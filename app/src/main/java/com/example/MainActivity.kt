package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.roomtape.ar.api.ArAvailability
import com.example.roomtape.ar.arcore.ArCoreAvailabilityHelper
import com.example.roomtape.core.AppContainer
import com.example.roomtape.core.diagnostics.DiagnosticsLogger
import com.example.roomtape.core.geometry.RoomTapeGeometry
import com.example.roomtape.core.model.AppSettings
import com.example.roomtape.export.PlanExporter
import com.example.roomtape.feature.capture.RoomCaptureScreen
import com.example.roomtape.feature.editor.PlanEditorScreen
import com.example.roomtape.feature.measure.QuickMeasureScreen
import com.example.roomtape.feature.projects.HomeScreen
import com.example.roomtape.feature.projects.OnboardingScreen
import com.example.roomtape.feature.settings.SettingsScreen
import com.example.roomtape.feature.settings.UnitConverterScreen
import com.example.ui.theme.RoomTapeTheme
import kotlinx.coroutines.launch

private object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val MEASURE = "measure"
    const val ACCURACY_LAB = "accuracy_lab"
    const val CONVERTER = "converter"
    const val SETTINGS = "settings"
    const val EDITOR = "editor/{projectId}"
    const val CAPTURE = "capture/{projectId}/{levelId}"
    fun editor(projectId: String) = "editor/$projectId"
    fun capture(projectId: String, levelId: String) = "capture/$projectId/$levelId"
}

class MainActivity : ComponentActivity() {
    private lateinit var container: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        container = AppContainer(applicationContext)
        enableEdgeToEdge()

