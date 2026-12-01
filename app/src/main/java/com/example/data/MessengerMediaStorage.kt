package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.storage.storage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.UUID

data class UploadedMediaResult(
    val url: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val usedStorageBucket: Boolean
)

object MessengerMediaStorage {
    private const val TAG = "MediaStorage"
    const val MAX_FILE_SIZE_BYTES = 100L * 1024L * 1024L

    fun queryUriMetadata(context: Context, uri: Uri): Triple<String, String, Long> {
        val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
        var name = "attachment_${System.currentTimeMillis()}"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (cursor.moveToFirst()) {
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
            }
        }
        if (size <= 0L) {
            try {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length > 0L) size = afd.length
                }
            } catch (_: Exception) {
            }
        }
        return Triple(name, mime, size)
    }

    suspend fun uploadMediaWithFallback(
        context: Context,
        storageFolder: String,
        uri: Uri,
        onProgress: (Float) -> Unit = {}
    ): Result<UploadedMediaResult> {
        return try {
            val (fileName, mimeType, sizeBytes) = queryUriMetadata(context, uri)
            if (sizeBytes > MAX_FILE_SIZE_BYTES) {
                return Result.failure(IllegalArgumentException("File exceeds 100 MB limit"))
            }

            // Try Firebase Storage first if configured/enabled in Firebase Console
            val storageUrl = tryUploadToFirebaseStorage(storageFolder, fileName, uri, onProgress)
            if (storageUrl != null) {
                return Result.success(
                    UploadedMediaResult(
                        url = storageUrl,
                        fileName = fileName,
                        mimeType = mimeType,
                        sizeBytes = sizeBytes,
                        usedStorageBucket = true
                    )
                )
            }

            // Graceful fallback for Firestore-only provisioning: inline compressed image or small clip
            onProgress(0.6f)
            val fallbackDataUri = when {
                mimeType.startsWith("image/") -> compressImageToDataUri(context, uri, maxDim = 640, quality = 70)
                else -> readSmallFileToDataUri(context, uri, mimeType, maxBytes = 280_000)
            }
            onProgress(1f)
            if (fallbackDataUri != null) {
                Result.success(
                    UploadedMediaResult(
                        url = fallbackDataUri,
                        fileName = fileName,
                        mimeType = mimeType,
                        sizeBytes = sizeBytes,
                        usedStorageBucket = false
                    )
                )
            } else {
                Result.failure(
                    IllegalStateException(
                        "File exceeds inline preview size (280 KB). Enable Firebase Storage in the Firebase Console to upload large videos/files."
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Media upload failed", e)
            Result.failure(e)
        }
    }

    suspend fun uploadVoiceFileWithFallback(
        file: File,
        storageFolder: String,
        onProgress: (Float) -> Unit = {}
    ): Result<UploadedMediaResult> {
        return try {
            if (file.length() > MAX_FILE_SIZE_BYTES) {
                return Result.failure(IllegalArgumentException("Voice file exceeds 100 MB limit"))
            }
            val uri = Uri.fromFile(file)
            val storageUrl = tryUploadToFirebaseStorage(storageFolder, file.name, uri, onProgress)
            if (storageUrl != null) {
                return Result.success(
                    UploadedMediaResult(
                        url = storageUrl,
                        fileName = file.name,
                        mimeType = "audio/mp4",
                        sizeBytes = file.length(),
                        usedStorageBucket = true
                    )
                )
            }
            onProgress(0.7f)
            val bytes = file.readBytes()
            if (bytes.size <= 280_000) {
                val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                onProgress(1f)
                Result.success(
                    UploadedMediaResult(
                        url = "data:audio/mp4;base64,$b64",
                        fileName = file.name,
                        mimeType = "audio/mp4",
                        sizeBytes = file.length(),
                        usedStorageBucket = false
                    )
                )
            } else {
                Result.failure(
                    IllegalStateException("Voice clip too long without Firebase Storage enabled.")
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun tryUploadToFirebaseStorage(
        folder: String,
        fileName: String,
        uri: Uri,
        onProgress: (Float) -> Unit
    ): String? {
        return try {
            val ref = Firebase.storage.reference.child("$folder/${UUID.randomUUID()}_$fileName")
            val task = ref.putFile(uri)
            task.addOnProgressListener { snap ->
                if (snap.totalByteCount > 0) {
                    onProgress(snap.bytesTransferred.toFloat() / snap.totalByteCount.toFloat())
                }
            }
            task.await()
            ref.downloadUrl.await().toString()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Firebase Storage unavailable (${e.message}); using Firestore fallback")
            null
        }
    }
}
