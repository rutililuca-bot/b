package com.example.export

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.text.TextPaint
import android.text.TextUtils
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.FileProvider
import com.example.engine.MonthlyOperatorSummary
import com.example.engine.Operator
import com.example.engine.ShiftCode
import com.example.engine.ShiftEngine
import com.example.engine.ShiftOverride
import com.example.engine.UtcDate
import java.io.ByteArrayOutputStream
import java.io.File

data class OperatorPdfDayRow(
    val date: UtcDate,
    val code: ShiftCode,
    val isOverride: Boolean,
    val timeRangeText: String,
    val noteText: String,
)

data class OperatorPdfReportData(
    val operator: Operator,
    val year: Int,
    val month: Int,
    val rows: List<OperatorPdfDayRow>,
    val summary: MonthlyOperatorSummary,
    val morningHours: Int = summary.morningHours,
    val afternoonHours: Int = summary.afternoonHours,
    val nightHours: Int = summary.nightHours,
    val extraHours: Int = summary.extraHours,
) {
    val workedShiftsTotal: Int
        get() = summary.morningCount + summary.afternoonCount + summary.nightCount + summary.extraCount
}

data class TeamPdfOperatorRow(
    val operator: Operator,
    val morningCount: Int,
    val afternoonCount: Int,
    val nightCount: Int,
    val extraCount: Int,
    val workedShiftsTotal: Int,
    val permCount: Int,
    val ripCount: Int,
    val ferieCount: Int,
    val malCount: Int,
    val sundaysWorked: Int,
    val totalHours: Int,
)

data class TeamPdfReportData(
    val year: Int,
    val month: Int,
    val rows: List<TeamPdfOperatorRow>,
    val totals: TeamPdfOperatorRow,
)

object ExportUtils {

    private const val A4_SHORT_PT = 595
    private const val A4_LONG_PT = 842

    private data class PdfColorPair(val bg: Int, val fg: Int)

    private val PDF_SHIFT_COLORS: Map<ShiftCode, PdfColorPair> = mapOf(
        ShiftCode.M to PdfColorPair(0xFFFACC15.toInt(), 0xFF0F172A.toInt()),
        ShiftCode.P to PdfColorPair(0xFFF97316.toInt(), 0xFFFFFFFF.toInt()),
        ShiftCode.N to PdfColorPair(0xFF1E3A8A.toInt(), 0xFFFFFFFF.toInt()),
        ShiftCode.D12 to PdfColorPair(0xFFFACC15.toInt(), 0xFF0F172A.toInt()),
        ShiftCode.N12 to PdfColorPair(0xFF172554.toInt(), 0xFFFFFFFF.toInt()),
        ShiftCode.PERM to PdfColorPair(0xFF10B981.toInt(), 0xFFFFFFFF.toInt()),
        ShiftCode.RIP to PdfColorPair(0xFFE2E8F0.toInt(), 0xFF334155.toInt()),
        ShiftCode.FERIE to PdfColorPair(0xFFA855F7.toInt(), 0xFFFFFFFF.toInt()),
        ShiftCode.MAL to PdfColorPair(0xFFEF4444.toInt(), 0xFFFFFFFF.toInt()),
        ShiftCode.EXTRA to PdfColorPair(0xFF06B6D4.toInt(), 0xFF0F172A.toInt()),
    )

    fun csvFileName(year: Int, month: Int): String =
        "Turni_SalaOperativa_${year}_${"%02d".format(month)}.csv"

    fun pdfTeamFileName(year: Int, month: Int): String {
        val monthName = UtcDate.MONTH_NAMES_IT.getOrElse(month - 1) { "%02d".format(month) }
        return "Turni_Squadra_${monthName}_${year}.pdf"
    }

    fun pdfOperatorFileName(operatorName: String, year: Int, month: Int): String {
        val monthName = UtcDate.MONTH_NAMES_IT.getOrElse(month - 1) { "%02d".format(month) }
        val safeName = operatorName.trim()
            .replace(Regex("[^A-Za-z0-9À-ÖØ-öø-ÿ]+"), "_")
            .trim('_')
            .ifEmpty { "Operatore" }
        return "Turni_${safeName}_${monthName}_${year}.pdf"
    }

    fun buildOperatorPdfReportData(
        year: Int,
        month: Int,
        operator: Operator,
        anchorISO: String,
        overrides: List<ShiftOverride>,
    ): OperatorPdfReportData {
        val daysInMonth = UtcDate.daysInMonth(year, month)
        val rows = ArrayList<OperatorPdfDayRow>(daysInMonth)

        var totalHours = 0
        var morningCount = 0
        var afternoonCount = 0
        var nightCount = 0
        var extraCount = 0
        var d12Count = 0
        var n12Count = 0
        var morningHours = 0
        var afternoonHours = 0
        var nightHours = 0
        var extraHours = 0
        var permCount = 0
        var ripCount = 0
        var ferieCount = 0
        var malCount = 0
        var sundaysWorked = 0
        var impossibleRestCount = 0

        for (day in 1..daysInMonth) {
            val date = UtcDate(year, month, day)
            val dateISO = date.toIsoString()
            val shift = ShiftEngine.getOperatorShift(operator, dateISO, anchorISO, overrides)
            val prevShift = ShiftEngine.getOperatorShift(
                operator,
                date.plusDays(-1).toIsoString(),
                anchorISO,
                overrides,
            )
            if (ShiftEngine.checkRestTransition(
                    prevCode = prevShift.code,
                    prevCustomStart = prevShift.customStart,
                    prevCustomEnd = prevShift.customEnd,
                    nextCode = shift.code,
                    nextCustomStart = shift.customStart,
                    nextCustomEnd = shift.customEnd,
                ) != null
            ) {
                impossibleRestCount++
            }

            val def = ShiftEngine.definitionOf(shift.code)
            val workedHours = shift.effectiveHours
            totalHours += workedHours
            when (shift.code) {
                ShiftCode.M -> {
                    morningCount++
                    morningHours += workedHours
                }
                ShiftCode.D12 -> {
                    morningCount++
                    d12Count++
                    morningHours += workedHours
                }
                ShiftCode.P -> {
                    afternoonCount++
                    afternoonHours += workedHours
                }
                ShiftCode.N -> {
                    nightCount++
                    nightHours += workedHours
                }
                ShiftCode.N12 -> {
                    nightCount++
                    n12Count++
                    nightHours += workedHours
                }
                ShiftCode.EXTRA -> {
                    extraCount++
                    extraHours += workedHours
                }
                ShiftCode.PERM -> permCount++
                ShiftCode.RIP -> ripCount++
                ShiftCode.FERIE -> ferieCount++
                ShiftCode.MAL -> malCount++
            }
            if (date.isSunday && def.isWorking) {
                sundaysWorked++
            }

            val timeRange = when {
                !def.isWorking -> "—"
                shift.hasCustomTime || shift.code == ShiftCode.D12 || shift.code == ShiftCode.N12 -> {
                    val s = shift.effectiveStart
                    val e = shift.effectiveEnd
                    if (s != null && e != null) "$s-$e (${workedHours}h)" else "${workedHours}h"
                }
                def.start != null && def.end != null -> "${def.start}-${def.end}"
                shift.code == ShiftCode.EXTRA -> "${workedHours}h (Straord.)"
                else -> "—"
            }

            val cleanNote = shift.note?.trim()?.takeIf { it.isNotEmpty() }
            val noteText = when {
                cleanNote != null -> cleanNote
                shift.isOverride -> "Variazione manuale"
                else -> "Ciclo base"
            }

            rows += OperatorPdfDayRow(
                date = date,
                code = shift.code,
                isOverride = shift.isOverride,
                timeRangeText = timeRange,
                noteText = noteText,
            )
        }

        val summary = MonthlyOperatorSummary(
            operator = operator,
            totalHours = totalHours,
            morningCount = morningCount,
            afternoonCount = afternoonCount,
            nightCount = nightCount,
            extraCount = extraCount,
            permCount = permCount,
            ripCount = ripCount,
            ferieCount = ferieCount,
            malCount = malCount,
            sundaysWorked = sundaysWorked,
            impossibleRestCount = impossibleRestCount,
            d12Count = d12Count,
            n12Count = n12Count,
            morningHours = morningHours,
            afternoonHours = afternoonHours,
            nightHours = nightHours,
            extraHours = extraHours,
        )

        return OperatorPdfReportData(
            operator = operator,
            year = year,
            month = month,
            rows = rows,
            summary = summary,
            morningHours = morningHours,
            afternoonHours = afternoonHours,
            nightHours = nightHours,
            extraHours = extraHours,
        )
    }

