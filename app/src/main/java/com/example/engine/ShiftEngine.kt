package com.example.engine

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

enum class ShiftCode {
    M, N, P, D12, N12, PERM, RIP, FERIE, MAL, EXTRA;

    companion object {
        fun fromCode(raw: String): ShiftCode? = entries.firstOrNull { it.name == raw }
    }
}

data class ShiftDefinition(
    val code: ShiftCode,
    val label: String,
    val start: String? = null,
    val end: String? = null,
    val hours: Int,
    val isWorking: Boolean,
) {
    val timeRange: String
        get() = if (start != null && end != null) "$start–$end" else label
}

enum class AppThemeMode(val id: String, val label: String) {
    SYSTEM("SYSTEM", "Sistema"),
    LIGHT("LIGHT", "Chiaro"),
    DARK("DARK", "Scuro");

    companion object {
        fun fromId(raw: String?): AppThemeMode =
            entries.firstOrNull { it.id == raw } ?: DARK
    }
}

data class Operator(
    val id: String,
    val name: String,
    val cycleOffset: Int, // 0, 2, 4, 6
    val isJolly: Boolean = false,
    val enabled: Boolean = true,
)

data class ShiftOverride(
    val dateISO: String, // YYYY-MM-DD
    val operatorId: String,
    val code: ShiftCode,
    val note: String? = null,
    val swappedWithId: String? = null,
    val customStart: String? = null,
    val customEnd: String? = null,
    val customHours: Int? = null,
)

enum class SwapRequestType {
    SAME_DAY,
    TWO_DAYS;

    companion object {
        fun fromRaw(raw: String?): SwapRequestType =
            entries.firstOrNull { it.name == raw } ?: SAME_DAY
    }
}

enum class SwapRequestStatus {
    PENDING,
    APPROVED,
    REJECTED;

