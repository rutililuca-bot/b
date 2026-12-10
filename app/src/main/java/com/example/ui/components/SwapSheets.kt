package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.engine.Operator
import com.example.engine.ShiftEngine
import com.example.engine.ShiftScheduleConfig
import com.example.engine.SwapRequest
import com.example.engine.SwapRequestStatus
import com.example.engine.SwapRequestType
import com.example.engine.UtcDate
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalShiftPalette

fun buildSwapWhatsAppMessage(request: SwapRequest): String {
    val reqDate = UtcDate.parseIso(request.requesterDateISO)?.toDisplayItalian() ?: request.requesterDateISO
    val tgtDate = UtcDate.parseIso(request.targetDateISO)?.toDisplayItalian() ?: request.targetDateISO
    val noteSuffix = request.note?.trim()?.takeIf { it.isNotEmpty() }?.let { " Nota: $it." }.orEmpty()
    return if (request.type == SwapRequestType.SAME_DAY) {
        "Ciao ${request.targetOperatorName}, ti ho chiesto un cambio turno per il $reqDate (${request.requesterShiftCode.name} ↔ ${request.targetShiftCode.name}) sull'app Turni H24, entra per confermare!$noteSuffix"
    } else {
        "Ciao ${request.targetOperatorName}, ti ho chiesto un cambio turno su due giorni (prendi il mio ${request.requesterShiftCode.name} del $reqDate e io prendo il tuo ${request.targetShiftCode.name} del $tgtDate) sull'app Turni H24, entra per confermare!$noteSuffix"
    }
}

