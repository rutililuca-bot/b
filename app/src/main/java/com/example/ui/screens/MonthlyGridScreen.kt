package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.Operator
import com.example.engine.ShiftCode
import com.example.engine.ShiftEngine
import com.example.engine.UtcDate
import com.example.ui.ShiftUiState
import com.example.ui.components.ShiftCodePill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalShiftPalette
import com.example.ui.theme.OlimpicoGold
import com.example.ui.theme.OutfitFontFamily

private val OPERATOR_COL_WIDTH = 128.dp
private val DAY_CELL_WIDTH = 50.dp
private val DAY_CELL_HEIGHT = 48.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MonthlyGridScreen(
    state: ShiftUiState,
    onStepMonth: (Int) -> Unit,
    onJumpCurrentMonth: () -> Unit,
    onCellClick: (Operator, UtcDate) -> Unit,
    onOperatorClick: (Operator) -> Unit,
    onDayHeaderClick: (UtcDate) -> Unit = {},
    onOpenTeamSettings: () -> Unit,
    onOpenTwoShiftCoverage: (UtcDate) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = LocalShiftPalette.current
    val grid = state.monthlyGrid
    val hScrollState = rememberScrollState()
    val vScrollState = rememberScrollState()
    val activeJollys = grid.activeOperators.filter { it.isJolly }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(vScrollState)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, palette.cardBorderGold),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = { onStepMonth(-1) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("grid_prev_month_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Mese precedente")
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = UtcDate.monthLabelIt(grid.year, grid.month).uppercase(),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp,
                            ),
                        )
                        if (grid.year != state.todayDate.year || grid.month != state.todayDate.month) {
                            TextButton(
                                onClick = onJumpCurrentMonth,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            ) {
                                Text("Mese corrente")
                            }
                        }
                    }

                    IconButton(
                        onClick = { onStepMonth(1) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("grid_next_month_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Mese successivo")
                    }
                }

                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = activeJollys.isNotEmpty(),
                        onClick = onOpenTeamSettings,
                        leadingIcon = {
                            Icon(
                                Icons.Filled.PersonAdd,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text("Jolly (${activeJollys.size}) • Gestisci") },
                        modifier = Modifier.testTag("grid_manage_jolly_chip"),
                    )

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (grid.alertDaysCount > 0) palette.alertRedContainer else palette.okGreenContainer,
                        border = BorderStroke(
                            1.dp,
                            if (grid.alertDaysCount > 0) palette.alertRed else palette.okGreen.copy(alpha = 0.4f),
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (grid.alertDaysCount > 0) {
                                Icon(
                                    Icons.Filled.Error,
                                    contentDescription = null,
                                    tint = palette.alertRed,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Text(
                                text = if (grid.alertDaysCount > 0) {
                                    "${grid.alertDaysCount} giorni con anomalie"
                                } else {
                                    "Copertura H24 ok"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = if (grid.alertDaysCount > 0) palette.alertRed else palette.okGreen,
                            )
                        }
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, palette.cardBorderGold),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(OPERATOR_COL_WIDTH)
                            .height(54.dp)
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = "Operatore",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Row(modifier = Modifier.horizontalScroll(hScrollState)) {
                        grid.dates.forEach { date ->
                            val status = grid.dayStatuses[date]
                            val isToday = date == state.todayDate
                            val hasCoverageGap = status != null && !status.isComplete
                            val hasAnyAlert = status?.hasAnyAlert == true

                            Column(
                                modifier = Modifier
                                    .width(DAY_CELL_WIDTH)
                                    .height(54.dp)
                                    .background(
                                        when {
                                            hasAnyAlert -> palette.alertRedContainer
                                            isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                            date.isSunday -> MaterialTheme.colorScheme.surfaceVariant
                                            else -> Color.Transparent
                                        }
                                    )
                                    .border(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                                    .clickable { onDayHeaderClick(date) }
                                    .semantics {
                                        contentDescription = "Cerca turno del ${date.toDisplayItalian()}"
                                    }
                                    .testTag("grid_day_header_${date.day}")
                                    .padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "%02d".format(date.day),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = when {
                                        hasAnyAlert -> palette.alertRed
                                        isToday -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                )
                                Text(
                                    text = date.shortWeekdayIt(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hasAnyAlert) palette.alertRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                hasCoverageGap || hasAnyAlert -> palette.alertRed
                                                else -> palette.okGreen
                                            }
                                        )
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(thickness = 1.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.75f))

                grid.activeOperators.forEachIndexed { rowIdx, operator ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .width(OPERATOR_COL_WIDTH)
                                .height(DAY_CELL_HEIGHT + 4.dp)
                                .clickable { onOperatorClick(operator) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("grid_operator_header_${operator.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = operator.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val offsetTag = if (operator.isJolly) "Jolly • RIP" else "Ciclo +${operator.cycleOffset}"
                                Text(
                                    text = offsetTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Modifica ${operator.name}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                        }

                        Row(modifier = Modifier.horizontalScroll(hScrollState)) {
                            grid.dates.forEach { date ->
                                val cell = grid.cells[ShiftEngine.cellKey(operator.id, date)]
                                val isToday = date == state.todayDate
                                val hasError = cell?.hasImpossibleRest == true
                                val code = cell?.effectiveShift ?: ShiftCode.RIP
                                val def = ShiftEngine.definitionOf(code)

                                Box(
                                    modifier = Modifier
                                        .width(DAY_CELL_WIDTH)
                                        .height(DAY_CELL_HEIGHT + 4.dp)
                                        .background(
                                            when {
                                                isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                                                date.isSunday -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                                else -> Color.Transparent
                                            }
                                        )
                                        .border(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                                        .padding(2.5.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onCellClick(operator, date) }
                                        .semantics {
                                            contentDescription = "${operator.name} ${date.toDisplayItalian()}: ${def.label}"
                                        }
                                        .testTag("grid_cell_${operator.id}_${date.day}"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    ShiftCodePill(
                                        code = code,
                                        isOverride = cell?.isOverride == true,
                                        hasError = hasError,
                                        hasCustomTime = cell?.hasCustomTime == true,
                                        compact = true,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                    }
                    if (rowIdx < grid.activeOperators.lastIndex) {
                        val nextIsJolly = grid.activeOperators[rowIdx + 1].isJolly
                        val isRegularToJollyBoundary = !operator.isJolly && nextIsJolly
                        if (isRegularToJollyBoundary) {
                            HorizontalDivider(
                                thickness = 2.dp,
                                color = OlimpicoGold,
                            )
                        } else {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                            )
                        }
                    }
                }
            }
        }

        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ShiftCode.entries.forEach { code ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ShiftCodePill(code = code, compact = true)
                    Text(
                        text = ShiftEngine.definitionOf(code).label,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        val alertDates = grid.dates.mapNotNull { date ->
            val st = grid.dayStatuses[date] ?: return@mapNotNull null
            if (st.hasAnyAlert) date to st else null
        }

        if (alertDates.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = palette.alertRedContainer),
                border = BorderStroke(1.5.dp, palette.alertRed),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Anomalie rilevate (${alertDates.size} giorni)",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.alertRed,
                    )
                    alertDates.forEach { (date, status) ->
                        val reasons = buildList {
                            if (!status.isComplete) {
                                if (status.uncoveredWindows.isNotEmpty()) {
                                    add("Ore scoperte: ${status.uncoveredWindows.joinToString(", ")}")
                                } else if (status.missing.isNotEmpty()) {
                                    add("Manca ${status.missing.joinToString(", ") { it.name }}")
                                }
                            }
                            if (status.impossibleRestOperators.isNotEmpty()) {
                                add("Riposo < 8h: ${status.impossibleRestOperators.joinToString(", ") { it.name }}")
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "• ${date.shortWeekdayIt()} ${date.toDisplayItalian()}: ${reasons.joinToString(" • ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.alertOnRedContainer,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                            if (!status.isComplete) {
                                TextButton(
                                    onClick = { onOpenTwoShiftCoverage(date) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Schedule,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = palette.alertRed,
                                    )
                                    Text(
                                        text = " 2 turni",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.alertRed,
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
