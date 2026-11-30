package com.example.media

import android.annotation.SuppressLint
import android.content.Context
import android.provider.ContactsContract
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.tasks.await

data class DeviceContactItem(
    val name: String,
    val phoneOrEmail: String
)

data class LocationSnapshot(
    val latitude: Double,
    val longitude: Double,
    val label: String
)

object DeviceHelpers {
    fun readDeviceContacts(context: Context): List<DeviceContactItem> {
        val result = mutableListOf<DeviceContactItem>()
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Email.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Email.ADDRESS
                ),
                null,
                null,
                ContactsContract.CommonDataKinds.Email.DISPLAY_NAME + " ASC"
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.DISPLAY_NAME)
                val emailIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.ADDRESS)
                while (cursor.moveToNext() && result.size < 100) {
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                    val email = if (emailIdx >= 0) cursor.getString(emailIdx) else null
                    if (!name.isNullOrBlank() && !email.isNullOrBlank()) {
                        result.add(DeviceContactItem(name = name, phoneOrEmail = email))
                    }
                }
            }
        } catch (_: Exception) {
        }
        return result.distinctBy { it.phoneOrEmail.lowercase() }
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(context: Context): LocationSnapshot? {
        return try {
            val client = LocationServices.getFusedLocationProviderClient(context)
            val loc = client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null).await()
                ?: client.lastLocation.await()
            loc?.let {
                LocationSnapshot(
                    latitude = it.latitude,
                    longitude = it.longitude,
                    label = "%.4f, %.4f".format(it.latitude, it.longitude)
                )
            }
        } catch (_: Exception) {
            null
        }
    }
}
