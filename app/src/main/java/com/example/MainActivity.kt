package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.SupportChatService
import com.example.firebase.configureAppCheck
import com.example.firebase.signOutUser
import com.example.ui.SupportChatViewModel
import com.example.ui.screens.AppSelectorScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.SupportChatScreen
import com.example.ui.theme.DocMindTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

private const val REQUIRE_LOGIN = false
private const val TEST_SESSION_KEY = "test_session"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // App Check MUST run first before any UI or Firebase AI operation
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )

        setContent {
            DocMindTheme(darkTheme = false) {
                val context = LocalContext.current
                val appContext = remember(context) { context.applicationContext }
                val credentialManager = remember(appContext) {
                    CredentialManager.create(appContext)
                }
                val scope = rememberCoroutineScope()

                var currentUser by remember {
                    mutableStateOf(if (REQUIRE_LOGIN) Firebase.auth.currentUser else null)
                }

                if (REQUIRE_LOGIN) {
                    DisposableEffect(Unit) {
                        val listener = FirebaseAuth.AuthStateListener { auth ->
                            currentUser = auth.currentUser
                        }
                        Firebase.auth.addAuthStateListener(listener)
                        onDispose {
                            Firebase.auth.removeAuthStateListener(listener)
                        }
                    }
                }

                val sessionKey: String? = if (REQUIRE_LOGIN) currentUser?.uid else TEST_SESSION_KEY

                Crossfade(
                    targetState = sessionKey,
                    animationSpec = tween(durationMillis = 360),
                    label = "auth_screen_transition"
                ) { uid ->
                    if (uid == null) {
                        LoginScreen(credentialManager = credentialManager)
                    } else {
                        key(uid) {
                            val factory = remember(uid) {
                                viewModelFactory {
                                    initializer {
                                        SupportChatViewModel(SupportChatService(appContext))
                                    }
                                }
                            }
                            val viewModel: SupportChatViewModel = viewModel(
                                key = uid,
                                factory = factory
                            )
                            val selectedApp by viewModel.selectedApp.collectAsStateWithLifecycle()
                            val selectedModel by viewModel.selectedModel.collectAsStateWithLifecycle()
                            val autoSwitchNotice by viewModel.autoSwitchNotice.collectAsStateWithLifecycle()
                            val messages by viewModel.messages.collectAsStateWithLifecycle()
                            val status by viewModel.status.collectAsStateWithLifecycle()

                            val handleSignOut: (() -> Unit)? = if (REQUIRE_LOGIN) {
                                {
                                    viewModel.stopGeneration()
                                    signOutUser(credentialManager, scope)
                                }
                            } else {
                                null
                            }

                            Crossfade(
                                targetState = selectedApp,
                                animationSpec = tween(durationMillis = 260),
                                label = "app_selector_chat_transition"
                            ) { app ->
                                if (app == null) {
                                    AppSelectorScreen(
                                        onSelectApp = viewModel::selectApp,
                                        onSignOut = handleSignOut
                                    )
                                } else {
                                    SupportChatScreen(
                                        selectedApp = app,
                                        selectedModel = selectedModel,
                                        autoSwitchNotice = autoSwitchNotice,
                                        messages = messages,
                                        status = status,
                                        onSelectModel = viewModel::selectModel,
                                        onDismissAutoSwitchNotice = viewModel::dismissAutoSwitchNotice,
                                        onSendMessage = viewModel::sendMessage,
                                        onStopGeneration = viewModel::stopGeneration,
                                        onDismissError = viewModel::dismissError,
                                        onResetConversation = viewModel::resetConversation,
                                        onBackToApps = viewModel::clearSelectedApp,
                                        onSignOut = handleSignOut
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
