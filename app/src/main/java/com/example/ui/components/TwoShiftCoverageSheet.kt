package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.Operator
import com.example.engine.ShiftCode
import com.example.engine.ShiftEngine
import com.example.engine.ShiftOverride
import com.example.engine.ShiftScheduleConfig
import com.example.engine.UtcDate
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalShiftPalette
import com.example.ui.theme.OlimpicoGold

val TIME_PICKER_SLOTS: List<String> = buildList {
    for (h in 0..23) {
        add("%02d:00".format(h))
        add("%02d:30".format(h))
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TwoShiftCoverageSheet(
    config: ShiftScheduleConfig,
    date: UtcDate,
    onApply: (overrides: List<ShiftOverride>, note: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalShiftPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dateISO = date.toIsoString()

    val activeOps = remember(config.operators) {
        config.operators
            .filter { it.enabled }
            .sortedBy { if (it.isJolly) 1 else 0 }
    }

    val currentShiftsByOp = remember(config, activeOps, dateISO) {
        activeOps.associate { op ->
            op.id to ShiftEngine.getOperatorShift(op, dateISO, config.anchorISO, config.overrides).code
        }
    }

    val initialDayOp = remember(activeOps, currentShiftsByOp) {
        activeOps.firstOrNull { currentShiftsByOp[it.id] == ShiftCode.M }
            ?: activeOps.firstOrNull { currentShiftsByOp[it.id] == ShiftCode.D12 }
            ?: activeOps.firstOrNull {
                val c = currentShiftsByOp[it.id]
                c != ShiftCode.FERIE && c != ShiftCode.MAL
            }
            ?: activeOps.firstOrNull()
    }

    val initialNightOp = remember(activeOps, currentShiftsByOp, initialDayOp?.id) {
        activeOps.firstOrNull { it.id != initialDayOp?.id && currentShiftsByOp[it.id] == ShiftCode.N }
            ?: activeOps.firstOrNull { it.id != initialDayOp?.id && currentShiftsByOp[it.id] == ShiftCode.N12 }
            ?: activeOps.firstOrNull { it.id != initialDayOp?.id && currentShiftsByOp[it.id] == ShiftCode.P }
            ?: activeOps.firstOrNull { it.id != initialDayOp?.id }
    }

    var dayOperator by remember(initialDayOp) { mutableStateOf(initialDayOp) }
    var nightOperator by remember(initialNightOp) { mutableStateOf(initialNightOp) }

    var dayStart by remember { mutableStateOf("06:00") }
    var dayEnd by remember { mutableStateOf("18:00") }
    var nightStart by remember { mutableStateOf("18:00") }
    var nightEnd by remember { mutableStateOf("06:00") }
    var noteInput by remember { mutableStateOf("Copertura H24 su 2 turni") }
    var allowDespiteRestConflict by remember { mutableStateOf(false) }

    val planValidation = remember(
        config,
        date,
        dayOperator,
        dayStart,
        dayEnd,
        nightOperator,
        nightStart,
        nightEnd,
        noteInput,
    ) {
        val dOp = dayOperator
        val nOp = nightOperator
        if (dOp != null && nOp != null) {
            ShiftEngine.validateTwoShiftPlan(
                config = config,
                date = date,
                dayOperator = dOp,
                dayStart = dayStart,
                dayEnd = dayEnd,
                nightOperator = nOp,
                nightStart = nightStart,
                nightEnd = nightEnd,
                note = noteInput,
            )
        } else {
            null
        }
    }

    val dayHours = ShiftEngine.computeDurationHours(dayStart, dayEnd)
    val nightHours = ShiftEngine.computeDurationHours(nightStart, nightEnd)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = OlimpicoGold,
                    )
                    Column {
                        Text(
                            text = "Copri giornata su 2 turni",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = "${date.fullWeekdayIt()} ${date.toDisplayItalian()} • Turni prolungati H24",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Chiudi")
                }
            }

            if (activeOps.size < 2) {
                Text(
                    text = "Servono almeno due operatori attivi per coprire le 24 ore su 2 turni.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.alertRed,
                )
            } else {
                // Quick 2-shift preset pairs
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Schemi rapidi H24",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val presets = listOf(
                            Triple("06-18 / 18-06", "06:00" to "18:00", "18:00" to "06:00"),
                            Triple("07-19 / 19-07", "07:00" to "19:00", "19:00" to "07:00"),
                            Triple("08-20 / 20-08", "08:00" to "20:00", "20:00" to "08:00"),
                        )
                        presets.forEach { (label, dPair, nPair) ->
                            val selected = dayStart == dPair.first &&
                                dayEnd == dPair.second &&
                                nightStart == nPair.first &&
                                nightEnd == nPair.second
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    dayStart = dPair.first
                                    dayEnd = dPair.second
                                    nightStart = nPair.first
                                    nightEnd = nPair.second
                                    allowDespiteRestConflict = false
                                },
                                label = { Text(label, fontFamily = JetBrainsMonoFontFamily) },
                                modifier = Modifier.testTag("two_shift_preset_$label"),
                            )
                        }
                    }
                }

                // Slot 1: Diurno 12h (D12)
                TwoShiftOperatorCard(
                    title = "Operatore 1 • Turno Diurno (${ShiftCode.D12.name})",
                    code = ShiftCode.D12,
                    selectedOperator = dayOperator,
                    allOperators = activeOps,
                    currentShiftsByOp = currentShiftsByOp,
                    startTime = dayStart,
                    endTime = dayEnd,
                    computedHours = dayHours,
                    testTagPrefix = "two_shift_op1",
                    onSelectOperator = { op ->
                        dayOperator = op
                        if (nightOperator?.id == op.id) {
                            nightOperator = activeOps.firstOrNull { it.id != op.id }
                        }
                        allowDespiteRestConflict = false
                    },
                    onSelectStart = {
                        dayStart = it
                        allowDespiteRestConflict = false
                    },
                    onSelectEnd = {
                        dayEnd = it
                        allowDespiteRestConflict = false
                    },
                )

                // Slot 2: Notturno 12h (N12)
                TwoShiftOperatorCard(
                    title = "Operatore 2 • Turno Notturno (${ShiftCode.N12.name})",
                    code = ShiftCode.N12,
                    selectedOperator = nightOperator,
                    allOperators = activeOps.filter { it.id != dayOperator?.id },
                    currentShiftsByOp = currentShiftsByOp,
                    startTime = nightStart,
                    endTime = nightEnd,
                    computedHours = nightHours,
                    testTagPrefix = "two_shift_op2",
                    onSelectOperator = { op ->
                        nightOperator = op
                        allowDespiteRestConflict = false
                    },
                    onSelectStart = {
                        nightStart = it
                        allowDespiteRestConflict = false
                    },
                    onSelectEnd = {
                        nightEnd = it
                        allowDespiteRestConflict = false
                    },
                )

                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    label = { Text("Nota per la giornata (opzionale)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("two_shift_note_input"),
                )

                // Live 24h Coverage & Rest Check
                planValidation?.let { plan ->
                    if (plan.errorMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.alertRedContainer,
                            border = BorderStroke(1.dp, palette.alertRed),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = plan.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.alertOnRedContainer,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (plan.is24hCovered) palette.okGreenContainer else palette.alertRedContainer,
                            border = BorderStroke(
                                1.dp,
                                if (plan.is24hCovered) palette.okGreen else palette.alertRed,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("two_shift_coverage_preview"),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = if (plan.is24hCovered) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                                    contentDescription = null,
                                    tint = if (plan.is24hCovered) palette.okGreen else palette.alertRed,
                                )
                                Column {
                                    Text(
                                        text = if (plan.is24hCovered) {
                                            "Copertura H24 Completa (Modalità 2 Turni)"
                                        } else {
                                            "Ore scoperte: ${plan.uncoveredWindows.joinToString(", ")}"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (plan.is24hCovered) palette.okGreen else palette.alertRed,
                                    )
                                    Text(
                                        text = "${dayOperator?.name}: $dayStart–$dayEnd (${dayHours}h) • ${nightOperator?.name}: $nightStart–$nightEnd (${nightHours}h)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (plan.is24hCovered) MaterialTheme.colorScheme.onSurface else palette.alertOnRedContainer,
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = plan.restWarnings.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.alertRedContainer,
                                border = BorderStroke(1.5.dp, palette.alertRed),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("two_shift_rest_warning"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Warning,
                                            contentDescription = "Avviso riposo insufficiente",
                                            tint = palette.alertRed,
                                        )
                                        Text(
                                            text = "Attenzione: Riposo minimo < 8 ore",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = palette.alertRed,
                                        )
                                    }
                                    plan.restWarnings.forEach { msg ->
                                        Text(
                                            text = "• $msg",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.alertOnRedContainer,
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { allowDespiteRestConflict = !allowDespiteRestConflict }
                                            .padding(vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Applica comunque nonostante riposo < 8h",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.alertRed,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Switch(
                                            checked = allowDespiteRestConflict,
                                            onCheckedChange = { allowDespiteRestConflict = it },
                                            modifier = Modifier.testTag("two_shift_force_switch"),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val canConfirm = planValidation != null &&
                    planValidation.errorMessage == null &&
                    planValidation.overridesToApply.size == 2 &&
                    (planValidation.restWarnings.isEmpty() || allowDespiteRestConflict)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(0.4f),
                    ) {
                        Text("Annulla", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Button(
                        onClick = {
                            val plan = planValidation ?: return@Button
                            onApply(plan.overridesToApply, noteInput)
                        },
                        enabled = canConfirm,
                        modifier = Modifier
                            .weight(0.6f)
                            .testTag("confirm_two_shift_coverage_button"),
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Applica 2 Turni",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TwoShiftOperatorCard(
    title: String,
    code: ShiftCode,
    selectedOperator: Operator?,
    allOperators: List<Operator>,
    currentShiftsByOp: Map<String, ShiftCode>,
    startTime: String,
    endTime: String,
    computedHours: Int,
    testTagPrefix: String,
    onSelectOperator: (Operator) -> Unit,
    onSelectStart: (String) -> Unit,
    onSelectEnd: (String) -> Unit,
) {
    val palette = LocalShiftPalette.current
    val style = palette.styleFor(code)
    var opExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, style.accent.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                ShiftCodePill(code = code, compact = true)
            }

            ExposedDropdownMenuBox(
                expanded = opExpanded,
                onExpandedChange = { opExpanded = !opExpanded },
            ) {
                val curShift = selectedOperator?.let { currentShiftsByOp[it.id] }
                OutlinedTextField(
                    value = selectedOperator?.let {
                        val roleSuffix = if (it.isJolly) " • Jolly" else ""
                        val shiftSuffix = curShift?.let { s -> " (attuale: ${s.name})" }.orEmpty()
                        "${it.name}$roleSuffix$shiftSuffix"
                    }.orEmpty(),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Operatore") },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = opExpanded)
                    },
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                        .testTag("${testTagPrefix}_dropdown"),
                )
                ExposedDropdownMenu(
                    expanded = opExpanded,
                    onDismissRequest = { opExpanded = false },
                ) {
                    allOperators.forEach { op ->
                        val opCode = currentShiftsByOp[op.id]
                        DropdownMenuItem(
                            text = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(if (op.isJolly) "${op.name} (Jolly)" else op.name)
                                    if (opCode != null) {
                                        ShiftCodePill(code = opCode, compact = true)
                                    }
                                }
                            },
                            onClick = {
                                onSelectOperator(op)
                                opExpanded = false
                            },
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TimeSlotDropdown(
                    label = "Ora inizio",
                    value = startTime,
                    onSelect = onSelectStart,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${testTagPrefix}_start"),
                )
                TimeSlotDropdown(
                    label = "Ora fine",
                    value = endTime,
                    onSelect = onSelectEnd,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${testTagPrefix}_end"),
                )
            }

            Text(
                text = "Durata calcolata: $computedHours ore ($startTime – $endTime)",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = JetBrainsMonoFontFamily,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeSlotDropdown(
    label: String,
    value: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            TIME_PICKER_SLOTS.forEach { slot ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = slot,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = if (slot == value) FontWeight.Bold else FontWeight.Normal,
                        )
                    },
                    onClick = {
                        onSelect(slot)
                        expanded = false
                    },
                )
            }
        }
    }
}
