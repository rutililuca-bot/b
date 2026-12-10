package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.AuthScreen
import com.example.auth.signOut
import com.example.data.FirestoreShiftRepository
import com.example.data.ShiftRepository
import com.example.engine.ShiftEngine
import com.example.export.ExportUtils
import com.example.ui.CloudSyncStatus
import com.example.ui.OpsTab
import com.example.ui.ShiftViewModel
import com.example.ui.components.BulkSwapSheet
import com.example.ui.components.CellQuickMenuSheet
import com.example.ui.components.CycleReprogramSheet
import com.example.ui.components.OlimpicoBackdrop
import com.example.ui.components.OlimpicoHeaderBar
import com.example.ui.components.OperatorEditSheet
import com.example.ui.components.PdfExportScope
import com.example.ui.components.PdfExportSheet
import com.example.ui.components.SettingsAndBackupSheet
import com.example.ui.components.SwapRequestSheet
import com.example.ui.components.SwapRequestsSheet
import com.example.ui.components.TwoShiftCoverageSheet
import com.example.ui.components.launchWhatsAppSwapMessage
import com.example.ui.screens.MonthlyGridScreen
import com.example.ui.screens.MonthlySummaryScreen
import com.example.ui.screens.SearchDayScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.theme.LocalShiftPalette
import com.example.ui.theme.OlimpicoGold
import com.example.ui.theme.OlimpicoNightDeep
import com.example.ui.theme.TurniH24Theme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppContent()
        }
    }
}

@Composable
fun AppContent() {
    val appScope = rememberCoroutineScope()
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
        TurniH24Theme {
            AuthScreen(
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                authScope = appScope,
            )
        }
    } else {
        val uid = user.uid
        key(uid) {
            val viewModel: ShiftViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        ShiftViewModel(
                            cloudRepository = FirestoreShiftRepository(db),
                            localRepository = ShiftRepository(app.applicationContext),
                            currentUserId = uid,
                            userEmail = user.email,
                        )
                    }
                },
            )
            TurniH24App(
                viewModel = viewModel,
                appScope = appScope,
                onSignedOut = { currentUser = null },
            )
        }
    }
}

