package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CloudScheduleSnapshot
import com.example.data.FirestoreShiftRepository
import com.example.data.ShiftJsonCodec
import com.example.data.ShiftRepository
import com.example.engine.AppThemeMode
import com.example.engine.DailyCoverageResult
import com.example.engine.LiveHandoverSnapshot
import com.example.engine.MonthlyGridData
import com.example.engine.Operator
import com.example.engine.ResolvedCell
import com.example.engine.ShiftCode
import com.example.engine.ShiftEngine
import com.example.engine.ShiftOverride
import com.example.engine.ShiftScheduleConfig
import com.example.engine.SwapRequest
import com.example.engine.SwapRequestStatus
import com.example.engine.SwapRequestType
import com.example.engine.UtcDate
import java.util.UUID
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class OpsTab(val title: String) {
    OGGI("Oggi"),
    CERCA("Cerca Turno"),
    GRIGLIA("Griglia"),
    RIEPILOGO("Riepilogo"),
}

sealed interface CloudSyncStatus {
    data object Connecting : CloudSyncStatus
    data object Online : CloudSyncStatus
    data class Error(val message: String) : CloudSyncStatus
}

data class EditingCellTarget(
    val operator: Operator,
    val date: UtcDate,
)

data class ShiftUiState(
    val isLoaded: Boolean = false,
    val syncStatus: CloudSyncStatus = CloudSyncStatus.Connecting,
    val userEmail: String? = null,
    val config: ShiftScheduleConfig = ShiftEngine.defaultConfig(),
    val selectedTab: OpsTab = OpsTab.OGGI,
    val todayDate: UtcDate = UtcDate.todayLocal(),
    val inspectedDate: UtcDate = UtcDate.todayLocal(),
    val searchDate: UtcDate = UtcDate.todayLocal(),
    val searchOperatorId: String? = null,
    val currentHour: Int = UtcDate.currentHourLocal(),
    val selectedYear: Int = UtcDate.todayLocal().year,
    val selectedMonth: Int = UtcDate.todayLocal().month,
    val monthlyGrid: MonthlyGridData = ShiftEngine.buildMonthlyGrid(
        ShiftEngine.defaultConfig(),
        UtcDate.todayLocal().year,
        UtcDate.todayLocal().month,
    ),
    val inspectedCoverage: DailyCoverageResult = ShiftEngine.computeDayCoverage(
        ShiftEngine.defaultConfig(),
        UtcDate.todayLocal(),
    ),
    val liveHandover: LiveHandoverSnapshot = ShiftEngine.computeLiveHandover(
        ShiftEngine.defaultConfig(),
        UtcDate.todayLocal(),
        UtcDate.currentHourLocal(),
    ),
    val editingCell: EditingCellTarget? = null,
    val editingOperator: Operator? = null,
    val showSettingsSheet: Boolean = false,
    val swapRequestTarget: EditingCellTarget? = null,
    val showSwapRequestsSheet: Boolean = false,
    val reprogramTarget: EditingCellTarget? = null,
    val showPdfExportSheet: Boolean = false,
    val showBulkSwapSheet: Boolean = false,
    val bulkSwapInitialOperatorId: String? = null,
    val twoShiftTargetDate: UtcDate? = null,
    val recentlyCreatedSwapId: String? = null,
    val snackbarMessage: String? = null,
) {
    val inspectedCellsByOperator: Map<String, ResolvedCell>
        get() = config.operators.filter { it.enabled }.associate { op ->
            op.id to ShiftEngine.resolveCell(config, op, inspectedDate)
        }

    val pendingSwapCount: Int
        get() = config.swapRequests.count { it.status == SwapRequestStatus.PENDING }
}

private sealed interface CloudStreamState {
    data object Loading : CloudStreamState
    data class Ready(val snapshot: CloudScheduleSnapshot) : CloudStreamState
    data class Failed(val message: String) : CloudStreamState
}

