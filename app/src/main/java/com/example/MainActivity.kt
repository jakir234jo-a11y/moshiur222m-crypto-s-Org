package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.call.WebRtcCallManager
import com.example.data.ChatRepository
import com.example.data.PreferencesManager
import com.example.data.SocialCallRepository
import com.example.data.UiState
import com.example.data.UserRepository
import com.example.data.authStateFlow
import com.example.data.signOutUser
import com.example.notifications.NotificationHelper
import com.example.ui.screens.AppLockScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.MainAdaptiveShell
import com.example.ui.screens.ProfileSetupScreen
import com.example.ui.theme.MsMessengerTheme
import com.example.ui.viewmodel.ChatDetailViewModel
import com.example.ui.viewmodel.MainSessionViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val pendingInviteCode = mutableStateOf<String?>(null)

    private val prefs by lazy { PreferencesManager(applicationContext) }
    private val firestore by lazy {
        FirebaseFirestore.getInstance(applicationContext.getString(R.string.firestore_database_id))
    }
    private val userRepo by lazy { UserRepository(firestore) }
    private val chatRepo by lazy { ChatRepository(firestore) }
    private val socialCallRepo by lazy { SocialCallRepository(firestore) }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractInviteCode(intent)

        lifecycleScope.launch(Dispatchers.IO) {
            NotificationHelper.ensureChannels(applicationContext)
        }

        setContent {
            val themeModePref by prefs.themeModeFlow.collectAsStateWithLifecycle(initialValue = "system")
            val firebaseUser by remember { Firebase.auth.authStateFlow() }
                .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

            MsMessengerTheme(themeMode = themeModePref) {
                val user = firebaseUser
                if (user == null) {
                    AuthScreen(onAuthSuccess = {})
                } else {
                    val windowSizeClass = calculateWindowSizeClass(this)
                    val uid = user.uid
                    key(uid) {
                        val scope = rememberCoroutineScope()
                        val credentialManager = remember { CredentialManager.create(this@MainActivity) }
                        val callManager = remember(uid) {
                            WebRtcCallManager(applicationContext, socialCallRepo, scope)
                        }
                        DisposableEffect(callManager) {
                            onDispose { callManager.release() }
                        }

                        val sessionVm: MainSessionViewModel = viewModel(
                            key = "session_$uid",
                            factory = viewModelFactory {
                                initializer {
                                    MainSessionViewModel(
                                        currentUserId = uid,
                                        currentUserEmail = user.email.orEmpty(),
                                        userRepo = userRepo,
                                        chatRepo = chatRepo,
                                        socialCallRepo = socialCallRepo,
                                        prefs = prefs
                                    )
                                }
                            }
                        )
                        val chatDetailVm: ChatDetailViewModel = viewModel(
                            key = "chat_$uid",
                            factory = viewModelFactory {
                                initializer {
                                    ChatDetailViewModel(
                                        currentUserId = uid,
                                        chatRepo = chatRepo
                                    )
                                }
                            }
                        )

                        val publicProfileState by sessionVm.publicProfileState.collectAsStateWithLifecycle()
                        val appLockEnabled by sessionVm.appLockEnabled.collectAsStateWithLifecycle()
                        val appUnlocked by sessionVm.appUnlocked.collectAsStateWithLifecycle()
                        val isBusy by sessionVm.isBusy.collectAsStateWithLifecycle()

                        // Sync online presence with lifecycle
                        val lifecycleOwner = LocalLifecycleOwner.current
                        DisposableEffect(lifecycleOwner, uid) {
                            val observer = LifecycleEventObserver { _, event ->
                                when (event) {
                                    Lifecycle.Event.ON_START -> sessionVm.setOnlinePresence(true)
                                    Lifecycle.Event.ON_STOP -> sessionVm.setOnlinePresence(false)
                                    else -> Unit
                                }
                            }
                            lifecycleOwner.lifecycle.addObserver(observer)
                            onDispose {
                                lifecycleOwner.lifecycle.removeObserver(observer)
                            }
                        }

                        // Sync FCM token when profile exists
                        LaunchedEffect(publicProfileState) {
                            if ((publicProfileState as? UiState.Success)?.data != null) {
                                try {
                                    FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                                        if (!token.isNullOrBlank()) {
                                            sessionVm.syncFcmToken(token)
                                        }
                                    }
                                } catch (_: Exception) {
                                }
                            }
                        }

                        when (val profileRes = publicProfileState) {
                            is UiState.Loading -> {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                            }
                            is UiState.Error,
                            is UiState.Success -> {
                                val profile = (profileRes as? UiState.Success)?.data
                                if (profile == null) {
                                    ProfileSetupScreen(
                                        initialDisplayName = user.displayName.orEmpty(),
                                        initialEmail = user.email.orEmpty(),
                                        initialPhotoUrl = user.photoUrl?.toString(),
                                        isBusy = isBusy,
                                        onSaveProfile = { username, displayName, about, uri ->
                                            sessionVm.saveProfile(
                                                context = this@MainActivity,
                                                username = username,
                                                displayName = displayName,
                                                about = about,
                                                avatarUri = uri,
                                                existingAvatarUrl = user.photoUrl?.toString()
                                            )
                                        }
                                    )
                                } else if (appLockEnabled && !appUnlocked) {
                                    AppLockScreen(onVerifyPin = { pin -> sessionVm.unlockWithPin(pin) })
                                } else {
                                    val invite by pendingInviteCode
                                    MainAdaptiveShell(
                                        windowWidthSizeClass = windowSizeClass.widthSizeClass,
                                        sessionVm = sessionVm,
                                        chatDetailVm = chatDetailVm,
                                        callManager = callManager,
                                        prefs = prefs,
                                        initialInviteCode = invite,
                                        onInviteConsumed = { pendingInviteCode.value = null },
                                        onLogout = {
                                            callManager.endCallLocally()
                                            signOutUser(
                                                credentialManager = credentialManager,
                                                scope = scope,
                                                beforeSignOut = { userRepo.setOnlineStatus(false) }
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractInviteCode(intent)
    }

    private fun extractInviteCode(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "msmessenger" && data.host == "join") {
            val code = data.lastPathSegment?.trim()?.uppercase()
            if (!code.isNullOrBlank()) {
                pendingInviteCode.value = code
            }
        }
    }
}
