package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.Operator
import com.example.engine.ShiftEngine
import com.example.engine.ShiftScheduleConfig
import com.example.engine.UtcDate
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalShiftPalette
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

private enum class ActiveDatePicker {
    START,
    END,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CycleReprogramSheet(
    config: ShiftScheduleConfig,
    initialOperator: Operator,
    initialDate: UtcDate,
    onApply: (
        operator: Operator,
        startDate: UtcDate,
        endDate: UtcDate,
        isIndefinite: Boolean,
        chosenStep: Int,
        realignOthers: Boolean,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalShiftPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val enabledOperators = remember(config.operators) {
        config.operators.filter { it.enabled }
    }

    var selectedOperator by remember(initialOperator.id) {
        mutableStateOf(
            enabledOperators.firstOrNull { it.id == initialOperator.id } ?: initialOperator
        )
    }
    var operatorDropdownExpanded by remember { mutableStateOf(false) }

    var startDate by remember(initialDate) { mutableStateOf(initialDate) }
    var endDate by remember(initialDate) {
        val monthEnd = UtcDate(
            initialDate.year,
            initialDate.month,
            UtcDate.daysInMonth(initialDate.year, initialDate.month),
        )
        mutableStateOf(if (monthEnd >= initialDate) monthEnd else initialDate.plusDays(14))
    }
    var isIndefinite by remember(selectedOperator.id) { mutableStateOf(false) }
    var chosenStep by remember { mutableIntStateOf(0) }
    var stepDropdownExpanded by remember { mutableStateOf(false) }
    var realignOthers by remember(selectedOperator.id) {
        mutableStateOf(!selectedOperator.isJolly)
    }
    var activePicker by remember { mutableStateOf<ActiveDatePicker?>(null) }

    val selectedStepOption = ShiftEngine.CYCLE_STEP_OPTIONS.getOrElse(chosenStep) {
        ShiftEngine.CYCLE_STEP_OPTIONS.first()
    }
    val effectiveIndefinite = isIndefinite && !selectedOperator.isJolly
    val effectiveRealign = realignOthers && !selectedOperator.isJolly
    val previewRows = remember(config, selectedOperator, startDate, chosenStep, effectiveRealign) {
        ShiftEngine.buildCyclePreview(
            config = config,
            operator = selectedOperator,
            startDate = startDate,
            chosenStep = chosenStep,
            realignOthers = effectiveRealign,
            daysCount = 8,
        )
    }

    // Check if the transition from (startDate - 1) to startDate causes any N -> M conflict
    val boundaryRestWarnings = remember(config, previewRows, startDate) {
        val prevISO = startDate.plusDays(-1).toIsoString()
        previewRows.mapNotNull { (op, days) ->
            val firstNewCode = days.firstOrNull()?.second ?: return@mapNotNull null
            val prevCode = ShiftEngine.getOperatorShift(op, prevISO, config.anchorISO, config.overrides).code
            if (ShiftEngine.validateTransition(prevCode, firstNewCode) != null) {
                op.name
            } else {
                null
            }
        }
    }

    val totalDays = (ShiftEngine.diffDaysUTC(startDate.toIsoString(), endDate.toIsoString()) + 1).coerceAtLeast(0)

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
                        imageVector = Icons.Filled.Autorenew,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Riprogrammazione Ciclo",
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Chiudi")
                }
            }

