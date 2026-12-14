package com.example.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.data.ai.VideoMindAiService
import com.example.data.export.PdfExporter
import com.example.data.export.PptxExporter
import com.example.data.firebase.FirestoreStudyRepository
import com.example.data.local.AppOfflineDatabase
import com.example.data.network.ConnectivityObserver
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.youtube.YouTubeExtractor
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.screens.CompareVideosScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FlashcardsScreen
import com.example.ui.screens.FormulaLabScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PdfAudioScreen
import com.example.ui.screens.PowerPointScreen
import com.example.ui.screens.QuizScreen
import com.example.ui.screens.TutorChatScreen
import com.example.ui.screens.YoutubeToPdfScreen
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.VideoMindTheme
import com.example.ui.viewmodel.LibrarySessionViewModel
import com.example.ui.viewmodel.LibraryUiState
import com.example.ui.viewmodel.StudioToolsViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

object VideoMindRoutes {
    const val DASHBOARD = "dashboard"
    const val YOUTUBE_TO_PDF = "youtube_to_pdf"
    const val PDF_TO_AUDIO = "pdf_to_audio"
    const val TUTOR_CHAT = "tutor_chat"
    const val FLASHCARDS = "flashcards"
    const val QUIZ = "quiz"
    const val COMPARE_VIDEOS = "compare_videos"
    const val FORMULA_LAB = "formula_lab"
    const val POWERPOINT = "powerpoint"
    const val LIBRARY = "library"
}

