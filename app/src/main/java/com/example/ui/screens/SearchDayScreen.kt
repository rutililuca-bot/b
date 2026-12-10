package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.DailyCoverageResult
import com.example.engine.Operator
import com.example.engine.ResolvedCell
import com.example.engine.ShiftCode
import com.example.engine.ShiftEngine
import com.example.engine.UtcDate
import com.example.ui.ShiftUiState
import com.example.ui.components.OlimpicoGoldPrimaryButton
import com.example.ui.components.OlimpicoNavySecondaryButton
import com.example.ui.components.ShiftCodePill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalShiftPalette
import com.example.ui.theme.OlimpicoGold
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SearchDayScreen(
    state: ShiftUiState,
    onSelectDate: (UtcDate) -> Unit,
    onStepDate: (Int) -> Unit,
    onSelectOperator: (String?) -> Unit,
    onEditCell: (Operator, UtcDate) -> Unit,
    onOpenTwoShiftCoverage: (UtcDate) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = LocalShiftPalette.current
    val date = state.searchDate
    val today = state.todayDate
    val activeOps = remember(state.config.operators) {
        state.config.operators
            .filter { it.enabled }
            .sortedBy { if (it.isJolly) 1 else 0 }
    }
    val selectedOperator = remember(activeOps, state.searchOperatorId) {
        activeOps.firstOrNull { it.id == state.searchOperatorId }
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var operatorDropdownExpanded by remember { mutableStateOf(false) }

    val coverage = remember(state.config, date) {
        ShiftEngine.computeDayCoverage(state.config, date)
    }
    val resolvedCellsByOp = remember(state.config, activeOps, date) {
        activeOps.associate { op ->
            op.id to ShiftEngine.resolveCell(state.config, op, date)
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. TOP SELECTORS CARD: Date picker + quick buttons + arrows + operator dropdown
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, palette.cardBorderGold),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val goldLabelColor = if (palette.isDark) OlimpicoGold else Color(0xFF92400E)
                        Text(
                            text = "CERCA TURNO / GIORNO",
                            style = MaterialTheme.typography.labelLarge,
                            color = goldLabelColor,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.6.sp,
                        )

                        // "Scegli una data" + calendar button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Scegli una data",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "${date.shortWeekdayIt()} ${date.toDisplayItalian()}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            OlimpicoGoldPrimaryButton(
                                onClick = { showDatePicker = true },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier.testTag("search_open_date_picker_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CalendarMonth,
                                    contentDescription = "Apri calendario",
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Calendario",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        // Quick date presets: Oggi, Domani, Dopodomani
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val quickTargets = listOf(
                                Triple("Oggi", today, "search_quick_today"),
                                Triple("Domani", today.plusDays(1), "search_quick_tomorrow"),
                                Triple("Dopodomani", today.plusDays(2), "search_quick_day_after"),
                            )
                            quickTargets.forEach { (label, targetDate, tag) ->
                                val selected = date == targetDate
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectDate(targetDate) },
                                    label = {
                                        Text(
                                            text = label,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = OlimpicoGold,
                                        selectedLabelColor = Color(0xFF091124),
                                    ),
                                    modifier = Modifier.testTag(tag),
                                )
                            }
                        }

                        // Fast step arrows "< Giorno prima" / "Giorno dopo >"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OlimpicoNavySecondaryButton(
                                onClick = { onStepDate(-1) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("search_prev_day_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Giorno prima",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            OlimpicoNavySecondaryButton(
                                onClick = { onStepDate(1) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("search_next_day_button"),
                            ) {
                                Text(
                                    text = "Giorno dopo",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        // "Filtra per Operatore" dropdown
                        ExposedDropdownMenuBox(
                            expanded = operatorDropdownExpanded,
                            onExpandedChange = { operatorDropdownExpanded = !operatorDropdownExpanded },
                        ) {
                            val selectedLabel = if (selectedOperator == null) {
                                "Tutta la Squadra (Copertura H24)"
                            } else {
                                selectedOperator.name
                            }
                            OutlinedTextField(
                                value = selectedLabel,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Filtra per Operatore") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (selectedOperator == null) Icons.Filled.Group else Icons.Filled.Person,
                                        contentDescription = null,
                                        tint = OlimpicoGold,
                                    )
                                },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = operatorDropdownExpanded)
                                },
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                                    .testTag("search_operator_dropdown"),
                            )

                            ExposedDropdownMenu(
                                expanded = operatorDropdownExpanded,
                                onDismissRequest = { operatorDropdownExpanded = false },
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(Icons.Filled.Group, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Text(
                                                text = "Tutta la Squadra (Copertura H24)",
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    },
                                    onClick = {
                                        onSelectOperator(null)
                                        operatorDropdownExpanded = false
                                    },
                                    modifier = Modifier.testTag("search_operator_option_all"),
                                )
                                activeOps.forEach { op ->
                                    val opShift = resolvedCellsByOp[op.id]?.effectiveShift
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(op.name, style = MaterialTheme.typography.bodyMedium)
                                                if (opShift != null) {
                                                    ShiftCodePill(code = opShift, compact = true)
                                                }
                                            }
                                        },
                                        onClick = {
                                            onSelectOperator(op.id)
                                            operatorDropdownExpanded = false
                                        },
                                        modifier = Modifier.testTag("search_operator_option_${op.id}"),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. FULL EXTENDED ITALIAN DATE HEADER + COVERAGE STATUS
            item {
                val fullDateLabel = formatFullDateItalian(date)
                val relativeTag = when (date) {
                    today -> "Oggi"
                    today.plusDays(1) -> "Domani"
                    today.plusDays(2) -> "Dopodomani"
                    today.plusDays(-1) -> "Ieri"
                    else -> null
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.2.dp, palette.cardBorderGold),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = fullDateLabel,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.weight(1f),
                            )
                            if (relativeTag != null) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = OlimpicoGold.copy(alpha = 0.18f),
                                    border = BorderStroke(1.dp, OlimpicoGold),
                                ) {
                                    Text(
                                        text = relativeTag.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (palette.isDark) OlimpicoGold else Color(0xFF78350F),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }

                        if (selectedOperator == null) {
                            SearchCoverageTrafficLight(
                                coverage = coverage,
                                onOpenTwoShiftCoverage = { onOpenTwoShiftCoverage(date) },
                            )
                        }
                    }
                }
            }

            // 3A. FULL SQUAD MODE
            if (selectedOperator == null) {
                val d12Cells = activeOps.mapNotNull { op ->
                    resolvedCellsByOp[op.id]?.takeIf { it.effectiveShift == ShiftCode.D12 }
                }
                val n12Cells = activeOps.mapNotNull { op ->
                    resolvedCellsByOp[op.id]?.takeIf { it.effectiveShift == ShiftCode.N12 }
                }

                val extendedSlots = listOfNotNull(
                    if (d12Cells.isNotEmpty() || coverage.isTwoShiftMode) {
                        Triple(ShiftCode.D12, "DIURNO 12H (06:00 - 18:00)", Icons.Filled.Schedule)
                    } else null,
                    if (n12Cells.isNotEmpty() || coverage.isTwoShiftMode) {
                        Triple(ShiftCode.N12, "NOTTURNO 12H (18:00 - 06:00)", Icons.Filled.Bedtime)
                    } else null,
                )

                val standardSlots = listOf(
                    Triple(ShiftCode.M, "MATTINA (06:00 - 14:00)", Icons.Filled.WbSunny),
                    Triple(ShiftCode.P, "POMERIGGIO (14:00 - 22:00)", Icons.Filled.WbTwilight),
                    Triple(ShiftCode.N, "NOTTE (22:00 - 06:00)", Icons.Filled.Bedtime),
                ).filter { (code, _, _) ->
                    !coverage.isTwoShiftMode || activeOps.any { resolvedCellsByOp[it.id]?.effectiveShift == code }
                }

                val slots = extendedSlots + standardSlots

                items(slots.size) { index ->
                    val (code, title, icon) = slots[index]
                    val assignedCells = activeOps.mapNotNull { op ->
                        val cell = resolvedCellsByOp[op.id]
                        if (cell?.effectiveShift == code) cell else null
                    }
                    SearchShiftSlotCard(
                        code = code,
                        title = title,
                        icon = icon,
                        cells = assignedCells,
                        date = date,
                        onEditCell = onEditCell,
                    )
                }

                // Extra shifts on this date if any
                val extraCells = activeOps.mapNotNull { op ->
                    val cell = resolvedCellsByOp[op.id]
                    if (cell?.effectiveShift == ShiftCode.EXTRA) cell else null
                }
                if (extraCells.isNotEmpty()) {
                    item {
                        SearchShiftSlotCard(
                            code = ShiftCode.EXTRA,
                            title = "STRAORDINARIO (EXTRA)",
                            icon = Icons.Filled.Star,
                            cells = extraCells,
                            date = date,
                            onEditCell = onEditCell,
                        )
                    }
                }

                // Compact "A Riposo / Assenti oggi" box (PERM, RIP, FERIE, MAL)
                val offDutyCells = activeOps.mapNotNull { op ->
                    val cell = resolvedCellsByOp[op.id] ?: return@mapNotNull null
                    if (cell.effectiveShift in setOf(ShiftCode.PERM, ShiftCode.RIP, ShiftCode.FERIE, ShiftCode.MAL)) {
                        cell
                    } else {
                        null
                    }
                }
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.EventBusy,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "A Riposo / Assenti oggi",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                            }

                            if (offDutyCells.isEmpty()) {
                                Text(
                                    text = "Nessun operatore in riposo, permesso, ferie o malattia in questa data.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    offDutyCells.forEach { cell ->
                                        SearchOffDutyRow(
                                            cell = cell,
                                            onClick = { onEditCell(cell.operator, date) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // 3B. SINGLE OPERATOR MODE
                val opCell = resolvedCellsByOp[selectedOperator.id]
                    ?: ShiftEngine.resolveCell(state.config, selectedOperator, date)

                item {
                    SingleOperatorHeroCard(
                        configOperators = activeOps,
                        cell = opCell,
                        date = date,
                        onEdit = { onEditCell(selectedOperator, date) },
                    )
                }

                item {
                    SingleOperatorHandoverCard(
                        config = state.config,
                        operator = selectedOperator,
                        cell = opCell,
                        date = date,
                    )
                }

                item {
                    SevenDayBlockStripCard(
                        config = state.config,
                        operator = selectedOperator,
                        centerDate = date,
                        onSelectDate = onSelectDate,
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = date.toUtcMillis())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            onSelectDate(utcMillisToUtcDate(millis))
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Conferma")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Annulla")
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun SearchCoverageTrafficLight(
    coverage: DailyCoverageResult,
    onOpenTwoShiftCoverage: (() -> Unit)? = null,
) {
    val palette = LocalShiftPalette.current
    val allOk = !coverage.hasAnyAlert
    val bg = if (allOk) palette.okGreenContainer else palette.alertRedContainer
    val borderColor = if (allOk) palette.okGreen else palette.alertRed
    val fg = if (allOk) palette.okGreen else palette.alertRed

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.2.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("search_coverage_status"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (allOk) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            allOk && coverage.isTwoShiftMode -> "Copertura H24 Completa (Modalità 2 Turni)"
                            allOk -> "Copertura H24 Completa"
                            else -> "Attenzione: Copertura Incompleta o Riposo < 8h"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (allOk) fg else palette.alertOnRedContainer,
                    )
                    if (!allOk) {
                        val details = buildList {
                            if (!coverage.isComplete) {
                                if (coverage.uncoveredWindows.isNotEmpty()) {
                                    add("Ore scoperte: ${coverage.uncoveredWindows.joinToString(", ")}")
                                } else if (coverage.missing.isNotEmpty()) {
                                    add("Manca: ${coverage.missing.joinToString(", ") { ShiftEngine.definitionOf(it).label + " (" + it.name + ")" }}")
                                }
                            }
                            if (coverage.impossibleRestOperators.isNotEmpty()) {
                                if (coverage.restViolationMessages.isNotEmpty()) {
                                    add(
                                        coverage.restViolationMessages.entries.joinToString(" • ") { (opId, msg) ->
                                            val opName = coverage.impossibleRestOperators.firstOrNull { it.id == opId }?.name ?: opId
                                            "$opName: $msg"
                                        }
                                    )
                                } else {
                                    add("Riposo < 8h: ${coverage.impossibleRestOperators.joinToString(", ") { it.name }}")
                                }
                            }
                        }
                        Text(
                            text = details.joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.alertOnRedContainer,
                        )
                    }
                }
            }

            if (!coverage.isComplete && onOpenTwoShiftCoverage != null) {
                OlimpicoGoldPrimaryButton(
                    onClick = onOpenTwoShiftCoverage,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_open_two_shift_coverage_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Copri giornata su 2 turni (es. 06-18 / 18-06)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchShiftSlotCard(
    code: ShiftCode,
    title: String,
    icon: ImageVector,
    cells: List<ResolvedCell>,
    date: UtcDate,
    onEditCell: (Operator, UtcDate) -> Unit,
) {
    val palette = LocalShiftPalette.current
    val style = palette.styleFor(code)
    val isMissing = cells.isEmpty()

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isMissing) palette.alertRedContainer else MaterialTheme.colorScheme.surface,
        ),
        border = BorderStroke(
            width = 1.5.dp,
            color = if (isMissing) palette.alertRed else style.container,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("search_slot_card_${code.name}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Vivid full-color shift header band matching the requested high-contrast colors
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isMissing) palette.alertRed else style.container)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (isMissing) Icons.Filled.Warning else icon,
                        contentDescription = title,
                        tint = if (isMissing) Color.White else style.content,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isMissing) Color.White else style.content,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0x33000000),
                ) {
                    Text(
                        text = if (isMissing) "SCOPERTO" else code.name,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp,
                        color = if (isMissing) Color.White else style.content,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isMissing) {
                    Text(
                        text = "Nessun operatore assegnato in questa fascia oraria.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.alertOnRedContainer,
                    )
                } else {
                    cells.forEach { cell ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (cell.hasImpossibleRest) palette.alertRedContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                width = if (cell.hasImpossibleRest) 1.5.dp else 1.dp,
                                color = if (cell.hasImpossibleRest) palette.alertRed else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onEditCell(cell.operator, date) },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = cell.operator.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    val subLine = buildString {
                                        if (cell.hasCustomTime || cell.effectiveShift in setOf(ShiftCode.D12, ShiftCode.N12, ShiftCode.EXTRA)) {
                                            append("${cell.effectiveTimeRange} (${cell.effectiveHours}h)")
                                        }
                                        if (!cell.note.isNullOrBlank()) {
                                            if (isNotEmpty()) append(" • ")
                                            append(cell.note)
                                        } else if (cell.isOverride && isEmpty()) {
                                            append("Eccezione / Cambio manuale")
                                        }
                                        if (cell.hasImpossibleRest) {
                                            if (isNotEmpty()) append(" • ")
                                            append(cell.restWarning ?: "Riposo insufficiente (< 8h)")
                                        }
                                    }
                                    if (subLine.isNotEmpty()) {
                                        Text(
                                            text = subLine,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (cell.hasImpossibleRest) palette.alertRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }
                                ShiftCodePill(
                                    code = cell.effectiveShift,
                                    isOverride = cell.isOverride,
                                    hasError = cell.hasImpossibleRest,
                                    hasCustomTime = cell.hasCustomTime,
                                    compact = true,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchOffDutyRow(
    cell: ResolvedCell,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = cell.operator.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                val note = cell.note
                if (!note.isNullOrBlank()) {
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = ShiftEngine.definitionOf(cell.effectiveShift).label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ShiftCodePill(
                    code = cell.effectiveShift,
                    isOverride = cell.isOverride,
                    compact = true,
                )
            }
        }
    }
}

@Composable
private fun SingleOperatorHeroCard(
    configOperators: List<Operator>,
    cell: ResolvedCell,
    date: UtcDate,
    onEdit: () -> Unit,
) {
    val palette = LocalShiftPalette.current
    val def = ShiftEngine.definitionOf(cell.effectiveShift)
    val style = palette.styleFor(cell.effectiveShift)
    val timeLabel = if (def.isWorking) {
        "${cell.effectiveTimeRange} (${cell.effectiveHours}h)"
    } else {
        "Non in servizio"
    }
    val swappedWithName = cell.swappedWithId?.let { partnerId ->
        configOperators.firstOrNull { it.id == partnerId }?.name
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, if (cell.hasImpossibleRest) palette.alertRed else style.container),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("search_single_operator_hero"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "OPERATORE SELEZIONATO",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (palette.isDark) OlimpicoGold else Color(0xFF92400E),
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = cell.operator.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                OlimpicoNavySecondaryButton(
                    onClick = onEdit,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("search_single_edit_button"),
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Modifica", style = MaterialTheme.typography.labelLarge)
                }
            }

            // Vivid large shift display banner
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = style.container,
                border = BorderStroke(1.5.dp, style.accent),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = def.label.uppercase(),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = style.content,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = style.content,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = timeLabel,
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = style.content,
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0x33000000),
                    ) {
                        Text(
                            text = cell.effectiveShift.name,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 20.sp,
                            color = style.content,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            if (cell.hasImpossibleRest) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.alertRedContainer,
                    border = BorderStroke(1.dp, palette.alertRed),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = palette.alertRed)
                        Text(
                            text = cell.restWarning ?: "Riposo insufficiente (< 8 ore rispetto al giorno precedente).",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.alertOnRedContainer,
                        )
                    }
                }
            }

            if (!cell.note.isNullOrBlank() || swappedWithName != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, OlimpicoGold.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SwapHoriz,
                            contentDescription = null,
                            tint = OlimpicoGold,
                            modifier = Modifier.size(18.dp),
                        )
                        val noteText = buildString {
                            if (!cell.note.isNullOrBlank()) append(cell.note)
                            if (swappedWithName != null) {
                                if (isNotEmpty()) append(" • ")
                                append("Cambio con $swappedWithName")
                            }
                        }
                        Text(
                            text = noteText,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            } else if (cell.isOverride) {
                Text(
                    text = "Turno modificato manualmente rispetto al ciclo base (Ciclo previsto: ${ShiftEngine.definitionOf(cell.baseShift).label}).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SingleOperatorHandoverCard(
    config: com.example.engine.ShiftScheduleConfig,
    operator: Operator,
    cell: ResolvedCell,
    date: UtcDate,
) {
    val palette = LocalShiftPalette.current
    val prevDate = date.plusDays(-1)
    val nextDate = date.plusDays(1)

    val prevCoverage = remember(config, prevDate) { ShiftEngine.computeDayCoverage(config, prevDate) }
    val todayCoverage = remember(config, date) { ShiftEngine.computeDayCoverage(config, date) }
    val nextCoverage = remember(config, nextDate) { ShiftEngine.computeDayCoverage(config, nextDate) }

    fun namesFor(cov: DailyCoverageResult, slot: ShiftCode): String {
        val list = cov.assigned.filter { it.code == slot && it.operator.id != operator.id }.map { it.operator.name }
        return if (list.isEmpty()) "Nessuno / Scoperto" else list.joinToString(", ")
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, palette.cardBorderGold),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Cambi & Colleghi nella giornata",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )

            when (cell.effectiveShift) {
                ShiftCode.M, ShiftCode.D12 -> {
                    val handOffTime = cell.effectiveStart ?: "06:00"
                    val handOnTime = cell.effectiveEnd ?: if (cell.effectiveShift == ShiftCode.D12) "18:00" else "14:00"
                    val prevNames = listOf(
                        namesFor(prevCoverage, ShiftCode.N),
                        namesFor(prevCoverage, ShiftCode.N12),
                    ).filter { it != "Nessuno / Scoperto" }.joinToString(", ").ifEmpty { "Nessuno / Scoperto" }
                    val nextNames = if (cell.effectiveShift == ShiftCode.D12) {
                        listOf(
                            namesFor(todayCoverage, ShiftCode.N12),
                            namesFor(todayCoverage, ShiftCode.N),
                            namesFor(todayCoverage, ShiftCode.P),
                        ).filter { it != "Nessuno / Scoperto" }.joinToString(", ").ifEmpty { "Nessuno / Scoperto" }
                    } else {
                        namesFor(todayCoverage, ShiftCode.P)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HandoverTile(
                            title = "TI DÀ IL CAMBIO PRIMA ($handOffTime)",
                            subtitle = "Smonta da Notte (${prevDate.shortWeekdayIt()} ${prevDate.day})",
                            names = prevNames,
                            modifier = Modifier.weight(1f),
                        )
                        HandoverTile(
                            title = "TI DÀ IL CAMBIO DOPO ($handOnTime)",
                            subtitle = if (cell.effectiveShift == ShiftCode.D12) "Monta in Notturno / Pom." else "Monta in Pomeriggio",
                            names = nextNames,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                ShiftCode.P -> {
                    val handOffTime = cell.effectiveStart ?: "14:00"
                    val handOnTime = cell.effectiveEnd ?: "22:00"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HandoverTile(
                            title = "TI DÀ IL CAMBIO PRIMA ($handOffTime)",
                            subtitle = "Smonta da Mattina / Diurno",
                            names = listOf(
                                namesFor(todayCoverage, ShiftCode.M),
                                namesFor(todayCoverage, ShiftCode.D12),
                            ).filter { it != "Nessuno / Scoperto" }.joinToString(", ").ifEmpty { "Nessuno / Scoperto" },
                            modifier = Modifier.weight(1f),
                        )
                        HandoverTile(
                            title = "TI DÀ IL CAMBIO DOPO ($handOnTime)",
                            subtitle = "Monta in Notte",
                            names = listOf(
                                namesFor(todayCoverage, ShiftCode.N),
                                namesFor(todayCoverage, ShiftCode.N12),
                            ).filter { it != "Nessuno / Scoperto" }.joinToString(", ").ifEmpty { "Nessuno / Scoperto" },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                ShiftCode.N, ShiftCode.N12 -> {
                    val handOffTime = cell.effectiveStart ?: if (cell.effectiveShift == ShiftCode.N12) "18:00" else "22:00"
                    val handOnTime = cell.effectiveEnd ?: "06:00"
                    val prevNames = if (cell.effectiveShift == ShiftCode.N12) {
                        listOf(
                            namesFor(todayCoverage, ShiftCode.D12),
                            namesFor(todayCoverage, ShiftCode.P),
                        ).filter { it != "Nessuno / Scoperto" }.joinToString(", ").ifEmpty { "Nessuno / Scoperto" }
                    } else {
                        namesFor(todayCoverage, ShiftCode.P)
                    }
                    val nextNames = listOf(
                        namesFor(nextCoverage, ShiftCode.M),
                        namesFor(nextCoverage, ShiftCode.D12),
                    ).filter { it != "Nessuno / Scoperto" }.joinToString(", ").ifEmpty { "Nessuno / Scoperto" }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HandoverTile(
                            title = "TI DÀ IL CAMBIO PRIMA ($handOffTime)",
                            subtitle = if (cell.effectiveShift == ShiftCode.N12) "Smonta da Diurno / Pom." else "Smonta da Pomeriggio",
                            names = prevNames,
                            modifier = Modifier.weight(1f),
                        )
                        HandoverTile(
                            title = "TI DÀ IL CAMBIO DOPO ($handOnTime)",
                            subtitle = "Monta in Mattina (${nextDate.shortWeekdayIt()} ${nextDate.day})",
                            names = nextNames,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Squadra in servizio nella giornata:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (todayCoverage.isTwoShiftMode || todayCoverage.assigned.any { it.code == ShiftCode.D12 || it.code == ShiftCode.N12 }) {
                            HandoverSummaryRow("Diurno 12h (06-18)", namesFor(todayCoverage, ShiftCode.D12), ShiftCode.D12)
                            HandoverSummaryRow("Notturno 12h (18-06)", namesFor(todayCoverage, ShiftCode.N12), ShiftCode.N12)
                        }
                        if (!todayCoverage.isTwoShiftMode) {
                            HandoverSummaryRow("Mattina (06-14)", namesFor(todayCoverage, ShiftCode.M), ShiftCode.M)
                            HandoverSummaryRow("Pomeriggio (14-22)", namesFor(todayCoverage, ShiftCode.P), ShiftCode.P)
                            HandoverSummaryRow("Notte (22-06)", namesFor(todayCoverage, ShiftCode.N), ShiftCode.N)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HandoverTile(
    title: String,
    subtitle: String,
    names: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalShiftPalette.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, OlimpicoGold.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                color = if (palette.isDark) OlimpicoGold else Color(0xFF92400E),
            )
            Text(
                text = names,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun HandoverSummaryRow(
    slotLabel: String,
    names: String,
    code: ShiftCode,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ShiftCodePill(code = code, compact = true)
            Text(text = slotLabel, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        }
        Text(
            text = names,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun SevenDayBlockStripCard(
    config: com.example.engine.ShiftScheduleConfig,
    operator: Operator,
    centerDate: UtcDate,
    onSelectDate: (UtcDate) -> Unit,
) {
    val palette = LocalShiftPalette.current
    val windowDates = remember(centerDate) { (-3..3).map { centerDate.plusDays(it) } }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, palette.cardBorderGold),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("search_7day_strip"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Blocco settimanale intorno al ${centerDate.toDisplayItalian()}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                windowDates.forEach { d ->
                    val cell = remember(config, operator, d) {
                        ShiftEngine.resolveCell(config, operator, d)
                    }
                    val isCenter = d == centerDate
                    val tileBg = if (isCenter) {
                        OlimpicoGold.copy(alpha = if (palette.isDark) 0.22f else 0.16f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                    val tileBorder = if (isCenter) {
                        BorderStroke(2.dp, OlimpicoGold)
                    } else {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = tileBg,
                        border = tileBorder,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectDate(d) }
                            .testTag("search_strip_day_${d.toIsoString()}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = d.shortWeekdayIt(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isCenter) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isCenter) {
                                    if (palette.isDark) OlimpicoGold else Color(0xFF92400E)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "%02d".format(d.day),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            ShiftCodePill(
                                code = cell.effectiveShift,
                                isOverride = cell.isOverride,
                                hasError = cell.hasImpossibleRest,
                                compact = true,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatFullDateItalian(date: UtcDate): String {
    val weekday = date.fullWeekdayIt()
    val monthName = UtcDate.MONTH_NAMES_IT.getOrElse(date.month - 1) { "" }
    return "$weekday ${date.day} $monthName ${date.year}"
}

private fun utcMillisToUtcDate(millis: Long): UtcDate {
    val cal = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = millis
    }
    return UtcDate(
        year = cal.get(Calendar.YEAR),
        month = cal.get(Calendar.MONTH) + 1,
        day = cal.get(Calendar.DAY_OF_MONTH),
    )
}