            // 1. Operator selector
            ExposedDropdownMenuBox(
                expanded = operatorDropdownExpanded,
                onExpandedChange = { operatorDropdownExpanded = !operatorDropdownExpanded },
            ) {
                OutlinedTextField(
                    value = if (selectedOperator.isJolly) {
                        "${selectedOperator.name} (Jolly)"
                    } else {
                        selectedOperator.name
                    },
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Operatore") },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = operatorDropdownExpanded)
                    },
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                        .testTag("reprogram_operator_dropdown"),
                )
                ExposedDropdownMenu(
                    expanded = operatorDropdownExpanded,
                    onDismissRequest = { operatorDropdownExpanded = false },
                ) {
                    enabledOperators.forEach { op ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (op.isJolly) "${op.name} (Jolly)" else op.name,
                                    fontWeight = if (op.id == selectedOperator.id) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                selectedOperator = op
                                if (op.isJolly) {
                                    isIndefinite = false
                                    realignOthers = false
                                }
                                operatorDropdownExpanded = false
                            },
                        )
                    }
                }
            }

            // 2. Start date selector
            DateSelectorRow(
                label = "Data di inizio",
                date = startDate,
                testTagPrefix = "reprogram_start",
                onStepDays = { delta ->
                    val nextStart = startDate.plusDays(delta)
                    startDate = nextStart
                    if (endDate < nextStart) {
                        endDate = nextStart.plusDays(7)
                    }
                },
                onOpenPicker = { activePicker = ActiveDatePicker.START },
            )

            // 3. Indefinite vs bounded end date
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !selectedOperator.isJolly) {
                            isIndefinite = !isIndefinite
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp),
                    ) {
                        Text(
                            text = "A tempo indeterminato",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = if (selectedOperator.isJolly) {
                                "Non disponibile per il Jolly (usa una data di fine)"
                            } else {
                                "Modifica il ciclo base per sempre e pulisce le eccezioni future"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = effectiveIndefinite,
                        enabled = !selectedOperator.isJolly,
                        onCheckedChange = { isIndefinite = it },
                        modifier = Modifier.testTag("reprogram_indefinite_switch"),
                    )
                }
            }

            AnimatedVisibility(visible = !effectiveIndefinite) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateSelectorRow(
                        label = "Fino al",
                        date = endDate,
                        testTagPrefix = "reprogram_end",
                        onStepDays = { delta ->
                            val candidate = endDate.plusDays(delta)
                            if (candidate >= startDate) {
                                endDate = candidate
                            }
                        },
                        onOpenPicker = { activePicker = ActiveDatePicker.END },
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val monthEnd = UtcDate(
                            startDate.year,
                            startDate.month,
                            UtcDate.daysInMonth(startDate.year, startDate.month),
                        )
                        val presets = listOf(
                            "+7 gg" to startDate.plusDays(6),
                            "+14 gg" to startDate.plusDays(13),
                            "+30 gg" to startDate.plusDays(29),
                            "Fine mese" to monthEnd,
                        )
                        presets.forEach { (label, presetDate) ->
                            FilterChip(
                                selected = endDate == presetDate,
                                onClick = { endDate = presetDate },
                                label = { Text(label) },
                            )
                        }
                    }

                    Text(
                        text = if (totalDays in 1..366) {
                            "Verranno salvati $totalDays giorni (${startDate.toDisplayItalian()} → ${endDate.toDisplayItalian()})."
                        } else if (totalDays > 366) {
                            "Intervallo limitato a massimo 366 giorni per salvataggio."
                        } else {
                            "La data di fine deve essere uguale o successiva a quella di inizio."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (totalDays in 1..366) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            palette.alertRed
                        },
                    )
                }
            }

            // 4. Starting step dropdown (8 steps)
            ExposedDropdownMenuBox(
                expanded = stepDropdownExpanded,
                onExpandedChange = { stepDropdownExpanded = !stepDropdownExpanded },
            ) {
                OutlinedTextField(
                    value = selectedStepOption.title,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Da quale passo del ciclo iniziare?") },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = stepDropdownExpanded)
                    },
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                        .testTag("reprogram_step_dropdown"),
                )
                ExposedDropdownMenu(
                    expanded = stepDropdownExpanded,
                    onDismissRequest = { stepDropdownExpanded = false },
                ) {
                    ShiftEngine.CYCLE_STEP_OPTIONS.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    ShiftCodePill(code = option.code, compact = true)
                                    Text(
                                        text = option.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (option.stepIndex == chosenStep) {
                                            FontWeight.Bold
                                        } else {
                                            FontWeight.Normal
                                        },
                                    )
                                }
                            },
                            onClick = {
                                chosenStep = option.stepIndex
                                stepDropdownExpanded = false
                            },
                            modifier = Modifier.testTag("cycle_step_option_${option.stepIndex}"),
                        )
                    }
                }
            }

            // 5. Realign other 3 operators toggle
            if (!selectedOperator.isJolly) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { realignOthers = !realignOthers }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp),
                        ) {
                            Text(
                                text = "Riallinea automaticamente anche gli altri 3 operatori",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "Sfasa gli altri titolari di +2, +4 e +6 giorni per garantire copertura M+P+N senza buchi",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = realignOthers,
                            onCheckedChange = { realignOthers = it },
                            modifier = Modifier.testTag("reprogram_realign_switch"),
                        )
                    }
                }
            }

            // 6. Optional N -> M boundary notice
            AnimatedVisibility(visible = boundaryRestWarnings.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.alertRedContainer,
                    border = BorderStroke(1.5.dp, palette.alertRed),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = "Avviso smonto N→M",
                            tint = palette.alertRed,
                        )
                        Text(
                            text = "Attenzione: al ${startDate.toDisplayItalian()} si crea uno smonto N→M (0h riposo rispetto al giorno precedente) per ${boundaryRestWarnings.joinToString(", ")}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.alertOnRedContainer,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            // 7. Visual preview of next 8 days
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Anteprima primi 8 giorni (da ${startDate.toDisplayItalian()})",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    val scrollState = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(scrollState),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        // Header dates
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Spacer(modifier = Modifier.width(88.dp))
                            previewRows.firstOrNull()?.second?.forEach { (d, _) ->
                                Column(
                                    modifier = Modifier.width(42.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = "%02d".format(d.day),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                    )
                                    Text(
                                        text = d.shortWeekdayIt(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        HorizontalDivider()

                        previewRows.forEach { (op, days) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = op.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (op.id == selectedOperator.id) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Medium
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.width(88.dp),
                                )
                                days.forEach { (_, code) ->
                                    ShiftCodePill(
                                        code = code,
                                        compact = true,
                                        modifier = Modifier.width(42.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 8. Action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Annulla")
                }
                Button(
                    onClick = {
                        onApply(
                            selectedOperator,
                            startDate,
                            endDate,
                            effectiveIndefinite,
                            chosenStep,
                            effectiveRealign,
                        )
                    },
                    enabled = effectiveIndefinite || totalDays >= 1,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("apply_cycle_reprogram_button"),
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Applica e Salva")
                }
            }
        }
    }

    activePicker?.let { pickerType ->
        val initialMillis = when (pickerType) {
            ActiveDatePicker.START -> startDate.toUtcMillis()
            ActiveDatePicker.END -> endDate.toUtcMillis()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { activePicker = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val picked = utcMillisToUtcDate(millis)
                            when (pickerType) {
                                ActiveDatePicker.START -> {
                                    startDate = picked
                                    if (endDate < picked) {
                                        endDate = picked.plusDays(7)
                                    }
                                }
                                ActiveDatePicker.END -> {
                                    endDate = if (picked < startDate) startDate else picked
                                }
                            }
                        }
                        activePicker = null
                    }
                ) {
                    Text("Conferma")
                }
            },
            dismissButton = {
                TextButton(onClick = { activePicker = null }) {
                    Text("Annulla")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun DateSelectorRow(
    label: String,
    date: UtcDate,
    testTagPrefix: String,
    onStepDays: (Int) -> Unit,
    onOpenPicker: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
        )
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { onStepDays(-1) },
                    modifier = Modifier.testTag("${testTagPrefix}_prev_day"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Giorno precedente",
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenPicker)
                        .padding(vertical = 10.dp)
                        .testTag("${testTagPrefix}_picker_button"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.CalendarToday,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${date.shortWeekdayIt()} ${date.toDisplayItalian()}",
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        textAlign = TextAlign.Center,
                    )
                }
                IconButton(
                    onClick = { onStepDays(1) },
                    modifier = Modifier.testTag("${testTagPrefix}_next_day"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Giorno successivo",
                    )
                }
            }
        }
    }
}