class ShiftViewModel(
    private val cloudRepository: FirestoreShiftRepository,
    private val localRepository: ShiftRepository,
    private val currentUserId: String,
    userEmail: String?,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ShiftUiState(userEmail = userEmail))
    val uiState: StateFlow<ShiftUiState> = _uiState.asStateFlow()

    private var seededCloud = false

    private val cloudStream: StateFlow<CloudStreamState> = cloudRepository
        .observeSchedule(currentUserId)
        .map<CloudScheduleSnapshot, CloudStreamState> { CloudStreamState.Ready(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing Firestore schedule", rootError)
            emit(CloudStreamState.Failed(rootError.localizedMessage ?: "Errore sincronizzazione cloud"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = CloudStreamState.Loading,
        )

    init {
        viewModelScope.launch {
            cloudStream.collect { streamState ->
                when (streamState) {
                    CloudStreamState.Loading -> {
                        _uiState.update { it.copy(syncStatus = CloudSyncStatus.Connecting) }
                    }
                    is CloudStreamState.Ready -> {
                        val snap = streamState.snapshot
                        if (!snap.existsInCloud && !seededCloud) {
                            seededCloud = true
                            val seed = localRepository.configFlow.firstOrNull() ?: ShiftEngine.defaultConfig()
                            val seedResult = cloudRepository.seedInitialScheduleIfMissing(currentUserId, seed)
                            if (seedResult.isFailure) {
                                _uiState.update {
                                    it.copy(
                                        syncStatus = CloudSyncStatus.Error(
                                            seedResult.exceptionOrNull()?.localizedMessage
                                                ?: "Errore inizializzazione cloud"
                                        )
                                    )
                                }
                            }
                        } else {
                            var resolvedConfig = snap.config
                            var needsCloudConfigSave = false

                            if (resolvedConfig.themeMode == AppThemeMode.SYSTEM &&
                                !localRepository.hasAppliedOlimpicoDarkDefault()
                            ) {
                                localRepository.markOlimpicoDarkDefaultApplied()
                                resolvedConfig = resolvedConfig.copy(themeMode = AppThemeMode.DARK)
                                needsCloudConfigSave = true
                            } else {
                                localRepository.markOlimpicoDarkDefaultApplied()
                            }

                            if (!localRepository.hasAppliedMultiJollyDefault()) {
                                localRepository.markMultiJollyDefaultApplied()
                                val existingJollys = resolvedConfig.operators.filter { it.isJolly }
                                val isLegacyDefaultSingle = existingJollys.isEmpty() ||
                                    (existingJollys.size == 1 && !existingJollys.first().enabled && existingJollys.first().name == "Jolly")
                                if (existingJollys.size < 2 || isLegacyDefaultSingle) {
                                    val regulars = resolvedConfig.operators.filter { !it.isJolly }
                                    val upgradedJollys = buildList {
                                        if (existingJollys.isEmpty()) {
                                            add(
                                                Operator(
                                                    id = "jolly",
                                                    name = "Jolly 1",
                                                    cycleOffset = 0,
                                                    isJolly = true,
                                                    enabled = true,
                                                )
                                            )
                                        } else {
                                            existingJollys.forEachIndexed { idx, j ->
                                                val upgradedName = if (idx == 0 && j.name == "Jolly") "Jolly 1" else j.name
                                                add(j.copy(name = upgradedName, enabled = true))
                                            }
                                        }
                                        if (size < 2) {
                                            add(ShiftEngine.nextJollyOperator(regulars + this))
                                        }
                                    }
                                    resolvedConfig = resolvedConfig.copy(operators = regulars + upgradedJollys)
                                    needsCloudConfigSave = true
                                }
                            }

                            if (needsCloudConfigSave) {
                                cloudRepository.saveScheduleConfig(
                                    userId = currentUserId,
                                    anchorISO = resolvedConfig.anchorISO,
                                    operators = resolvedConfig.operators,
                                    themeMode = resolvedConfig.themeMode,
                                )
                            }

                            _uiState.update { state ->
                                recomputeDerived(
                                    state.copy(
                                        isLoaded = true,
                                        syncStatus = CloudSyncStatus.Online,
                                        config = resolvedConfig,
                                    )
                                )
                            }
                            localRepository.saveConfig(resolvedConfig)
                        }
                    }
                    is CloudStreamState.Failed -> {
                        _uiState.update {
                            it.copy(
                                syncStatus = CloudSyncStatus.Error(streamState.message),
                                snackbarMessage = "Sync cloud: ${streamState.message}",
                            )
                        }
                    }
                }
            }
        }

        viewModelScope.launch {
            while (true) {
                delay(60_000L)
                val nowDate = UtcDate.todayLocal()
                val nowHour = UtcDate.currentHourLocal()
                _uiState.update { state ->
                    if (state.todayDate != nowDate || state.currentHour != nowHour) {
                        recomputeDerived(state.copy(todayDate = nowDate, currentHour = nowHour))
                    } else {
                        state
                    }
                }
            }
        }
    }

    private fun recomputeDerived(state: ShiftUiState): ShiftUiState {
        val grid = ShiftEngine.buildMonthlyGrid(state.config, state.selectedYear, state.selectedMonth)
        val coverage = ShiftEngine.computeDayCoverage(state.config, state.inspectedDate)
        val handover = ShiftEngine.computeLiveHandover(state.config, state.todayDate, state.currentHour)
        return state.copy(
            monthlyGrid = grid,
            inspectedCoverage = coverage,
            liveHandover = handover,
        )
    }

    fun selectTab(tab: OpsTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun openDayInSearch(date: UtcDate) {
        _uiState.update {
            it.copy(
                searchDate = date,
                selectedTab = OpsTab.CERCA,
            )
        }
    }

    fun selectSearchDate(date: UtcDate) {
        _uiState.update { it.copy(searchDate = date) }
    }

    fun stepSearchDate(deltaDays: Int) {
        _uiState.update { state ->
            state.copy(searchDate = state.searchDate.plusDays(deltaDays))
        }
    }

    fun selectSearchOperator(operatorId: String?) {
        _uiState.update { it.copy(searchOperatorId = operatorId) }
    }

    fun stepInspectedDate(deltaDays: Int) {
        _uiState.update { state ->
            val next = state.inspectedDate.plusDays(deltaDays)
            recomputeDerived(state.copy(inspectedDate = next))
        }
    }

    fun jumpToToday() {
        val today = UtcDate.todayLocal()
        val hour = UtcDate.currentHourLocal()
        _uiState.update { state ->
            recomputeDerived(
                state.copy(
                    todayDate = today,
                    inspectedDate = today,
                    currentHour = hour,
                )
            )
        }
    }

    fun stepMonth(deltaMonths: Int) {
        _uiState.update { state ->
            var y = state.selectedYear
            var m = state.selectedMonth + deltaMonths
            while (m < 1) {
                m += 12
                y -= 1
            }
            while (m > 12) {
                m -= 12
                y += 1
            }
            recomputeDerived(state.copy(selectedYear = y, selectedMonth = m))
        }
    }

    fun jumpToCurrentMonth() {
        val today = UtcDate.todayLocal()
        _uiState.update { state ->
            recomputeDerived(state.copy(selectedYear = today.year, selectedMonth = today.month))
        }
    }

    fun openCellEditor(operator: Operator, date: UtcDate) {
        _uiState.update {
            it.copy(
                editingCell = EditingCellTarget(operator, date),
                editingOperator = null,
                showSettingsSheet = false,
                swapRequestTarget = null,
                showSwapRequestsSheet = false,
                reprogramTarget = null,
                showPdfExportSheet = false,
                showBulkSwapSheet = false,
                twoShiftTargetDate = null,
            )
        }
    }

    fun closeCellEditor() {
        _uiState.update { it.copy(editingCell = null) }
    }

    fun openSwapRequestComposer(operator: Operator, date: UtcDate) {
        _uiState.update {
            it.copy(
                editingCell = null,
                editingOperator = null,
                showSettingsSheet = false,
                showSwapRequestsSheet = false,
                reprogramTarget = null,
                showPdfExportSheet = false,
                showBulkSwapSheet = false,
                twoShiftTargetDate = null,
                swapRequestTarget = EditingCellTarget(operator, date),
            )
        }
    }

    fun closeSwapRequestComposer() {
        _uiState.update { it.copy(swapRequestTarget = null) }
    }

    fun openSwapRequestsSheet() {
        _uiState.update {
            it.copy(
                showSwapRequestsSheet = true,
                editingCell = null,
                editingOperator = null,
                showSettingsSheet = false,
                swapRequestTarget = null,
                reprogramTarget = null,
                showPdfExportSheet = false,
                showBulkSwapSheet = false,
                twoShiftTargetDate = null,
            )
        }
    }

    fun closeSwapRequestsSheet() {
        _uiState.update {
            it.copy(
                showSwapRequestsSheet = false,
                recentlyCreatedSwapId = null,
            )
        }
    }

    fun openCycleReprogrammer(operator: Operator, initialDate: UtcDate) {
        _uiState.update {
            it.copy(
                reprogramTarget = EditingCellTarget(operator, initialDate),
                editingCell = null,
                editingOperator = null,
                showSettingsSheet = false,
                swapRequestTarget = null,
                showSwapRequestsSheet = false,
                showPdfExportSheet = false,
                showBulkSwapSheet = false,
                twoShiftTargetDate = null,
            )
        }
    }

    fun closeCycleReprogrammer() {
        _uiState.update { it.copy(reprogramTarget = null) }
    }

    fun openPdfExportSheet() {
        _uiState.update {
            it.copy(
                showPdfExportSheet = true,
                editingCell = null,
                editingOperator = null,
                showSettingsSheet = false,
                swapRequestTarget = null,
                showSwapRequestsSheet = false,
                reprogramTarget = null,
                showBulkSwapSheet = false,
                twoShiftTargetDate = null,
            )
        }
    }

    fun closePdfExportSheet() {
        _uiState.update { it.copy(showPdfExportSheet = false) }
    }

    fun openBulkSwapSheet(initialOperatorId: String? = null) {
        _uiState.update {
            it.copy(
                showBulkSwapSheet = true,
                bulkSwapInitialOperatorId = initialOperatorId,
                editingCell = null,
                editingOperator = null,
                showSettingsSheet = false,
                swapRequestTarget = null,
                showSwapRequestsSheet = false,
                reprogramTarget = null,
                showPdfExportSheet = false,
                twoShiftTargetDate = null,
            )
        }
    }

    fun closeBulkSwapSheet() {
        _uiState.update {
            it.copy(
                showBulkSwapSheet = false,
                bulkSwapInitialOperatorId = null,
            )
        }
    }

    fun openTwoShiftCoverage(date: UtcDate) {
        _uiState.update {
            it.copy(
                twoShiftTargetDate = date,
                editingCell = null,
                editingOperator = null,
                showSettingsSheet = false,
                swapRequestTarget = null,
                showSwapRequestsSheet = false,
                reprogramTarget = null,
                showPdfExportSheet = false,
                showBulkSwapSheet = false,
            )
        }
    }

    fun closeTwoShiftCoverage() {
        _uiState.update { it.copy(twoShiftTargetDate = null) }
    }

    fun applyTwoShiftCoverage(
        overrides: List<ShiftOverride>,
        note: String?,
    ) {
        if (overrides.isEmpty()) return
        val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
        val finalOverrides = if (cleanNote != null) {
            overrides.map { it.copy(note = cleanNote) }
        } else {
            overrides
        }
        val targetDateLabel = UtcDate.parseIso(finalOverrides.first().dateISO)?.toDisplayItalian()
            ?: finalOverrides.first().dateISO
        closeTwoShiftCoverage()
        viewModelScope.launch {
            cloudRepository.upsertOverridesBatch(currentUserId, finalOverrides).fold(
                onSuccess = {
                    showMessage("Copertura H24 su 2 turni applicata per il $targetDateLabel.")
                },
                onFailure = { err ->
                    showMessage("Errore applicazione 2 turni: ${err.localizedMessage ?: "operazione fallita"}")
                },
            )
        }
    }

    fun applyShiftOverride(
        operator: Operator,
        date: UtcDate,
        code: ShiftCode,
        note: String? = null,
        swappedWithId: String? = null,
        customStart: String? = null,
        customEnd: String? = null,
        customHours: Int? = null,
    ) {
        val dateISO = date.toIsoString()
        val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
        val base = ShiftEngine.computeBaseShift(operator, _uiState.value.config.anchorISO, dateISO)
        val def = ShiftEngine.definitionOf(code)
        val cleanStart = if (def.isWorking) customStart?.trim()?.takeIf { it.isNotEmpty() } else null
        val cleanEnd = if (def.isWorking) customEnd?.trim()?.takeIf { it.isNotEmpty() } else null
        val resolvedHours = if (def.isWorking && cleanStart != null && cleanEnd != null) {
            (customHours ?: ShiftEngine.computeDurationHours(cleanStart, cleanEnd)).coerceIn(1, 24)
        } else {
            null
        }
        val shouldPersistOverride = code != base ||
            cleanNote != null ||
            swappedWithId != null ||
            (cleanStart != null && cleanEnd != null)

        closeCellEditor()
        viewModelScope.launch {
            val result = if (shouldPersistOverride) {
                cloudRepository.upsertOverride(
                    currentUserId,
                    ShiftOverride(
                        dateISO = dateISO,
                        operatorId = operator.id,
                        code = code,
                        note = cleanNote,
                        swappedWithId = swappedWithId,
                        customStart = cleanStart,
                        customEnd = cleanEnd,
                        customHours = resolvedHours,
                    ),
                )
            } else {
                cloudRepository.deleteOverride(currentUserId, dateISO, operator.id)
            }

            result.fold(
                onSuccess = {
                    val timeSuffix = if (cleanStart != null && cleanEnd != null && resolvedHours != null) {
                        " ($cleanStart–$cleanEnd • ${resolvedHours}h)"
                    } else {
                        ""
                    }
                    showMessage("${operator.name} (${date.toDisplayItalian()}): ${def.label}$timeSuffix")
                },
                onFailure = { err ->
                    showMessage("Errore salvataggio cloud: ${err.localizedMessage ?: "operazione fallita"}")
                },
            )
        }
    }

    fun clearShiftOverride(operator: Operator, date: UtcDate) {
        val dateISO = date.toIsoString()
        closeCellEditor()
        viewModelScope.launch {
            cloudRepository.deleteOverride(currentUserId, dateISO, operator.id).fold(
                onSuccess = {
                    showMessage("${operator.name} (${date.toDisplayItalian()}): ripristinato ciclo base")
                },
                onFailure = { err ->
                    showMessage("Errore rimozione eccezione: ${err.localizedMessage ?: "operazione fallita"}")
                },
            )
        }
    }

    fun openOperatorEditor(operator: Operator) {
        _uiState.update {
            it.copy(
                editingOperator = operator,
                editingCell = null,
                showSettingsSheet = false,
                swapRequestTarget = null,
                showSwapRequestsSheet = false,
                reprogramTarget = null,
                showPdfExportSheet = false,
                showBulkSwapSheet = false,
                twoShiftTargetDate = null,
            )
        }
    }

    fun closeOperatorEditor() {
        _uiState.update { it.copy(editingOperator = null) }
    }

    fun saveOperatorConfig(
        operatorId: String,
        newName: String,
        newOffset: Int,
        enabled: Boolean,
    ) {
        val cleanName = newName.trim().ifEmpty { "Operatore" }
        val normalizedOffset = ((newOffset % 8) + 8) % 8
        val cfg = _uiState.value.config
        val updatedOps = cfg.operators.map { op ->
            if (op.id == operatorId) {
                op.copy(
                    name = cleanName,
                    cycleOffset = normalizedOffset,
                    enabled = if (op.isJolly) enabled else true,
                )
            } else {
                op
            }
        }
        closeOperatorEditor()
        viewModelScope.launch {
            cloudRepository.saveScheduleConfig(
                userId = currentUserId,
                anchorISO = cfg.anchorISO,
                operators = updatedOps,
                themeMode = cfg.themeMode,
            ).fold(
                onSuccess = { showMessage("Aggiornato $cleanName nel cloud") },
                onFailure = { err -> showMessage("Errore aggiornamento: ${err.localizedMessage ?: "fallito"}") },
            )
        }
    }

    fun addJollyOperator(customName: String? = null) {
        val cfg = _uiState.value.config
        if (cfg.operators.size >= FirestoreShiftRepository.MAX_OPERATORS) {
            showMessage("Limite massimo di operatori raggiunto (${FirestoreShiftRepository.MAX_OPERATORS}).")
            return
        }
        val baseNew = ShiftEngine.nextJollyOperator(cfg.operators)
        val cleanName = customName?.trim()?.takeIf { it.isNotEmpty() } ?: baseNew.name
        val newOp = baseNew.copy(name = cleanName)
        val updatedOps = cfg.operators + newOp
        viewModelScope.launch {
            cloudRepository.saveScheduleConfig(
                userId = currentUserId,
                anchorISO = cfg.anchorISO,
                operators = updatedOps,
                themeMode = cfg.themeMode,
            ).fold(
                onSuccess = { showMessage("Aggiunto ${newOp.name} alla squadra") },
                onFailure = { err -> showMessage("Errore aggiunta Jolly: ${err.localizedMessage ?: "fallito"}") },
            )
        }
    }

    fun removeJollyOperator(operatorId: String) {
        val cfg = _uiState.value.config
        val target = cfg.operators.firstOrNull { it.id == operatorId && it.isJolly } ?: return
        val updatedOps = cfg.operators.filterNot { it.id == operatorId }
        if (updatedOps.isEmpty()) return

        if (_uiState.value.editingOperator?.id == operatorId) {
            closeOperatorEditor()
        }
        if (_uiState.value.searchOperatorId == operatorId) {
            selectSearchOperator(null)
        }

        viewModelScope.launch {
            cloudRepository.saveScheduleConfig(
                userId = currentUserId,
                anchorISO = cfg.anchorISO,
                operators = updatedOps,
                themeMode = cfg.themeMode,
            ).fold(
                onSuccess = {
                    cloudRepository.deleteOperatorOverrides(currentUserId, operatorId)
                    showMessage("Rimosso ${target.name} dalla squadra")
                },
                onFailure = { err -> showMessage("Errore rimozione Jolly: ${err.localizedMessage ?: "fallito"}") },
            )
        }
    }

    fun renameOperator(operatorId: String, newName: String) {
        val cleanName = newName.trim().ifEmpty { return }
        val cfg = _uiState.value.config
        val updatedOps = cfg.operators.map { op ->
            if (op.id == operatorId) op.copy(name = cleanName) else op
        }
        viewModelScope.launch {
            cloudRepository.saveScheduleConfig(
                userId = currentUserId,
                anchorISO = cfg.anchorISO,
                operators = updatedOps,
                themeMode = cfg.themeMode,
            ).fold(
                onSuccess = { showMessage("Operatore rinominato in $cleanName") },
                onFailure = { err -> showMessage("Errore rinomina: ${err.localizedMessage ?: "fallito"}") },
            )
        }
    }

    fun openSettingsSheet() {
        _uiState.update {
            it.copy(
                showSettingsSheet = true,
                editingCell = null,
                editingOperator = null,
                swapRequestTarget = null,
                showSwapRequestsSheet = false,
                reprogramTarget = null,
                showPdfExportSheet = false,
                showBulkSwapSheet = false,
                twoShiftTargetDate = null,
            )
        }
    }

    fun closeSettingsSheet() {
        _uiState.update { it.copy(showSettingsSheet = false) }
    }

    fun updateAnchorDate(newAnchor: UtcDate) {
        val cfg = _uiState.value.config
        viewModelScope.launch {
            cloudRepository.saveScheduleConfig(
                userId = currentUserId,
                anchorISO = newAnchor.toIsoString(),
                operators = cfg.operators,
                themeMode = cfg.themeMode,
            ).fold(
                onSuccess = { showMessage("Data di ancoraggio aggiornata al ${newAnchor.toDisplayItalian()}") },
                onFailure = { err -> showMessage("Errore salvataggio data: ${err.localizedMessage ?: "fallito"}") },
            )
        }
    }

    fun cycleThemeMode() {
        val next = when (_uiState.value.config.themeMode) {
            AppThemeMode.DARK -> AppThemeMode.LIGHT
            AppThemeMode.LIGHT -> AppThemeMode.DARK
            AppThemeMode.SYSTEM -> AppThemeMode.LIGHT
        }
        setThemeMode(next)
    }

    fun setThemeMode(mode: AppThemeMode) {
        val cfg = _uiState.value.config
        viewModelScope.launch {
            cloudRepository.saveScheduleConfig(
                userId = currentUserId,
                anchorISO = cfg.anchorISO,
                operators = cfg.operators,
                themeMode = mode,
            ).onFailure { err ->
                showMessage("Errore tema: ${err.localizedMessage ?: "fallito"}")
            }
        }
    }

    fun exportConfigJson(): String = ShiftJsonCodec.encode(_uiState.value.config)

    fun importConfigJson(rawJson: String) {
        ShiftJsonCodec.decode(rawJson).fold(
            onSuccess = { imported ->
                closeSettingsSheet()
                viewModelScope.launch {
                    cloudRepository.replaceAllFromConfig(currentUserId, imported).fold(
                        onSuccess = {
                            showMessage("Configurazione ed eccezioni sincronizzate nel cloud (${imported.overrides.size} eccezioni).")
                        },
                        onFailure = { err ->
                            showMessage("Errore sync importazione: ${err.localizedMessage ?: "fallito"}")
                        },
                    )
                }
            },
            onFailure = { err ->
                showMessage("Importazione fallita: ${err.message ?: "JSON non valido"}")
            },
        )
    }

    fun clearAllOverridesInMonth() {
        val y = _uiState.value.selectedYear
        val m = _uiState.value.selectedMonth
        val prefix = "%04d-%02d-".format(y, m)
        viewModelScope.launch {
            cloudRepository.clearMonthOverrides(currentUserId, prefix).fold(
                onSuccess = { showMessage("Ripristinato ciclo base per ${UtcDate.monthLabelIt(y, m)}.") },
                onFailure = { err -> showMessage("Errore pulizia mese: ${err.localizedMessage ?: "fallito"}") },
            )
        }
    }

    fun resetAllToDefault() {
        val fresh = ShiftEngine.defaultConfig()
        closeSettingsSheet()
        viewModelScope.launch {
            cloudRepository.replaceAllFromConfig(currentUserId, fresh).fold(
                onSuccess = { showMessage("Configurazione ripristinata ai valori predefiniti nel cloud.") },
                onFailure = { err -> showMessage("Errore reset: ${err.localizedMessage ?: "fallito"}") },
            )
        }
    }

    fun submitSwapRequest(
        requester: Operator,
        target: Operator,
        type: SwapRequestType,
        requesterDate: UtcDate,
        targetDate: UtcDate,
        note: String?,
    ) {
        val cfg = _uiState.value.config
        val reqISO = requesterDate.toIsoString()
        val tgtISO = if (type == SwapRequestType.SAME_DAY) reqISO else targetDate.toIsoString()

        val reqShift = ShiftEngine.getOperatorShift(requester, reqISO, cfg.anchorISO, cfg.overrides).code
        val tgtShift = ShiftEngine.getOperatorShift(target, tgtISO, cfg.anchorISO, cfg.overrides).code

        val newReq = SwapRequest(
            id = "swap_${UUID.randomUUID().toString().take(8)}",
            requesterId = requester.id,
            requesterName = requester.name,
            targetOperatorId = target.id,
            targetOperatorName = target.name,
            type = type,
            requesterDateISO = reqISO,
            requesterShiftCode = reqShift,
            targetDateISO = tgtISO,
            targetShiftCode = tgtShift,
            note = note?.trim()?.takeIf { it.isNotEmpty() },
            status = SwapRequestStatus.PENDING,
            createdAtEpochMs = System.currentTimeMillis(),
        )

        val validationError = ShiftEngine.validateSwapRequest(cfg, newReq)
        if (validationError != null) {
            showMessage(validationError)
            return
        }

        val updatedList = listOf(newReq) + cfg.swapRequests
        _uiState.update {
            it.copy(
                swapRequestTarget = null,
                showSwapRequestsSheet = true,
                recentlyCreatedSwapId = newReq.id,
            )
        }

        viewModelScope.launch {
            cloudRepository.saveSwapRequests(currentUserId, updatedList, cfg).fold(
                onSuccess = {
                    showMessage("Richiesta di cambio inviata a ${target.name}!")
                },
                onFailure = { err ->
                    showMessage("Errore invio richiesta: ${err.localizedMessage ?: "fallito"}")
                },
            )
        }
    }

    fun acceptSwapRequest(requestId: String) {
        val cfg = _uiState.value.config
        val req = cfg.swapRequests.firstOrNull { it.id == requestId } ?: return
        if (req.status != SwapRequestStatus.PENDING) return

        val validationError = ShiftEngine.validateSwapRequest(cfg, req)
        if (validationError != null) {
            showMessage("Bloccato: $validationError")
            return
        }

        val overridesToApply = ShiftEngine.buildSwapOverrides(req)
        val updatedList = cfg.swapRequests.map { item ->
            if (item.id == requestId) item.copy(status = SwapRequestStatus.APPROVED) else item
        }

        viewModelScope.launch {
            cloudRepository.acceptSwapRequest(
                userId = currentUserId,
                updatedSwapRequests = updatedList,
                overridesToApply = overridesToApply,
                fallbackConfig = cfg,
            ).fold(
                onSuccess = {
                    showMessage("Cambio approvato e applicato alla griglia (${req.requesterName} ↔ ${req.targetOperatorName}).")
                },
                onFailure = { err ->
                    showMessage("Errore approvazione cambio: ${err.localizedMessage ?: "fallito"}")
                },
            )
        }
    }

    fun rejectSwapRequest(requestId: String) {
        val cfg = _uiState.value.config
        val req = cfg.swapRequests.firstOrNull { it.id == requestId } ?: return
        if (req.status != SwapRequestStatus.PENDING) return

        val updatedList = cfg.swapRequests.map { item ->
            if (item.id == requestId) item.copy(status = SwapRequestStatus.REJECTED) else item
        }

        viewModelScope.launch {
            cloudRepository.saveSwapRequests(currentUserId, updatedList, cfg).fold(
                onSuccess = {
                    showMessage("Richiesta archiviata (rifiutata).")
                },
                onFailure = { err ->
                    showMessage("Errore archiviazione richiesta: ${err.localizedMessage ?: "fallito"}")
                },
            )
        }
    }

    fun deleteSwapRequest(requestId: String) {
        val cfg = _uiState.value.config
        val updatedList = cfg.swapRequests.filterNot { it.id == requestId }
        viewModelScope.launch {
            cloudRepository.saveSwapRequests(currentUserId, updatedList, cfg).onFailure { err ->
                showMessage("Errore eliminazione richiesta: ${err.localizedMessage ?: "fallito"}")
            }
        }
    }

    fun applyCycleReprogram(
        operator: Operator,
        startDate: UtcDate,
        endDate: UtcDate,
        isIndefinite: Boolean,
        chosenStep: Int,
        realignOthers: Boolean,
    ) {
        val cfg = _uiState.value.config
        if (isIndefinite && operator.isJolly) {
            showMessage("L'operatore Jolly non ha un ciclo permanente; scegli una data di fine.")
            return
        }
        if (!isIndefinite && endDate < startDate) {
            showMessage("La data di fine deve essere uguale o successiva alla data di inizio.")
            return
        }

        val startISO = startDate.toIsoString()
        closeCycleReprogrammer()

        viewModelScope.launch {
            if (isIndefinite) {
                val updatedOps = ShiftEngine.realignOperatorsOffsets(
                    operators = cfg.operators,
                    anchorISO = cfg.anchorISO,
                    startISO = startISO,
                    targetOperatorId = operator.id,
                    chosenStep = chosenStep,
                    realignOthers = realignOthers,
                )
                val affectedIds = if (realignOthers) {
                    cfg.operators.filter { !it.isJolly && it.enabled }.map { it.id }.toSet()
                } else {
                    setOf(operator.id)
                }
                cloudRepository.applyIndefiniteCycleReprogram(
                    userId = currentUserId,
                    anchorISO = cfg.anchorISO,
                    updatedOperators = updatedOps,
                    themeMode = cfg.themeMode,
                    startISO = startISO,
                    affectedOperatorIds = affectedIds,
                ).fold(
                    onSuccess = {
                        val suffix = if (realignOthers) " e riallineati gli altri operatori" else ""
                        showMessage("Ciclo base aggiornato per sempre dal ${startDate.toDisplayItalian()}$suffix.")
                    },
                    onFailure = { err ->
                        showMessage("Errore riprogrammazione ciclo: ${err.localizedMessage ?: "fallito"}")
                    },
                )
            } else {
                val generated = ShiftEngine.generateCycleOverrides(
                    config = cfg,
                    operator = operator,
                    startDate = startDate,
                    endDate = endDate,
                    chosenStep = chosenStep,
                    realignOthers = realignOthers,
                )
                cloudRepository.applyCycleOverrides(currentUserId, generated).fold(
                    onSuccess = {
                        showMessage("Riprogrammati ${generated.size} turni fino al ${endDate.toDisplayItalian()}.")
                    },
                    onFailure = { err ->
                        showMessage("Errore salvataggio ciclo: ${err.localizedMessage ?: "fallito"}")
                    },
                )
            }
        }
    }

    fun applyBulkSwap(
        operatorA: Operator,
        operatorB: Operator,
        startDate: UtcDate,
        endDate: UtcDate,
        involvedShiftCodes: Set<ShiftCode>,
        mode: ShiftEngine.BulkSwapMode,
        directReplacementCode: ShiftCode,
        allowDespiteRestConflict: Boolean,
    ) {
        val cfg = _uiState.value.config
        val preview = ShiftEngine.buildBulkSwapPreview(
            config = cfg,
            operatorA = operatorA,
            operatorB = operatorB,
            startDate = startDate,
            endDate = endDate,
            involvedShiftCodes = involvedShiftCodes,
            mode = mode,
            directReplacementCode = directReplacementCode,
        )
        if (preview.errorMessage != null) {
            showMessage(preview.errorMessage)
            return
        }
        if (preview.matches.isEmpty()) {
            showMessage("Nessun turno corrispondente trovato nel periodo selezionato.")
            return
        }
        if (preview.restConflicts.isNotEmpty() && !allowDespiteRestConflict) {
            showMessage("Rilevati ${preview.restConflicts.size} riposi insufficienti (< 8h). Controlla l'avviso rosso prima di confermare.")
            return
        }

        closeBulkSwapSheet()
        viewModelScope.launch {
            cloudRepository.upsertOverridesBatch(currentUserId, preview.overridesToApply).fold(
                onSuccess = {
                    val count = preview.matches.size
                    val unit = if (count == 1) "giorno" else "giorni"
                    showMessage("Scambio multiplo applicato su $count $unit (${operatorA.name} ↔ ${operatorB.name}).")
                },
                onFailure = { err ->
                    showMessage("Errore salvataggio scambio multiplo: ${err.localizedMessage ?: "fallito"}")
                },
            )
        }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private companion object {
        const val TAG = "ShiftVM"
    }
}