    fun buildTeamPdfReportData(
        year: Int,
        month: Int,
        operators: List<Operator>,
        anchorISO: String,
        overrides: List<ShiftOverride>,
    ): TeamPdfReportData {
        val rows = operators.map { op ->
            val s = buildOperatorPdfReportData(year, month, op, anchorISO, overrides).summary
            TeamPdfOperatorRow(
                operator = op,
                morningCount = s.morningCount,
                afternoonCount = s.afternoonCount,
                nightCount = s.nightCount,
                extraCount = s.extraCount,
                workedShiftsTotal = s.morningCount + s.afternoonCount + s.nightCount + s.extraCount,
                permCount = s.permCount,
                ripCount = s.ripCount,
                ferieCount = s.ferieCount,
                malCount = s.malCount,
                sundaysWorked = s.sundaysWorked,
                totalHours = s.totalHours,
            )
        }
        val totals = TeamPdfOperatorRow(
            operator = Operator(id = "total", name = "TOTALE SQUADRA", cycleOffset = 0),
            morningCount = rows.sumOf { it.morningCount },
            afternoonCount = rows.sumOf { it.afternoonCount },
            nightCount = rows.sumOf { it.nightCount },
            extraCount = rows.sumOf { it.extraCount },
            workedShiftsTotal = rows.sumOf { it.workedShiftsTotal },
            permCount = rows.sumOf { it.permCount },
            ripCount = rows.sumOf { it.ripCount },
            ferieCount = rows.sumOf { it.ferieCount },
            malCount = rows.sumOf { it.malCount },
            sundaysWorked = rows.sumOf { it.sundaysWorked },
            totalHours = rows.sumOf { it.totalHours },
        )
        return TeamPdfReportData(
            year = year,
            month = month,
            rows = rows,
            totals = totals,
        )
    }