fun launchWhatsAppSwapMessage(context: Context, request: SwapRequest) {
    val msg = buildSwapWhatsAppMessage(request)
    val uri = Uri.parse("https://wa.me/?text=${Uri.encode(msg)}")
    val waIntent = Intent(Intent.ACTION_VIEW, uri)
    try {
        context.startActivity(waIntent)
    } catch (_: ActivityNotFoundException) {
        val fallback = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, msg)
        }
        context.startActivity(Intent.createChooser(fallback, "Invia richiesta cambio turno"))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwapRequestSheet(
    config: ShiftScheduleConfig,
    requester: Operator,
    requesterDate: UtcDate,
    onSubmit: (target: Operator, type: SwapRequestType, targetDate: UtcDate, note: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalShiftPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colleagues = remember(config.operators, requester.id) {
        config.operators
            .filter { it.enabled && it.id != requester.id }
            .sortedBy { if (it.isJolly) 1 else 0 }
    }

    var selectedTarget by remember(colleagues) { mutableStateOf(colleagues.firstOrNull()) }
    var dropdownExpanded by remember { mutableStateOf(false) }
    var swapType by remember { mutableStateOf(SwapRequestType.SAME_DAY) }
    var targetDate by remember(requesterDate) { mutableStateOf(requesterDate.plusDays(1)) }
    var noteInput by remember { mutableStateOf("") }

    val reqISO = requesterDate.toIsoString()
    val reqShift = ShiftEngine.getOperatorShift(requester, reqISO, config.anchorISO, config.overrides).code
    val effectiveTargetDate = if (swapType == SwapRequestType.SAME_DAY) requesterDate else targetDate
    val tgtISO = effectiveTargetDate.toIsoString()
    val colleagueShift = selectedTarget?.let {
        ShiftEngine.getOperatorShift(it, tgtISO, config.anchorISO, config.overrides).code
    }

    val candidateRequest = selectedTarget?.let { tgt ->
        SwapRequest(
            id = "preview",
            requesterId = requester.id,
            requesterName = requester.name,
            targetOperatorId = tgt.id,
            targetOperatorName = tgt.name,
            type = swapType,
            requesterDateISO = reqISO,
            requesterShiftCode = reqShift,
            targetDateISO = tgtISO,
            targetShiftCode = colleagueShift ?: reqShift,
            note = noteInput.trim().takeIf { it.isNotEmpty() },
        )
    }
    val validationError = candidateRequest?.let { ShiftEngine.validateSwapRequest(config, it) }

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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SwapHoriz,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text("Chiedi Cambio Turno", style = MaterialTheme.typography.titleLarge)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Chiudi")
                }
            }

            // Requester & Shift summary
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Richiedente: ${requester.name}",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "Turno da cedere: ${requesterDate.shortWeekdayIt()} ${requesterDate.toDisplayItalian()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ShiftCodePill(code = reqShift)
                }
            }

            if (colleagues.isEmpty()) {
                Text(
                    text = "Nessun altro operatore attivo disponibile per lo scambio.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.alertRed,
                )
            } else {
                // Colleague dropdown
                ExposedDropdownMenuBox(
                    expanded = dropdownExpanded,
                    onExpandedChange = { dropdownExpanded = !dropdownExpanded },
                ) {
                    val chosen = selectedTarget
                    val chosenShiftOnSameDay = chosen?.let {
                        ShiftEngine.getOperatorShift(it, reqISO, config.anchorISO, config.overrides).code
                    }
                    OutlinedTextField(
                        value = if (chosen != null) {
                            "${chosen.name} (${chosenShiftOnSameDay?.name ?: ""})"
                        } else {
                            ""
                        },
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Con quale collega?") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded)
                        },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                            .testTag("swap_colleague_dropdown"),
                    )

                    ExposedDropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false },
                    ) {
                        colleagues.forEach { op ->
                            val opShift = ShiftEngine.getOperatorShift(op, reqISO, config.anchorISO, config.overrides).code
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(op.name, style = MaterialTheme.typography.bodyMedium)
                                        ShiftCodePill(code = opShift, compact = true)
                                    }
                                },
                                onClick = {
                                    selectedTarget = op
                                    dropdownExpanded = false
                                },
                            )
                        }
                    }
                }

                // Swap type selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Tipo di cambio",
                        style = MaterialTheme.typography.labelLarge,
                    )

                    SwapTypeOptionCard(
                        selected = swapType == SwapRequestType.SAME_DAY,
                        title = "Cambio alla pari (stesso giorno)",
                        subtitle = if (selectedTarget != null) {
                            val sameDayTgtCode = ShiftEngine.getOperatorShift(
                                selectedTarget!!,
                                reqISO,
                                config.anchorISO,
                                config.overrides,
                            ).code
                            "${requester.name} prende $sameDayTgtCode • ${selectedTarget!!.name} prende $reqShift (${requesterDate.toDisplayItalian()})"
                        } else {
                            "Scambio dei rispettivi turni nella stessa data"
                        },
                        onClick = { swapType = SwapRequestType.SAME_DAY },
                        modifier = Modifier.testTag("swap_type_same_day"),
                    )

                    SwapTypeOptionCard(
                        selected = swapType == SwapRequestType.TWO_DAYS,
                        title = "Scambio su due giorni diversi",
                        subtitle = "${requester.name} cede il Giorno A (${requesterDate.toDisplayItalian()}) e prende il turno del collega nel Giorno B",
                        onClick = { swapType = SwapRequestType.TWO_DAYS },
                        modifier = Modifier.testTag("swap_type_two_days"),
                    )
                }

                // Day B selector if TWO_DAYS
                if (swapType == SwapRequestType.TWO_DAYS && selectedTarget != null) {
                    val col = selectedTarget!!
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Giorno B (turno di ${col.name} da prendere in cambio)",
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                IconButton(
                                    onClick = { targetDate = targetDate.plusDays(-1) },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Giorno B precedente")
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "${targetDate.shortWeekdayIt()} ${targetDate.toDisplayItalian()}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontFamily = JetBrainsMonoFontFamily,
                                    )
                                    colleagueShift?.let { ShiftCodePill(code = it, compact = true) }
                                }
                                IconButton(
                                    onClick = { targetDate = targetDate.plusDays(1) },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Giorno B successivo")
                                }
                            }

                            // Quick working-shift day chips for target colleague
                            val suggestedDays = remember(requesterDate, col.id, config) {
                                (1..10).map { requesterDate.plusDays(it) }.filter { d ->
                                    val code = ShiftEngine.getOperatorShift(col, d.toIsoString(), config.anchorISO, config.overrides).code
                                    ShiftEngine.definitionOf(code).isWorking
                                }.take(4)
                            }
                            if (suggestedDays.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    suggestedDays.forEach { d ->
                                        val dCode = ShiftEngine.getOperatorShift(col, d.toIsoString(), config.anchorISO, config.overrides).code
                                        FilterChip(
                                            selected = targetDate == d,
                                            onClick = { targetDate = d },
                                            label = {
                                                Text("${d.day}/${d.month} (${dCode.name})")
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Optional Note
                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    label = { Text("Nota (opzionale)") },
                    placeholder = { Text("Es. Visita medica") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("swap_note_input"),
                )

                // Anti-error automatic check
                if (validationError != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.alertRedContainer,
                        border = BorderStroke(1.5.dp, palette.alertRed),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("swap_validation_error"),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = "Avviso smonto vietato",
                                tint = palette.alertRed,
                            )
                            Column {
                                Text(
                                    text = "Cambio bloccato (smonto vietato)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.alertRed,
                                )
                                Text(
                                    text = validationError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.alertOnRedContainer,
                                )
                            }
                        }
                    }
                }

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
                            val tgt = selectedTarget ?: return@Button
                            onSubmit(tgt, swapType, effectiveTargetDate, noteInput)
                        },
                        enabled = selectedTarget != null && validationError == null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("submit_swap_request_button"),
                    ) {
                        Text("Invia Richiesta")
                    }
                }
            }
        }
    }
}