        setContent {
            val settings by container.settingsStore.settingsFlow.collectAsState(initial = AppSettings())
            val projects by container.repository.projectSummaries.collectAsState(initial = emptyList())
            val quickSaves by container.repository.quickSaves.collectAsState(initial = emptyList())
            val accuracyTrials by container.repository.accuracyTrials.collectAsState(initial = emptyList())
            val scope = rememberCoroutineScope()
            val homeSnackbar = remember { SnackbarHostState() }
            val arAvailability = remember { ArCoreAvailabilityHelper.checkAvailability(applicationContext) }
            val arCoreVersion = remember { ArCoreAvailabilityHelper.getInstalledVersion(applicationContext) ?: "not-installed" }

            RoomTapeTheme(themeMode = settings.themeMode) {
                val navController = rememberNavController()
                val startDest = if (settings.onboardingCompleted) Routes.HOME else Routes.ONBOARDING

                NavHost(navController = navController, startDestination = startDest) {
                    composable(Routes.ONBOARDING) {
                        OnboardingScreen(
                            onGetStarted = {
                                scope.launch {
                                    container.settingsStore.update { it.copy(onboardingCompleted = true) }
                                }
                                navController.navigate(Routes.HOME) {
                                    popUpTo(Routes.ONBOARDING) { inclusive = true }
                                }
                            }
                        )
                    }

                    composable(Routes.HOME) {
                        HomeScreen(
                            projects = projects,
                            quickSaves = quickSaves,
                            units = settings.defaultUnits,
                            arAvailability = arAvailability,
                            isDebugBuild = BuildConfig.DEBUG,
                            snackbarHostState = homeSnackbar,
                            onOpenQuickMeasure = { navController.navigate(Routes.MEASURE) },
                            onOpenAccuracyLab = { navController.navigate(Routes.ACCURACY_LAB) },
                            onCreateProject = { name, firstLvl ->
                                scope.launch {
                                    val (proj, _) = container.repository.createProject(name, firstLvl)
                                    navController.navigate(Routes.editor(proj.id))
                                }
                            },
                            onOpenProject = { id -> navController.navigate(Routes.editor(id)) },
                            onRenameProject = { id, newName ->
                                scope.launch { container.repository.renameProject(id, newName) }
                            },
                            onDuplicateProject = { id ->
                                scope.launch {
                                    container.repository.duplicateProject(id)
                                    homeSnackbar.showSnackbar("Project duplicated")
                                }
                            },
                            onBackupProjectZip = { id ->
                                scope.launch {
                                    val zip = container.repository.exportProjectZip(id)
                                    if (zip != null) {
                                        PlanExporter.shareFiles(this@MainActivity, listOf(zip), "application/zip", "RoomTape Backup")
                                    } else {
                                        homeSnackbar.showSnackbar("Could not create backup zip")
                                    }
                                }
                            },
                            onDeleteProject = { id ->
                                scope.launch {
                                    val snapshot = container.repository.deleteProject(id)
                                    if (snapshot != null) {
                                        val res = homeSnackbar.showSnackbar(
                                            message = "Deleted ${snapshot.first.name}",
                                            actionLabel = "Undo",
                                            duration = SnackbarDuration.Long
                                        )
                                        if (res == SnackbarResult.ActionPerformed) {
                                            container.repository.restoreProject(snapshot)
                                        }
                                    }
                                }
                            },
                            onImportZip = { uri ->
                                scope.launch {
                                    val ok = container.repository.importProjectZip(uri)
                                    homeSnackbar.showSnackbar(if (ok) "Project imported" else "Invalid backup zip file")
                                }
                            },
                            onDeleteQuickSave = { qsId ->
                                scope.launch { container.repository.deleteQuickSave(qsId) }
                            },
                            onOpenConverter = { navController.navigate(Routes.CONVERTER) },
                            onOpenSettings = { navController.navigate(Routes.SETTINGS) }
                        )
                    }

                    composable(Routes.MEASURE) {
                        QuickMeasureScreen(
                            settings = settings,
                            isAccuracyLabMode = false,
                            accuracyTrials = accuracyTrials,
                            onSaveQuickSave = { qs -> scope.launch { container.repository.saveQuickSave(qs) } },
                            onCopyPhotoUri = { uri -> container.repository.copyPhotoToPrivateStorage(uri) },
                            onLogAccuracyTrial = { t -> scope.launch { container.repository.logAccuracyTrial(t) } },
                            onShareTrialsCsv = {
                                val csv = DiagnosticsLogger.writeTrialsCsvFile(applicationContext, accuracyTrials)
                                PlanExporter.shareFiles(this@MainActivity, listOf(csv), "text/csv", "RoomTape Accuracy Trials")
                            },
                            onClose = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.ACCURACY_LAB) {
                        QuickMeasureScreen(
                            settings = settings,
                            isAccuracyLabMode = true,
                            accuracyTrials = accuracyTrials,
                            onSaveQuickSave = { qs -> scope.launch { container.repository.saveQuickSave(qs) } },
                            onCopyPhotoUri = { uri -> container.repository.copyPhotoToPrivateStorage(uri) },
                            onLogAccuracyTrial = { t -> scope.launch { container.repository.logAccuracyTrial(t) } },
                            onShareTrialsCsv = {
                                val csv = DiagnosticsLogger.writeTrialsCsvFile(applicationContext, accuracyTrials)
                                PlanExporter.shareFiles(this@MainActivity, listOf(csv), "text/csv", "RoomTape Accuracy Trials")
                            },
                            onClose = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = Routes.EDITOR,
                        arguments = listOf(navArgument("projectId") { type = NavType.StringType })
                    ) { entry ->
                        val projectId = entry.arguments?.getString("projectId") ?: return@composable
                        val levels by container.repository.observeLevels(projectId).collectAsState(initial = emptyList())
                        var projectName by remember(projectId) { mutableStateOf("Floor Plan") }
                        var activeLevelId by remember(projectId) { mutableStateOf("") }

                        LaunchedEffect(projectId) {
                            projectName = container.repository.getProject(projectId)?.name ?: "Floor Plan"
                        }
                        LaunchedEffect(levels) {
                            if (activeLevelId.isBlank() && levels.isNotEmpty()) {
                                activeLevelId = levels.first().id
                            }
                        }

                        PlanEditorScreen(
                            projectName = projectName,
                            levels = levels,
                            activeLevelId = activeLevelId,
                            units = settings.defaultUnits,
                            canScanWithAr = arAvailability == ArAvailability.READY || BuildConfig.DEBUG,
                            onSelectLevel = { activeLevelId = it },
                            onAddLevel = { name, copyFrom ->
                                scope.launch {
                                    val created = container.repository.addLevel(projectId, name, copyFrom)
                                    activeLevelId = created.id
                                }
                            },
                            onSaveLevel = { lvl -> scope.launch { container.repository.saveLevel(lvl) } },
                            onOpenRoomScan = { lvl -> navController.navigate(Routes.capture(projectId, lvl.id)) },
                            onExportPdf = {
                                scope.launch {
                                    val file = PlanExporter.exportProjectPdf(applicationContext, projectName, levels, settings.defaultUnits)
                                    PlanExporter.shareFiles(this@MainActivity, listOf(file), "application/pdf", "$projectName PDF")
                                }
                            },
                            onExportImages = { fmt ->
                                scope.launch {
                                    val files = PlanExporter.exportLevelImages(applicationContext, projectName, levels, settings.defaultUnits, fmt)
                                    PlanExporter.shareFiles(this@MainActivity, files, fmt.mimeType, "$projectName (${fmt.label})")
                                }
                            },
                            onExportZip = {
                                scope.launch {
                                    val zip = container.repository.exportProjectZip(projectId)
                                    if (zip != null) {
                                        PlanExporter.shareFiles(this@MainActivity, listOf(zip), "application/zip", "$projectName Backup")
                                    }
                                }
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = Routes.CAPTURE,
                        arguments = listOf(
                            navArgument("projectId") { type = NavType.StringType },
                            navArgument("levelId") { type = NavType.StringType }
                        )
                    ) { entry ->
                        val projectId = entry.arguments?.getString("projectId") ?: return@composable
                        val levelId = entry.arguments?.getString("levelId") ?: return@composable

                        RoomCaptureScreen(
                            settings = settings,
                            defaultCeilingM = 2.4384,
                            defaultWallThicknessM = 0.1143,
                            units = settings.defaultUnits,
                            onSaveRoom = { savedRoom, linkedFromRoomId, linkedFromOpeningId ->
                                scope.launch {
                                    val levels = container.repository.getLevels(projectId)
                                    val target = levels.firstOrNull { it.id == levelId } ?: return@launch
                                    val finalRoom = if (linkedFromRoomId != null && linkedFromOpeningId != null) {
                                        val roomA = target.rooms.firstOrNull { it.id == linkedFromRoomId }
                                        val wallA = roomA?.walls?.firstOrNull { w -> w.openings.any { it.id == linkedFromOpeningId } }
                                        val doorB = savedRoom.walls.firstNotNullOfOrNull { w -> w.openings.firstOrNull { !it.type.isWindow }?.let { w to it } }
                                        if (roomA != null && wallA != null && doorB != null) {
                                            RoomTapeGeometry.joinRoomByDoorway(roomA, wallA.id, linkedFromOpeningId, savedRoom, doorB.first.id, doorB.second.id)
                                        } else savedRoom
                                    } else savedRoom
                                    container.repository.saveLevel(target.copy(rooms = target.rooms + finalRoom))
                                }
                            },
                            onClose = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.CONVERTER) {
                        UnitConverterScreen(settings = settings, onBack = { navController.popBackStack() })
                    }

                    composable(Routes.SETTINGS) {
                        val bundlePreview = remember(accuracyTrials) {
                            DiagnosticsLogger.buildBundleText(applicationContext, arCoreVersion, accuracyTrials)
                        }
                        SettingsScreen(
                            settings = settings,
                            debugBundlePreview = bundlePreview,
                            arCoreVersion = arCoreVersion,
                            onUpdateSettings = { fn -> scope.launch { container.settingsStore.update(fn) } },
                            onOpenAccuracyLab = { navController.navigate(Routes.ACCURACY_LAB) },
                            onShareDebugBundle = {
                                val file = DiagnosticsLogger.writeDebugBundleFile(applicationContext, arCoreVersion, accuracyTrials)
                                PlanExporter.shareFiles(this@MainActivity, listOf(file), "text/plain", "RoomTape Debug Bundle")
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
