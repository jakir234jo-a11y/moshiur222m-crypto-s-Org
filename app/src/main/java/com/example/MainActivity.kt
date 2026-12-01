package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
import com.example.notifications.BackgroundMessagingService
import com.example.notifications.IncomingAlertCoordinator
import com.example.notifications.NotificationHelper
import com.example.ui.components.OrbitalAnimatedLogo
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
                LaunchedEffect(user?.uid) {
                    if (user == null) {
                        IncomingAlertCoordinator.resetSession()
                        BackgroundMessagingService.stop(applicationContext)
                    }
                }
                AnimatedContent(
                    targetState = user?.uid,
                    transitionSpec = {
                        (fadeIn(tween(280, easing = FastOutSlowInEasing)) +
                            scaleIn(initialScale = 0.96f, animationSpec = tween(280, easing = FastOutSlowInEasing)))
                            .togetherWith(fadeOut(tween(200)))
                    },
                    label = "root_auth_transition"
                ) { activeUid ->
                if (activeUid == null || user == null) {
                    AuthScreen(onAuthSuccess = {})
                } else {
                    val windowSizeClass = calculateWindowSizeClass(this@MainActivity)
                    val uid = user.uid
                    var retryKey by remember(uid) { mutableIntStateOf(0) }
                    key(uid, retryKey) {
                        val scope = rememberCoroutineScope()
                        val credentialManager = remember { CredentialManager.create(this@MainActivity) }
                        val callManager = remember(uid) {
                            WebRtcCallManager(applicationContext, socialCallRepo, scope)
                        }
                        DisposableEffect(callManager) {
                            onDispose { callManager.release() }
                        }

                        val sessionVm: MainSessionViewModel = viewModel(
                            key = "session_${uid}_$retryKey",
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

                        // Sync online presence and foreground alert state with lifecycle
                        val lifecycleOwner = LocalLifecycleOwner.current
                        DisposableEffect(lifecycleOwner, uid) {
                            val observer = LifecycleEventObserver { _, event ->
                                when (event) {
                                    Lifecycle.Event.ON_START -> {
                                        IncomingAlertCoordinator.setAppForeground(true)
                                        sessionVm.setOnlinePresence(true)
                                    }
                                    Lifecycle.Event.ON_STOP -> {
                                        IncomingAlertCoordinator.setAppForeground(false)
                                        sessionVm.setOnlinePresence(false)
                                    }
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

                        val screenPhase = when (publicProfileState) {
                            is UiState.Loading -> "loading"
                            is UiState.Error -> "error"
                            is UiState.Success -> {
                                val prof = (publicProfileState as UiState.Success).data
                                when {
                                    prof == null -> "setup"
                                    appLockEnabled && !appUnlocked -> "locked"
                                    else -> "main"
                                }
                            }
                        }

                        AnimatedContent(
                            targetState = screenPhase,
                            transitionSpec = {
                                (fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                                    scaleIn(initialScale = 0.97f, animationSpec = tween(260, easing = FastOutSlowInEasing)))
                                    .togetherWith(fadeOut(tween(180)))
                            },
                            label = "session_phase_transition"
                        ) { phase ->
                        when (phase) {
                            "loading" -> {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    OrbitalAnimatedLogo(size = 96.dp)
                                    Spacer(Modifier.height(18.dp))
                                    Text(
                                        text = "MS Messenger",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(26.dp),
                                        strokeWidth = 2.5.dp
                                    )
                                }
                            }
                            "error" -> {
                                val errorMsg = (publicProfileState as? UiState.Error)?.message ?: "Unknown error"
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    OrbitalAnimatedLogo(size = 72.dp)
                                    Spacer(Modifier.height(16.dp))
                                    Text(
                                        text = "Unable to load your profile",
                                        style = MaterialTheme.typography.titleLarge,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = errorMsg,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(20.dp))
                                    Button(onClick = { retryKey++ }) {
                                        Text("Retry")
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedButton(onClick = {
                                        callManager.endCallLocally()
                                        signOutUser(
                                            credentialManager = credentialManager,
                                            scope = scope,
                                            beforeSignOut = { userRepo.setOnlineStatus(false) }
                                        )
                                    }) {
                                        Text("Log Out")
                                    }
                                }
                            }
                            "setup" -> {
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
                            }
                            "locked" -> {
                                AppLockScreen(onVerifyPin = { pin -> sessionVm.unlockWithPin(pin) })
                            }
                            else -> {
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