@Composable
private fun SwapTypeOptionCard(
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
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SwapRequestsSheet(
    config: ShiftScheduleConfig,
    highlightedRequestId: String?,
    onAccept: (String) -> Unit,
    onReject: (String) -> Unit,
    onDelete: (String) -> Unit,
    onSendWhatsApp: (SwapRequest) -> Unit,
    onOpenBulkSwap: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalShiftPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sorted = remember(config.swapRequests) {
        config.swapRequests.sortedByDescending { it.createdAtEpochMs }
    }
    val pending = sorted.filter { it.status == SwapRequestStatus.PENDING }
    val archived = sorted.filter { it.status != SwapRequestStatus.PENDING }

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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SwapHoriz,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text("Cambi Turno", style = MaterialTheme.typography.titleLarge)
                    if (pending.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = palette.alertRed,
                        ) {
                            Text(
                                text = "${pending.size} in attesa",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Chiudi")
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenBulkSwap)
                    .testTag("open_bulk_swap_from_swaps_button"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SwapHoriz,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column {
                            Text(
                                text = "Scambio Multiplo / in Blocco",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Scambia o cedi tutte le Mattine, Pomeriggi o Notti in 1 clic",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Apri Scambio Multiplo",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (sorted.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SwapHoriz,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = "Nessuna richiesta di cambio turno",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "Tocca una cella della griglia mensile e scegli \"Chiedi Cambio Turno\" per proporre uno scambio.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                if (pending.isNotEmpty()) {
                    Text(
                        text = "Richieste in attesa (${pending.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    pending.forEach { req ->
                        val validationError = ShiftEngine.validateSwapRequest(config, req)
                        val isHighlighted = req.id == highlightedRequestId
                        SwapRequestCard(
                            request = req,
                            isHighlighted = isHighlighted,
                            validationError = validationError,
                            onAccept = { onAccept(req.id) },
                            onReject = { onReject(req.id) },
                            onDelete = { onDelete(req.id) },
                            onSendWhatsApp = { onSendWhatsApp(req) },
                        )
                    }
                }

                if (archived.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "Storico / Archiviate (${archived.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    archived.forEach { req ->
                        SwapRequestCard(
                            request = req,
                            isHighlighted = false,
                            validationError = null,
                            onAccept = {},
                            onReject = {},
                            onDelete = { onDelete(req.id) },
                            onSendWhatsApp = { onSendWhatsApp(req) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwapRequestCard(
    request: SwapRequest,
    isHighlighted: Boolean,
    validationError: String?,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onDelete: () -> Unit,
    onSendWhatsApp: () -> Unit,
) {
    val palette = LocalShiftPalette.current
    val reqDateDisplay = UtcDate.parseIso(request.requesterDateISO)?.toDisplayItalian() ?: request.requesterDateISO
    val tgtDateDisplay = UtcDate.parseIso(request.targetDateISO)?.toDisplayItalian() ?: request.targetDateISO

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isHighlighted) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
        border = BorderStroke(
            width = if (isHighlighted || validationError != null) 1.5.dp else 1.dp,
            color = when {
                validationError != null -> palette.alertRed
                isHighlighted -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("swap_card_${request.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${request.requesterName} ↔ ${request.targetOperatorName}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = if (request.type == SwapRequestType.SAME_DAY) {
                            "Cambio alla pari • $reqDateDisplay"
                        } else {
                            "Due giorni diversi • $reqDateDisplay ↔ $tgtDateDisplay"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                val (statusBg, statusFg, statusText) = when (request.status) {
                    SwapRequestStatus.PENDING -> Triple(
                        palette.alertRedContainer,
                        palette.alertRed,
                        "In attesa",
                    )
                    SwapRequestStatus.APPROVED -> Triple(
                        palette.okGreenContainer,
                        palette.okGreen,
                        "Approvata",
                    )
                    SwapRequestStatus.REJECTED -> Triple(
                        MaterialTheme.colorScheme.surfaceVariant,
                        MaterialTheme.colorScheme.onSurfaceVariant,
                        "Rifiutata",
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusBg,
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            // Shift breakdown row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (request.type == SwapRequestType.SAME_DAY) {
                        "${request.requesterName}:"
                    } else {
                        "${reqDateDisplay}:"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
                ShiftCodePill(code = request.requesterShiftCode, compact = true)
                Icon(
                    imageVector = Icons.Filled.SwapHoriz,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (request.type == SwapRequestType.TWO_DAYS) {
                    Text(
                        text = "${tgtDateDisplay}:",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                ShiftCodePill(code = request.targetShiftCode, compact = true)
            }

            if (!request.note.isNullOrBlank()) {
                Text(
                    text = "Nota: ${request.note}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            if (validationError != null && request.status == SwapRequestStatus.PENDING) {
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
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = "Blocco N→M",
                            tint = palette.alertRed,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = validationError,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.alertOnRedContainer,
                        )
                    }
                }
            }

            if (request.status == SwapRequestStatus.PENDING) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onAccept,
                        enabled = validationError == null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.okGreen,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier.testTag("accept_swap_${request.id}"),
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Accetta")
                    }

                    OutlinedButton(
                        onClick = onReject,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.alertRed),
                        border = BorderStroke(1.dp, palette.alertRed.copy(alpha = 0.6f)),
                        modifier = Modifier.testTag("reject_swap_${request.id}"),
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Rifiuta")
                    }

                    FilledTonalButton(
                        onClick = onSendWhatsApp,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFFDCFCE7),
                            contentColor = Color(0xFF166534),
                        ),
                        modifier = Modifier.testTag("whatsapp_swap_${request.id}"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Invia su WhatsApp")
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Elimina richiesta archiviata",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