@Composable
fun TurniH24App(
    viewModel: ShiftViewModel,
    appScope: kotlinx.coroutines.CoroutineScope,
    onSignedOut: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    BackHandler(enabled = state.selectedTab != OpsTab.OGGI) {
        viewModel.selectTab(OpsTab.OGGI)
    }

    val jsonExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val json = viewModel.exportConfigJson()
            ExportUtils.writeTextToUri(context, uri, json).fold(
                onSuccess = { viewModel.showMessage("Backup JSON esportato con successo.") },
                onFailure = { viewModel.showMessage("Errore esportazione JSON: ${it.message}") },
            )
        }
    }

    val jsonImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            ExportUtils.readTextFromUri(context, uri).fold(
                onSuccess = { raw -> viewModel.importConfigJson(raw) },
                onFailure = { viewModel.showMessage("Errore lettura file: ${it.message}") },
            )
        }
    }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            ExportUtils.exportMonthToCSV(
                context = context,
                targetUri = uri,
                year = state.selectedYear,
                month = state.selectedMonth,
                operators = state.monthlyGrid.activeOperators,
                anchorISO = state.config.anchorISO,
                overrides = state.config.overrides,
            ).fold(
                onSuccess = { viewModel.showMessage("CSV esportato: ${ExportUtils.csvFileName(state.selectedYear, state.selectedMonth)}") },
                onFailure = { viewModel.showMessage("Errore salvataggio CSV: ${it.message}") },
            )
        }
    }

    var pendingPdfDownload by remember { mutableStateOf<Pair<String, ByteArray>?>(null) }

    val pdfCreateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val payload = pendingPdfDownload
        pendingPdfDownload = null
        if (uri != null && payload != null) {
            ExportUtils.writeBytesToUri(context, uri, payload.second).fold(
                onSuccess = { viewModel.showMessage("PDF salvato: ${payload.first}") },
                onFailure = { viewModel.showMessage("Errore salvataggio PDF: ${it.message}") },
            )
        }
    }

    val triggerExportCsv: () -> Unit = {
        csvExportLauncher.launch(ExportUtils.csvFileName(state.selectedYear, state.selectedMonth))
    }

    val triggerSystemPrint: () -> Unit = {
        ExportUtils.printMonthPDF(
            context = context,
            year = state.selectedYear,
            month = state.selectedMonth,
            operators = state.monthlyGrid.activeOperators,
            anchorISO = state.config.anchorISO,
            overrides = state.config.overrides,
        )
    }

    fun generatePdfPayload(
        scope: PdfExportScope,
        operator: com.example.engine.Operator?,
    ): Pair<String, ByteArray> {
        return if (scope == PdfExportScope.SINGLE_OPERATOR && operator != null) {
            val fileName = ExportUtils.pdfOperatorFileName(
                operatorName = operator.name,
                year = state.selectedYear,
                month = state.selectedMonth,
            )
            val bytes = ExportUtils.buildOperatorMonthPdfBytes(
                year = state.selectedYear,
                month = state.selectedMonth,
                operator = operator,
                anchorISO = state.config.anchorISO,
                overrides = state.config.overrides,
            )
            fileName to bytes
        } else {
            val fileName = ExportUtils.pdfTeamFileName(state.selectedYear, state.selectedMonth)
            val bytes = ExportUtils.buildTeamMonthPdfBytes(
                year = state.selectedYear,
                month = state.selectedMonth,
                operators = state.monthlyGrid.activeOperators,
                anchorISO = state.config.anchorISO,
                overrides = state.config.overrides,
            )
            fileName to bytes
        }
    }

    fun buildShareBodyText(
        scope: PdfExportScope,
        operator: com.example.engine.Operator?,
    ): String {
        return if (scope == PdfExportScope.SINGLE_OPERATOR && operator != null) {
            ExportUtils.buildOperatorShareText(
                year = state.selectedYear,
                month = state.selectedMonth,
                operator = operator,
                anchorISO = state.config.anchorISO,
                overrides = state.config.overrides,
            )
        } else {
            ExportUtils.buildTeamShareText(
                year = state.selectedYear,
                month = state.selectedMonth,
                operators = state.monthlyGrid.activeOperators,
                anchorISO = state.config.anchorISO,
                overrides = state.config.overrides,
            )
        }
    }

    TurniH24Theme(themeMode = state.config.themeMode) {
        val palette = LocalShiftPalette.current
        val pendingSwaps = state.pendingSwapCount
        val badgeTransition = rememberInfiniteTransition(label = "swap_badge_pulse")
        val badgeAlpha by badgeTransition.animateFloat(
            initialValue = 1f,
            targetValue = 0.25f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 600),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "swap_badge_alpha",
        )

        OlimpicoBackdrop(isDark = palette.isDark) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavRail = maxWidth >= 600.dp
                val navBarBg = if (palette.isDark) Color(0xEB0B132B) else Color(0xF5FFFFFF)

                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    topBar = {
                        OlimpicoHeaderBar(
                            useNavRail = useNavRail,
                            syncStatus = state.syncStatus,
                            pendingSwaps = pendingSwaps,
                            badgeAlpha = badgeAlpha,
                            onOpenSwaps = { viewModel.openSwapRequestsSheet() },
                            onOpenPdfExport = { viewModel.openPdfExportSheet() },
                            onExportCsv = triggerExportCsv,
                            onToggleTheme = { viewModel.cycleThemeMode() },
                            onOpenSettings = { viewModel.openSettingsSheet() },
                        )
                    },
                    bottomBar = {
                        if (!useNavRail) {
                            Column {
                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = OlimpicoGold.copy(alpha = if (palette.isDark) 0.5f else 0.3f),
                                )
                                NavigationBar(
                                    containerColor = navBarBg,
                                ) {
                                    OpsTab.entries.forEach { tab ->
                                        val selected = state.selectedTab == tab
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { viewModel.selectTab(tab) },
                                            icon = {
                                                Icon(
                                                    imageVector = tabIcon(tab, selected),
                                                    contentDescription = tab.title,
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = tab.title,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            },
                                            colors = if (palette.isDark) {
                                                NavigationBarItemDefaults.colors(
                                                    selectedIconColor = OlimpicoNightDeep,
                                                    selectedTextColor = OlimpicoGold,
                                                    indicatorColor = OlimpicoGold,
                                                    unselectedIconColor = Color(0xFF94A3B8),
                                                    unselectedTextColor = Color(0xFF94A3B8),
                                                )
                                            } else {
                                                NavigationBarItemDefaults.colors()
                                            },
                                            modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                                        )
                                    }
                                }
                            }
                        }
                    },
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        if (useNavRail) {
                            NavigationRail(
                                containerColor = navBarBg,
                            ) {
                                OpsTab.entries.forEach { tab ->
                                    val selected = state.selectedTab == tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(tab) },
                                        icon = {
                                            Icon(
                                                imageVector = tabIcon(tab, selected),
                                                contentDescription = tab.title,
                                            )
                                        },
                                        label = { Text(tab.title) },
                                        colors = if (palette.isDark) {
                                            NavigationRailItemDefaults.colors(
                                                selectedIconColor = OlimpicoNightDeep,
                                                selectedTextColor = OlimpicoGold,
                                                indicatorColor = OlimpicoGold,
                                                unselectedIconColor = Color(0xFF94A3B8),
                                                unselectedTextColor = Color(0xFF94A3B8),
                                            )
                                        } else {
                                            NavigationRailItemDefaults.colors()
                                        },
                                        modifier = Modifier.testTag("nav_rail_${tab.name.lowercase()}"),
                                    )
                                }
                            }
                        }

                    when (state.selectedTab) {
                        OpsTab.OGGI -> TodayScreen(
                            state = state,
                            onStepDay = viewModel::stepInspectedDate,
                            onJumpToToday = viewModel::jumpToToday,
                            onEditCell = viewModel::openCellEditor,
                            onOpenTwoShiftCoverage = viewModel::openTwoShiftCoverage,
                        )
                        OpsTab.CERCA -> SearchDayScreen(
                            state = state,
                            onSelectDate = viewModel::selectSearchDate,
                            onStepDate = viewModel::stepSearchDate,
                            onSelectOperator = viewModel::selectSearchOperator,
                            onEditCell = viewModel::openCellEditor,
                            onOpenTwoShiftCoverage = viewModel::openTwoShiftCoverage,
                        )
                        OpsTab.GRIGLIA -> MonthlyGridScreen(
                            state = state,
                            onStepMonth = viewModel::stepMonth,
                            onJumpCurrentMonth = viewModel::jumpToCurrentMonth,
                            onCellClick = viewModel::openCellEditor,
                            onOperatorClick = viewModel::openOperatorEditor,
                            onDayHeaderClick = viewModel::openDayInSearch,
                            onOpenTeamSettings = viewModel::openSettingsSheet,
                            onOpenTwoShiftCoverage = viewModel::openTwoShiftCoverage,
                        )
                        OpsTab.RIEPILOGO -> MonthlySummaryScreen(
                            state = state,
                            onStepMonth = viewModel::stepMonth,
                            onExportCsvFile = triggerExportCsv,
                            onShareCsv = {
                                val csv = ExportUtils.buildMonthCSV(
                                    year = state.selectedYear,
                                    month = state.selectedMonth,
                                    operators = state.monthlyGrid.activeOperators,
                                    anchorISO = state.config.anchorISO,
                                    overrides = state.config.overrides,
                                )
                                ExportUtils.shareText(
                                    context = context,
                                    title = "Condividi Riepilogo CSV",
                                    subject = "Riepilogo Turni H24 ${state.selectedMonth}/${state.selectedYear}",
                                    content = csv,
                                    mimeType = "text/csv",
                                )
                            },
                            onOpenPdfExport = viewModel::openPdfExportSheet,
                        )
                    }
                }
            }

            state.editingCell?.let { target ->
                val resolved = ShiftEngine.resolveCell(state.config, target.operator, target.date)
                CellQuickMenuSheet(
                    config = state.config,
                    cell = resolved,
                    onApplyShift = { code, note, customStart, customEnd, customHours ->
                        viewModel.applyShiftOverride(
                            operator = target.operator,
                            date = target.date,
                            code = code,
                            note = note,
                            customStart = customStart,
                            customEnd = customEnd,
                            customHours = customHours,
                        )
                    },
                    onResetToBase = {
                        viewModel.clearShiftOverride(target.operator, target.date)
                    },
                    onRequestSwap = {
                        viewModel.openSwapRequestComposer(target.operator, target.date)
                    },
                    onRestartCycleHere = {
                        viewModel.openCycleReprogrammer(target.operator, target.date)
                    },
                    onDismiss = viewModel::closeCellEditor,
                )
            }

            state.swapRequestTarget?.let { target ->
                SwapRequestSheet(
                    config = state.config,
                    requester = target.operator,
                    requesterDate = target.date,
                    onSubmit = { colleague, type, targetDate, note ->
                        viewModel.submitSwapRequest(
                            requester = target.operator,
                            target = colleague,
                            type = type,
                            requesterDate = target.date,
                            targetDate = targetDate,
                            note = note,
                        )
                    },
                    onDismiss = viewModel::closeSwapRequestComposer,
                )
            }

            if (state.showSwapRequestsSheet) {
                SwapRequestsSheet(
                    config = state.config,
                    highlightedRequestId = state.recentlyCreatedSwapId,
                    onAccept = viewModel::acceptSwapRequest,
                    onReject = viewModel::rejectSwapRequest,
                    onDelete = viewModel::deleteSwapRequest,
                    onSendWhatsApp = { req -> launchWhatsAppSwapMessage(context, req) },
                    onOpenBulkSwap = { viewModel.openBulkSwapSheet() },
                    onDismiss = viewModel::closeSwapRequestsSheet,
                )
            }

            state.editingOperator?.let { op ->
                OperatorEditSheet(
                    operator = op,
                    anchorDate = state.config.anchorDate,
                    onSave = { name, offset, enabled ->
                        viewModel.saveOperatorConfig(op.id, name, offset, enabled)
                    },
                    onReprogramCycle = {
                        viewModel.openCycleReprogrammer(op, state.todayDate)
                    },
                    onOpenBulkSwap = {
                        viewModel.openBulkSwapSheet(initialOperatorId = op.id)
                    },
                    onDeleteJolly = if (op.isJolly) ({ viewModel.removeJollyOperator(op.id) }) else null,
                    onDismiss = viewModel::closeOperatorEditor,
                )
            }

            state.reprogramTarget?.let { target ->
                CycleReprogramSheet(
                    config = state.config,
                    initialOperator = target.operator,
                    initialDate = target.date,
                    onApply = viewModel::applyCycleReprogram,
                    onDismiss = viewModel::closeCycleReprogrammer,
                )
            }

            if (state.showPdfExportSheet) {
                val monthLabel = com.example.engine.UtcDate.monthLabelIt(state.selectedYear, state.selectedMonth)
                PdfExportSheet(
                    config = state.config,
                    selectedYear = state.selectedYear,
                    selectedMonth = state.selectedMonth,
                    onStepMonth = viewModel::stepMonth,
                    onDownloadPdf = { scope, op ->
                        val payload = generatePdfPayload(scope, op)
                        pendingPdfDownload = payload
                        pdfCreateLauncher.launch(payload.first)
                    },
                    onSharePdf = { scope, op ->
                        val (fileName, bytes) = generatePdfPayload(scope, op)
                        val subject = if (scope == PdfExportScope.SINGLE_OPERATOR && op != null) {
                            "Turni ${op.name} — $monthLabel"
                        } else {
                            "Turni Squadra H24 — $monthLabel"
                        }
                        val body = buildShareBodyText(scope, op)
                        ExportUtils.sharePdfFile(
                            context = context,
                            fileName = fileName,
                            pdfBytes = bytes,
                            chooserTitle = "Condividi PDF Turni",
                            subject = subject,
                            textBody = body,
                        ).onFailure { err ->
                            viewModel.showMessage("Errore condivisione PDF: ${err.localizedMessage ?: "fallito"}")
                        }
                    },
                    onOpenWhatsApp = { scope, op ->
                        ExportUtils.openWhatsAppWithText(context, buildShareBodyText(scope, op))
                    },
                    onSendEmail = { scope, op ->
                        val subject = if (scope == PdfExportScope.SINGLE_OPERATOR && op != null) {
                            "Turni ${op.name} $monthLabel"
                        } else {
                            "Turni $monthLabel"
                        }
                        ExportUtils.openEmailWithSummary(
                            context = context,
                            subject = subject,
                            body = buildShareBodyText(scope, op),
                        )
                    },
                    onSystemPrint = {
                        viewModel.closePdfExportSheet()
                        triggerSystemPrint()
                    },
                    onDismiss = viewModel::closePdfExportSheet,
                )
            }

            if (state.showSettingsSheet) {
                SettingsAndBackupSheet(
                    config = state.config,
                    userEmail = state.userEmail,
                    isOnline = state.syncStatus is CloudSyncStatus.Online,
                    selectedYear = state.selectedYear,
                    selectedMonth = state.selectedMonth,
                    onUpdateAnchorDate = viewModel::updateAnchorDate,
                    onAddJolly = { viewModel.addJollyOperator() },
                    onRemoveJolly = viewModel::removeJollyOperator,
                    onRenameOperator = viewModel::renameOperator,
                    onSetThemeMode = viewModel::setThemeMode,
                    onExportJsonFile = {
                        jsonExportLauncher.launch("turni_h24_backup.json")
                    },
                    onShareJson = {
                        ExportUtils.shareText(
                            context = context,
                            title = "Condividi Backup JSON",
                            subject = "Configurazione Turni H24",
                            content = viewModel.exportConfigJson(),
                            mimeType = "application/json",
                        )
                    },
                    onImportJsonFile = {
                        jsonImportLauncher.launch(arrayOf("application/json", "text/plain"))
                    },
                    onClearMonthOverrides = viewModel::clearAllOverridesInMonth,
                    onResetDefault = viewModel::resetAllToDefault,
                    onOpenBulkSwap = { viewModel.openBulkSwapSheet() },
                    onSignOut = {
                        viewModel.closeSettingsSheet()
                        signOut(
                            credentialManager = credentialManager,
                            scope = appScope,
                            onSignOutComplete = onSignedOut,
                        )
                    },
                    onDismiss = viewModel::closeSettingsSheet,
                )
            }

            if (state.showBulkSwapSheet) {
                BulkSwapSheet(
                    config = state.config,
                    selectedYear = state.selectedYear,
                    selectedMonth = state.selectedMonth,
                    initialOperatorId = state.bulkSwapInitialOperatorId,
                    onApply = viewModel::applyBulkSwap,
                    onDismiss = viewModel::closeBulkSwapSheet,
                )
            }

            state.twoShiftTargetDate?.let { targetDate ->
                TwoShiftCoverageSheet(
                    config = state.config,
                    date = targetDate,
                    onApply = viewModel::applyTwoShiftCoverage,
                    onDismiss = viewModel::closeTwoShiftCoverage,
                )
            }
        }
        }
    }
}

private fun tabIcon(tab: OpsTab, selected: Boolean) = when (tab) {
    OpsTab.OGGI -> if (selected) Icons.Filled.Today else Icons.Outlined.Today
    OpsTab.CERCA -> if (selected) Icons.Filled.Search else Icons.Outlined.Search
    OpsTab.GRIGLIA -> if (selected) Icons.Filled.CalendarMonth else Icons.Outlined.CalendarMonth
    OpsTab.RIEPILOGO -> if (selected) Icons.Filled.Assessment else Icons.Outlined.Assessment
}
