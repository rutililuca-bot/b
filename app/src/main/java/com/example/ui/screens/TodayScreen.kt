package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.Operator
import com.example.engine.ResolvedCell
import com.example.engine.ShiftCode
import com.example.engine.ShiftEngine
import com.example.engine.UtcDate
import com.example.ui.ShiftUiState
import com.example.ui.components.CoverageBanner
import com.example.ui.components.ShiftCodePill
import com.example.ui.components.rememberAsyncImageBitmap
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalShiftPalette
import com.example.ui.theme.OutfitFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodayScreen(
    state: ShiftUiState,
    onStepDay: (Int) -> Unit,
    onJumpToToday: () -> Unit,
    onEditCell: (Operator, UtcDate) -> Unit,
    onOpenTwoShiftCoverage: (UtcDate) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = LocalShiftPalette.current
    val handover = state.liveHandover
    val isInspectingToday = state.inspectedDate == state.todayDate
    val inspectedCells = state.inspectedCellsByOperator
    val activeOps = state.config.operators.filter { it.enabled }

    val morningOps = state.inspectedCoverage.assigned.filter { it.code == ShiftCode.M }.map { it.operator }
    val afternoonOps = state.inspectedCoverage.assigned.filter { it.code == ShiftCode.P }.map { it.operator }
    val nightOps = state.inspectedCoverage.assigned.filter { it.code == ShiftCode.N }.map { it.operator }
    val d12Ops = state.inspectedCoverage.assigned.filter { it.code == ShiftCode.D12 }.map { it.operator }
    val n12Ops = state.inspectedCoverage.assigned.filter { it.code == ShiftCode.N12 }.map { it.operator }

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
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    border = BorderStroke(1.2.dp, palette.cardBorderGold),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val bannerBitmap = rememberAsyncImageBitmap(R.drawable.img_stadio_olimpico_bg_1796853435782)
                    Box(modifier = Modifier.fillMaxWidth().background(Color(0xFF091124))) {
                        if (bannerBitmap != null) {
                            Image(
                                bitmap = bannerBitmap,
                                contentDescription = "Stadio Olimpico di Roma",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color(0xB3091124),
                                            Color(0xE8091124),
                                        )
                                    )
                                )
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF4ADE80))
                                    )
                                    Text(
                                        text = "SALA OPERATIVA H24 • ADESSO",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = OutfitFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.0.sp,
                                        ),
                                        color = Color(0xFFD4AF37),
                                    )
                                }
                                val activeSlotStyle = palette.styleFor(handover.activeSlot)
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = activeSlotStyle.container,
                                    border = BorderStroke(1.5.dp, activeSlotStyle.accent),
                                ) {
                                    Text(
                                        text = handover.activeSlot.name,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = activeSlotStyle.content,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }

                            Text(
                                text = handover.slotWindowLabel,
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "IN TURNO ADESSO",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF94A3B8),
                                )
                                if (handover.onDutyNow.isEmpty()) {
                                    Text(
                                        text = "NESSUN OPERATORE ASSEGNATO!",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color(0xFFFCA5A5),
                                    )
                                } else {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        handover.onDutyNow.forEach { op ->
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = Color(0xFF111C38),
                                                border = BorderStroke(1.dp, Color(0xFFD4AF37)),
                                            ) {
                                                Text(
                                                    text = op.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                HandoverMiniBox(
                                    title = "CHI SMONTA (${handover.previousSlot.name})",
                                    operators = handover.comingOffPrevious,
                                    accentColor = Color(0xFFFACC15),
                                    modifier = Modifier.weight(1f),
                                )
                                HandoverMiniBox(
                                    title = "CHI MONTA DOPO (${handover.nextSlot.name})",
                                    operators = handover.comingOnNext,
                                    accentColor = Color(0xFFD4AF37),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, palette.cardBorderGold),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        IconButton(
                            onClick = { onStepDay(-1) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("today_prev_day_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Giorno precedente")
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${state.inspectedDate.fullWeekdayIt()} ${state.inspectedDate.toDisplayItalian()}",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            if (!isInspectingToday) {
                                TextButton(
                                    onClick = onJumpToToday,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                ) {
                                    Icon(Icons.Filled.Today, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Torna a Oggi")
                                }
                            } else {
                                Text(
                                    text = "Giorno corrente",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }

                        IconButton(
                            onClick = { onStepDay(1) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("today_next_day_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Giorno successivo")
                        }
                    }
                }
            }

            item {
                CoverageBanner(
                    date = state.inspectedDate,
                    coverage = state.inspectedCoverage,
                    onOpenTwoShiftCoverage = { onOpenTwoShiftCoverage(state.inspectedDate) },
                )
            }

            val extendedSlots = listOfNotNull(
                if (d12Ops.isNotEmpty() || state.inspectedCoverage.isTwoShiftMode) {
                    Triple(ShiftCode.D12, Icons.Filled.Schedule, d12Ops)
                } else null,
                if (n12Ops.isNotEmpty() || state.inspectedCoverage.isTwoShiftMode) {
                    Triple(ShiftCode.N12, Icons.Filled.Bedtime, n12Ops)
                } else null,
            )

            val standardSlots = listOf(
                Triple(ShiftCode.M, Icons.Filled.WbSunny, morningOps),
                Triple(ShiftCode.P, Icons.Filled.WbTwilight, afternoonOps),
                Triple(ShiftCode.N, Icons.Filled.Bedtime, nightOps),
            ).filter { (_, _, ops) ->
                !state.inspectedCoverage.isTwoShiftMode || ops.isNotEmpty()
            }

            val coreSlots = extendedSlots + standardSlots

            items(coreSlots.size) { index ->
                val (slot, icon, assignedOps) = coreSlots[index]
                val def = ShiftEngine.definitionOf(slot)
                val isCurrentLive = isInspectingToday &&
                    handover.activeSlot == slot &&
                    handover.currentShiftDate == state.inspectedDate
                val isMissing = assignedOps.isEmpty()
                val slotStyle = palette.styleFor(slot)

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isMissing) palette.alertRedContainer else MaterialTheme.colorScheme.surface,
                    ),
                    border = BorderStroke(
                        width = if (isMissing || isCurrentLive) 1.5.dp else 1.dp,
                        color = when {
                            isMissing -> palette.alertRed
                            isCurrentLive -> slotStyle.accent
                            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                        },
                    ),
                    modifier = Modifier.fillMaxWidth(),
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isMissing) palette.alertRed else slotStyle.container,
                                    border = BorderStroke(
                                        1.5.dp,
                                        if (isMissing) palette.alertRed else slotStyle.accent,
                                    ),
                                ) {
                                    Icon(
                                        imageVector = if (isMissing) Icons.Filled.Warning else icon,
                                        contentDescription = def.label,
                                        tint = if (isMissing) Color.White else slotStyle.content,
                                        modifier = Modifier.padding(8.dp),
                                    )
                                }
                                Column {
                                    Text(
                                        text = "${def.label} (${slot.name})",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isMissing) palette.alertOnRedContainer else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = def.timeRange,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = if (isMissing) palette.alertRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            if (isCurrentLive) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = slotStyle.container,
                                    border = BorderStroke(1.5.dp, slotStyle.accent),
                                ) {
                                    Text(
                                        text = "IN TURNO",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = slotStyle.content,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            } else if (isMissing) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = palette.alertRed,
                                ) {
                                    Text(
                                        text = "SCOPERTO",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }

                        if (isMissing) {
                            Text(
                                text = "Nessun operatore assegnato al turno ${def.label}. Tocca un operatore qui sotto o usa la griglia per coprire.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.alertOnRedContainer,
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                assignedOps.forEach { op ->
                                    val cell = inspectedCells[op.id]
                                    OperatorShiftChip(
                                        operator = op,
                                        cell = cell,
                                        onClick = { onEditCell(op, state.inspectedDate) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val nonCoreCells = activeOps.mapNotNull { op ->
                val cell = inspectedCells[op.id] ?: return@mapNotNull null
                if (cell.effectiveShift !in listOf(ShiftCode.M, ShiftCode.P, ShiftCode.N, ShiftCode.D12, ShiftCode.N12)) {
                    cell
                } else {
                    null
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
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
                                text = "Riposi, Permessi, Assenze & Extra",
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }

                        if (nonCoreCells.isEmpty()) {
                            Text(
                                text = "Tutti gli operatori attivi sono assegnati a M, P o N.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                nonCoreCells.forEach { cell ->
                                    OperatorShiftChip(
                                        operator = cell.operator,
                                        cell = cell,
                                        onClick = { onEditCell(cell.operator, state.inspectedDate) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HandoverMiniBox(
    title: String,
    operators: List<Operator>,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Color(0x1FFFFFFF),
        border = BorderStroke(1.dp, Color(0x33FFFFFF)),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (operators.isEmpty()) "Scoperto" else operators.joinToString(", ") { it.name },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (operators.isEmpty()) Color(0xFFFCA5A5) else Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun OperatorShiftChip(
    operator: Operator,
    cell: ResolvedCell?,
    onClick: () -> Unit,
) {
    val palette = LocalShiftPalette.current
    val hasError = cell?.hasImpossibleRest == true

    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("today_operator_chip_${operator.id}"),
        shape = RoundedCornerShape(12.dp),
        color = if (hasError) palette.alertRedContainer else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            width = if (hasError) 1.5.dp else 1.dp,
            color = if (hasError) palette.alertRed else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column {
                Text(
                    text = operator.name,
                    style = MaterialTheme.typography.titleSmall,
                )
                val showCustomRange = cell != null && (
                    cell.hasCustomTime ||
                        cell.effectiveShift in setOf(ShiftCode.D12, ShiftCode.N12)
                    )
                val subParts = buildList {
                    if (showCustomRange) {
                        add("${cell.effectiveTimeRange} (${cell.effectiveHours}h)")
                    }
                    val note = cell?.note
                    if (!note.isNullOrBlank()) {
                        add(note)
                    }
                }
                if (subParts.isNotEmpty()) {
                    Text(
                        text = subParts.joinToString(" • "),
                        style = if (showCustomRange) {
                            MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            )
                        } else {
                            MaterialTheme.typography.bodySmall
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (cell != null) {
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