    companion object {
        fun fromRaw(raw: String?): SwapRequestStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

data class SwapRequest(
    val id: String,
    val requesterId: String,
    val requesterName: String,
    val targetOperatorId: String,
    val targetOperatorName: String,
    val type: SwapRequestType,
    val requesterDateISO: String,
    val requesterShiftCode: ShiftCode,
    val targetDateISO: String,
    val targetShiftCode: ShiftCode,
    val note: String? = null,
    val status: SwapRequestStatus = SwapRequestStatus.PENDING,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
)

data class OperatorShiftResult(
    val code: ShiftCode,
    val isOverride: Boolean,
    val note: String? = null,
    val swappedWithId: String? = null,
    val customStart: String? = null,
    val customEnd: String? = null,
    val customHours: Int? = null,
) {
    val effectiveStart: String?
        get() = customStart ?: ShiftEngine.definitionOf(code).start

    val effectiveEnd: String?
        get() = customEnd ?: ShiftEngine.definitionOf(code).end

    val hasCustomTime: Boolean
        get() = customStart != null && customEnd != null

    val effectiveHours: Int
        get() {
            val def = ShiftEngine.definitionOf(code)
            if (!def.isWorking) return 0
            return customHours
                ?: if (customStart != null && customEnd != null) {
                    ShiftEngine.computeDurationHours(customStart, customEnd)
                } else {
                    def.hours
                }
        }

    val effectiveTimeRange: String
        get() {
            val s = effectiveStart
            val e = effectiveEnd
            return if (s != null && e != null) "$s–$e" else ShiftEngine.definitionOf(code).label
        }
}

data class AssignedShift(
    val operator: Operator,
    val code: ShiftCode,
    val isOverride: Boolean,
    val note: String? = null,
    val swappedWithId: String? = null,
    val customStart: String? = null,
    val customEnd: String? = null,
    val customHours: Int? = null,
) {
    val effectiveStart: String?
        get() = customStart ?: ShiftEngine.definitionOf(code).start

    val effectiveEnd: String?
        get() = customEnd ?: ShiftEngine.definitionOf(code).end

    val effectiveHours: Int
        get() {
            val def = ShiftEngine.definitionOf(code)
            if (!def.isWorking) return 0
            return customHours
                ?: if (customStart != null && customEnd != null) {
                    ShiftEngine.computeDurationHours(customStart, customEnd)
                } else {
                    def.hours
                }
        }

    val effectiveTimeRange: String
        get() {
            val s = effectiveStart
            val e = effectiveEnd
            return if (s != null && e != null) "$s–$e" else ShiftEngine.definitionOf(code).label
        }
}

data class CoverageCount(
    val M: Int,
    val P: Int,
    val N: Int,
)

data class DailyCoverageResult(
    val assigned: List<AssignedShift>,
    val count: CoverageCount,
    val missing: List<ShiftCode>,
    val isComplete: Boolean,
    val impossibleRestOperators: List<Operator> = emptyList(),
    val isTwoShiftMode: Boolean = false,
    val uncoveredWindows: List<String> = emptyList(),
    val restViolationMessages: Map<String, String> = emptyMap(),
) {
    val hasAnyAlert: Boolean get() = !isComplete || impossibleRestOperators.isNotEmpty()
}

data class UtcDate(
    val year: Int,
    val month: Int,
    val day: Int,
) : Comparable<UtcDate> {

    fun toUtcMillis(): Long {
        val cal = GregorianCalendar(UTC_TZ).apply {
            isLenient = false
            clear()
            set(year, month - 1, day, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun plusDays(days: Int): UtcDate {
        val cal = GregorianCalendar(UTC_TZ).apply {
            timeInMillis = toUtcMillis()
            add(Calendar.DAY_OF_MONTH, days)
        }
        return UtcDate(
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH),
        )
    }

    /** ISO-8601 day of week: 1 = Monday .. 7 = Sunday */
    fun dayOfWeekIso(): Int {
        val cal = GregorianCalendar(UTC_TZ).apply { timeInMillis = toUtcMillis() }
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 7
            else -> 1
        }
    }

    val isSunday: Boolean get() = dayOfWeekIso() == 7

    fun shortWeekdayIt(): String = when (dayOfWeekIso()) {
        1 -> "Lun"
        2 -> "Mar"
        3 -> "Mer"
        4 -> "Gio"
        5 -> "Ven"
        6 -> "Sab"
        7 -> "Dom"
        else -> ""
    }

    fun fullWeekdayIt(): String = when (dayOfWeekIso()) {
        1 -> "Lunedì"
        2 -> "Martedì"
        3 -> "Mercoledì"
        4 -> "Giovedì"
        5 -> "Venerdì"
        6 -> "Sabato"
        7 -> "Domenica"
        else -> ""
    }

    fun toIsoString(): String = "%04d-%02d-%02d".format(year, month, day)

    fun toDisplayItalian(): String = "%02d/%02d/%04d".format(day, month, year)

    override fun compareTo(other: UtcDate): Int =
        compareValuesBy(this, other, { it.year }, { it.month }, { it.day })

    companion object {
        private val UTC_TZ: TimeZone = TimeZone.getTimeZone("UTC")
        const val MILLIS_PER_DAY = 86_400_000L

        val MONTH_NAMES_IT = listOf(
            "Gennaio", "Febbraio", "Marzo", "Aprile", "Maggio", "Giugno",
            "Luglio", "Agosto", "Settembre", "Ottobre", "Novembre", "Dicembre",
        )

        fun monthLabelIt(year: Int, month: Int): String =
            "${MONTH_NAMES_IT.getOrElse(month - 1) { "" }} $year"

        fun utcMidnightMillis(year: Int, month: Int, day: Int): Long {
            val cal = GregorianCalendar(UTC_TZ).apply {
                isLenient = false
                clear()
                set(year, month - 1, day, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }
            return cal.timeInMillis
        }

        fun daysInMonth(year: Int, month: Int): Int {
            val cal = GregorianCalendar(UTC_TZ).apply {
                clear()
                set(year, month - 1, 1, 0, 0, 0)
            }
            return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        }

        fun parseIso(raw: String): UtcDate? {
            val parts = raw.trim().split("-")
            if (parts.size != 3) return null
            val y = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            val d = parts[2].toIntOrNull() ?: return null
            if (m !in 1..12) return null
            val maxD = daysInMonth(y, m)
            if (d !in 1..maxD) return null
            return UtcDate(y, m, d)
        }

        fun todayLocal(): UtcDate {
            val now = Calendar.getInstance()
            return UtcDate(
                year = now.get(Calendar.YEAR),
                month = now.get(Calendar.MONTH) + 1,
                day = now.get(Calendar.DAY_OF_MONTH),
            )
        }

        fun currentHourLocal(): Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    }
}

data class ShiftScheduleConfig(
    val anchorISO: String,
    val operators: List<Operator>,
    val overrides: List<ShiftOverride>,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val swapRequests: List<SwapRequest> = emptyList(),
) {
    val anchorDate: UtcDate
        get() = UtcDate.parseIso(anchorISO) ?: UtcDate.todayLocal()
}

data class ResolvedCell(
    val operator: Operator,
    val date: UtcDate,
    val baseShift: ShiftCode,
    val effectiveShift: ShiftCode,
    val isOverride: Boolean,
    val note: String? = null,
    val swappedWithId: String? = null,
    val hasImpossibleRest: Boolean = false,
    val customStart: String? = null,
    val customEnd: String? = null,
    val customHours: Int? = null,
    val restWarning: String? = null,
) {
    val effectiveStart: String?
        get() = customStart ?: ShiftEngine.definitionOf(effectiveShift).start

    val effectiveEnd: String?
        get() = customEnd ?: ShiftEngine.definitionOf(effectiveShift).end

    val hasCustomTime: Boolean
        get() = customStart != null && customEnd != null

    val effectiveHours: Int
        get() {
            val def = ShiftEngine.definitionOf(effectiveShift)
            if (!def.isWorking) return 0
            return customHours
                ?: if (customStart != null && customEnd != null) {
                    ShiftEngine.computeDurationHours(customStart, customEnd)
                } else {
                    def.hours
                }
        }

    val effectiveTimeRange: String
        get() {
            val s = effectiveStart
            val e = effectiveEnd
            return if (s != null && e != null) "$s–$e" else ShiftEngine.definitionOf(effectiveShift).label
        }
}

data class LiveHandoverSnapshot(
    val activeSlot: ShiftCode,
    val currentShiftDate: UtcDate,
    val onDutyNow: List<Operator>,
    val comingOffPrevious: List<Operator>,
    val comingOnNext: List<Operator>,
    val nextSlot: ShiftCode,
    val previousSlot: ShiftCode,
    val slotWindowLabel: String,
)

data class MonthlyOperatorSummary(
    val operator: Operator,
    val totalHours: Int,
    val morningCount: Int,
    val afternoonCount: Int,
    val nightCount: Int,
    val extraCount: Int,
    val permCount: Int,
    val ripCount: Int,
    val ferieCount: Int,
    val malCount: Int,
    val sundaysWorked: Int,
    val impossibleRestCount: Int,
    val swapsGiven: Int = 0,
    val swapsTaken: Int = 0,
    val swapsSameDay: Int = 0,
    val d12Count: Int = 0,
    val n12Count: Int = 0,
    val morningHours: Int = morningCount * 8,
    val afternoonHours: Int = afternoonCount * 8,
    val nightHours: Int = nightCount * 8,
    val extraHours: Int = extraCount * 8,
) {
    val swapBalance: Int get() = swapsTaken - swapsGiven
}

data class MonthlyGridData(
    val year: Int,
    val month: Int,
    val dates: List<UtcDate>,
    val activeOperators: List<Operator>,
    val cells: Map<String, ResolvedCell>,
    val dayStatuses: Map<UtcDate, DailyCoverageResult>,
    val summaries: List<MonthlyOperatorSummary>,
    val alertDaysCount: Int,
    val impossibleRestTotal: Int,
)

object ShiftEngine {

    val SHIFTS: Map<ShiftCode, ShiftDefinition> = mapOf(
        ShiftCode.M to ShiftDefinition(ShiftCode.M, "Mattina", "06:00", "14:00", 8, true),
        ShiftCode.N to ShiftDefinition(ShiftCode.N, "Notte", "22:00", "06:00", 8, true),
        ShiftCode.P to ShiftDefinition(ShiftCode.P, "Pomeriggio", "14:00", "22:00", 8, true),
        ShiftCode.D12 to ShiftDefinition(ShiftCode.D12, "Diurno 12h", "06:00", "18:00", 12, true),
        ShiftCode.N12 to ShiftDefinition(ShiftCode.N12, "Notturno 12h", "18:00", "06:00", 12, true),
        ShiftCode.PERM to ShiftDefinition(ShiftCode.PERM, "Permesso", null, null, 0, false),
        ShiftCode.RIP to ShiftDefinition(ShiftCode.RIP, "Riposo", null, null, 0, false),
        ShiftCode.FERIE to ShiftDefinition(ShiftCode.FERIE, "Ferie", null, null, 0, false),
        ShiftCode.MAL to ShiftDefinition(ShiftCode.MAL, "Malattia", null, null, 0, false),
        ShiftCode.EXTRA to ShiftDefinition(ShiftCode.EXTRA, "Straord.", null, null, 8, true),
    )

    // Sequenza fissa di 8 giorni
    val BASE_CYCLE: List<ShiftCode> = listOf(
        ShiftCode.M,
        ShiftCode.M,
        ShiftCode.N,
        ShiftCode.N,
        ShiftCode.P,
        ShiftCode.P,
        ShiftCode.PERM,
        ShiftCode.RIP,
    )

    fun definitionOf(code: ShiftCode): ShiftDefinition = SHIFTS.getValue(code)

    fun parseTimeMinutes(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    fun formatMinutesHHmm(totalMinutes: Int): String {
        val norm = ((totalMinutes % 1440) + 1440) % 1440
        return "%02d:%02d".format(norm / 60, norm % 60)
    }

    fun computeDurationMinutes(startHHmm: String, endHHmm: String): Int {
        val s = parseTimeMinutes(startHHmm) ?: return 0
        val e = parseTimeMinutes(endHHmm) ?: return 0
        return if (e > s) e - s else (1440 - s) + e
    }

    fun computeDurationHours(startHHmm: String, endHHmm: String): Int {
        val mins = computeDurationMinutes(startHHmm, endHHmm)
        if (mins <= 0) return 0
        return ((mins + 30) / 60).coerceIn(1, 24)
    }

    private fun buildDailyIntervals(
        code: ShiftCode,
        customStart: String?,
        customEnd: String?,
    ): List<Pair<Int, Int>> {
        val def = definitionOf(code)
        if (!def.isWorking) return emptyList()
        val sStr = customStart ?: def.start ?: return emptyList()
        val eStr = customEnd ?: def.end ?: return emptyList()
        val s = parseTimeMinutes(sStr) ?: return emptyList()
        val e = parseTimeMinutes(eStr) ?: return emptyList()
        return when {
            e > s -> listOf(s to e)
            e < s -> listOf(s to 1440, 0 to e)
            else -> listOf(0 to 1440)
        }
    }

    private fun mergeIntervals24h(rawIntervals: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
        if (rawIntervals.isEmpty()) return emptyList()
        val sorted = rawIntervals.sortedWith(compareBy({ it.first }, { it.second }))
        val merged = mutableListOf<Pair<Int, Int>>()
        var cur = sorted[0]
        for (i in 1 until sorted.size) {
            val next = sorted[i]
            if (next.first <= cur.second) {
                cur = cur.first to maxOf(cur.second, next.second)
            } else {
                merged += cur
                cur = next
            }
        }
        merged += cur
        return merged
    }

    private fun isSegmentCovered(merged: List<Pair<Int, Int>>, segStart: Int, segEnd: Int): Boolean {
        return merged.any { it.first <= segStart && it.second >= segEnd }
    }

    /** Calcola la differenza esatta in giorni solari immune al cambio dell'ora legale */
    fun diffDaysUTC(anchorISO: String, targetISO: String): Int {
        val (ay, am, ad) = anchorISO.split("-").map { it.toInt() }
        val (ty, tm, td) = targetISO.split("-").map { it.toInt() }
        val utcA = UtcDate.utcMidnightMillis(ay, am, ad)
        val utcT = UtcDate.utcMidnightMillis(ty, tm, td)
        return Math.floorDiv(utcT - utcA, UtcDate.MILLIS_PER_DAY).toInt()
    }

    /** Restituisce il turno effettivo di un operatore in una data */
    fun getOperatorShift(
        operator: Operator,
        dateISO: String,
        anchorISO: String,
        overrides: List<ShiftOverride>,
    ): OperatorShiftResult {
        val override = overrides.firstOrNull {
            it.dateISO == dateISO && it.operatorId == operator.id
        }
        if (override != null) {
            return OperatorShiftResult(
                code = override.code,
                isOverride = true,
                note = override.note,
                swappedWithId = override.swappedWithId,
                customStart = override.customStart,
                customEnd = override.customEnd,
                customHours = override.customHours,
            )
        }

        if (operator.isJolly) {
            return OperatorShiftResult(code = ShiftCode.RIP, isOverride = false)
        }

        val days = diffDaysUTC(anchorISO, dateISO)
        // Modulo sempre positivo anche per date precedenti alla data di inizio
        val index = (((days + operator.cycleOffset) % 8) + 8) % 8
        return OperatorShiftResult(code = BASE_CYCLE[index], isOverride = false)
    }

    /** Verifica la copertura H24 di una giornata (3 turni classici o 2 turni/orari personalizzati sulle 24h) */
    fun checkDailyCoverage(
        operators: List<Operator>,
        dateISO: String,
        anchorISO: String,
        overrides: List<ShiftOverride>,
    ): DailyCoverageResult {
        val assigned = operators.map { op ->
            val res = getOperatorShift(op, dateISO, anchorISO, overrides)
            AssignedShift(
                operator = op,
                code = res.code,
                isOverride = res.isOverride,
                note = res.note,
                swappedWithId = res.swappedWithId,
                customStart = res.customStart,
                customEnd = res.customEnd,
                customHours = res.customHours,
            )
        }

        val count = CoverageCount(
            M = assigned.count { it.code == ShiftCode.M },
            P = assigned.count { it.code == ShiftCode.P },
            N = assigned.count { it.code == ShiftCode.N },
        )

        val rawIntervals = assigned.flatMap { entry ->
            buildDailyIntervals(entry.code, entry.customStart, entry.customEnd)
        }
        val mergedIntervals = mergeIntervals24h(rawIntervals)

        val gaps = mutableListOf<Pair<Int, Int>>()
        var cursor = 0
        for ((s, e) in mergedIntervals) {
            if (s > cursor) gaps += cursor to s
            cursor = maxOf(cursor, e)
        }
        if (cursor < 1440) gaps += cursor to 1440

        val is24hIntervalsCovered = gaps.isEmpty()
        val uncoveredWindows = gaps.map { (s, e) ->
            "${formatMinutesHHmm(s)}-${if (e >= 1440) "24:00" else formatMinutesHHmm(e)}"
        }

        val missing = if (is24hIntervalsCovered) {
            emptyList()
        } else {
            buildList {
                if (!isSegmentCovered(mergedIntervals, 360, 840)) add(ShiftCode.M)
                if (!isSegmentCovered(mergedIntervals, 840, 1320)) add(ShiftCode.P)
                if (!isSegmentCovered(mergedIntervals, 1320, 1440) || !isSegmentCovered(mergedIntervals, 0, 360)) {
                    add(ShiftCode.N)
                }
            }
        }

        val isTwoShiftMode = is24hIntervalsCovered && (count.M == 0 || count.P == 0 || count.N == 0)

        val date = UtcDate.parseIso(dateISO)
        val restViolations = LinkedHashMap<String, String>()
        val impossibleRestOps = if (date != null) {
            val prevISO = date.plusDays(-1).toIsoString()
            assigned.mapNotNull { entry ->
                val prev = getOperatorShift(entry.operator, prevISO, anchorISO, overrides)
                val msg = checkRestTransition(
                    prevCode = prev.code,
                    prevCustomStart = prev.customStart,
                    prevCustomEnd = prev.customEnd,
                    nextCode = entry.code,
                    nextCustomStart = entry.customStart,
                    nextCustomEnd = entry.customEnd,
                )
                if (msg != null) {
                    restViolations[entry.operator.id] = msg
                    entry.operator
                } else {
                    null
                }
            }
        } else {
            emptyList()
        }

        return DailyCoverageResult(
            assigned = assigned,
            count = count,
            missing = missing,
            isComplete = is24hIntervalsCovered,
            impossibleRestOperators = impossibleRestOps,
            isTwoShiftMode = isTwoShiftMode,
            uncoveredWindows = uncoveredWindows,
            restViolationMessages = restViolations,
        )
    }

    private fun absShiftWindow(
        dayIndex: Int,
        code: ShiftCode,
        customStart: String?,
        customEnd: String?,
    ): Pair<Int, Int>? {
        val def = definitionOf(code)
        if (!def.isWorking) return null
        val sStr = customStart ?: def.start ?: return null
        val eStr = customEnd ?: def.end ?: return null
        val s = parseTimeMinutes(sStr) ?: return null
        val e = parseTimeMinutes(eStr) ?: return null
        val absStart = dayIndex * 1440 + s
        val absEnd = if (e > s) dayIndex * 1440 + e else (dayIndex + 1) * 1440 + e
        return absStart to absEnd
    }

    fun computeRestMinutesBetween(
        prevCode: ShiftCode,
        prevCustomStart: String? = null,
        prevCustomEnd: String? = null,
        nextCode: ShiftCode,
        nextCustomStart: String? = null,
        nextCustomEnd: String? = null,
    ): Int? {
        val prevWin = absShiftWindow(0, prevCode, prevCustomStart, prevCustomEnd) ?: return null
        val nextWin = absShiftWindow(1, nextCode, nextCustomStart, nextCustomEnd) ?: return null
        return nextWin.first - prevWin.second
    }

    fun checkRestTransition(
        prevCode: ShiftCode,
        prevCustomStart: String? = null,
        prevCustomEnd: String? = null,
        nextCode: ShiftCode,
        nextCustomStart: String? = null,
        nextCustomEnd: String? = null,
    ): String? {
        val restMins = computeRestMinutesBetween(
            prevCode, prevCustomStart, prevCustomEnd,
            nextCode, nextCustomStart, nextCustomEnd,
        ) ?: return null

        if (restMins < 8 * 60) {
            val restLabel = when {
                restMins <= 0 -> "0h"
                restMins % 60 == 0 -> "${restMins / 60}h"
                else -> "${restMins / 60}h ${restMins % 60}m"
            }
            val prevRange = if (prevCustomStart != null && prevCustomEnd != null) {
                "$prevCustomStart–$prevCustomEnd"
            } else {
                definitionOf(prevCode).timeRange
            }
            val nextRange = if (nextCustomStart != null && nextCustomEnd != null) {
                "$nextCustomStart–$nextCustomEnd"
            } else {
                definitionOf(nextCode).timeRange
            }
            return "Riposo insufficiente ($restLabel < 8h): impossibile fare ${nextCode.name} ($nextRange) subito dopo ${prevCode.name} ($prevRange)."
        }
        return null
    }

    /** Valida che il cambio turno non crei uno smonto con meno di 8 ore di riposo */
    fun validateTransition(prevDayCode: ShiftCode, nextDayCode: ShiftCode): String? =
        checkRestTransition(prevCode = prevDayCode, nextCode = nextDayCode)

    fun defaultConfig(today: UtcDate = UtcDate.todayLocal()): ShiftScheduleConfig {
        val firstOfMonth = UtcDate(today.year, today.month, 1)
        return ShiftScheduleConfig(
            anchorISO = firstOfMonth.toIsoString(),
            operators = listOf(
                Operator(id = "op1", name = "Operatore 1", cycleOffset = 0),
                Operator(id = "op2", name = "Operatore 2", cycleOffset = 2),
                Operator(id = "op3", name = "Operatore 3", cycleOffset = 4),
                Operator(id = "op4", name = "Operatore 4", cycleOffset = 6),
                Operator(
                    id = "jolly",
                    name = "Jolly 1",
                    cycleOffset = 0,
                    isJolly = true,
                    enabled = true,
                ),
                Operator(
                    id = "jolly2",
                    name = "Jolly 2",
                    cycleOffset = 0,
                    isJolly = true,
                    enabled = true,
                ),
            ),
            overrides = emptyList(),
            themeMode = AppThemeMode.DARK,
        )
    }

    fun nextJollyOperator(existing: List<Operator>): Operator {
        val existingIds = existing.map { it.id }.toSet()
        val existingNames = existing.map { it.name.trim().lowercase() }.toSet()
        var num = (existing.count { it.isJolly } + 1).coerceAtLeast(1)
        while ("jolly$num" in existingIds || "jolly_$num" in existingIds || "jolly $num" in existingNames) {
            num++
        }
        return Operator(
            id = "jolly$num",
            name = "Jolly $num",
            cycleOffset = 0,
            isJolly = true,
            enabled = true,
        )
    }

    fun cellKey(operatorId: String, date: UtcDate): String = "$operatorId|${date.toIsoString()}"

    fun computeBaseShift(operator: Operator, anchorISO: String, dateISO: String): ShiftCode =
        getOperatorShift(operator, dateISO, anchorISO, emptyList()).code

    fun wouldCauseImpossibleRest(
        config: ShiftScheduleConfig,
        operator: Operator,
        date: UtcDate,
        candidateShift: ShiftCode,
        customStart: String? = null,
        customEnd: String? = null,
    ): String? {
        val prevDate = date.plusDays(-1)
        val prev = getOperatorShift(operator, prevDate.toIsoString(), config.anchorISO, config.overrides)
        checkRestTransition(
            prevCode = prev.code,
            prevCustomStart = prev.customStart,
            prevCustomEnd = prev.customEnd,
            nextCode = candidateShift,
            nextCustomStart = customStart,
            nextCustomEnd = customEnd,
        )?.let { msg ->
            return "$msg (${operator.name} ha ${prev.code.name} il ${prevDate.toDisplayItalian()})"
        }

        val nextDate = date.plusDays(1)
        val next = getOperatorShift(operator, nextDate.toIsoString(), config.anchorISO, config.overrides)
        checkRestTransition(
            prevCode = candidateShift,
            prevCustomStart = customStart,
            prevCustomEnd = customEnd,
            nextCode = next.code,
            nextCustomStart = next.customStart,
            nextCustomEnd = next.customEnd,
        )?.let { msg ->
            return "$msg (${operator.name} ha ${next.code.name} il ${nextDate.toDisplayItalian()})"
        }
        return null
    }

    fun buildSwapOverrides(request: SwapRequest): List<ShiftOverride> {
        val extraSuffix = request.note?.trim()?.takeIf { it.isNotEmpty() }?.let { " ($it)" }.orEmpty()
        val noteForRequester = "Cambio con ${request.targetOperatorName}$extraSuffix".take(200)
        val noteForTarget = "Cambio con ${request.requesterName}$extraSuffix".take(200)

        return when (request.type) {
            SwapRequestType.SAME_DAY -> listOf(
                ShiftOverride(
                    dateISO = request.requesterDateISO,
                    operatorId = request.requesterId,
                    code = request.targetShiftCode,
                    note = noteForRequester,
                    swappedWithId = request.targetOperatorId,
                ),
                ShiftOverride(
                    dateISO = request.requesterDateISO,
                    operatorId = request.targetOperatorId,
                    code = request.requesterShiftCode,
                    note = noteForTarget,
                    swappedWithId = request.requesterId,
                ),
            )
            SwapRequestType.TWO_DAYS -> listOf(
                ShiftOverride(
                    dateISO = request.requesterDateISO,
                    operatorId = request.requesterId,
                    code = ShiftCode.RIP,
                    note = noteForRequester,
                    swappedWithId = request.targetOperatorId,
                ),
                ShiftOverride(
                    dateISO = request.requesterDateISO,
                    operatorId = request.targetOperatorId,
                    code = request.requesterShiftCode,
                    note = noteForTarget,
                    swappedWithId = request.requesterId,
                ),
                ShiftOverride(
                    dateISO = request.targetDateISO,
                    operatorId = request.requesterId,
                    code = request.targetShiftCode,
                    note = noteForRequester,
                    swappedWithId = request.targetOperatorId,
                ),
                ShiftOverride(
                    dateISO = request.targetDateISO,
                    operatorId = request.targetOperatorId,
                    code = ShiftCode.RIP,
                    note = noteForTarget,
                    swappedWithId = request.requesterId,
                ),
            )
        }
    }

    /** Verifica se lo scambio crea uno smonto vietato Notte -> Mattina (0h riposo) per uno dei due operatori */
    fun validateSwapRequest(config: ShiftScheduleConfig, request: SwapRequest): String? {
        if (request.requesterId == request.targetOperatorId) {
            return "Seleziona un collega diverso dal richiedente."
        }
        val reqDate = UtcDate.parseIso(request.requesterDateISO)
            ?: return "Data turno di origine non valida."
        val tgtDate = UtcDate.parseIso(request.targetDateISO)
            ?: return "Data turno di destinazione non valida."
        if (request.type == SwapRequestType.TWO_DAYS && request.requesterDateISO == request.targetDateISO) {
            return "Per uno scambio su due giorni diversi scegli una data diversa dal Giorno A."
        }

        val requester = config.operators.firstOrNull { it.id == request.requesterId }
            ?: Operator(request.requesterId, request.requesterName, 0)
        val target = config.operators.firstOrNull { it.id == request.targetOperatorId }
            ?: Operator(request.targetOperatorId, request.targetOperatorName, 0)

        val generated = buildSwapOverrides(request)
        val mergedOverrides = config.overrides.toMutableList()
        generated.forEach { ov ->
            mergedOverrides.removeAll { it.dateISO == ov.dateISO && it.operatorId == ov.operatorId }
            mergedOverrides.add(ov)
        }
        val simulated = config.copy(overrides = mergedOverrides)

        val datesToCheck = buildSet {
            add(reqDate)
            add(reqDate.plusDays(1))
            add(tgtDate)
            add(tgtDate.plusDays(1))
        }

        for (op in listOf(requester, target)) {
            for (d in datesToCheck) {
                val prevDate = d.plusDays(-1)
                val prev = getOperatorShift(op, prevDate.toIsoString(), simulated.anchorISO, simulated.overrides)
                val curr = getOperatorShift(op, d.toIsoString(), simulated.anchorISO, simulated.overrides)
                val msg = checkRestTransition(
                    prevCode = prev.code,
                    prevCustomStart = prev.customStart,
                    prevCustomEnd = prev.customEnd,
                    nextCode = curr.code,
                    nextCustomStart = curr.customStart,
                    nextCustomEnd = curr.customEnd,
                )
                if (msg != null) {
                    return "Smonto con meno di 8h di riposo per ${op.name}: ${prev.code.name} il ${prevDate.toDisplayItalian()} → ${curr.code.name} il ${d.toDisplayItalian()}."
                }
            }
        }
        return null
    }

    enum class BulkSwapMode {
        MUTUAL_SAME_DAYS,
        DIRECT_COVERAGE,
    }

    data class BulkSwapMatch(
        val date: UtcDate,
        val operatorAShift: ShiftCode,
        val operatorBShift: ShiftCode,
    )

    data class BulkSwapConflict(
        val operator: Operator,
        val prevDate: UtcDate,
        val date: UtcDate,
    ) {
        fun toDisplayMessage(): String =
            "${operator.name}: Notte il ${prevDate.toDisplayItalian()} → Mattina il ${date.toDisplayItalian()} (0h riposo)"
    }

    data class BulkSwapPreview(
        val matches: List<BulkSwapMatch>,
        val overridesToApply: List<ShiftOverride>,
        val restConflicts: List<BulkSwapConflict>,
        val summaryLabel: String,
        val errorMessage: String? = null,
    )

    fun buildBulkSwapPreview(
        config: ShiftScheduleConfig,
        operatorA: Operator,
        operatorB: Operator,
        startDate: UtcDate,
        endDate: UtcDate,
        involvedShiftCodes: Set<ShiftCode>,
        mode: BulkSwapMode,
        directReplacementCode: ShiftCode = ShiftCode.RIP,
    ): BulkSwapPreview {
        if (operatorA.id == operatorB.id) {
            return BulkSwapPreview(
                matches = emptyList(),
                overridesToApply = emptyList(),
                restConflicts = emptyList(),
                summaryLabel = "",
                errorMessage = "Seleziona due operatori diversi per lo scambio.",
            )
        }
        if (involvedShiftCodes.isEmpty()) {
            return BulkSwapPreview(
                matches = emptyList(),
                overridesToApply = emptyList(),
                restConflicts = emptyList(),
                summaryLabel = "",
                errorMessage = "Seleziona almeno un tipo di turno da coinvolgere (M, P o N).",
            )
        }
        if (endDate < startDate) {
            return BulkSwapPreview(
                matches = emptyList(),
                overridesToApply = emptyList(),
                restConflicts = emptyList(),
                summaryLabel = "",
                errorMessage = "La data di fine deve essere uguale o successiva alla data di inizio.",
            )
        }

        val totalDays = diffDaysUTC(startDate.toIsoString(), endDate.toIsoString()) + 1
        if (totalDays > 366) {
            return BulkSwapPreview(
                matches = emptyList(),
                overridesToApply = emptyList(),
                restConflicts = emptyList(),
                summaryLabel = "",
                errorMessage = "L'intervallo massimo per uno scambio in blocco è 366 giorni.",
            )
        }

        val safeDirectCode = when (directReplacementCode) {
            ShiftCode.RIP, ShiftCode.PERM, ShiftCode.FERIE -> directReplacementCode
            else -> ShiftCode.RIP
        }

        val noteForA = "Scambio blocco con ${operatorB.name}".take(200)
        val noteForB = "Scambio blocco con ${operatorA.name}".take(200)

        val matches = mutableListOf<BulkSwapMatch>()
        val overridesToApply = mutableListOf<ShiftOverride>()

        for (dayIdx in 0 until totalDays) {
            val date = startDate.plusDays(dayIdx)
            val dateISO = date.toIsoString()
            val shiftA = getOperatorShift(operatorA, dateISO, config.anchorISO, config.overrides).code
            if (shiftA !in involvedShiftCodes) continue

            val shiftB = getOperatorShift(operatorB, dateISO, config.anchorISO, config.overrides).code
            matches += BulkSwapMatch(
                date = date,
                operatorAShift = shiftA,
                operatorBShift = shiftB,
            )

            val newCodeA = when (mode) {
                BulkSwapMode.MUTUAL_SAME_DAYS -> shiftB
                BulkSwapMode.DIRECT_COVERAGE -> safeDirectCode
            }
            val newCodeB = shiftA

            overridesToApply += ShiftOverride(
                dateISO = dateISO,
                operatorId = operatorA.id,
                code = newCodeA,
                note = noteForA,
                swappedWithId = operatorB.id,
            )
            overridesToApply += ShiftOverride(
                dateISO = dateISO,
                operatorId = operatorB.id,
                code = newCodeB,
                note = noteForB,
                swappedWithId = operatorA.id,
            )
        }

        val mergedOverrides = config.overrides.toMutableList()
        overridesToApply.forEach { ov ->
            mergedOverrides.removeAll { it.dateISO == ov.dateISO && it.operatorId == ov.operatorId }
            mergedOverrides.add(ov)
        }
        val simulated = config.copy(overrides = mergedOverrides)

        val datesToCheck = buildSet {
            matches.forEach { m ->
                add(m.date)
                add(m.date.plusDays(1))
            }
        }.sorted()

        val conflicts = mutableListOf<BulkSwapConflict>()
        val seenKeys = hashSetOf<String>()
        for (op in listOf(operatorA, operatorB)) {
            for (d in datesToCheck) {
                val prevDate = d.plusDays(-1)
                val prev = getOperatorShift(op, prevDate.toIsoString(), simulated.anchorISO, simulated.overrides)
                val curr = getOperatorShift(op, d.toIsoString(), simulated.anchorISO, simulated.overrides)
                if (checkRestTransition(
                        prevCode = prev.code,
                        prevCustomStart = prev.customStart,
                        prevCustomEnd = prev.customEnd,
                        nextCode = curr.code,
                        nextCustomStart = curr.customStart,
                        nextCustomEnd = curr.customEnd,
                    ) != null
                ) {
                    val key = "${op.id}|${d.toIsoString()}"
                    if (seenKeys.add(key)) {
                        conflicts += BulkSwapConflict(
                            operator = op,
                            prevDate = prevDate,
                            date = d,
                        )
                    }
                }
            }
        }

        val shiftNoun = when {
            involvedShiftCodes == setOf(ShiftCode.M) -> if (matches.size == 1) "turno Mattina" else "turni Mattina"
            involvedShiftCodes == setOf(ShiftCode.P) -> if (matches.size == 1) "turno Pomeriggio" else "turni Pomeriggio"
            involvedShiftCodes == setOf(ShiftCode.N) -> if (matches.size == 1) "turno Notte" else "turni Notte"
            else -> {
                val codesStr = listOf(ShiftCode.M, ShiftCode.P, ShiftCode.N)
                    .filter { it in involvedShiftCodes }
                    .joinToString("+") { it.name }
                val baseWord = if (matches.size == 1) "turno" else "turni"
                "$baseWord ($codesStr)"
            }
        }

        val summaryLabel = if (matches.isEmpty()) {
            "Nessun turno corrispondente trovato per ${operatorA.name} nel periodo selezionato."
        } else {
            val datesStr = matches.joinToString(", ") {
                "%02d/%02d".format(it.date.day, it.date.month)
            }
            val foundWord = if (matches.size == 1) "Trovato" else "Trovati"
            "$foundWord ${matches.size} $shiftNoun nel periodo selezionato: $datesStr"
        }

        return BulkSwapPreview(
            matches = matches,
            overridesToApply = overridesToApply,
            restConflicts = conflicts,
            summaryLabel = summaryLabel,
        )
    }

    data class CycleStepOption(
        val stepIndex: Int,
        val code: ShiftCode,
        val title: String,
    )

    val CYCLE_STEP_OPTIONS: List<CycleStepOption> = listOf(
        CycleStepOption(0, ShiftCode.M, "Passo 1: M (1ª Mattina - segue M-N-N-P-P-PERM-RIP)"),
        CycleStepOption(1, ShiftCode.M, "Passo 2: M (2ª Mattina - segue N-N-P-P-PERM-RIP-M)"),
        CycleStepOption(2, ShiftCode.N, "Passo 3: N (1ª Notte - segue N-P-P-PERM-RIP-M-M)"),
        CycleStepOption(3, ShiftCode.N, "Passo 4: N (2ª Notte - segue P-P-PERM-RIP-M-M-N)"),
        CycleStepOption(4, ShiftCode.P, "Passo 5: P (1° Pomeriggio - segue P-PERM-RIP-M-M-N-N)"),
        CycleStepOption(5, ShiftCode.P, "Passo 6: P (2° Pomeriggio - segue PERM-RIP-M-M-N-N-P)"),
        CycleStepOption(6, ShiftCode.PERM, "Passo 7: PERM (Permesso - segue RIP-M-M-N-N-P-P)"),
        CycleStepOption(7, ShiftCode.RIP, "Passo 8: RIP (Riposo - segue M-M-N-N-P-P-PERM)"),
    )

    fun computeOffsetForCycleStep(anchorISO: String, startISO: String, chosenStep: Int): Int {
        val daysFromAnchor = diffDaysUTC(anchorISO, startISO)
        val normalizedStep = ((chosenStep % 8) + 8) % 8
        return (((normalizedStep - daysFromAnchor) % 8) + 8) % 8
    }

    fun realignOperatorsOffsets(
        operators: List<Operator>,
        anchorISO: String,
        startISO: String,
        targetOperatorId: String,
        chosenStep: Int,
        realignOthers: Boolean,
    ): List<Operator> {
        val baseNewOffset = computeOffsetForCycleStep(anchorISO, startISO, chosenStep)
        val otherRegularIds = operators
            .filter { !it.isJolly && it.enabled && it.id != targetOperatorId }
            .map { it.id }

        return operators.map { op ->
            when {
                op.id == targetOperatorId && !op.isJolly -> op.copy(cycleOffset = baseNewOffset)
                realignOthers && !op.isJolly && op.enabled -> {
                    val rank = otherRegularIds.indexOf(op.id)
                    if (rank >= 0) {
                        val staggeredOffset = (((baseNewOffset + (rank + 1) * 2) % 8) + 8) % 8
                        op.copy(cycleOffset = staggeredOffset)
                    } else {
                        op
                    }
                }
                else -> op
            }
        }
    }

    fun generateCycleOverrides(
        config: ShiftScheduleConfig,
        operator: Operator,
        startDate: UtcDate,
        endDate: UtcDate,
        chosenStep: Int,
        realignOthers: Boolean,
    ): List<ShiftOverride> {
        val startISO = startDate.toIsoString()
        val endISO = endDate.toIsoString()
        val totalDays = (diffDaysUTC(startISO, endISO) + 1).coerceIn(1, 366)
        val normalizedStep = ((chosenStep % 8) + 8) % 8
        val otherRegularOps = if (realignOthers) {
            config.operators.filter { !it.isJolly && it.enabled && it.id != operator.id }
        } else {
            emptyList()
        }

        val result = mutableListOf<ShiftOverride>()
        for (dayIdx in 0 until totalDays) {
            val dateISO = startDate.plusDays(dayIdx).toIsoString()
            val code = BASE_CYCLE[(normalizedStep + dayIdx) % 8]
            result += ShiftOverride(
                dateISO = dateISO,
                operatorId = operator.id,
                code = code,
            )
            otherRegularOps.forEachIndexed { idx, otherOp ->
                val otherCode = BASE_CYCLE[(normalizedStep + (idx + 1) * 2 + dayIdx) % 8]
                result += ShiftOverride(
                    dateISO = dateISO,
                    operatorId = otherOp.id,
                    code = otherCode,
                )
            }
        }
        return result
    }

    fun buildCyclePreview(
        config: ShiftScheduleConfig,
        operator: Operator,
        startDate: UtcDate,
        chosenStep: Int,
        realignOthers: Boolean,
        daysCount: Int = 8,
    ): List<Pair<Operator, List<Pair<UtcDate, ShiftCode>>>> {
        val normalizedStep = ((chosenStep % 8) + 8) % 8
        val dates = (0 until daysCount).map { startDate.plusDays(it) }
        val rows = mutableListOf<Pair<Operator, List<Pair<UtcDate, ShiftCode>>>>()

        rows += operator to dates.mapIndexed { idx, d ->
            d to BASE_CYCLE[(normalizedStep + idx) % 8]
        }

        if (realignOthers) {
            val others = config.operators.filter { !it.isJolly && it.enabled && it.id != operator.id }
            others.forEachIndexed { rank, otherOp ->
                rows += otherOp to dates.mapIndexed { idx, d ->
                    d to BASE_CYCLE[(normalizedStep + (rank + 1) * 2 + idx) % 8]
                }
            }
        }
        return rows
    }

    fun resolveCell(
        config: ShiftScheduleConfig,
        operator: Operator,
        date: UtcDate,
    ): ResolvedCell {
        val dateISO = date.toIsoString()
        val baseShift = computeBaseShift(operator, config.anchorISO, dateISO)
        val effective = getOperatorShift(operator, dateISO, config.anchorISO, config.overrides)
        val prevShift = getOperatorShift(operator, date.plusDays(-1).toIsoString(), config.anchorISO, config.overrides)
        val restWarning = checkRestTransition(
            prevCode = prevShift.code,
            prevCustomStart = prevShift.customStart,
            prevCustomEnd = prevShift.customEnd,
            nextCode = effective.code,
            nextCustomStart = effective.customStart,
            nextCustomEnd = effective.customEnd,
        )

        return ResolvedCell(
            operator = operator,
            date = date,
            baseShift = baseShift,
            effectiveShift = effective.code,
            isOverride = effective.isOverride,
            note = effective.note,
            swappedWithId = effective.swappedWithId,
            hasImpossibleRest = restWarning != null,
            customStart = effective.customStart,
            customEnd = effective.customEnd,
            customHours = effective.customHours,
            restWarning = restWarning,
        )
    }

    data class TwoShiftPlanValidation(
        val overridesToApply: List<ShiftOverride>,
        val is24hCovered: Boolean,
        val uncoveredWindows: List<String>,
        val restWarnings: List<String>,
        val errorMessage: String? = null,
    )

    fun validateTwoShiftPlan(
        config: ShiftScheduleConfig,
        date: UtcDate,
        dayOperator: Operator,
        dayStart: String,
        dayEnd: String,
        nightOperator: Operator,
        nightStart: String,
        nightEnd: String,
        note: String? = null,
    ): TwoShiftPlanValidation {
        if (dayOperator.id == nightOperator.id) {
            return TwoShiftPlanValidation(
                overridesToApply = emptyList(),
                is24hCovered = false,
                uncoveredWindows = listOf("00:00-24:00"),
                restWarnings = emptyList(),
                errorMessage = "Seleziona due operatori diversi per i due turni.",
            )
        }
        val dayHours = computeDurationHours(dayStart, dayEnd)
        val nightHours = computeDurationHours(nightStart, nightEnd)
        if (dayHours <= 0 || nightHours <= 0) {
            return TwoShiftPlanValidation(
                overridesToApply = emptyList(),
                is24hCovered = false,
                uncoveredWindows = listOf("00:00-24:00"),
                restWarnings = emptyList(),
                errorMessage = "Orari non validi.",
            )
        }

        val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() } ?: "Copertura H24 su 2 turni"
        val dateISO = date.toIsoString()
        val ov1 = ShiftOverride(
            dateISO = dateISO,
            operatorId = dayOperator.id,
            code = ShiftCode.D12,
            note = cleanNote,
            customStart = dayStart,
            customEnd = dayEnd,
            customHours = dayHours,
        )
        val ov2 = ShiftOverride(
            dateISO = dateISO,
            operatorId = nightOperator.id,
            code = ShiftCode.N12,
            note = cleanNote,
            customStart = nightStart,
            customEnd = nightEnd,
            customHours = nightHours,
        )
        val overridesToApply = listOf(ov1, ov2)

        val mergedOverrides = config.overrides.toMutableList()
        overridesToApply.forEach { ov ->
            mergedOverrides.removeAll { it.dateISO == ov.dateISO && it.operatorId == ov.operatorId }
            mergedOverrides.add(ov)
        }
        val simulated = config.copy(overrides = mergedOverrides)
        val simCoverage = computeDayCoverage(simulated, date)

        val warnings = mutableListOf<String>()
        wouldCauseImpossibleRest(simulated, dayOperator, date, ShiftCode.D12, dayStart, dayEnd)?.let {
            warnings += it
        }
        wouldCauseImpossibleRest(simulated, nightOperator, date, ShiftCode.N12, nightStart, nightEnd)?.let {
            warnings += it
        }

        return TwoShiftPlanValidation(
            overridesToApply = overridesToApply,
            is24hCovered = simCoverage.isComplete,
            uncoveredWindows = simCoverage.uncoveredWindows,
            restWarnings = warnings.distinct(),
        )
    }

    fun computeDayCoverage(
        config: ShiftScheduleConfig,
        date: UtcDate,
    ): DailyCoverageResult {
        val activeOps = config.operators
            .filter { it.enabled }
            .sortedBy { if (it.isJolly) 1 else 0 }
        return checkDailyCoverage(activeOps, date.toIsoString(), config.anchorISO, config.overrides)
    }

    fun computeLiveHandover(
        config: ShiftScheduleConfig,
        today: UtcDate,
        hourOfDay: Int,
    ): LiveHandoverSnapshot {
        val activeOps = config.operators.filter { it.enabled }

        fun opsFor(date: UtcDate, vararg codes: ShiftCode): List<Operator> {
            val iso = date.toIsoString()
            val codeSet = codes.toSet()
            return activeOps.filter { getOperatorShift(it, iso, config.anchorISO, config.overrides).code in codeSet }
        }

        val nowMinutes = hourOfDay * 60
        fun isActiveAtMinute(res: OperatorShiftResult, minuteOfDay: Int): Boolean {
            val def = definitionOf(res.code)
            if (!def.isWorking) return false
            val s = parseTimeMinutes(res.effectiveStart) ?: return false
            val e = parseTimeMinutes(res.effectiveEnd) ?: return false
            return when {
                e > s -> minuteOfDay in s until e
                e < s -> minuteOfDay >= s || minuteOfDay < e
                else -> true
            }
        }

        val todayISO = today.toIsoString()
        val yesterday = today.plusDays(-1)
        val yesterdayISO = yesterday.toIsoString()

        val customTodayOnDuty = activeOps.filter { op ->
            val res = getOperatorShift(op, todayISO, config.anchorISO, config.overrides)
            val s = parseTimeMinutes(res.effectiveStart)
            val e = parseTimeMinutes(res.effectiveEnd)
            res.code !in setOf(ShiftCode.M, ShiftCode.P, ShiftCode.N) &&
                s != null && e != null &&
                ((e > s && nowMinutes in s until e) || (e < s && nowMinutes >= s))
        }
        val customYesterdayNight = activeOps.filter { op ->
            val res = getOperatorShift(op, yesterdayISO, config.anchorISO, config.overrides)
            val s = parseTimeMinutes(res.effectiveStart)
            val e = parseTimeMinutes(res.effectiveEnd)
            res.code !in setOf(ShiftCode.M, ShiftCode.P, ShiftCode.N) &&
                s != null && e != null && e < s && nowMinutes < e
        }

        return when (hourOfDay) {
            in 6..13 -> {
                val standard = opsFor(today, ShiftCode.M)
                val onDuty = (standard + customTodayOnDuty).distinctBy { it.id }
                LiveHandoverSnapshot(
                    activeSlot = if (standard.isEmpty() && customTodayOnDuty.any { getOperatorShift(it, todayISO, config.anchorISO, config.overrides).code == ShiftCode.D12 }) ShiftCode.D12 else ShiftCode.M,
                    currentShiftDate = today,
                    onDutyNow = onDuty,
                    comingOffPrevious = opsFor(yesterday, ShiftCode.N, ShiftCode.N12),
                    comingOnNext = opsFor(today, ShiftCode.P, ShiftCode.N12),
                    previousSlot = ShiftCode.N,
                    nextSlot = ShiftCode.P,
                    slotWindowLabel = "06:00–14:00 • Turno Mattina",
                )
            }
            in 14..21 -> {
                val standard = opsFor(today, ShiftCode.P)
                val onDuty = (standard + customTodayOnDuty).distinctBy { it.id }
                val activeCode = when {
                    standard.isNotEmpty() -> ShiftCode.P
                    onDuty.isNotEmpty() -> getOperatorShift(onDuty.first(), todayISO, config.anchorISO, config.overrides).code
                    else -> ShiftCode.P
                }
                LiveHandoverSnapshot(
                    activeSlot = activeCode,
                    currentShiftDate = today,
                    onDutyNow = onDuty,
                    comingOffPrevious = opsFor(today, ShiftCode.M, ShiftCode.D12),
                    comingOnNext = opsFor(today, ShiftCode.N, ShiftCode.N12),
                    previousSlot = ShiftCode.M,
                    nextSlot = ShiftCode.N,
                    slotWindowLabel = "14:00–22:00 • Turno Pomeriggio",
                )
            }
            in 22..23 -> {
                val standard = opsFor(today, ShiftCode.N)
                val onDuty = (standard + customTodayOnDuty).distinctBy { it.id }
                LiveHandoverSnapshot(
                    activeSlot = if (standard.isEmpty() && customTodayOnDuty.any { getOperatorShift(it, todayISO, config.anchorISO, config.overrides).code == ShiftCode.N12 }) ShiftCode.N12 else ShiftCode.N,
                    currentShiftDate = today,
                    onDutyNow = onDuty,
                    comingOffPrevious = opsFor(today, ShiftCode.P, ShiftCode.D12),
                    comingOnNext = opsFor(today.plusDays(1), ShiftCode.M, ShiftCode.D12),
                    previousSlot = ShiftCode.P,
                    nextSlot = ShiftCode.M,
                    slotWindowLabel = "22:00–06:00 • Turno Notte",
                )
            }
            else -> {
                val standard = opsFor(yesterday, ShiftCode.N)
                val onDuty = (standard + customYesterdayNight).distinctBy { it.id }
                LiveHandoverSnapshot(
                    activeSlot = if (standard.isEmpty() && customYesterdayNight.any { getOperatorShift(it, yesterdayISO, config.anchorISO, config.overrides).code == ShiftCode.N12 }) ShiftCode.N12 else ShiftCode.N,
                    currentShiftDate = yesterday,
                    onDutyNow = onDuty,
                    comingOffPrevious = opsFor(yesterday, ShiftCode.P, ShiftCode.D12),
                    comingOnNext = opsFor(today, ShiftCode.M, ShiftCode.D12),
                    previousSlot = ShiftCode.P,
                    nextSlot = ShiftCode.M,
                    slotWindowLabel = "22:00–06:00 • Turno Notte",
                )
            }
        }
    }

    fun buildMonthlyGrid(
        config: ShiftScheduleConfig,
        year: Int,
        month: Int,
    ): MonthlyGridData {
        val totalDays = UtcDate.daysInMonth(year, month)
        val dates = (1..totalDays).map { day -> UtcDate(year, month, day) }
        val activeOps = config.operators
            .filter { it.enabled }
            .sortedBy { if (it.isJolly) 1 else 0 }

        val cells = LinkedHashMap<String, ResolvedCell>(activeOps.size * totalDays)
        val dayStatuses = LinkedHashMap<UtcDate, DailyCoverageResult>(totalDays)
        val summaries = mutableListOf<MonthlyOperatorSummary>()

        var alertDaysCount = 0
        var impossibleRestTotal = 0

        for (date in dates) {
            val status = computeDayCoverage(config, date)
            dayStatuses[date] = status
            if (status.hasAnyAlert) {
                alertDaysCount++
            }
        }

        val yearMonthPrefix = "%04d-%02d-".format(year, month)
        val approvedSwaps = config.swapRequests.filter { it.status == SwapRequestStatus.APPROVED }

        for (op in activeOps) {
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
            var impossibleCount = 0

            for (date in dates) {
                val cell = resolveCell(config, op, date)
                cells[cellKey(op.id, date)] = cell

                val def = definitionOf(cell.effectiveShift)
                val workedHours = cell.effectiveHours
                totalHours += workedHours
                when (cell.effectiveShift) {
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
                if (cell.hasImpossibleRest) {
                    impossibleCount++
                    impossibleRestTotal++
                }
            }

            var swapsGiven = 0
            var swapsTaken = 0
            var swapsSameDay = 0
            for (swap in approvedSwaps) {
                when (swap.type) {
                    SwapRequestType.SAME_DAY -> {
                        if (swap.requesterDateISO.startsWith(yearMonthPrefix) &&
                            (swap.requesterId == op.id || swap.targetOperatorId == op.id)
                        ) {
                            swapsGiven++
                            swapsTaken++
                            swapsSameDay++
                        }
                    }
                    SwapRequestType.TWO_DAYS -> {
                        if (swap.requesterDateISO.startsWith(yearMonthPrefix)) {
                            if (swap.requesterId == op.id) swapsGiven++
                            if (swap.targetOperatorId == op.id) swapsTaken++
                        }
                        if (swap.targetDateISO.startsWith(yearMonthPrefix)) {
                            if (swap.targetOperatorId == op.id) swapsGiven++
                            if (swap.requesterId == op.id) swapsTaken++
                        }
                    }
                }
            }

            summaries += MonthlyOperatorSummary(
                operator = op,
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
                impossibleRestCount = impossibleCount,
                swapsGiven = swapsGiven,
                swapsTaken = swapsTaken,
                swapsSameDay = swapsSameDay,
                d12Count = d12Count,
                n12Count = n12Count,
                morningHours = morningHours,
                afternoonHours = afternoonHours,
                nightHours = nightHours,
                extraHours = extraHours,
            )
        }

        return MonthlyGridData(
            year = year,
            month = month,
            dates = dates,
            activeOperators = activeOps,
            cells = cells,
            dayStatuses = dayStatuses,
            summaries = summaries,
            alertDaysCount = alertDaysCount,
            impossibleRestTotal = impossibleRestTotal,
        )
    }

    fun generateMonthlyCsv(grid: MonthlyGridData): String {
        val sb = StringBuilder()
        sb.appendLine("Riepilogo Mensile Turni H24;${UtcDate.monthLabelIt(grid.year, grid.month)}")
        sb.appendLine("Operatore;Ruolo;Offset;Ore Totali;Mattine/Diurni (M/D12);Pomeriggi (P);Notti (N/N12);Straordinari (EXTRA);Domeniche Lavorate;Ferie;Malattia;Permessi;Riposi;Avvisi Riposo")
        for (s in grid.summaries) {
            val role = if (s.operator.isJolly) "Jolly" else "Titolare"
            val offset = if (s.operator.isJolly) "RIP" else "+${s.operator.cycleOffset}"
            sb.appendLine(
                listOf(
                    s.operator.name.replace(";", ","),
                    role,
                    offset,
                    s.totalHours.toString(),
                    s.morningCount.toString(),
                    s.afternoonCount.toString(),
                    s.nightCount.toString(),
                    s.extraCount.toString(),
                    s.sundaysWorked.toString(),
                    s.ferieCount.toString(),
                    s.malCount.toString(),
                    s.permCount.toString(),
                    s.ripCount.toString(),
                    s.impossibleRestCount.toString(),
                ).joinToString(";")
            )
        }
        sb.appendLine()
        sb.append("Operatore;")
        sb.appendLine(grid.dates.joinToString(";") { "%02d %s".format(it.day, it.shortWeekdayIt()) })
        for (op in grid.activeOperators) {
            val row = grid.dates.joinToString(";") { d ->
                val cell = grid.cells[cellKey(op.id, d)]
                val code = cell?.effectiveShift?.name ?: ""
                if (cell?.isOverride == true) "$code*" else code
            }
            sb.appendLine("${op.name.replace(";", ",")};$row")
        }
        return sb.toString()
    }
}