@Composable
fun VideoMindRoot() {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val prefsRepo = remember(appContext) { UserPreferencesRepository(appContext) }
    val themeMode by prefsRepo.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
    val scope = rememberCoroutineScope()

    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val toggleTheme: () -> Unit = {
        val next = when (themeMode) {
            ThemeMode.SYSTEM -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.LIGHT
            ThemeMode.LIGHT -> ThemeMode.DARK
        }
        scope.launch {
            prefsRepo.setThemeMode(next)
        }
    }

    VideoMindTheme(themeMode = themeMode) {
        val user = currentUser
        if (user == null) {
            AuthScreen(
                onAuthSuccess = {
                    currentUser = Firebase.auth.currentUser
                }
            )
        } else {
            androidx.compose.runtime.key(user.uid) {
                AuthenticatedVideoMindApp(
                    user = user,
                    themeMode = themeMode,
                    onToggleTheme = toggleTheme,
                    onUserSignedOut = { currentUser = null }
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedVideoMindApp(
    user: FirebaseUser,
    themeMode: ThemeMode,
    onToggleTheme: () -> Unit,
    onUserSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val repository = remember(user.uid) {
        FirestoreStudyRepository(
            context = appContext,
            offlineDao = AppOfflineDatabase.getInstance(appContext).offlineStudyDao()
        )
    }
    val aiService = remember(user.uid) { VideoMindAiService() }
    val connectivityObserver = remember(appContext) { ConnectivityObserver(appContext) }
    val youtubeExtractor = remember { YouTubeExtractor() }
    val pdfExporter = remember(appContext) { PdfExporter(appContext) }
    val pptxExporter = remember(appContext) { PptxExporter(appContext) }

    val libraryVm: LibrarySessionViewModel = viewModel(
        key = "library_${user.uid}",
        factory = viewModelFactory {
            initializer {
                LibrarySessionViewModel(
                    currentUserId = user.uid,
                    repository = repository,
                    aiService = aiService,
                    connectivityObserver = connectivityObserver
                )
            }
        }
    )

    val studioVm: StudioToolsViewModel = viewModel(
        key = "studio_${user.uid}",
        factory = viewModelFactory {
            initializer {
                StudioToolsViewModel(
                    currentUserId = user.uid,
                    appContext = appContext,
                    repository = repository,
                    aiService = aiService,
                    youtubeExtractor = youtubeExtractor,
                    pdfExporter = pdfExporter,
                    pptxExporter = pptxExporter
                )
            }
        }
    )

    val navController = rememberNavController()

    val isOnline by libraryVm.isOnline.collectAsStateWithLifecycle()
    val documentsState by libraryVm.documentsState.collectAsStateWithLifecycle()
    val flashcardsState by libraryVm.flashcardsState.collectAsStateWithLifecycle()
    val quizAttemptsState by libraryVm.quizAttemptsState.collectAsStateWithLifecycle()
    val presentationsState by libraryVm.presentationsState.collectAsStateWithLifecycle()
    val comparisonsState by libraryVm.comparisonsState.collectAsStateWithLifecycle()
    val offlineDocuments by libraryVm.offlineDocuments.collectAsStateWithLifecycle()
    val exportedFiles by libraryVm.exportedFiles.collectAsStateWithLifecycle()
    val selectedDocId by libraryVm.selectedDocumentId.collectAsStateWithLifecycle()
    val actionMessage by libraryVm.actionMessage.collectAsStateWithLifecycle()
    val isGeneratingFlashcards by libraryVm.isGeneratingFlashcards.collectAsStateWithLifecycle()

    val documents = (documentsState as? LibraryUiState.Success)?.data ?: emptyList()
    val flashcards = (flashcardsState as? LibraryUiState.Success)?.data ?: emptyList()
    val presentations = (presentationsState as? LibraryUiState.Success)?.data ?: emptyList()
    val comparisons = (comparisonsState as? LibraryUiState.Success)?.data ?: emptyList()

    val urlInput by studioVm.urlInput.collectAsStateWithLifecycle()
    val options by studioVm.options.collectAsStateWithLifecycle()
    val videoPreviewState by studioVm.videoPreviewState.collectAsStateWithLifecycle()
    val docGenState by studioVm.docGenState.collectAsStateWithLifecycle()
    val diagramGeneratingChapter by studioVm.diagramGeneratingChapter.collectAsStateWithLifecycle()
    val diagramImageErrors by studioVm.diagramImageErrors.collectAsStateWithLifecycle()
    val isExportingPdf by studioVm.isExportingPdf.collectAsStateWithLifecycle()

    val tutorMessages by studioVm.tutorMessages.collectAsStateWithLifecycle()
    val tutorStreamingReply by studioVm.tutorStreamingReply.collectAsStateWithLifecycle()
    val tutorError by studioVm.tutorError.collectAsStateWithLifecycle()

    val quizQuestionsState by studioVm.quizQuestions.collectAsStateWithLifecycle()
    val quizEvaluations by studioVm.quizEvaluations.collectAsStateWithLifecycle()
    val isGradingQuiz by studioVm.isGradingQuiz.collectAsStateWithLifecycle()

    val comparisonState by studioVm.comparisonState.collectAsStateWithLifecycle()
    val formulaState by studioVm.formulaState.collectAsStateWithLifecycle()
    val presentationState by studioVm.presentationState.collectAsStateWithLifecycle()

    fun navigateSingleTop(route: String) {
        navController.navigate(route) {
            launchSingleTop = true
        }
    }

    fun navigateBackToDashboard() {
        if (!navController.popBackStack()) {
            navController.navigate(VideoMindRoutes.DASHBOARD) {
                launchSingleTop = true
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = VideoMindRoutes.DASHBOARD
    ) {
        composable(VideoMindRoutes.DASHBOARD) {
            DashboardScreen(
                userName = user.displayName?.takeIf { it.isNotBlank() } ?: user.email ?: "Estudante",
                isOnline = isOnline,
                themeMode = themeMode,
                documentsState = documentsState,
                flashcardsState = flashcardsState,
                quizAttemptsState = quizAttemptsState,
                offlineDocsCount = offlineDocuments.size,
                exportedFilesCount = exportedFiles.size,
                onToggleTheme = onToggleTheme,
                onSignOut = {
                    signOutUser(
                        credentialManager = credentialManager,
                        scope = scope,
                        onSignOutComplete = onUserSignedOut
                    )
                },
                onStartYoutubeToPdf = { prefillUrl ->
                    if (prefillUrl.isNotBlank()) {
                        studioVm.analyzeYouTubeUrl(prefillUrl)
                    }
                    navigateSingleTop(VideoMindRoutes.YOUTUBE_TO_PDF)
                },
                onOpenDocument = { doc ->
                    libraryVm.selectDocument(doc.id)
                    studioVm.openSavedDocument(doc)
                    navigateSingleTop(VideoMindRoutes.YOUTUBE_TO_PDF)
                },
                onNavigateAudio = { navigateSingleTop(VideoMindRoutes.PDF_TO_AUDIO) },
                onNavigateTutor = {
                    val targetId = selectedDocId ?: documents.firstOrNull()?.id
                    if (targetId != null) {
                        libraryVm.selectDocument(targetId)
                        studioVm.loadTutorConversation(targetId)
                    }
                    navigateSingleTop(VideoMindRoutes.TUTOR_CHAT)
                },
                onNavigateFlashcards = { navigateSingleTop(VideoMindRoutes.FLASHCARDS) },
                onNavigateQuiz = { navigateSingleTop(VideoMindRoutes.QUIZ) },
                onNavigateCompare = { navigateSingleTop(VideoMindRoutes.COMPARE_VIDEOS) },
                onNavigateFormulas = { navigateSingleTop(VideoMindRoutes.FORMULA_LAB) },
                onNavigatePowerPoint = { navigateSingleTop(VideoMindRoutes.POWERPOINT) },
                onNavigateLibrary = { navigateSingleTop(VideoMindRoutes.LIBRARY) }
            )
        }

        composable(VideoMindRoutes.YOUTUBE_TO_PDF) {
            YoutubeToPdfScreen(
                isOnline = isOnline,
                urlInput = urlInput,
                options = options,
                videoPreviewState = videoPreviewState,
                docGenState = docGenState,
                diagramGeneratingChapter = diagramGeneratingChapter,
                diagramImageErrors = diagramImageErrors,
                isExportingPdf = isExportingPdf,
                onUrlChange = studioVm::updateUrlInput,
                onAnalyzeUrl = studioVm::analyzeYouTubeUrl,
                onAttachAudioBytes = studioVm::transcribeFallbackAudio,
                onAttachManualNotes = studioVm::attachManualNotesToPreview,
                onUpdateOptions = studioVm::updateOptions,
                onGenerateDocument = studioVm::generateStudyDocument,
                onGenerateDiagramImage = studioVm::generateAiDiagramImageForChapter,
                onEditDocument = studioVm::updateActiveDocumentSummaryAndTitle,
                onExportPdf = { studioVm.exportActiveDocumentPdf() },
                onOpenInTutor = { docId ->
                    libraryVm.selectDocument(docId)
                    studioVm.loadTutorConversation(docId)
                    navigateSingleTop(VideoMindRoutes.TUTOR_CHAT)
                },
                onOpenInAudio = { docId ->
                    libraryVm.selectDocument(docId)
                    navigateSingleTop(VideoMindRoutes.PDF_TO_AUDIO)
                },
                onOpenInFlashcards = { docId ->
                    libraryVm.selectDocument(docId)
                    navigateSingleTop(VideoMindRoutes.FLASHCARDS)
                },
                onOpenInQuiz = { docId ->
                    libraryVm.selectDocument(docId)
                    navigateSingleTop(VideoMindRoutes.QUIZ)
                },
                onOpenInPowerPoint = { docId ->
                    libraryVm.selectDocument(docId)
                    navigateSingleTop(VideoMindRoutes.POWERPOINT)
                },
                onBack = ::navigateBackToDashboard
            )
        }

        composable(VideoMindRoutes.PDF_TO_AUDIO) {
            PdfAudioScreen(
                isOnline = isOnline,
                documents = documents,
                selectedDocId = selectedDocId,
                onExtractExternalPdfScript = studioVm::extractPdfScript,
                onRegisterAudioExport = studioVm::registerAudioExportFile,
                onBack = ::navigateBackToDashboard
            )
        }

        composable(VideoMindRoutes.TUTOR_CHAT) {
            TutorChatScreen(
                isOnline = isOnline,
                documents = documents,
                selectedDocId = selectedDocId,
                messages = tutorMessages,
                streamingReply = tutorStreamingReply,
                tutorError = tutorError,
                onSelectDocument = { docId ->
                    libraryVm.selectDocument(docId)
                    studioVm.loadTutorConversation(docId)
                },
                onSendPrompt = studioVm::sendTutorPrompt,
                onBack = ::navigateBackToDashboard
            )
        }

        composable(VideoMindRoutes.FLASHCARDS) {
            FlashcardsScreen(
                isOnline = isOnline,
                documents = documents,
                flashcards = flashcards,
                selectedDocId = selectedDocId,
                isGenerating = isGeneratingFlashcards,
                actionMessage = actionMessage,
                onClearMessage = libraryVm::clearActionMessage,
                onGenerateForDoc = libraryVm::generateFlashcardsForDocument,
                onCreateManual = libraryVm::createManualFlashcard,
                onReviewCard = libraryVm::reviewFlashcard,
                onBack = ::navigateBackToDashboard
            )
        }

        composable(VideoMindRoutes.QUIZ) {
            QuizScreen(
                isOnline = isOnline,
                documents = documents,
                selectedDocId = selectedDocId,
                quizQuestionsState = quizQuestionsState,
                evaluations = quizEvaluations,
                isGrading = isGradingQuiz,
                onGenerateQuiz = { doc ->
                    libraryVm.selectDocument(doc.id)
                    studioVm.generateQuiz(doc)
                },
                onSubmitAnswers = studioVm::submitQuizAnswers,
                onReviewInTutor = { docId ->
                    libraryVm.selectDocument(docId)
                    studioVm.loadTutorConversation(docId)
                    navigateSingleTop(VideoMindRoutes.TUTOR_CHAT)
                },
                onBack = ::navigateBackToDashboard
            )
        }

        composable(VideoMindRoutes.COMPARE_VIDEOS) {
            CompareVideosScreen(
                isOnline = isOnline,
                comparisonState = comparisonState,
                onCompareVideos = studioVm::compareYouTubeVideos,
                onBack = ::navigateBackToDashboard
            )
        }

        composable(VideoMindRoutes.FORMULA_LAB) {
            FormulaLabScreen(
                isOnline = isOnline,
                formulaState = formulaState,
                onAnalyzeFormula = studioVm::analyzeFormulaInput,
                onBack = ::navigateBackToDashboard
            )
        }

        composable(VideoMindRoutes.POWERPOINT) {
            PowerPointScreen(
                isOnline = isOnline,
                documents = documents,
                selectedDocId = selectedDocId,
                presentationState = presentationState,
                onGenerateSlides = studioVm::generatePowerPointFromDocument,
                onBack = ::navigateBackToDashboard
            )
        }

        composable(VideoMindRoutes.LIBRARY) {
            LibraryScreen(
                isOnline = isOnline,
                documents = documents,
                presentations = presentations,
                comparisons = comparisons,
                exportedFiles = exportedFiles,
                onOpenDocument = { doc ->
                    libraryVm.selectDocument(doc.id)
                    studioVm.openSavedDocument(doc)
                    navigateSingleTop(VideoMindRoutes.YOUTUBE_TO_PDF)
                },
                onToggleOffline = libraryVm::toggleOfflineDownload,
                onDeleteDocument = libraryVm::deleteDocument,
                onBack = ::navigateBackToDashboard
            )
        }
    }
}