    fun buildTeamMonthPdfBytes(
        year: Int,
        month: Int,
        operators: List<Operator>,
        anchorISO: String,
        overrides: List<ShiftOverride>,
    ): ByteArray {
        val document = PdfDocument()
        val daysInMonth = UtcDate.daysInMonth(year, month)
        val monthLabel = UtcDate.monthLabelIt(year, month)
        val weekDays = listOf("D", "L", "M", "M", "G", "V", "S")
        val teamReport = buildTeamPdfReportData(year, month, operators, anchorISO, overrides)

        val margin = 24f
        val contentWidth = A4_LONG_PT - margin * 2f // 794f
        val opColW = 86f
        val hoursColW = 34f
        val nightsColW = 34f
        val dayColW = (contentWidth - opColW - hoursColW - nightsColW) / daysInMonth

        val headerHeight = 36f
        val tableHeaderHeight = 24f
        val rowHeight = 23f
        val footerRowHeight = 20f
        val maxPageBottom = A4_SHORT_PT - margin // 571f

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = 0xFF334155.toInt()
            strokeWidth = 0.9f
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFCBD5E1.toInt()
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val cellTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val leftTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.LEFT
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        try {
            var pageNumber = 1
            var page = document.startPage(PdfDocument.PageInfo.Builder(A4_LONG_PT, A4_SHORT_PT, pageNumber).create())
            var canvas = page.canvas
            canvas.drawColor(0xFFFFFFFF.toInt())

            var y = margin

            // Header Banner
            fillPaint.color = 0xFF0F172A.toInt()
            canvas.drawRoundRect(RectF(margin, y, margin + contentWidth, y + headerHeight), 6f, 6f, fillPaint)
            canvas.drawText("TURNAZIONE SALA OPERATIVA H24 — ${monthLabel.uppercase()}", margin + 12f, y + 15.5f, titlePaint)
            canvas.drawText(
                "Griglia completa squadra • Ciclo M-M-N-N-P-P-PERM-RIP • * = Variazione/Eccezione",
                margin + 12f,
                y + 28f,
                subtitlePaint,
            )
            y += headerHeight + 8f

            // Main Monthly Grid Header Row
            val tableLeft = margin
            var x = tableLeft

            fillPaint.color = 0xFF1E293B.toInt()
            canvas.drawRect(x, y, x + opColW, y + tableHeaderHeight, fillPaint)
            canvas.drawRect(x, y, x + opColW, y + tableHeaderHeight, borderPaint)
            leftTextPaint.color = 0xFFFFFFFF.toInt()
            leftTextPaint.textSize = 8.2f
            drawVerticallyCenteredText(canvas, "Operatore", x + 6f, y, tableHeaderHeight, leftTextPaint)
            x += opColW

            for (d in 1..daysInMonth) {
                val isoDay = UtcDate(year, month, d).dayOfWeekIso()
                val dow = if (isoDay == 7) 0 else isoDay
                val isSun = dow == 0
                fillPaint.color = if (isSun) 0xFFFECACA.toInt() else 0xFFF1F5F9.toInt()
                canvas.drawRect(x, y, x + dayColW, y + tableHeaderHeight, fillPaint)
                canvas.drawRect(x, y, x + dayColW, y + tableHeaderHeight, borderPaint)

                cellTextPaint.color = if (isSun) 0xFF991B1B.toInt() else 0xFF0F172A.toInt()
                cellTextPaint.textSize = 7.2f
                canvas.drawText(d.toString(), x + dayColW / 2f, y + 10.5f, cellTextPaint)
                cellTextPaint.textSize = 6f
                canvas.drawText(weekDays[dow], x + dayColW / 2f, y + 19.5f, cellTextPaint)
                x += dayColW
            }

            fillPaint.color = 0xFF1E293B.toInt()
            canvas.drawRect(x, y, x + hoursColW, y + tableHeaderHeight, fillPaint)
            canvas.drawRect(x, y, x + hoursColW, y + tableHeaderHeight, borderPaint)
            cellTextPaint.color = 0xFFFFFFFF.toInt()
            cellTextPaint.textSize = 7.8f
            drawVerticallyCenteredText(canvas, "Ore", x + hoursColW / 2f, y, tableHeaderHeight, cellTextPaint)
            x += hoursColW

            canvas.drawRect(x, y, x + nightsColW, y + tableHeaderHeight, fillPaint)
            canvas.drawRect(x, y, x + nightsColW, y + tableHeaderHeight, borderPaint)
            drawVerticallyCenteredText(canvas, "Notti", x + nightsColW / 2f, y, tableHeaderHeight, cellTextPaint)
            y += tableHeaderHeight

            val effectiveRowHeight = if (operators.size > 10) {
                ((maxPageBottom - y - footerRowHeight - 28f) / operators.size.coerceAtLeast(1)).coerceIn(16f, rowHeight)
            } else {
                rowHeight
            }

            operators.forEachIndexed { idx, op ->
                val summaryRow = teamReport.rows[idx]
                x = tableLeft
                fillPaint.color = 0xFFF8FAFC.toInt()
                canvas.drawRect(x, y, x + opColW, y + effectiveRowHeight, fillPaint)
                canvas.drawRect(x, y, x + opColW, y + effectiveRowHeight, borderPaint)

                leftTextPaint.color = 0xFF0F172A.toInt()
                leftTextPaint.textSize = 8.2f
                val ellipsizedName = TextUtils.ellipsize(op.name, leftTextPaint, opColW - 10f, TextUtils.TruncateAt.END).toString()
                drawVerticallyCenteredText(canvas, ellipsizedName, x + 5f, y, effectiveRowHeight, leftTextPaint)
                x += opColW

                for (d in 1..daysInMonth) {
                    val dateISO = "%04d-%02d-%02d".format(year, month, d)
                    val shift = ShiftEngine.getOperatorShift(op, dateISO, anchorISO, overrides)
                    val pair = PDF_SHIFT_COLORS[shift.code] ?: PdfColorPair(0xFFFFFFFF.toInt(), 0xFF0F172A.toInt())
                    fillPaint.color = pair.bg
                    drawShiftCellRect(
                        canvas = canvas,
                        left = x,
                        top = y,
                        right = x + dayColW,
                        bottom = y + effectiveRowHeight,
                        code = shift.code,
                        fillPaint = fillPaint,
                        borderPaint = borderPaint,
                    )

                    val codeLabel = if (shift.isOverride) "${shift.code.name}*" else shift.code.name
                    cellTextPaint.color = pair.fg
                    fitTextSize(cellTextPaint, codeLabel, dayColW - 3f, 7.0f, 4.5f)
                    drawVerticallyCenteredText(canvas, codeLabel, x + dayColW / 2f, y, effectiveRowHeight, cellTextPaint)
                    x += dayColW
                }

                fillPaint.color = 0xFFF8FAFC.toInt()
                canvas.drawRect(x, y, x + hoursColW, y + effectiveRowHeight, fillPaint)
                canvas.drawRect(x, y, x + hoursColW, y + effectiveRowHeight, borderPaint)
                cellTextPaint.color = 0xFF0F172A.toInt()
                cellTextPaint.textSize = 8f
                drawVerticallyCenteredText(canvas, summaryRow.totalHours.toString(), x + hoursColW / 2f, y, effectiveRowHeight, cellTextPaint)
                x += hoursColW

                canvas.drawRect(x, y, x + nightsColW, y + effectiveRowHeight, fillPaint)
                canvas.drawRect(x, y, x + nightsColW, y + effectiveRowHeight, borderPaint)
                drawVerticallyCenteredText(canvas, summaryRow.nightCount.toString(), x + nightsColW / 2f, y, effectiveRowHeight, cellTextPaint)

                y += effectiveRowHeight
            }

            // Grid Totals Row
            x = tableLeft
            fillPaint.color = 0xFFE2E8F0.toInt()
            val spanWidth = opColW + dayColW * daysInMonth
            canvas.drawRect(x, y, x + spanWidth, y + footerRowHeight, fillPaint)
            canvas.drawRect(x, y, x + spanWidth, y + footerRowHeight, borderPaint)
            leftTextPaint.color = 0xFF0F172A.toInt()
            leftTextPaint.textSize = 8.2f
            drawVerticallyCenteredText(canvas, "Totale Squadra (${operators.size} operatori)", x + 6f, y, footerRowHeight, leftTextPaint)
            x += spanWidth

            canvas.drawRect(x, y, x + hoursColW, y + footerRowHeight, fillPaint)
            canvas.drawRect(x, y, x + hoursColW, y + footerRowHeight, borderPaint)
            cellTextPaint.color = 0xFF0F172A.toInt()
            cellTextPaint.textSize = 8.2f
            drawVerticallyCenteredText(canvas, teamReport.totals.totalHours.toString(), x + hoursColW / 2f, y, footerRowHeight, cellTextPaint)
            x += hoursColW

            canvas.drawRect(x, y, x + nightsColW, y + footerRowHeight, fillPaint)
            canvas.drawRect(x, y, x + nightsColW, y + footerRowHeight, borderPaint)
            drawVerticallyCenteredText(canvas, teamReport.totals.nightCount.toString(), x + nightsColW / 2f, y, footerRowHeight, cellTextPaint)
            y += footerRowHeight + 8f

            // Legend with colored swatches
            val legendItems = listOf(
                ShiftCode.M to "M: 06-14",
                ShiftCode.P to "P: 14-22",
                ShiftCode.N to "N: 22-06",
                ShiftCode.D12 to "D12: 06-18 (12h)",
                ShiftCode.N12 to "N12: 18-06 (12h)",
                ShiftCode.PERM to "PERM: Permesso",
                ShiftCode.RIP to "RIP: Riposo",
                ShiftCode.FERIE to "FERIE: Ferie",
                ShiftCode.MAL to "MAL: Malattia",
                ShiftCode.EXTRA to "EXTRA: Straord.",
            )
            var lx = margin
            var ly = y
            val legendLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF334155.toInt()
                textSize = 7.2f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            legendItems.forEach { (code, text) ->
                val itemW = 10f + 4f + legendLabelPaint.measureText(text) + 10f
                if (lx + itemW > margin + contentWidth) {
                    lx = margin
                    ly += 13f
                }
                val pair = PDF_SHIFT_COLORS[code] ?: PdfColorPair(0xFFE2E8F0.toInt(), 0xFF0F172A.toInt())
                fillPaint.color = pair.bg
                drawShiftCellRect(
                    canvas = canvas,
                    left = lx,
                    top = ly,
                    right = lx + 10f,
                    bottom = ly + 10f,
                    code = code,
                    fillPaint = fillPaint,
                    borderPaint = borderPaint,
                )
                canvas.drawText(text, lx + 14f, ly + 7.8f, legendLabelPaint)
                lx += itemW
            }
            y = ly + 22f

            // Second Table: Riepilogo Mensile Turni e Ore per Operatore
            val sumTitleH = 18f
            val sumHeaderH = 26f
            val sumRowH = 20f
            val sumFooterH = 22f
            val neededSummaryHeight = sumTitleH + sumHeaderH + teamReport.rows.size * sumRowH + sumFooterH
            if (y + neededSummaryHeight > maxPageBottom) {
                document.finishPage(page)
                pageNumber++
                page = document.startPage(PdfDocument.PageInfo.Builder(A4_LONG_PT, A4_SHORT_PT, pageNumber).create())
                canvas = page.canvas
                canvas.drawColor(0xFFFFFFFF.toInt())
                y = margin
            }

            val sumTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF0F172A.toInt()
                textSize = 10.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            canvas.drawText("Riepilogo Mensile Turni e Ore per Operatore", margin, y + 11f, sumTitlePaint)
            y += sumTitleH

            data class SummaryCol(val line1: String, val line2: String?, val width: Float, val tintBg: Int? = null)
            val sumCols = listOf(
                SummaryCol("Operatore", null, 102f),
                SummaryCol("Mattine", "(M)", 58f),
                SummaryCol("Pomeriggi", "(P)", 62f),
                SummaryCol("Notti", "(N)", 52f),
                SummaryCol("Extra / Straord.", "(EXTRA)", 72f),
                SummaryCol("Tot. Turni", "Lavorati", 68f, 0xFFEFF6FF.toInt()),
                SummaryCol("Permessi", "(PERM)", 64f),
                SummaryCol("Riposi", "(RIP)", 56f),
                SummaryCol("Ferie", null, 48f),
                SummaryCol("Malattie", "(MAL)", 62f),
                SummaryCol("Domeniche", "Lavorate", 72f),
                SummaryCol("Ore Totali", "Effettuate", 78f, 0xFFEEF2FF.toInt()),
            )

            // Summary table header
            x = tableLeft
            sumCols.forEachIndexed { colIdx, col ->
                fillPaint.color = 0xFF1E293B.toInt()
                canvas.drawRect(x, y, x + col.width, y + sumHeaderH, fillPaint)
                canvas.drawRect(x, y, x + col.width, y + sumHeaderH, borderPaint)

                if (colIdx == 0) {
                    leftTextPaint.color = 0xFFFFFFFF.toInt()
                    leftTextPaint.textSize = 8f
                    drawVerticallyCenteredText(canvas, col.line1, x + 6f, y, sumHeaderH, leftTextPaint)
                } else {
                    cellTextPaint.color = 0xFFFFFFFF.toInt()
                    cellTextPaint.textSize = 7.4f
                    if (col.line2 != null) {
                        canvas.drawText(col.line1, x + col.width / 2f, y + 10.5f, cellTextPaint)
                        canvas.drawText(col.line2, x + col.width / 2f, y + 20f, cellTextPaint)
                    } else {
                        drawVerticallyCenteredText(canvas, col.line1, x + col.width / 2f, y, sumHeaderH, cellTextPaint)
                    }
                }
                x += col.width
            }
            y += sumHeaderH

            // Summary rows per operator
            teamReport.rows.forEachIndexed { idx, row ->
                x = tableLeft
                val baseRowBg = if (idx % 2 == 1) 0xFFF8FAFC.toInt() else 0xFFFFFFFF.toInt()
                val values = listOf(
                    row.operator.name,
                    row.morningCount.toString(),
                    row.afternoonCount.toString(),
                    row.nightCount.toString(),
                    row.extraCount.toString(),
                    row.workedShiftsTotal.toString(),
                    row.permCount.toString(),
                    row.ripCount.toString(),
                    row.ferieCount.toString(),
                    row.malCount.toString(),
                    row.sundaysWorked.toString(),
                    "${row.totalHours}h",
                )
                sumCols.forEachIndexed { colIdx, col ->
                    fillPaint.color = col.tintBg ?: baseRowBg
                    canvas.drawRect(x, y, x + col.width, y + sumRowH, fillPaint)
                    canvas.drawRect(x, y, x + col.width, y + sumRowH, borderPaint)

                    if (colIdx == 0) {
                        leftTextPaint.color = 0xFF0F172A.toInt()
                        leftTextPaint.textSize = 8.2f
                        val clipped = TextUtils.ellipsize(values[colIdx], leftTextPaint, col.width - 10f, TextUtils.TruncateAt.END).toString()
                        drawVerticallyCenteredText(canvas, clipped, x + 6f, y, sumRowH, leftTextPaint)
                    } else {
                        cellTextPaint.color = if (colIdx == 11) 0xFF1E3A8A.toInt() else 0xFF0F172A.toInt()
                        cellTextPaint.typeface = Typeface.create(
                            Typeface.SANS_SERIF,
                            if (colIdx == 5 || colIdx == 11) Typeface.BOLD else Typeface.NORMAL,
                        )
                        cellTextPaint.textSize = 8.2f
                        drawVerticallyCenteredText(canvas, values[colIdx], x + col.width / 2f, y, sumRowH, cellTextPaint)
                    }
                    x += col.width
                }
                y += sumRowH
            }

            // TOTALE SQUADRA Footer Row
            x = tableLeft
            val tot = teamReport.totals
            val totalValues = listOf(
                "TOTALE SQUADRA",
                tot.morningCount.toString(),
                tot.afternoonCount.toString(),
                tot.nightCount.toString(),
                tot.extraCount.toString(),
                tot.workedShiftsTotal.toString(),
                tot.permCount.toString(),
                tot.ripCount.toString(),
                tot.ferieCount.toString(),
                tot.malCount.toString(),
                tot.sundaysWorked.toString(),
                "${tot.totalHours}h",
            )
            sumCols.forEachIndexed { colIdx, col ->
                fillPaint.color = 0xFFE2E8F0.toInt()
                canvas.drawRect(x, y, x + col.width, y + sumFooterH, fillPaint)
                canvas.drawRect(x, y, x + col.width, y + sumFooterH, borderPaint)

                if (colIdx == 0) {
                    leftTextPaint.color = 0xFF0F172A.toInt()
                    leftTextPaint.textSize = 8.2f
                    drawVerticallyCenteredText(canvas, totalValues[0], x + 6f, y, sumFooterH, leftTextPaint)
                } else {
                    cellTextPaint.color = if (colIdx == 11) 0xFF1E3A8A.toInt() else 0xFF0F172A.toInt()
                    cellTextPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    cellTextPaint.textSize = 8.4f
                    drawVerticallyCenteredText(canvas, totalValues[colIdx], x + col.width / 2f, y, sumFooterH, cellTextPaint)
                }
                x += col.width
            }
            cellTextPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)

            document.finishPage(page)
            val out = ByteArrayOutputStream()
            document.writeTo(out)
            return out.toByteArray()
        } finally {
            document.close()
        }
    }

    fun buildOperatorMonthPdfBytes(
        year: Int,
        month: Int,
        operator: Operator,
        anchorISO: String,
        overrides: List<ShiftOverride>,
    ): ByteArray {
        val report = buildOperatorPdfReportData(year, month, operator, anchorISO, overrides)
        val document = PdfDocument()
        val monthLabel = UtcDate.monthLabelIt(year, month)

        val margin = 20f
        val contentWidth = A4_SHORT_PT - margin * 2f // 555f
        val colDateW = 64f
        val colDayW = 74f
        val colShiftW = 92f
        val colTimeW = 86f
        val colNoteW = contentWidth - colDateW - colDayW - colShiftW - colTimeW // 239f

        val headerHeight = 44f
        val tableHeaderHeight = 20f
        val rowHeight = 17.4f // 31 * 17.4 = 539.4f

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = 0xFF334155.toInt()
            strokeWidth = 0.9f
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFCBD5E1.toInt()
            textSize = 8.2f
        }
        val cellCenterPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 8f
        }
        val cellLeftPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.LEFT
            textSize = 8f
        }

        try {
            val pageInfo = PdfDocument.PageInfo.Builder(A4_SHORT_PT, A4_LONG_PT, 1).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(0xFFFFFFFF.toInt())

            var y = margin

            // Header
            fillPaint.color = 0xFF0F172A.toInt()
            canvas.drawRoundRect(RectF(margin, y, margin + contentWidth, y + headerHeight), 6f, 6f, fillPaint)
            canvas.drawText("SCHEDA TURNI PERSONALE — ${operator.name.uppercase()}", margin + 12f, y + 18.5f, titlePaint)
            val roleDesc = if (operator.isJolly) {
                "Operatore Jolly (sostituzioni ed eccezioni)"
            } else {
                "Operatore Titolare • Sfasamento ciclo +${operator.cycleOffset}"
            }
            canvas.drawText("${monthLabel.replaceFirstChar { it.uppercase() }} • $roleDesc", margin + 12f, y + 33.5f, subtitlePaint)
            y += headerHeight + 8f

            // Table Header
            var x = margin
            fillPaint.color = 0xFF1E293B.toInt()
            val headers = listOf(
                "Data" to colDateW,
                "Giorno" to colDayW,
                "Turno" to colShiftW,
                "Orario" to colTimeW,
                "Note / Cambi" to colNoteW,
            )
            headers.forEach { (label, w) ->
                canvas.drawRect(x, y, x + w, y + tableHeaderHeight, fillPaint)
                canvas.drawRect(x, y, x + w, y + tableHeaderHeight, borderPaint)
                cellLeftPaint.color = 0xFFFFFFFF.toInt()
                cellLeftPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                cellLeftPaint.textSize = 8.2f
                drawVerticallyCenteredText(canvas, label, x + 6f, y, tableHeaderHeight, cellLeftPaint)
                x += w
            }
            y += tableHeaderHeight

            // Daily Rows
            report.rows.forEachIndexed { idx, row ->
                x = margin
                val isSun = row.date.isSunday
                val rowBg = when {
                    isSun -> 0xFFFEF2F2.toInt()
                    idx % 2 == 1 -> 0xFFF8FAFC.toInt()
                    else -> 0xFFFFFFFF.toInt()
                }

                // Data
                fillPaint.color = rowBg
                canvas.drawRect(x, y, x + colDateW, y + rowHeight, fillPaint)
                canvas.drawRect(x, y, x + colDateW, y + rowHeight, borderPaint)
                cellCenterPaint.color = if (isSun) 0xFF991B1B.toInt() else 0xFF0F172A.toInt()
                cellCenterPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                cellCenterPaint.textSize = 7.8f
                drawVerticallyCenteredText(canvas, row.date.toDisplayItalian(), x + colDateW / 2f, y, rowHeight, cellCenterPaint)
                x += colDateW

                // Giorno
                fillPaint.color = rowBg
                canvas.drawRect(x, y, x + colDayW, y + rowHeight, fillPaint)
                canvas.drawRect(x, y, x + colDayW, y + rowHeight, borderPaint)
                cellLeftPaint.color = if (isSun) 0xFF991B1B.toInt() else 0xFF334155.toInt()
                cellLeftPaint.typeface = Typeface.create(
                    Typeface.SANS_SERIF,
                    if (isSun) Typeface.BOLD else Typeface.NORMAL,
                )
                cellLeftPaint.textSize = 8f
                drawVerticallyCenteredText(canvas, row.date.fullWeekdayIt(), x + 6f, y, rowHeight, cellLeftPaint)
                x += colDayW

                // Turno (colored)
                val pair = PDF_SHIFT_COLORS[row.code] ?: PdfColorPair(0xFFE2E8F0.toInt(), 0xFF0F172A.toInt())
                fillPaint.color = pair.bg
                drawShiftCellRect(
                    canvas = canvas,
                    left = x,
                    top = y,
                    right = x + colShiftW,
                    bottom = y + rowHeight,
                    code = row.code,
                    fillPaint = fillPaint,
                    borderPaint = borderPaint,
                )
                val def = ShiftEngine.definitionOf(row.code)
                val shiftLabel = buildString {
                    append(row.code.name)
                    if (row.isOverride) append("*")
                    append(" • ")
                    append(def.label)
                }
                cellCenterPaint.color = pair.fg
                cellCenterPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                fitTextSize(cellCenterPaint, shiftLabel, colShiftW - 8f, 8f, 6f)
                drawVerticallyCenteredText(canvas, shiftLabel, x + colShiftW / 2f, y, rowHeight, cellCenterPaint)
                x += colShiftW

                // Orario
                fillPaint.color = rowBg
                canvas.drawRect(x, y, x + colTimeW, y + rowHeight, fillPaint)
                canvas.drawRect(x, y, x + colTimeW, y + rowHeight, borderPaint)
                cellCenterPaint.color = 0xFF0F172A.toInt()
                cellCenterPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
                cellCenterPaint.textSize = 7.8f
                drawVerticallyCenteredText(canvas, row.timeRangeText, x + colTimeW / 2f, y, rowHeight, cellCenterPaint)
                x += colTimeW

                // Note
                fillPaint.color = rowBg
                canvas.drawRect(x, y, x + colNoteW, y + rowHeight, fillPaint)
                canvas.drawRect(x, y, x + colNoteW, y + rowHeight, borderPaint)
                cellLeftPaint.color = if (row.isOverride) 0xFF0F172A.toInt() else 0xFF64748B.toInt()
                cellLeftPaint.typeface = Typeface.create(
                    Typeface.SANS_SERIF,
                    if (row.isOverride) Typeface.BOLD else Typeface.NORMAL,
                )
                cellLeftPaint.textSize = 7.6f
                val clippedNote = TextUtils.ellipsize(row.noteText, cellLeftPaint, colNoteW - 10f, TextUtils.TruncateAt.END).toString()
                drawVerticallyCenteredText(canvas, clippedNote, x + 6f, y, rowHeight, cellLeftPaint)

                y += rowHeight
            }

            // Detailed Personal Statistical Summary Table
            y += 10f
            val sum = report.summary

            // Summary Header Bar
            val sumHeaderBarH = 20f
            fillPaint.color = 0xFF0F172A.toInt()
            canvas.drawRect(margin, y, margin + contentWidth, y + sumHeaderBarH, fillPaint)
            canvas.drawRect(margin, y, margin + contentWidth, y + sumHeaderBarH, borderPaint)
            cellLeftPaint.color = 0xFFFFFFFF.toInt()
            cellLeftPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            cellLeftPaint.textSize = 8.8f
            drawVerticallyCenteredText(
                canvas,
                "RIEPILOGO STATISTICO MENSILE — ${operator.name.uppercase()} (${monthLabel.uppercase()})",
                margin + 8f,
                y,
                sumHeaderBarH,
                cellLeftPaint,
            )
            y += sumHeaderBarH

            // Row 1: Worked Shifts + Hours (4 columns)
            val workedColW = contentWidth / 4f
            val workedSubHeaderH = 17f
            val workedValH = 21f
            val workedCols = listOf(
                Triple(ShiftCode.M, "Mattina (M)", "${sum.morningCount} turni • ${report.morningHours}h"),
                Triple(ShiftCode.P, "Pomeriggio (P)", "${sum.afternoonCount} turni • ${report.afternoonHours}h"),
                Triple(ShiftCode.N, "Notte (N)", "${sum.nightCount} turni • ${report.nightHours}h"),
                Triple(ShiftCode.EXTRA, "Extra (EXTRA)", "${sum.extraCount} turni • ${report.extraHours}h"),
            )
            x = margin
            workedCols.forEach { (code, label, _) ->
                val pair = PDF_SHIFT_COLORS[code] ?: PdfColorPair(0xFFE2E8F0.toInt(), 0xFF0F172A.toInt())
                fillPaint.color = pair.bg
                canvas.drawRect(x, y, x + workedColW, y + workedSubHeaderH, fillPaint)
                canvas.drawRect(x, y, x + workedColW, y + workedSubHeaderH, borderPaint)
                cellCenterPaint.color = pair.fg
                cellCenterPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                cellCenterPaint.textSize = 8f
                drawVerticallyCenteredText(canvas, label, x + workedColW / 2f, y, workedSubHeaderH, cellCenterPaint)
                x += workedColW
            }
            y += workedSubHeaderH

            x = margin
            workedCols.forEach { (_, _, valText) ->
                fillPaint.color = 0xFFFFFFFF.toInt()
                canvas.drawRect(x, y, x + workedColW, y + workedValH, fillPaint)
                canvas.drawRect(x, y, x + workedColW, y + workedValH, borderPaint)
                cellCenterPaint.color = 0xFF0F172A.toInt()
                cellCenterPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                cellCenterPaint.textSize = 8.6f
                drawVerticallyCenteredText(canvas, valText, x + workedColW / 2f, y, workedValH, cellCenterPaint)
                x += workedColW
            }
            y += workedValH

            // Row 2: PERM, RIP, FERIE, MAL, Domeniche lavorate (5 columns)
            val otherColW = contentWidth / 5f
            val otherCols = listOf(
                "Permessi (PERM)" to "${sum.permCount} gg",
                "Riposi (RIP)" to "${sum.ripCount} gg",
                "Ferie" to "${sum.ferieCount} gg",
                "Malattia (MAL)" to "${sum.malCount} gg",
                "Domeniche Lav." to "${sum.sundaysWorked}",
            )
            x = margin
            otherCols.forEach { (label, _) ->
                fillPaint.color = 0xFFF1F5F9.toInt()
                canvas.drawRect(x, y, x + otherColW, y + workedSubHeaderH, fillPaint)
                canvas.drawRect(x, y, x + otherColW, y + workedSubHeaderH, borderPaint)
                cellCenterPaint.color = 0xFF0F172A.toInt()
                cellCenterPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                cellCenterPaint.textSize = 7.6f
                drawVerticallyCenteredText(canvas, label, x + otherColW / 2f, y, workedSubHeaderH, cellCenterPaint)
                x += otherColW
            }
            y += workedSubHeaderH

            x = margin
            otherCols.forEach { (_, valText) ->
                fillPaint.color = 0xFFFFFFFF.toInt()
                canvas.drawRect(x, y, x + otherColW, y + workedValH, fillPaint)
                canvas.drawRect(x, y, x + otherColW, y + workedValH, borderPaint)
                cellCenterPaint.color = 0xFF0F172A.toInt()
                cellCenterPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                cellCenterPaint.textSize = 8.6f
                drawVerticallyCenteredText(canvas, valText, x + otherColW / 2f, y, workedValH, cellCenterPaint)
                x += otherColW
            }
            y += workedValH

            // Row 3: Bold Totals Highlight Bar
            val totalsBarH = 26f
            val halfW = contentWidth / 2f
            fillPaint.color = 0xFFEFF6FF.toInt()
            canvas.drawRect(margin, y, margin + halfW, y + totalsBarH, fillPaint)
            canvas.drawRect(margin, y, margin + halfW, y + totalsBarH, borderPaint)
            cellCenterPaint.color = 0xFF0F172A.toInt()
            cellCenterPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            cellCenterPaint.textSize = 9.5f
            drawVerticallyCenteredText(
                canvas,
                "TOTALE TURNI LAVORATI: ${report.workedShiftsTotal}",
                margin + halfW / 2f,
                y,
                totalsBarH,
                cellCenterPaint,
            )

            fillPaint.color = 0xFFEEF2FF.toInt()
            canvas.drawRect(margin + halfW, y, margin + contentWidth, y + totalsBarH, fillPaint)
            canvas.drawRect(margin + halfW, y, margin + contentWidth, y + totalsBarH, borderPaint)
            cellCenterPaint.color = 0xFF1E3A8A.toInt()
            drawVerticallyCenteredText(
                canvas,
                "TOTALE ORE EFFETTUATE: ${sum.totalHours} ore",
                margin + halfW + halfW / 2f,
                y,
                totalsBarH,
                cellCenterPaint,
            )
            y += totalsBarH + 10f

            val footnotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF475569.toInt()
                textSize = 7.3f
            }
            canvas.drawText(
                "* = Turno modificato da variazione/cambio • Le ore totali includono M, P, N, EXTRA ed escludono PERM, RIP, FERIE, MAL.",
                margin,
                y + 2f,
                footnotePaint,
            )

            document.finishPage(page)
            val out = ByteArrayOutputStream()
            document.writeTo(out)
            return out.toByteArray()
        } finally {
            document.close()
        }
    }

    private fun drawShiftCellRect(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        code: ShiftCode,
        fillPaint: Paint,
        borderPaint: Paint,
    ) {
        canvas.drawRect(left, top, right, bottom, fillPaint)
        canvas.drawRect(left, top, right, bottom, borderPaint)
        if (code == ShiftCode.D12 || code == ShiftCode.N12) {
            val inset = 1.6f
            if (right - left > inset * 3 && bottom - top > inset * 3) {
                val doublePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 0.85f
                    color = if (code == ShiftCode.D12) 0xFFB45309.toInt() else 0xFFD4AF37.toInt()
                }
                canvas.drawRect(left + inset, top + inset, right - inset, bottom - inset, doublePaint)
            }
        }
    }

    private fun fitTextSize(
        paint: TextPaint,
        text: String,
        maxWidth: Float,
        startSize: Float,
        minSize: Float,
    ) {
        var size = startSize
        paint.textSize = size
        while (size > minSize && paint.measureText(text) > maxWidth) {
            size -= 0.4f
            paint.textSize = size
        }
    }

    private fun drawVerticallyCenteredText(
        canvas: Canvas,
        text: String,
        x: Float,
        rowTop: Float,
        rowHeight: Float,
        paint: Paint,
    ) {
        val fm = paint.fontMetrics
        val baseline = rowTop + rowHeight / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, x, baseline, paint)
    }

    fun buildTeamShareText(
        year: Int,
        month: Int,
        operators: List<Operator>,
        anchorISO: String,
        overrides: List<ShiftOverride>,
    ): String {
        val monthLabel = UtcDate.monthLabelIt(year, month)
        val lines = operators.map { op ->
            val r = buildOperatorPdfReportData(year, month, op, anchorISO, overrides).summary
            "• ${op.name}: ${r.totalHours}h (M:${r.morningCount}, P:${r.afternoonCount}, N:${r.nightCount}, Dom:${r.sundaysWorked}, Ferie:${r.ferieCount}, Perm:${r.permCount})"
        }
        return buildString {
            appendLine("Turnazione Sala Operativa H24 — $monthLabel")
            appendLine()
            lines.forEach { appendLine(it) }
        }.trim()
    }

    fun buildOperatorShareText(
        year: Int,
        month: Int,
        operator: Operator,
        anchorISO: String,
        overrides: List<ShiftOverride>,
    ): String {
        val report = buildOperatorPdfReportData(year, month, operator, anchorISO, overrides)
        val sum = report.summary
        val monthLabel = UtcDate.monthLabelIt(year, month)
        return buildString {
            appendLine("Turni ${operator.name} — $monthLabel")
            appendLine("Riepilogo: ${sum.totalHours}h totali | Notti: ${sum.nightCount} | Domeniche: ${sum.sundaysWorked} | Ferie: ${sum.ferieCount} | Permessi: ${sum.permCount}")
            appendLine()
            report.rows.forEach { row ->
                val dayNum = "%02d".format(row.date.day)
                val star = if (row.isOverride) "*" else ""
                val extra = if (row.timeRangeText != "—") " (${row.timeRangeText})" else ""
                appendLine("$dayNum ${row.date.shortWeekdayIt()}: ${row.code.name}$star$extra")
            }
        }.trim()
    }

    fun sharePdfFile(
        context: Context,
        fileName: String,
        pdfBytes: ByteArray,
        chooserTitle: String,
        subject: String,
        textBody: String,
    ): Result<Unit> = runCatching {
        val pdfDir = File(context.cacheDir, "pdfs").apply { mkdirs() }
        val file = File(pdfDir, fileName)
        file.writeBytes(pdfBytes)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, textBody)
            clipData = ClipData.newRawUri(fileName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    fun openWhatsAppWithText(context: Context, message: String) {
        val uri = Uri.parse("https://wa.me/?text=${Uri.encode(message)}")
        val waIntent = Intent(Intent.ACTION_VIEW, uri)
        try {
            context.startActivity(waIntent)
        } catch (_: ActivityNotFoundException) {
            shareText(context, "Condividi su WhatsApp / Messaggi", "Turni H24", message, "text/plain")
        }
    }

    fun openEmailWithSummary(context: Context, subject: String, body: String) {
        val mailUri = Uri.parse("mailto:?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}")
        val emailIntent = Intent(Intent.ACTION_SENDTO, mailUri)
        try {
            context.startActivity(emailIntent)
        } catch (_: ActivityNotFoundException) {
            shareText(context, "Invia via Email", subject, body, "text/plain")
        }
    }

    fun buildMonthCSV(
        year: Int,
        month: Int,
        operators: List<Operator>,
        anchorISO: String,
        overrides: List<ShiftOverride>,
    ): String {
        val daysInMonth = UtcDate.daysInMonth(year, month)
        val headers = buildList {
            add("Operatore")
            for (day in 1..daysInMonth) {
                add("$day/$month")
            }
            add("Ore Tot.")
            add("Notti")
        }
        val rows = mutableListOf(headers)

        operators.forEach { op ->
            var totalHours = 0
            var totalNights = 0
            val row = mutableListOf(op.name.replace(";", ","))

            for (day in 1..daysInMonth) {
                val dateISO = "%04d-%02d-%02d".format(year, month, day)
                val shift = ShiftEngine.getOperatorShift(op, dateISO, anchorISO, overrides)
                totalHours += shift.effectiveHours
                if (shift.code == ShiftCode.N || shift.code == ShiftCode.N12) totalNights++
                val baseLabel = if (shift.isOverride) "${shift.code.name}*" else shift.code.name
                val cellText = if (shift.hasCustomTime) {
                    "$baseLabel(${shift.effectiveStart}-${shift.effectiveEnd})"
                } else {
                    baseLabel
                }
                row.add(cellText)
            }

            row.add(totalHours.toString())
            row.add(totalNights.toString())
            rows.add(row)
        }

        return "\uFEFF" + rows.joinToString("\n") { it.joinToString(";") }
    }

    fun exportMonthToCSV(
        context: Context,
        targetUri: Uri,
        year: Int,
        month: Int,
        operators: List<Operator>,
        anchorISO: String,
        overrides: List<ShiftOverride>,
    ): Result<Unit> {
        val csvContent = buildMonthCSV(year, month, operators, anchorISO, overrides)
        return writeTextToUri(context, targetUri, csvContent)
    }

    fun buildMonthPrintHTML(
        year: Int,
        month: Int,
        operators: List<Operator>,
        anchorISO: String,
        overrides: List<ShiftOverride>,
    ): String {
        val daysInMonth = UtcDate.daysInMonth(year, month)
        val monthName = UtcDate.monthLabelIt(year, month)
        val weekDays = listOf("D", "L", "M", "M", "G", "V", "S")

        val cellStyles = mapOf(
            ShiftCode.M to ("#FACC15" to "#0F172A"),
            ShiftCode.P to ("#F97316" to "#FFFFFF"),
            ShiftCode.N to ("#1E3A8A" to "#FFFFFF"),
            ShiftCode.D12 to ("#FACC15" to "#0F172A"),
            ShiftCode.N12 to ("#172554" to "#FFFFFF"),
            ShiftCode.PERM to ("#10B981" to "#FFFFFF"),
            ShiftCode.RIP to ("#E2E8F0" to "#334155"),
            ShiftCode.FERIE to ("#A855F7" to "#FFFFFF"),
            ShiftCode.MAL to ("#EF4444" to "#FFFFFF"),
            ShiftCode.EXTRA to ("#06B6D4" to "#0F172A"),
        )

        fun escapeHtml(text: String): String = text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")

        val headerDays = StringBuilder()
        for (d in 1..daysInMonth) {
            val isoDay = UtcDate(year, month, d).dayOfWeekIso()
            val dow = if (isoDay == 7) 0 else isoDay
            val isSun = dow == 0
            headerDays.append(
                "<th style=\"background:${if (isSun) "#FECACA" else "#F1F5F9"};color:${if (isSun) "#991B1B" else "#0F172A"}\">$d<br><small>${weekDays[dow]}</small></th>"
            )
        }

        val bodyRows = StringBuilder()
        operators.forEach { op ->
            var hours = 0
            var nights = 0
            val cells = StringBuilder()

            for (d in 1..daysInMonth) {
                val dateISO = "%04d-%02d-%02d".format(year, month, d)
                val shift = ShiftEngine.getOperatorShift(op, dateISO, anchorISO, overrides)
                hours += shift.effectiveHours
                if (shift.code == ShiftCode.N || shift.code == ShiftCode.N12) nights++
                val (bg, fg) = cellStyles[shift.code] ?: ("#FFFFFF" to "#0F172A")
                val star = if (shift.isOverride) "*" else ""
                val extraStyle = buildString {
                    if (shift.isOverride) append("text-decoration:underline;")
                    if (shift.code == ShiftCode.D12) append("border:3px double #B45309;")
                    if (shift.code == ShiftCode.N12) append("border:3px double #D4AF37;")
                }
                val timeHint = if (shift.hasCustomTime) {
                    "<br><small style=\"font-size:7px;font-weight:500;\">${shift.effectiveStart}-${shift.effectiveEnd}</small>"
                } else {
                    ""
                }
                cells.append("<td style=\"background:$bg;color:$fg;font-weight:700;$extraStyle\">${shift.code.name}$star$timeHint</td>")
            }

            bodyRows.append(
                "<tr><td class=\"op-name\">${escapeHtml(op.name)}</td>$cells<td><b>$hours</b></td><td><b>$nights</b></td></tr>"
            )
        }

        val teamReport = buildTeamPdfReportData(year, month, operators, anchorISO, overrides)
        val summaryRowsHtml = StringBuilder()
        teamReport.rows.forEach { row ->
            summaryRowsHtml.append(
                """
                <tr>
                  <td class="op-name">${escapeHtml(row.operator.name)}</td>
                  <td>${row.morningCount}</td>
                  <td>${row.afternoonCount}</td>
                  <td>${row.nightCount}</td>
                  <td>${row.extraCount}</td>
                  <td><b>${row.workedShiftsTotal}</b></td>
                  <td>${row.permCount}</td>
                  <td>${row.ripCount}</td>
                  <td>${row.ferieCount}</td>
                  <td>${row.malCount}</td>
                  <td>${row.sundaysWorked}</td>
                  <td><b>${row.totalHours}h</b></td>
                </tr>
                """.trimIndent()
            )
        }
        val tot = teamReport.totals
        summaryRowsHtml.append(
            """
            <tr style="background:#E2E8F0;font-weight:700;">
              <td class="op-name" style="background:#E2E8F0;">TOTALE SQUADRA</td>
              <td>${tot.morningCount}</td>
              <td>${tot.afternoonCount}</td>
              <td>${tot.nightCount}</td>
              <td>${tot.extraCount}</td>
              <td>${tot.workedShiftsTotal}</td>
              <td>${tot.permCount}</td>
              <td>${tot.ripCount}</td>
              <td>${tot.ferieCount}</td>
              <td>${tot.malCount}</td>
              <td>${tot.sundaysWorked}</td>
              <td>${tot.totalHours}h</td>
            </tr>
            """.trimIndent()
        )

        return """
            <!DOCTYPE html>
            <html lang="it">
            <head>
              <meta charset="UTF-8" />
              <title>Turni ${escapeHtml(monthName)}</title>
              <link rel="preconnect" href="https://fonts.googleapis.com" />
              <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin />
              <link href="https://fonts.googleapis.com/css2?family=JetBrains+Mono:wght@600;700;800&family=Outfit:wght@500;600;700;800&family=Plus+Jakarta+Sans:wght@400;500;600;700&display=swap" rel="stylesheet" />
              <style>
                @page { size: A4 landscape; margin: 10mm; }
                * { -webkit-print-color-adjust: exact !important; print-color-adjust: exact !important; }
                body { font-family: 'Plus Jakarta Sans', system-ui, -apple-system, sans-serif; color: #0F172A; margin: 0; }
                h2, h3 { font-family: 'Outfit', system-ui, sans-serif; text-transform: uppercase; letter-spacing: 0.05em; }
                h2 { margin: 0 0 8px 0; font-size: 16px; font-weight: 800; }
                h3 { margin: 14px 0 6px 0; font-size: 13px; font-weight: 700; }
                table { width: 100%; border-collapse: collapse; font-size: 10px; text-align: center; }
                th, td { border: 1.5px solid #334155; padding: 5px 2px; font-family: 'JetBrains Mono', monospace; font-variant-numeric: tabular-nums; }
                .op-name { font-family: 'Plus Jakarta Sans', sans-serif; text-align: left; padding-left: 6px; font-weight: 700; white-space: nowrap; background: #F8FAFC; }
                .legend { margin-top: 8px; font-size: 9px; color: #334155; font-weight: 600; }
              </style>
            </head>
            <body>
              <h2>Turnazione H24 — ${escapeHtml(monthName)}</h2>
              <table>
                <thead><tr><th class="op-name">Operatore</th>$headerDays<th>Ore</th><th>Notti</th></tr></thead>
                <tbody>$bodyRows</tbody>
              </table>
              <div class="legend">
                M: 06-14 | P: 14-22 | N: 22-06 | D12: 06-18 (12h) | N12: 18-06 (12h) | PERM: Permesso | RIP: Riposo | FERIE: Ferie | MAL: Malattia | EXTRA: Straordinario | * = Variazione/Eccezione
              </div>
              <h3>Riepilogo Mensile Turni e Ore per Operatore</h3>
              <table>
                <thead>
                  <tr style="background:#1E293B;color:#FFFFFF;">
                    <th class="op-name" style="background:#1E293B;color:#FFFFFF;">Operatore</th>
                    <th>Mattine (M)</th>
                    <th>Pomeriggi (P)</th>
                    <th>Notti (N)</th>
                    <th>Extra / Straord. (EXTRA)</th>
                    <th>Tot. Turni Lavorati</th>
                    <th>Permessi (PERM)</th>
                    <th>Riposi (RIP)</th>
                    <th>Ferie</th>
                    <th>Malattie (MAL)</th>
                    <th>Domeniche Lavorate</th>
                    <th>Ore Totali Effettuate</th>
                  </tr>
                </thead>
                <tbody>$summaryRowsHtml</tbody>
              </table>
            </body>
            </html>
        """.trimIndent()
    }

    fun printMonthPDF(
        context: Context,
        year: Int,
        month: Int,
        operators: List<Operator>,
        anchorISO: String,
        overrides: List<ShiftOverride>,
    ) {
        val webView = WebView(context)
        val html = buildMonthPrintHTML(year, month, operators, anchorISO, overrides)
        val jobName = "Turni_H24_${year}_${"%02d".format(month)}"

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false

            override fun onPageFinished(view: WebView?, url: String?) {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
                val adapter = webView.createPrintDocumentAdapter(jobName)
                val attrs = PrintAttributes.Builder()
                    .setMediaSize(PrintAttributes.MediaSize.ISO_A4.asLandscape())
                    .build()
                printManager.print(jobName, adapter, attrs)
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }

    fun writeBytesToUri(context: Context, uri: Uri, bytes: ByteArray): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { stream ->
            stream.write(bytes)
            stream.flush()
        } ?: error("Impossibile aprire il file PDF di destinazione.")
    }

    fun writeTextToUri(context: Context, uri: Uri, content: String): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { stream ->
            stream.write(content.toByteArray(Charsets.UTF_8))
            stream.flush()
        } ?: error("Impossibile aprire il file di destinazione.")
    }

    fun readTextFromUri(context: Context, uri: Uri): Result<String> = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            stream.bufferedReader(Charsets.UTF_8).readText()
        } ?: error("Impossibile leggere il file selezionato.")
    }

    fun shareText(context: Context, title: String, subject: String, content: String, mimeType: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, content)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }
}
