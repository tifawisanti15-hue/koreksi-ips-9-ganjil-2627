package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.GeminiAiService
import com.example.ai.configureAppCheck
import com.example.auth.AuthScreen
import com.example.auth.authStateFlow
import com.example.auth.signOutUser
import com.example.data.CerdasIpsRepository
import com.example.model.TeacherSettings
import com.example.model.UiState
import com.example.ui.MainViewModel
import com.example.ui.components.AppDestination
import com.example.ui.components.ROUTE_ANALISIS
import com.example.ui.components.ROUTE_DASHBOARD
import com.example.ui.components.ROUTE_DATA_ASESMEN
import com.example.ui.components.ROUTE_HASIL_KOREKSI
import com.example.ui.components.ROUTE_KOREKSI_OTOMATIS
import com.example.ui.components.ROUTE_PANDUAN
import com.example.ui.components.ROUTE_PENGATURAN
import com.example.ui.components.ROUTE_PESERTA_DIDIK
import com.example.ui.components.ROUTE_REKAPITULASI
import com.example.ui.components.ROUTE_UNGGAH_JAWABAN
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.AssessmentsScreen
import com.example.ui.screens.AutoGradingScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GuideAndApkScreen
import com.example.ui.screens.RecapScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudentResultScreen
import com.example.ui.screens.StudentsScreen
import com.example.ui.screens.UploadAnswerSheetsScreen
import com.example.ui.theme.CerdasIpsTheme
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.NavySecondary
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureAppCheck(this, intent)

        setContent {
            CerdasIpsTheme {
                val currentUser by Firebase.auth.authStateFlow()
                    .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

                if (currentUser == null) {
                    AuthScreen(onAuthSuccess = { })
                } else {
                    val user = currentUser!!
                    key(user.uid) {
                        MainAppShell(
                            currentUserId = user.uid,
                            userEmail = user.email
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainAppShell(
    currentUserId: String,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val viewModel: MainViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                MainViewModel(
                    repository = CerdasIpsRepository(app),
                    aiService = GeminiAiService(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
    val assessmentsState by viewModel.assessmentsState.collectAsStateWithLifecycle()
    val studentsState by viewModel.studentsState.collectAsStateWithLifecycle()
    val submissionsState by viewModel.submissionsState.collectAsStateWithLifecycle()
    val selectedAssessmentId by viewModel.selectedAssessmentId.collectAsStateWithLifecycle()
    val selectedStudentId by viewModel.selectedStudentId.collectAsStateWithLifecycle()
    val extractionState by viewModel.extractionState.collectAsStateWithLifecycle()
    val pgOcrState by viewModel.pgOcrState.collectAsStateWithLifecycle()
    val essayOcrState by viewModel.essayOcrState.collectAsStateWithLifecycle()
    val gradingBusy by viewModel.gradingBusy.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()

    val settings = (settingsState as? UiState.Success)?.data ?: TeacherSettings(userId = currentUserId)
    val assessments = (assessmentsState as? UiState.Success)?.data.orEmpty()
    val students = (studentsState as? UiState.Success)?.data.orEmpty()
    val submissions = (submissionsState as? UiState.Success)?.data.orEmpty()
    val activeAssessment = assessments.firstOrNull { it.id == selectedAssessmentId } ?: assessments.firstOrNull()

    val streamError = listOfNotNull(
        (settingsState as? UiState.Error)?.message,
        (assessmentsState as? UiState.Error)?.message,
        (studentsState as? UiState.Error)?.message,
        (submissionsState as? UiState.Error)?.message
    ).firstOrNull()

    val isInitialLoading = settingsState is UiState.Loading &&
        assessmentsState is UiState.Loading &&
        studentsState is UiState.Loading

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(actionMessage) {
        val msg = actionMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_DASHBOARD
    val currentDestination = AppDestination.entries.firstOrNull { it.route == currentRoute } ?: AppDestination.DASHBOARD

    val navigateTo: (AppDestination) -> Unit = { dest ->
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val bottomBarDestinations = remember {
        listOf(
            AppDestination.DASHBOARD,
            AppDestination.PESERTA_DIDIK,
            AppDestination.UNGGAH_JAWABAN,
            AppDestination.KOREKSI_OTOMATIS,
            AppDestination.REKAPITULASI
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 840.dp
        val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

        val drawerContent: @Composable () -> Unit = {
            DrawerMenuContent(
                teacherName = settings.teacherName,
                academicYear = settings.academicYear,
                currentDestination = currentDestination,
                onSelect = { dest ->
                    navigateTo(dest)
                    if (!isWideScreen) {
                        scope.launch { drawerState.close() }
                    }
                }
            )
        }

        val mainScaffold: @Composable () -> Unit = {
            Scaffold(
                contentWindowInsets = ScaffoldDefaults.contentWindowInsets,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = NavyPrimary,
                            titleContentColor = Color.White,
                            navigationIconContentColor = Color.White
                        ),
                        navigationIcon = {
                            if (!isWideScreen) {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("drawer_menu_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Menu,
                                        contentDescription = "Buka menu navigasi"
                                    )
                                }
                            }
                        },
                        title = {
                            Column {
                                Text(
                                    text = currentDestination.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = activeAssessment?.title ?: "CERDAS IPS • Kelas IX",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    )
                },
                bottomBar = {
                    if (!isWideScreen) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 4.dp
                        ) {
                            bottomBarDestinations.forEach { dest ->
                                val selected = currentDestination == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTo(dest) },
                                    icon = { Icon(dest.icon, contentDescription = dest.title) },
                                    label = {
                                        Text(
                                            text = dest.shortTitle,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = NavyPrimary,
                                        selectedTextColor = NavyPrimary,
                                        indicatorColor = EmeraldAccent.copy(alpha = 0.16f)
                                    ),
                                    modifier = Modifier.testTag("bottom_nav_${dest.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    if (!streamError.isNullOrBlank()) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = streamError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    if (isInitialLoading) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(color = NavyPrimary)
                                Text(
                                    text = "Memuat data asesmen CERDAS IPS...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = 980.dp)
                            ) {
                                CerdasIpsNavHost(
                                    navController = navController,
                                    viewModel = viewModel,
                                    settings = settings,
                                    assessments = assessments,
                                    activeAssessment = activeAssessment,
                                    students = students,
                                    selectedStudentId = selectedStudentId,
                                    submissions = submissions,
                                    extractionState = extractionState,
                                    pgOcrState = pgOcrState,
                                    essayOcrState = essayOcrState,
                                    gradingBusy = gradingBusy,
                                    userEmail = userEmail,
                                    onNavigate = navigateTo,
                                    onSignOut = {
                                        signOutUser(
                                            credentialManager = credentialManager,
                                            scope = scope
                                        )
                                    },
                                    onCameraDenied = {
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                "Izin kamera ditolak. Gunakan tombol Galeri atau input manual."
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isWideScreen) {
            PermanentNavigationDrawer(
                drawerContent = {
                    PermanentDrawerSheet(
                        modifier = Modifier.width(276.dp),
                        drawerContainerColor = MaterialTheme.colorScheme.surface
                    ) {
                        drawerContent()
                    }
                }
            ) {
                mainScaffold()
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        modifier = Modifier.width(292.dp),
                        drawerContainerColor = MaterialTheme.colorScheme.surface
                    ) {
                        drawerContent()
                    }
                }
            ) {
                mainScaffold()
            }
        }
    }
}

@Composable
private fun DrawerMenuContent(
    teacherName: String,
    academicYear: String,
    currentDestination: AppDestination,
    onSelect: (AppDestination) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Surface(
            color = NavyPrimary,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = EmeraldAccent.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.School,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "CERDAS IPS",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Kelas IX • $academicYear",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFA7F3D0)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = teacherName,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        HorizontalDivider()
        Spacer(Modifier.height(8.dp))

        AppDestination.entries.forEach { dest ->
            NavigationDrawerItem(
                selected = currentDestination == dest,
                onClick = { onSelect(dest) },
                icon = { Icon(dest.icon, contentDescription = null) },
                label = { Text(dest.title) },
                colors = NavigationDrawerItemDefaults.colors(
                    selectedContainerColor = NavySecondary.copy(alpha = 0.12f),
                    selectedIconColor = NavyPrimary,
                    selectedTextColor = NavyPrimary
                ),
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 2.dp)
                    .testTag("nav_item_${dest.route}")
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun CerdasIpsNavHost(
    navController: NavHostController,
    viewModel: MainViewModel,
    settings: TeacherSettings,
    assessments: List<com.example.model.Assessment>,
    activeAssessment: com.example.model.Assessment?,
    students: List<com.example.model.Student>,
    selectedStudentId: String?,
    submissions: List<com.example.model.Submission>,
    extractionState: UiState<com.example.ai.ExtractedAssessmentData>?,
    pgOcrState: UiState<com.example.ai.PgOcrResult>?,
    essayOcrState: UiState<com.example.ai.EssayOcrResult>?,
    gradingBusy: Boolean,
    userEmail: String?,
    onNavigate: (AppDestination) -> Unit,
    onSignOut: () -> Unit,
    onCameraDenied: () -> Unit
) {
    val context = LocalContext.current

    NavHost(
        navController = navController,
        startDestination = ROUTE_DASHBOARD,
        modifier = Modifier.fillMaxSize()
    ) {
        composable(ROUTE_DASHBOARD) {
            DashboardScreen(
                settings = settings,
                activeAssessment = activeAssessment,
                students = students,
                submissions = submissions,
                onNavigate = onNavigate
            )
        }
        composable(ROUTE_PESERTA_DIDIK) {
            StudentsScreen(
                students = students,
                onSaveStudent = viewModel::saveStudent,
                onDeleteStudent = viewModel::deleteStudent,
                onImportExcel = { uri -> viewModel.importStudentsFromExcel(context, uri) }
            )
        }
        composable(ROUTE_DATA_ASESMEN) {
            AssessmentsScreen(
                settings = settings,
                assessments = assessments,
                activeAssessment = activeAssessment,
                extractionState = extractionState,
                onSelectAssessment = viewModel::selectAssessment,
                onExtractDocuments = { soalUri, kisiUri, useBundled ->
                    viewModel.extractAssessmentDocuments(context, soalUri, kisiUri, useBundled)
                },
                onSaveAssessment = viewModel::saveAndConfirmAssessment,
                onDeleteAssessment = viewModel::deleteAssessment
            )
        }
        composable(ROUTE_UNGGAH_JAWABAN) {
            UploadAnswerSheetsScreen(
                settings = settings,
                assessment = activeAssessment,
                students = students,
                selectedStudentId = selectedStudentId,
                submissions = submissions,
                pgOcrState = pgOcrState,
                essayOcrState = essayOcrState,
                onSelectStudent = viewModel::selectStudent,
                onRunPgOcr = { asm, stu, sub, uri, cols, dir ->
                    viewModel.runPgOcr(context, asm, stu, sub, uri, cols, dir)
                },
                onSaveManualPg = viewModel::updateManualPgAnswers,
                onRunEssayOcr = { asm, stu, sub, uris ->
                    viewModel.runEssayOcr(context, asm, stu, sub, uris)
                },
                onSaveEssayTranscripts = viewModel::updateEssayTranscripts,
                onProceedToGrading = { onNavigate(AppDestination.KOREKSI_OTOMATIS) },
                onCameraDenied = onCameraDenied
            )
        }
        composable(ROUTE_KOREKSI_OTOMATIS) {
            AutoGradingScreen(
                assessment = activeAssessment,
                students = students,
                selectedStudentId = selectedStudentId,
                submissions = submissions,
                gradingBusy = gradingBusy,
                onSelectStudent = viewModel::selectStudent,
                onRunAiEssayGrading = viewModel::runAiEssayGrading,
                onSaveTeacherOverrides = viewModel::updateTeacherOverride,
                onOpenFullResult = { onNavigate(AppDestination.HASIL_KOREKSI) }
            )
        }
        composable(ROUTE_HASIL_KOREKSI) {
            StudentResultScreen(
                settings = settings,
                assessment = activeAssessment,
                students = students,
                selectedStudentId = selectedStudentId,
                submissions = submissions,
                onSelectStudent = viewModel::selectStudent
            )
        }
        composable(ROUTE_REKAPITULASI) {
            RecapScreen(
                settings = settings,
                assessment = activeAssessment,
                students = students,
                submissions = submissions,
                onEditStudentGrading = { studentId ->
                    viewModel.selectStudent(studentId)
                    onNavigate(AppDestination.KOREKSI_OTOMATIS)
                }
            )
        }
        composable(ROUTE_ANALISIS) {
            AnalyticsScreen(
                settings = settings,
                assessment = activeAssessment,
                students = students,
                submissions = submissions,
                onConfirmKktp = { kktp ->
                    viewModel.saveSettings(
                        settings.copy(
                            kktp = kktp,
                            kktpConfirmedByTeacher = true
                        )
                    )
                }
            )
        }
        composable(ROUTE_PENGATURAN) {
            SettingsScreen(
                settings = settings,
                userEmail = userEmail,
                onSaveSettings = viewModel::saveSettings,
                onExportBackup = {
                    viewModel.exportBackupJson(settings, assessments, students, submissions)
                },
                onRestoreBackup = viewModel::restoreBackupJson,
                onSignOut = onSignOut
            )
        }
        composable(ROUTE_PANDUAN) {
            GuideAndApkScreen()
        }
    }
}
