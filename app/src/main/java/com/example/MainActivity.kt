package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.VisionAiService
import com.example.data.PreferencesManager
import com.example.data.ScanRepository
import com.example.firebase.configureAppCheck
import com.example.firebase.signOutUser
import com.example.model.AppLanguage
import com.example.tts.TtsController
import com.example.ui.components.SettingsBottomSheet
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.SavedScreen
import com.example.ui.screens.ScanDetailScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OpticalCyanContainer
import com.example.ui.theme.SmartVisionTheme
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.SmartVisionViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class AppTab(val testTag: String) {
    SCAN("nav_scan_tab"),
    HISTORY("nav_history_tab"),
    SAVED("nav_saved_tab")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE Compose UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            SmartVisionTheme {
                SmartVisionRoot()
            }
        }
    }
}

@Composable
private fun SmartVisionRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        // Key composition and ViewModel strictly by UID so sign-out/switch resets listeners cleanly
        key(user.uid) {
            AuthenticatedSmartVisionApp(
                currentUserId = user.uid,
                userEmail = user.email,
                userName = user.displayName
            )
        }
    }
}

@Composable
private fun AuthenticatedSmartVisionApp(
    currentUserId: String,
    userEmail: String?,
    userName: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: SmartVisionViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                SmartVisionViewModel(
                    repository = ScanRepository(db),
                    aiService = VisionAiService(),
                    preferences = PreferencesManager(app),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val ttsController = remember(context) { TtsController(context) }
    DisposableEffect(ttsController) {
        onDispose { ttsController.shutdown() }
    }

    val scansState by viewModel.scansState.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    val autoScanEnabled by viewModel.autoScanEnabled.collectAsStateWithLifecycle()
    val speechRate by viewModel.speechRate.collectAsStateWithLifecycle()
    val analysisState by viewModel.analysisState.collectAsStateWithLifecycle()
    val liveDetection by viewModel.liveDetection.collectAsStateWithLifecycle()
    val isLiveDetecting by viewModel.isLiveDetecting.collectAsStateWithLifecycle()
    val selectedScan by viewModel.selectedScan.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val streamingAnswer by viewModel.streamingAnswer.collectAsStateWithLifecycle()
    val isAskingFollowUp by viewModel.isAskingFollowUp.collectAsStateWithLifecycle()
    val isTranslating by viewModel.isTranslating.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()

    val isSpeaking by ttsController.isSpeaking.collectAsStateWithLifecycle()
    val activeSpeechId by ttsController.activeSpeechId.collectAsStateWithLifecycle()
    val ttsNotice by ttsController.ttsNotice.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(AppTab.SCAN) }
    var showSettings by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearBanner()
    }

    LaunchedEffect(ttsNotice) {
        val msg = ttsNotice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        ttsController.clearNotice()
    }

    val detail = selectedScan
    if (detail != null) {
        Scaffold(
            containerColor = ObsidianVoid,
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { _ ->
            ScanDetailScreen(
                scan = detail,
                messages = messages,
                streamingAnswer = streamingAnswer,
                isAskingFollowUp = isAskingFollowUp,
                isTranslating = isTranslating,
                isSpeaking = isSpeaking,
                activeSpeechId = activeSpeechId,
                onBack = {
                    ttsController.stop()
                    viewModel.closeScanDetail()
                },
                onTogglePin = { viewModel.togglePin(detail) },
                onDelete = {
                    ttsController.stop()
                    viewModel.deleteScan(detail)
                },
                onToggleSpeak = {
                    if (isSpeaking && activeSpeechId == detail.id) {
                        ttsController.stop()
                    } else {
                        ttsController.speak(
                            text = detail.buildSpeechText(),
                            language = detail.appLanguage,
                            speechRate = speechRate,
                            itemId = detail.id
                        )
                    }
                },
                onTranslate = { target ->
                    ttsController.stop()
                    viewModel.translateSelectedScan(target)
                },
                onAskFollowUp = { q -> viewModel.askFollowUp(q) }
            )
        }
    } else {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianVoid)
        ) {
            val useNavRail = maxWidth >= 840.dp

            Scaffold(
                containerColor = ObsidianVoid,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!useNavRail) {
                        NavigationBar(
                            containerColor = ObsidianSurface.copy(alpha = 0.96f),
                            tonalElevation = 0.dp
                        ) {
                            AppTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = tabLabel(tab, language)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tabLabel(tab, language),
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = OpticalCyan,
                                        selectedTextColor = OpticalCyan,
                                        indicatorColor = OpticalCyanContainer,
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary
                                    ),
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(modifier = Modifier.fillMaxSize()) {
                    if (useNavRail) {
                        NavigationRail(
                            containerColor = ObsidianSurface
                        ) {
                            AppTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = tabLabel(tab, language)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tabLabel(tab, language),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = OpticalCyan,
                                        selectedTextColor = OpticalCyan,
                                        indicatorColor = OpticalCyanContainer,
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary
                                    ),
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        val contentPadding = if (useNavRail) PaddingValues(bottom = 16.dp) else innerPadding
                        when (currentTab) {
                            AppTab.SCAN -> ScannerScreen(
                                language = language,
                                autoScanEnabled = autoScanEnabled,
                                liveDetection = liveDetection,
                                isLiveDetecting = isLiveDetecting,
                                analysisState = analysisState,
                                onToggleLanguage = viewModel::toggleLanguage,
                                onToggleAutoScan = viewModel::setAutoScanEnabled,
                                onLiveFrame = viewModel::onLiveFrameAvailable,
                                onAnalyzeBitmap = { bitmap, hint ->
                                    viewModel.analyzeAndSaveBitmap(
                                        appContext = context.applicationContext,
                                        bitmap = bitmap,
                                        hintName = hint,
                                        onComplete = { /* Detail opens automatically via selectedScan */ }
                                    )
                                },
                                onDismissAnalysisError = viewModel::clearAnalysisError,
                                onOpenSettings = { showSettings = true },
                                bottomContentPadding = contentPadding
                            )

                            AppTab.HISTORY -> HistoryScreen(
                                scansState = scansState,
                                language = language,
                                onOpenScan = viewModel::openScan,
                                onTogglePin = viewModel::togglePin,
                                onDeleteScan = { viewModel.deleteScan(it) },
                                onGoToScanner = { currentTab = AppTab.SCAN },
                                onOpenSettings = { showSettings = true },
                                bottomContentPadding = contentPadding
                            )

                            AppTab.SAVED -> SavedScreen(
                                scansState = scansState,
                                language = language,
                                isSpeaking = isSpeaking,
                                activeSpeechId = activeSpeechId,
                                onOpenScan = viewModel::openScan,
                                onTogglePin = viewModel::togglePin,
                                onToggleSpeak = { scan ->
                                    if (isSpeaking && activeSpeechId == scan.id) {
                                        ttsController.stop()
                                    } else {
                                        ttsController.speak(
                                            text = scan.buildSpeechText(),
                                            language = scan.appLanguage,
                                            speechRate = speechRate,
                                            itemId = scan.id
                                        )
                                    }
                                },
                                onGoToScanner = { currentTab = AppTab.SCAN },
                                onOpenSettings = { showSettings = true },
                                bottomContentPadding = contentPadding
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSettings) {
        SettingsBottomSheet(
            userEmail = userEmail,
            userName = userName,
            language = language,
            autoScanEnabled = autoScanEnabled,
            speechRate = speechRate,
            onSelectLanguage = viewModel::setLanguage,
            onToggleAutoScan = viewModel::setAutoScanEnabled,
            onChangeSpeechRate = viewModel::setSpeechRate,
            onSignOut = {
                ttsController.stop()
                signOutUser(credentialManager, scope)
            },
            onDismiss = { showSettings = false }
        )
    }
}

@Composable
private fun tabLabel(tab: AppTab, language: AppLanguage): String = when (tab) {
    AppTab.SCAN -> if (language == AppLanguage.HINDI) "स्कैन" else stringResource(R.string.nav_scan)
    AppTab.HISTORY -> if (language == AppLanguage.HINDI) "इतिहास" else stringResource(R.string.nav_history)
    AppTab.SAVED -> if (language == AppLanguage.HINDI) "सहेजे गए" else stringResource(R.string.nav_saved)
}

private fun tabIcon(tab: AppTab, selected: Boolean) = when (tab) {
    AppTab.SCAN -> if (selected) Icons.Rounded.QrCodeScanner else Icons.Outlined.QrCodeScanner
    AppTab.HISTORY -> if (selected) Icons.Rounded.History else Icons.Outlined.History
    AppTab.SAVED -> if (selected) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder
}
