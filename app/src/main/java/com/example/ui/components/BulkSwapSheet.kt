package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.Operator
import com.example.engine.ShiftCode
import com.example.engine.ShiftEngine
import com.example.engine.ShiftScheduleConfig
import com.example.engine.UtcDate
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalShiftPalette
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

private enum class BulkDatePickerTarget {
    START,
    END,
}

private fun millisToUtcDate(millis: Long): UtcDate {
    val cal = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = millis
    }
    return UtcDate(
        year = cal.get(Calendar.YEAR),
        month = cal.get(Calendar.MONTH) + 1,
        day = cal.get(Calendar.DAY_OF_MONTH),
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BulkSwapSheet(
    config: ShiftScheduleConfig,
    selectedYear: Int,
    selectedMonth: Int,
    initialOperatorId: String?,
    onApply: (
        operatorA: Operator,
        operatorB: Operator,
        startDate: UtcDate,
        endDate: UtcDate,
        involvedShiftCodes: Set<ShiftCode>,
        mode: ShiftEngine.BulkSwapMode,
        directReplacementCode: ShiftCode,
        allowDespiteRestConflict: Boolean,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalShiftPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val enabledOperators = remember(config.operators) {
        config.operators
            .filter { it.enabled }
            .sortedBy { if (it.isJolly) 1 else 0 }
    }

    val monthStart = remember(selectedYear, selectedMonth) {
        UtcDate(selectedYear, selectedMonth, 1)
    }
    val monthEnd = remember(selectedYear, selectedMonth) {
        UtcDate(selectedYear, selectedMonth, UtcDate.daysInMonth(selectedYear, selectedMonth))
    }

    var startDate by remember(monthStart) { mutableStateOf(monthStart) }
    var endDate by remember(monthEnd) { mutableStateOf(monthEnd) }
    var activePicker by remember { mutableStateOf<BulkDatePickerTarget?>(null) }

    var operatorA by remember(enabledOperators, initialOperatorId) {
        mutableStateOf(
            enabledOperators.firstOrNull { it.id == initialOperatorId } ?: enabledOperators.firstOrNull()
        )
    }
    var operatorB by remember(enabledOperators, operatorA?.id) {
        mutableStateOf(
            enabledOperators.firstOrNull { it.id != operatorA?.id }
        )
    }
    var dropdownAExpanded by remember { mutableStateOf(false) }
    var dropdownBExpanded by remember { mutableStateOf(false) }

    var involvedCodes by remember { mutableStateOf(setOf(ShiftCode.M)) }
    var swapMode by remember { mutableStateOf(ShiftEngine.BulkSwapMode.MUTUAL_SAME_DAYS) }
    var directReplacementCode by remember { mutableStateOf(ShiftCode.RIP) }
    var allowDespiteConflict by remember { mutableStateOf(false) }

    val availableTargetsForB = remember(enabledOperators, operatorA?.id) {
        enabledOperators.filter { it.id != operatorA?.id }
    }

    val preview = remember(
        config,
        operatorA,
        operatorB,
        startDate,
        endDate,
        involvedCodes,
        swapMode,
        directReplacementCode,
    ) {
        val opA = operatorA
        val opB = operatorB
        if (opA != null && opB != null) {
            ShiftEngine.buildBulkSwapPreview(
                config = config,
                operatorA = opA,
                operatorB = opB,
                startDate = startDate,
                endDate = endDate,
                involvedShiftCodes = involvedCodes,
                mode = swapMode,
                directReplacementCode = directReplacementCode,
            )
        } else {
            null
        }
    }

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
            // Header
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
                        imageVector = Icons.Filled.SwapHoriz,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column {
                        Text(
                            text = "Scambio Multiplo / in Blocco",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = "Sposta più turni tra colleghi con 1 clic",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Chiudi")
                }
            }

            if (enabledOperators.size < 2) {
                Text(
                    text = "Servono almeno due operatori attivi per eseguire uno scambio multiplo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.alertRed,
                )
            } else {
                // 1. Periodo
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DateRange,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text("Periodo", style = MaterialTheme.typography.titleSmall)
                        }
                        if (startDate != monthStart || endDate != monthEnd) {
                            TextButton(
                                onClick = {
                                    startDate = monthStart
                                    endDate = monthEnd
                                    allowDespiteConflict = false
                                },
                            ) {
                                Text("Mese corrente")
                            }
                        }
                    }

                    BulkDateFieldRow(
                        label = "Dal",
                        date = startDate,
                        testTagPrefix = "bulk_start",
                        onStepDays = { delta ->
                            val nextStart = startDate.plusDays(delta)
                            startDate = nextStart
                            if (endDate < nextStart) endDate = nextStart
                            allowDespiteConflict = false
                        },
                        onOpenPicker = { activePicker = BulkDatePickerTarget.START },
                    )

                    BulkDateFieldRow(
                        label = "Al",
                        date = endDate,
                        testTagPrefix = "bulk_end",
                        onStepDays = { delta ->
                            val nextEnd = endDate.plusDays(delta)
                            if (nextEnd >= startDate) {
                                endDate = nextEnd
                                allowDespiteConflict = false
                            }
                        },
                        onOpenPicker = { activePicker = BulkDatePickerTarget.END },
                    )
                }

                // 2. Operatore A & Operatore B
                ExposedDropdownMenuBox(
                    expanded = dropdownAExpanded,
                    onExpandedChange = { dropdownAExpanded = !dropdownAExpanded },
                ) {
                    OutlinedTextField(
                        value = operatorA?.let { if (it.isJolly) "${it.name} (Jolly)" else it.name }.orEmpty(),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Operatore A (chi cede / scambia)") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownAExpanded)
                        },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                            .testTag("bulk_operator_a_dropdown"),
                    )
                    ExposedDropdownMenu(
                        expanded = dropdownAExpanded,
                        onDismissRequest = { dropdownAExpanded = false },
                    ) {
                        enabledOperators.forEach { op ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (op.isJolly) "${op.name} (Jolly)" else op.name,
                                        fontWeight = if (op.id == operatorA?.id) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    operatorA = op
                                    if (operatorB?.id == op.id) {
                                        operatorB = enabledOperators.firstOrNull { it.id != op.id }
                                    }
                                    allowDespiteConflict = false
                                    dropdownAExpanded = false
                                },
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(
                    expanded = dropdownBExpanded,
                    onExpandedChange = { dropdownBExpanded = !dropdownBExpanded },
                ) {
                    OutlinedTextField(
                        value = operatorB?.let { if (it.isJolly) "${it.name} (Jolly)" else it.name }.orEmpty(),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Operatore B (chi subentra / scambia)") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownBExpanded)
                        },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                            .testTag("bulk_operator_b_dropdown"),
                    )
                    ExposedDropdownMenu(
                        expanded = dropdownBExpanded,
                        onDismissRequest = { dropdownBExpanded = false },
                    ) {
                        availableTargetsForB.forEach { op ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (op.isJolly) "${op.name} (Jolly)" else op.name,
                                        fontWeight = if (op.id == operatorB?.id) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    operatorB = op
                                    allowDespiteConflict = false
                                    dropdownBExpanded = false
                                },
                            )
                        }
                    }
                }

                // 3. Quali turni coinvolgere?
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Quali turni coinvolgere?",
                        style = MaterialTheme.typography.titleSmall,
                    )

                    val presets = listOf(
                        "Tutte le Mattine (M)" to setOf(ShiftCode.M),
                        "Tutti i Pomeriggi (P)" to setOf(ShiftCode.P),
                        "Tutte le Notti (N)" to setOf(ShiftCode.N),
                        "Tutti lavorativi (M+P+N)" to setOf(ShiftCode.M, ShiftCode.P, ShiftCode.N),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        presets.forEach { (label, codeSet) ->
                            FilterChip(
                                selected = involvedCodes == codeSet,
                                onClick = {
                                    involvedCodes = codeSet
                                    allowDespiteConflict = false
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("bulk_preset_${codeSet.joinToString("_") { it.name }}"),
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Scelta multipla:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                listOf(ShiftCode.M, ShiftCode.P, ShiftCode.N).forEach { code ->
                                    val checked = code in involvedCodes
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                involvedCodes = if (checked) {
                                                    involvedCodes - code
                                                } else {
                                                    involvedCodes + code
                                                }
                                                allowDespiteConflict = false
                                            }
                                            .padding(end = 6.dp)
                                            .testTag("bulk_check_${code.name}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = null,
                                        )
                                        ShiftCodePill(code = code, compact = true)
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Modalità di scambio
                val opAName = operatorA?.name ?: "Op. A"
                val opBName = operatorB?.name ?: "Op. B"
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Modalità di scambio",
                        style = MaterialTheme.typography.titleSmall,
                    )

                    BulkModeOptionCard(
                        selected = swapMode == ShiftEngine.BulkSwapMode.MUTUAL_SAME_DAYS,
                        title = "Scambio alla pari nei rispettivi giorni",
                        subtitle = "$opBName prende i turni selezionati di $opAName, e negli stessi giorni $opAName prende il turno di $opBName (inclusi RIP o PERM) mantenendo intatta la copertura H24.",
                        onClick = {
                            swapMode = ShiftEngine.BulkSwapMode.MUTUAL_SAME_DAYS
                            allowDespiteConflict = false
                        },
                        modifier = Modifier.testTag("bulk_mode_mutual"),
                    )

                    BulkModeOptionCard(
                        selected = swapMode == ShiftEngine.BulkSwapMode.DIRECT_COVERAGE,
                        title = "Cessione diretta ($opBName copre i turni di $opAName)",
                        subtitle = "Nei giorni selezionati $opBName passa a fare il turno di $opAName, mentre $opAName passa in RIP, PERM o FERIE a scelta.",
                        onClick = {
                            swapMode = ShiftEngine.BulkSwapMode.DIRECT_COVERAGE
                            allowDespiteConflict = false
                        },
                        modifier = Modifier.testTag("bulk_mode_direct"),
                    )

                    AnimatedVisibility(visible = swapMode == ShiftEngine.BulkSwapMode.DIRECT_COVERAGE) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Turno assegnato a $opAName nei giorni ceduti:",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(
                                        ShiftCode.RIP to "RIP (Riposo)",
                                        ShiftCode.PERM to "PERM (Permesso)",
                                        ShiftCode.FERIE to "FERIE",
                                    ).forEach { (code, label) ->
                                        FilterChip(
                                            selected = directReplacementCode == code,
                                            onClick = {
                                                directReplacementCode = code
                                                allowDespiteConflict = false
                                            },
                                            label = { Text(label) },
                                            modifier = Modifier.testTag("bulk_direct_code_${code.name}"),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. Anteprima date & Controllo anti-errore
                preview?.let { p ->
                    if (p.errorMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.alertRedContainer,
                            border = BorderStroke(1.dp, palette.alertRed),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = p.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.alertOnRedContainer,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("bulk_swap_preview_card"),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Anteprima scambio",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = p.summaryLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (p.matches.isEmpty()) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                )

                                if (p.matches.isNotEmpty()) {
                                    HorizontalDivider()
                                    val maxPreviewRows = 12
                                    p.matches.take(maxPreviewRows).forEach { match ->
                                        val newA = if (swapMode == ShiftEngine.BulkSwapMode.MUTUAL_SAME_DAYS) {
                                            match.operatorBShift
                                        } else {
                                            directReplacementCode
                                        }
                                        val newB = match.operatorAShift
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "${"%02d/%02d".format(match.date.day, match.date.month)} ${match.date.shortWeekdayIt()}",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            ) {
                                                Text(
                                                    text = "${opAName.take(8)}:",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                ShiftCodePill(code = match.operatorAShift, compact = true)
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(12.dp),
                                                )
                                                ShiftCodePill(code = newA, compact = true)
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = "${opBName.take(8)}:",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                ShiftCodePill(code = match.operatorBShift, compact = true)
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(12.dp),
                                                )
                                                ShiftCodePill(code = newB, compact = true)
                                            }
                                        }
                                    }
                                    if (p.matches.size > maxPreviewRows) {
                                        Text(
                                            text = "...e altri ${p.matches.size - maxPreviewRows} giorni nel periodo selezionato.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }

                        // Red anti-error N -> M banner
                        AnimatedVisibility(visible = p.restConflicts.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.alertRedContainer,
                                border = BorderStroke(1.5.dp, palette.alertRed),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("bulk_swap_conflict_banner"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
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
                                            text = "Riposo insufficiente (< 8h) rilevato (${p.restConflicts.size})",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = palette.alertRed,
                                        )
                                    }
                                    p.restConflicts.forEach { conflict ->
                                        Text(
                                            text = "• ${conflict.toDisplayMessage()}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.alertOnRedContainer,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { allowDespiteConflict = !allowDespiteConflict }
                                            .padding(vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Consenti comunque nonostante riposo < 8h",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.alertRed,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Switch(
                                            checked = allowDespiteConflict,
                                            onCheckedChange = { allowDespiteConflict = it },
                                            modifier = Modifier.testTag("bulk_allow_conflict_switch"),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 6. CTA Buttons
                val canApply = preview != null &&
                    preview.errorMessage == null &&
                    preview.matches.isNotEmpty() &&
                    (preview.restConflicts.isEmpty() || allowDespiteConflict)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(0.42f),
                    ) {
                        Text("Annulla", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Button(
                        onClick = {
                            val opA = operatorA ?: return@Button
                            val opB = operatorB ?: return@Button
                            onApply(
                                opA,
                                opB,
                                startDate,
                                endDate,
                                involvedCodes,
                                swapMode,
                                directReplacementCode,
                                allowDespiteConflict,
                            )
                        },
                        enabled = canApply,
                        modifier = Modifier
                            .weight(0.58f)
                            .testTag("apply_bulk_swap_button"),
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Applica Scambio Multiplo (1 Clic)",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    activePicker?.let { pickerTarget ->
        val initialMillis = when (pickerTarget) {
            BulkDatePickerTarget.START -> startDate.toUtcMillis()
            BulkDatePickerTarget.END -> endDate.toUtcMillis()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { activePicker = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val picked = millisToUtcDate(millis)
                            when (pickerTarget) {
                                BulkDatePickerTarget.START -> {
                                    startDate = picked
                                    if (endDate < picked) endDate = picked
                                }
                                BulkDatePickerTarget.END -> {
                                    endDate = if (picked < startDate) startDate else picked
                                }
                            }
                            allowDespiteConflict = false
                        }
                        activePicker = null
                    },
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
private fun BulkDateFieldRow(
    label: String,
    date: UtcDate,
    testTagPrefix: String,
    onStepDays: (Int) -> Unit,
    onOpenPicker: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 8.dp, end = 4.dp),
            )
            IconButton(
                onClick = { onStepDays(-1) },
                modifier = Modifier.testTag("${testTagPrefix}_prev_day"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "$label giorno precedente",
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
                    modifier = Modifier.size(15.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(6.dp))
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
                    contentDescription = "$label giorno successivo",
                )
            }
        }
    }
}

@Composable
private fun BulkModeOptionCard(
    selected: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
            },
        ),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RadioButton(selected = selected, onClick = null)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
