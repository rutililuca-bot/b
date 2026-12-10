package com.example

import com.example.engine.ShiftCode
import com.example.engine.ShiftEngine
import com.example.engine.ShiftOverride
import com.example.engine.SwapRequest
import com.example.engine.SwapRequestStatus
import com.example.engine.SwapRequestType
import com.example.engine.UtcDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShiftEngineTest {

    @Test
    fun baseCycle_guaranteesFullCoverageAcrossEntireYearIncludingDstTransitions() {
        val anchor = UtcDate(2026, 1, 1)
        val config = ShiftEngine.defaultConfig(anchor).copy(anchorISO = anchor.toIsoString())
        val activeOps = config.operators.filter { it.enabled }

        for (offsetDay in -30..400) {
            val dateISO = anchor.plusDays(offsetDay).toIsoString()
            val coverage = ShiftEngine.checkDailyCoverage(activeOps, dateISO, config.anchorISO, emptyList())
            assertTrue("Missing coverage on $dateISO: ${coverage.missing}", coverage.isComplete)
            assertTrue("Unexpected impossible rest on $dateISO", coverage.impossibleRestOperators.isEmpty())
        }
    }

    @Test
    fun diffDaysUTC_handlesDstSwitchDaysAndNegativeOffsets() {
        assertEquals(2, ShiftEngine.diffDaysUTC("2026-03-28", "2026-03-30"))
        assertEquals(2, ShiftEngine.diffDaysUTC("2026-10-24", "2026-10-26"))
        assertEquals(-5, ShiftEngine.diffDaysUTC("2026-12-06", "2026-12-01"))
    }

    @Test
    fun validateTransition_andOverrides_detectImpossibleNightToMorning() {
        assertNotNull(ShiftEngine.validateTransition(ShiftCode.N, ShiftCode.M))
        assertNull(ShiftEngine.validateTransition(ShiftCode.N, ShiftCode.P))
        assertNull(ShiftEngine.validateTransition(ShiftCode.N, ShiftCode.RIP))

        val anchor = UtcDate(2026, 12, 1)
        val config = ShiftEngine.defaultConfig(anchor)
        val op1 = config.operators.first { it.id == "op1" }

        val dec4 = UtcDate(2026, 12, 4)
        val warning = ShiftEngine.wouldCauseImpossibleRest(config, op1, dec4, ShiftCode.M)
        assertNotNull(warning)

        val brokenConfig = config.copy(
            overrides = listOf(
                ShiftOverride(
                    dateISO = dec4.toIsoString(),
                    operatorId = op1.id,
                    code = ShiftCode.M,
                    note = "Test",
                )
            )
        )
        val cell = ShiftEngine.resolveCell(brokenConfig, op1, dec4)
        assertTrue(cell.hasImpossibleRest)
        assertEquals("Test", cell.note)
    }

    @Test
    fun checkDailyCoverage_andJollyReplacement_updatesStatus() {
        val anchor = UtcDate(2026, 12, 1)
        val baseConfig = ShiftEngine.defaultConfig(anchor)
        val op1 = baseConfig.operators.first { it.id == "op1" }
        val dec1 = UtcDate(2026, 12, 1)

        val missingConfig = baseConfig.copy(
            overrides = listOf(
                ShiftOverride(dateISO = dec1.toIsoString(), operatorId = op1.id, code = ShiftCode.FERIE)
            )
        )
        val uncovered = ShiftEngine.computeDayCoverage(missingConfig, dec1)
        assertFalse(uncovered.isComplete)
        assertEquals(listOf(ShiftCode.M), uncovered.missing)

        val coveredByJolly = missingConfig.copy(
            operators = missingConfig.operators.map {
                if (it.isJolly) it.copy(enabled = true) else it
            },
            overrides = missingConfig.overrides + ShiftOverride(
                dateISO = dec1.toIsoString(),
                operatorId = "jolly",
                code = ShiftCode.M,
            ),
        )
        val restored = ShiftEngine.computeDayCoverage(coveredByJolly, dec1)
        assertTrue(restored.isComplete)
    }

    @Test
    fun liveHandover_earlyMorningUsesPreviousNightShift() {
        val anchor = UtcDate(2026, 12, 1)
        val config = ShiftEngine.defaultConfig(anchor)
        val dec2 = UtcDate(2026, 12, 2)

        val snapshot = ShiftEngine.computeLiveHandover(config, dec2, hourOfDay = 4)
        assertEquals(ShiftCode.N, snapshot.activeSlot)
        assertEquals(UtcDate(2026, 12, 1), snapshot.currentShiftDate)
        assertEquals(listOf("op2"), snapshot.onDutyNow.map { it.id })
        assertEquals(listOf("op3"), snapshot.comingOffPrevious.map { it.id })
        assertEquals(listOf("op1"), snapshot.comingOnNext.map { it.id })
    }

    @Test
    fun monthlySummary_andCsvExport_computeHoursNightsSundaysAndOverrides() {
        val anchor = UtcDate(2026, 12, 1)
        val config = ShiftEngine.defaultConfig(anchor).copy(
            overrides = listOf(
                ShiftOverride(dateISO = "2026-12-06", operatorId = "op1", code = ShiftCode.EXTRA),
                ShiftOverride(dateISO = "2026-12-10", operatorId = "op2", code = ShiftCode.MAL),
                ShiftOverride(dateISO = "2026-12-12", operatorId = "op3", code = ShiftCode.FERIE),
            )
        )

        val grid = ShiftEngine.buildMonthlyGrid(config, 2026, 12)
        val op1Summary = grid.summaries.first { it.operator.id == "op1" }
        val op2Summary = grid.summaries.first { it.operator.id == "op2" }
        val op3Summary = grid.summaries.first { it.operator.id == "op3" }

        assertTrue(op1Summary.totalHours > 0)
        assertEquals(1, op1Summary.extraCount)
        assertTrue(op1Summary.sundaysWorked >= 1)
        assertEquals(1, op2Summary.malCount)
        assertEquals(1, op3Summary.ferieCount)

        val csv = com.example.export.ExportUtils.buildMonthCSV(
            year = 2026,
            month = 12,
            operators = grid.activeOperators,
            anchorISO = config.anchorISO,
            overrides = config.overrides,
        )
        assertTrue(csv.startsWith("\uFEFFOperatore;1/12;"))
        assertTrue(csv.contains(";Ore Tot.;Notti"))
        assertTrue(csv.contains("EXTRA*"))
        assertTrue(csv.contains("MAL*"))

        val html = com.example.export.ExportUtils.buildMonthPrintHTML(
            year = 2026,
            month = 12,
            operators = grid.activeOperators,
            anchorISO = config.anchorISO,
            overrides = config.overrides,
        )
        assertTrue(html.contains("Turnazione H24"))
        assertTrue(html.contains("EXTRA*"))
        assertTrue(html.contains("border: 1.5px solid #334155"))
        assertTrue(html.contains("background:#FACC15;color:#0F172A"))
        assertTrue(html.contains("background:#F97316;color:#FFFFFF"))
        assertTrue(html.contains("background:#1E3A8A;color:#FFFFFF"))
        assertTrue(html.contains("background:#10B981;color:#FFFFFF"))
        assertTrue(html.contains("background:#E2E8F0;color:#334155"))
        assertTrue(html.contains("background:#A855F7;color:#FFFFFF"))
        assertTrue(html.contains("background:#EF4444;color:#FFFFFF"))
        assertTrue(html.contains("background:#06B6D4;color:#0F172A"))
    }

    @Test
    fun swapValidation_blocksImpossibleRest_andCalculatesMonthlyBalance() {
        val anchor = UtcDate(2026, 12, 1)
        val config = ShiftEngine.defaultConfig(anchor)
        // Dec 3: op1 = N, op2 = M, op3 = RIP, op4 = P
        // Dec 4: op1 = N, op2 = M, op3 = M, op4 = N? Let's test op1 swapping Dec 4 (N) -> taking op2's Dec 4 (M) right after Dec 3 (N)!
        val op1 = config.operators.first { it.id == "op1" }
        val op2 = config.operators.first { it.id == "op2" }

        val badSwap = SwapRequest(
            id = "s1",
            requesterId = op1.id,
            requesterName = op1.name,
            targetOperatorId = op2.id,
            targetOperatorName = op2.name,
            type = SwapRequestType.SAME_DAY,
            requesterDateISO = "2026-12-04",
            requesterShiftCode = ShiftCode.N,
            targetDateISO = "2026-12-04",
            targetShiftCode = ShiftCode.M,
        )
        // Dec 3 op1 has N, so taking M on Dec 4 creates N -> M!
        val error = ShiftEngine.validateSwapRequest(config, badSwap)
        assertNotNull(error)

        // Valid TWO_DAYS swap: op1 (Dec 1 = M) <-> op2 (Dec 7 = N? Let's use safe Dec 1 M and Dec 5 P)
        val op1Dec1 = ShiftEngine.getOperatorShift(op1, "2026-12-01", config.anchorISO, emptyList()).code // M
        val op2Dec6 = ShiftEngine.getOperatorShift(op2, "2026-12-06", config.anchorISO, emptyList()).code // P
        val goodTwoDaySwap = SwapRequest(
            id = "s2",
            requesterId = op1.id,
            requesterName = op1.name,
            targetOperatorId = op2.id,
            targetOperatorName = op2.name,
            type = SwapRequestType.TWO_DAYS,
            requesterDateISO = "2026-12-01",
            requesterShiftCode = op1Dec1,
            targetDateISO = "2026-12-06",
            targetShiftCode = op2Dec6,
            note = "Visita medica",
            status = SwapRequestStatus.APPROVED,
        )
        assertNull(ShiftEngine.validateSwapRequest(config, goodTwoDaySwap))

        val overrides = ShiftEngine.buildSwapOverrides(goodTwoDaySwap)
        assertEquals(4, overrides.size)
        assertTrue(overrides.all { it.note?.startsWith("Cambio con ") == true })

        // Cross-month two-day swap: Dec 20 (op1 gives) <-> Jan 3 (op2 gives)
        val crossMonth = SwapRequest(
            id = "s3",
            requesterId = op1.id,
            requesterName = op1.name,
            targetOperatorId = op2.id,
            targetOperatorName = op2.name,
            type = SwapRequestType.TWO_DAYS,
            requesterDateISO = "2026-12-20",
            requesterShiftCode = ShiftCode.M,
            targetDateISO = "2027-01-03",
            targetShiftCode = ShiftCode.P,
            status = SwapRequestStatus.APPROVED,
        )
        val pendingIgnored = crossMonth.copy(id = "s4", status = SwapRequestStatus.PENDING)
        val grid = ShiftEngine.buildMonthlyGrid(
            config.copy(overrides = overrides, swapRequests = listOf(goodTwoDaySwap, crossMonth, pendingIgnored)),
            2026,
            12,
        )
        val op1Summary = grid.summaries.first { it.operator.id == "op1" }
        val op2Summary = grid.summaries.first { it.operator.id == "op2" }
        assertEquals(2, op1Summary.swapsGiven)
        assertEquals(1, op1Summary.swapsTaken)
        assertEquals(-1, op1Summary.swapBalance)
        assertEquals(1, op2Summary.swapsGiven)
        assertEquals(2, op2Summary.swapsTaken)
        assertEquals(1, op2Summary.swapBalance)
    }

    @Test
    fun cycleReprogram_indefiniteAndBoundedPreserveCycleAndCoverage() {
        val anchor = UtcDate(2026, 12, 1)
        val baseConfig = ShiftEngine.defaultConfig(anchor)
        val op2 = baseConfig.operators.first { it.id == "op2" }
        val startDate = UtcDate(2026, 12, 10)
        val startISO = startDate.toIsoString()

        // 1. Verify computeOffsetForCycleStep matches every single step 0..7
        for (step in 0..7) {
            val newOffset = ShiftEngine.computeOffsetForCycleStep(baseConfig.anchorISO, startISO, step)
            val shiftedOp = op2.copy(cycleOffset = newOffset)
            for (d in 0 until 8) {
                val expected = ShiftEngine.BASE_CYCLE[(step + d) % 8]
                val actual = ShiftEngine.getOperatorShift(
                    shiftedOp,
                    startDate.plusDays(d).toIsoString(),
                    baseConfig.anchorISO,
                    emptyList(),
                ).code
                assertEquals("Step $step day +$d mismatch", expected, actual)
            }
        }

        // 2. Verify indefinite realignment of all 4 operators preserves H24 M+P+N coverage with zero gaps
        val realignedOps = ShiftEngine.realignOperatorsOffsets(
            operators = baseConfig.operators,
            anchorISO = baseConfig.anchorISO,
            startISO = startISO,
            targetOperatorId = op2.id,
            chosenStep = 2, // Passo 3: 1ª Notte
            realignOthers = true,
        )
        val realignedActive = realignedOps.filter { it.enabled }
        for (d in 0..30) {
            val dateISO = startDate.plusDays(d).toIsoString()
            val cov = ShiftEngine.checkDailyCoverage(realignedActive, dateISO, baseConfig.anchorISO, emptyList())
            assertTrue("Missing shift on $dateISO: ${cov.missing}", cov.isComplete)
            assertTrue("Impossible rest on $dateISO", cov.impossibleRestOperators.isEmpty())
        }

        // 3. Verify bounded override generation (e.g., Dec 10..Dec 19 = 10 days x 4 ops = 40 overrides)
        val endDate = UtcDate(2026, 12, 19)
        val generated = ShiftEngine.generateCycleOverrides(
            config = baseConfig,
            operator = op2,
            startDate = startDate,
            endDate = endDate,
            chosenStep = 4, // Passo 5: 1° Pomeriggio
            realignOthers = true,
        )
        assertEquals(40, generated.size)
        val boundedConfig = baseConfig.copy(overrides = generated)
        for (d in 0..9) {
            val date = startDate.plusDays(d)
            val cov = ShiftEngine.computeDayCoverage(boundedConfig, date)
            assertTrue("Bounded coverage failed on ${date.toIsoString()}", cov.isComplete)
        }

        // 4. Verify 8-day preview structure
        val preview = ShiftEngine.buildCyclePreview(
            config = baseConfig,
            operator = op2,
            startDate = startDate,
            chosenStep = 4,
            realignOthers = true,
        )
        assertEquals(4, preview.size)
        assertEquals(8, preview.first().second.size)
        assertEquals(ShiftCode.P, preview.first().second.first().second)
    }

    @Test
    fun pdfExport_filenamesReportRowsAndShareText() {
        val anchor = UtcDate(2026, 12, 1)
        val config = ShiftEngine.defaultConfig(anchor).copy(
            overrides = listOf(
                ShiftOverride(
                    dateISO = "2026-12-06",
                    operatorId = "op1",
                    code = ShiftCode.FERIE,
                    note = "Riposo compensativo",
                ),
            )
        )
        val op1 = config.operators.first { it.id == "op1" }

        assertEquals(
            "Turni_Squadra_Dicembre_2026.pdf",
            com.example.export.ExportUtils.pdfTeamFileName(2026, 12),
        )
        assertEquals(
            "Turni_Operatore_1_Dicembre_2026.pdf",
            com.example.export.ExportUtils.pdfOperatorFileName(op1.name, 2026, 12),
        )

        val report = com.example.export.ExportUtils.buildOperatorPdfReportData(
            year = 2026,
            month = 12,
            operator = op1,
            anchorISO = config.anchorISO,
            overrides = config.overrides,
        )
        assertEquals(31, report.rows.size)
        assertEquals("06:00-14:00", report.rows[0].timeRangeText)
        assertEquals("22:00-06:00", report.rows[2].timeRangeText)
        assertEquals(ShiftCode.FERIE, report.rows[5].code)
        assertTrue(report.rows[5].isOverride)
        assertEquals("Riposo compensativo", report.rows[5].noteText)
        assertEquals(1, report.summary.ferieCount)

        val teamText = com.example.export.ExportUtils.buildTeamShareText(
            year = 2026,
            month = 12,
            operators = config.operators.filter { it.enabled },
            anchorISO = config.anchorISO,
            overrides = config.overrides,
        )
        assertTrue(teamText.contains("Turnazione Sala Operativa H24"))
        assertTrue(teamText.contains("Operatore 1"))

        val opText = com.example.export.ExportUtils.buildOperatorShareText(
            year = 2026,
            month = 12,
            operator = op1,
            anchorISO = config.anchorISO,
            overrides = config.overrides,
        )
        assertTrue(opText.contains("Turni Operatore 1 — Dicembre 2026"))
        assertTrue(opText.contains("06 Dom: FERIE*"))
    }

    @Test
    fun pdfStatisticalSummaries_computeTeamAndOperatorTotals() {
        val anchor = UtcDate(2026, 12, 1)
        val config = ShiftEngine.defaultConfig(anchor).copy(
            overrides = listOf(
                ShiftOverride(dateISO = "2026-12-06", operatorId = "op1", code = ShiftCode.EXTRA, note = "Copertura"),
                ShiftOverride(dateISO = "2026-12-07", operatorId = "op1", code = ShiftCode.FERIE),
                ShiftOverride(dateISO = "2026-12-08", operatorId = "op2", code = ShiftCode.MAL),
                ShiftOverride(dateISO = "2026-12-09", operatorId = "op3", code = ShiftCode.PERM),
            )
        )
        val activeOps = config.operators.filter { it.enabled }
        val op1 = activeOps.first { it.id == "op1" }

        val opReport = com.example.export.ExportUtils.buildOperatorPdfReportData(
            year = 2026,
            month = 12,
            operator = op1,
            anchorISO = config.anchorISO,
            overrides = config.overrides,
        )
        assertEquals(opReport.summary.morningCount * 8, opReport.morningHours)
        assertEquals(opReport.summary.afternoonCount * 8, opReport.afternoonHours)
        assertEquals(opReport.summary.nightCount * 8, opReport.nightHours)
        assertEquals(opReport.summary.extraCount * 8, opReport.extraHours)
        assertEquals(
            opReport.summary.morningCount +
                opReport.summary.afternoonCount +
                opReport.summary.nightCount +
                opReport.summary.extraCount,
            opReport.workedShiftsTotal,
        )
        assertEquals(opReport.workedShiftsTotal * 8, opReport.summary.totalHours)
        assertTrue(opReport.summary.extraCount >= 1)
        assertTrue(opReport.summary.ferieCount >= 1)

        val teamReport = com.example.export.ExportUtils.buildTeamPdfReportData(
            year = 2026,
            month = 12,
            operators = activeOps,
            anchorISO = config.anchorISO,
            overrides = config.overrides,
        )
        assertEquals(activeOps.size, teamReport.rows.size)
        assertEquals("TOTALE SQUADRA", teamReport.totals.operator.name)
        assertEquals(teamReport.rows.sumOf { it.morningCount }, teamReport.totals.morningCount)
        assertEquals(teamReport.rows.sumOf { it.afternoonCount }, teamReport.totals.afternoonCount)
        assertEquals(teamReport.rows.sumOf { it.nightCount }, teamReport.totals.nightCount)
        assertEquals(teamReport.rows.sumOf { it.extraCount }, teamReport.totals.extraCount)
        assertEquals(teamReport.rows.sumOf { it.workedShiftsTotal }, teamReport.totals.workedShiftsTotal)
        assertEquals(teamReport.rows.sumOf { it.permCount }, teamReport.totals.permCount)
        assertEquals(teamReport.rows.sumOf { it.ripCount }, teamReport.totals.ripCount)
        assertEquals(teamReport.rows.sumOf { it.ferieCount }, teamReport.totals.ferieCount)
        assertEquals(teamReport.rows.sumOf { it.malCount }, teamReport.totals.malCount)
        assertEquals(teamReport.rows.sumOf { it.sundaysWorked }, teamReport.totals.sundaysWorked)
        assertEquals(teamReport.rows.sumOf { it.totalHours }, teamReport.totals.totalHours)

        val html = com.example.export.ExportUtils.buildMonthPrintHTML(
            year = 2026,
            month = 12,
            operators = activeOps,
            anchorISO = config.anchorISO,
            overrides = config.overrides,
        )
        assertTrue(html.contains("Riepilogo Mensile Turni e Ore per Operatore"))
        assertTrue(html.contains("Tot. Turni Lavorati"))
        assertTrue(html.contains("Ore Totali Effettuate"))
        assertTrue(html.contains("TOTALE SQUADRA"))
    }

    @Test
    fun bulkSwap_previewDirectMutualAndRestConflictCheck() {
        val anchor = UtcDate(2026, 12, 1)
        val config = ShiftEngine.defaultConfig(anchor)
        val op1 = config.operators.first { it.id == "op1" }
        val op2 = config.operators.first { it.id == "op2" }
        val op3 = config.operators.first { it.id == "op3" }
        val start = UtcDate(2026, 12, 1)
        val end = UtcDate(2026, 12, 31)

        // 1. Mutual swap of all M shifts for op1 with op2 in Dec 2026
        val mutualPreview = ShiftEngine.buildBulkSwapPreview(
            config = config,
            operatorA = op1,
            operatorB = op2,
            startDate = start,
            endDate = end,
            involvedShiftCodes = setOf(ShiftCode.M),
            mode = ShiftEngine.BulkSwapMode.MUTUAL_SAME_DAYS,
        )
        assertNull(mutualPreview.errorMessage)
        assertEquals(8, mutualPreview.matches.size)
        assertEquals(16, mutualPreview.overridesToApply.size)
        assertTrue(mutualPreview.summaryLabel.startsWith("Trovati 8 turni Mattina nel periodo selezionato: 01/12, 02/12"))
        assertTrue(
            mutualPreview.overridesToApply.any {
                it.operatorId == op1.id && it.note == "Scambio blocco con Operatore 2" && it.swappedWithId == op2.id
            }
        )
        assertTrue(
            mutualPreview.overridesToApply.any {
                it.operatorId == op2.id && it.note == "Scambio blocco con Operatore 1" && it.swappedWithId == op1.id
            }
        )
        // Mutual swap preserves H24 coverage (M+P+N) on every swapped day
        val mutualConfig = config.copy(overrides = mutualPreview.overridesToApply)
        mutualPreview.matches.forEach { match ->
            val cov = ShiftEngine.computeDayCoverage(mutualConfig, match.date)
            assertTrue("Coverage gap on ${match.date.toIsoString()}", cov.isComplete)
        }

        // 2. Direct coverage of M+P shifts with PERM replacement
        val directPreview = ShiftEngine.buildBulkSwapPreview(
            config = config,
            operatorA = op1,
            operatorB = op2,
            startDate = start,
            endDate = UtcDate(2026, 12, 15),
            involvedShiftCodes = setOf(ShiftCode.M, ShiftCode.P),
            mode = ShiftEngine.BulkSwapMode.DIRECT_COVERAGE,
            directReplacementCode = ShiftCode.PERM,
        )
        assertNull(directPreview.errorMessage)
        assertTrue(directPreview.matches.isNotEmpty())
        assertTrue(
            directPreview.overridesToApply
                .filter { it.operatorId == op1.id }
                .all { it.code == ShiftCode.PERM }
        )
        assertTrue(
            directPreview.overridesToApply
                .filter { it.operatorId == op2.id }
                .all { it.code == ShiftCode.M || it.code == ShiftCode.P }
        )

        // 3. Detect N -> M impossible rest conflict when op3 (Night Dec 8) takes op1's Morning on Dec 9
        val conflictPreview = ShiftEngine.buildBulkSwapPreview(
            config = config,
            operatorA = op1,
            operatorB = op3,
            startDate = start,
            endDate = end,
            involvedShiftCodes = setOf(ShiftCode.M),
            mode = ShiftEngine.BulkSwapMode.MUTUAL_SAME_DAYS,
        )
        assertTrue(conflictPreview.restConflicts.isNotEmpty())
        assertTrue(
            conflictPreview.restConflicts.any {
                it.operator.id == op3.id && it.prevDate == UtcDate(2026, 12, 8) && it.date == UtcDate(2026, 12, 9)
            }
        )
    }

    @Test
    fun multiJolly_defaultsAndOrdering_preservesRegularCycle() {
        val anchor = UtcDate(2026, 12, 1)
        val base = ShiftEngine.defaultConfig(anchor)
        val jollys = base.operators.filter { it.isJolly }
        assertEquals(2, jollys.size)
        assertEquals(listOf("Jolly 1", "Jolly 2"), jollys.map { it.name })
        assertTrue(jollys.all { it.enabled })

        // Dynamic Jolly 3 generation and ordering even if inserted out of order
        val jolly3 = ShiftEngine.nextJollyOperator(base.operators)
        assertEquals("Jolly 3", jolly3.name)
        assertTrue(jolly3.isJolly)
        assertTrue(jolly3.enabled)

        val extended = base.copy(
            operators = listOf(jolly3) + base.operators,
            overrides = listOf(
                ShiftOverride(dateISO = "2026-12-05", operatorId = jolly3.id, code = ShiftCode.EXTRA),
            ),
        )
        val grid = ShiftEngine.buildMonthlyGrid(extended, 2026, 12)
        // Regular 4 operators come first, followed by all Jollys
        assertFalse(grid.activeOperators.take(4).any { it.isJolly })
        assertTrue(grid.activeOperators.drop(4).all { it.isJolly })
        assertEquals(7, grid.activeOperators.size)
        assertEquals(8, grid.summaries.first { it.operator.id == jolly3.id }.totalHours)
        assertEquals(0, grid.summaries.first { it.operator.id == "jolly2" }.totalHours)
    }

    @Test
    fun twoShiftCoverage_durationCalculation_and24hIntervalUnion() {
        assertEquals(12, ShiftEngine.computeDurationHours("06:00", "18:00"))
        assertEquals(12, ShiftEngine.computeDurationHours("18:00", "06:00"))
        assertEquals(12, ShiftEngine.computeDurationHours("14:00", "02:00"))
        assertEquals(12, ShiftEngine.computeDurationHours("22:00", "10:00"))
        assertEquals(6, ShiftEngine.computeDurationHours("14:00", "20:00"))

        val anchor = UtcDate(2026, 12, 1)
        val base = ShiftEngine.defaultConfig(anchor)
        val activeOps = base.operators.filter { it.enabled }

        // 1. Standard 2-shift coverage: op1 = D12 (06:00-18:00), op2 = N12 (18:00-06:00), op3/op4 = FERIE/RIP
        val standardTwoShift = listOf(
            ShiftOverride("2026-12-01", "op1", ShiftCode.D12, customStart = "06:00", customEnd = "18:00", customHours = 12),
            ShiftOverride("2026-12-01", "op2", ShiftCode.N12, customStart = "18:00", customEnd = "06:00", customHours = 12),
            ShiftOverride("2026-12-01", "op3", ShiftCode.RIP),
            ShiftOverride("2026-12-01", "op4", ShiftCode.FERIE),
        )
        val covStandard = ShiftEngine.checkDailyCoverage(activeOps, "2026-12-01", base.anchorISO, standardTwoShift)
        assertTrue(covStandard.isComplete)
        assertTrue(covStandard.isTwoShiftMode)
        assertTrue(covStandard.uncoveredWindows.isEmpty())

        // 2. Shifted custom 2-shift coverage: 07:00-19:00 + 19:00-07:00
        val customTwoShift = listOf(
            ShiftOverride("2026-12-01", "op1", ShiftCode.D12, customStart = "07:00", customEnd = "19:00", customHours = 12),
            ShiftOverride("2026-12-01", "op2", ShiftCode.N12, customStart = "19:00", customEnd = "07:00", customHours = 12),
            ShiftOverride("2026-12-01", "op3", ShiftCode.RIP),
            ShiftOverride("2026-12-01", "op4", ShiftCode.MAL),
        )
        val covCustom = ShiftEngine.checkDailyCoverage(activeOps, "2026-12-01", base.anchorISO, customTwoShift)
        assertTrue(covCustom.isComplete)
        assertTrue(covCustom.isTwoShiftMode)

        // 3. Hybrid coverage: M (06:00-14:00) + P custom (14:00-06:00)
        val hybridTwoShift = listOf(
            ShiftOverride("2026-12-01", "op1", ShiftCode.M),
            ShiftOverride("2026-12-01", "op2", ShiftCode.P, customStart = "14:00", customEnd = "06:00", customHours = 16),
            ShiftOverride("2026-12-01", "op3", ShiftCode.RIP),
            ShiftOverride("2026-12-01", "op4", ShiftCode.FERIE),
        )
        val covHybrid = ShiftEngine.checkDailyCoverage(activeOps, "2026-12-01", base.anchorISO, hybridTwoShift)
        assertTrue(covHybrid.isComplete)
        assertTrue(covHybrid.isTwoShiftMode)

        // 4. Incomplete day gap: D12 (06:00-18:00) + N (22:00-06:00) -> 18:00-22:00 uncovered
        val gapped = listOf(
            ShiftOverride("2026-12-01", "op1", ShiftCode.D12, customStart = "06:00", customEnd = "18:00", customHours = 12),
            ShiftOverride("2026-12-01", "op2", ShiftCode.N),
            ShiftOverride("2026-12-01", "op3", ShiftCode.RIP),
            ShiftOverride("2026-12-01", "op4", ShiftCode.FERIE),
        )
        val covGap = ShiftEngine.checkDailyCoverage(activeOps, "2026-12-01", base.anchorISO, gapped)
        assertFalse(covGap.isComplete)
        assertTrue(covGap.uncoveredWindows.contains("18:00-22:00"))
    }

    @Test
    fun restValidation_enforces8HoursAcrossExtendedAndCustomShifts() {
        // N12 (18:00-06:00) -> D12 (06:00-18:00): 0h rest -> blocked
        assertNotNull(
            ShiftEngine.checkRestTransition(
                prevCode = ShiftCode.N12,
                prevCustomStart = "18:00",
                prevCustomEnd = "06:00",
                nextCode = ShiftCode.D12,
                nextCustomStart = "06:00",
                nextCustomEnd = "18:00",
            )
        )
        // Custom crossover 22:00-10:00 -> P 14:00-22:00: 4h rest (< 8h) -> blocked
        assertNotNull(
            ShiftEngine.checkRestTransition(
                prevCode = ShiftCode.P,
                prevCustomStart = "22:00",
                prevCustomEnd = "10:00",
                nextCode = ShiftCode.P,
                nextCustomStart = "14:00",
                nextCustomEnd = "22:00",
            )
        )
        // P (14:00-22:00) -> D12 (06:00-18:00): exactly 8h rest -> allowed
        assertNull(
            ShiftEngine.checkRestTransition(
                prevCode = ShiftCode.P,
                prevCustomStart = "14:00",
                prevCustomEnd = "22:00",
                nextCode = ShiftCode.D12,
                nextCustomStart = "06:00",
                nextCustomEnd = "18:00",
            )
        )

        val anchor = UtcDate(2026, 12, 1)
        val config = ShiftEngine.defaultConfig(anchor)
        val op1 = config.operators.first { it.id == "op1" }
        val op2 = config.operators.first { it.id == "op2" }
        // On Dec 4, op1 had N on Dec 3 (ending 06:00), so assigning D12 (06:00-18:00) flags a rest warning
        val plan = ShiftEngine.validateTwoShiftPlan(
            config = config,
            date = UtcDate(2026, 12, 4),
            dayOperator = op1,
            dayStart = "06:00",
            dayEnd = "18:00",
            nightOperator = op2,
            nightStart = "18:00",
            nightEnd = "06:00",
            note = "Sostituzione emergenza",
        )
        assertNull(plan.errorMessage)
        assertEquals(2, plan.overridesToApply.size)
        assertEquals(ShiftCode.D12, plan.overridesToApply[0].code)
        assertEquals(ShiftCode.N12, plan.overridesToApply[1].code)
        assertTrue(plan.is24hCovered)
        assertTrue(plan.restWarnings.isNotEmpty())
    }

    @Test
    fun extendedShifts_computeRealHoursInMonthlyGridCsvHtmlAndPdf() {
        val anchor = UtcDate(2026, 12, 1)
        val base = ShiftEngine.defaultConfig(anchor)
        val op1 = base.operators.first { it.id == "op1" }
        val jolly = base.operators.first { it.id == "jolly" }

        val overrides = listOf(
            // Dec 6 is P for op1 -> replace with D12 (12h instead of 8h)
            ShiftOverride(
                dateISO = "2026-12-06",
                operatorId = op1.id,
                code = ShiftCode.D12,
                customStart = "06:00",
                customEnd = "18:00",
                customHours = 12,
                note = "Copertura 2 turni",
            ),
            // Dec 7 is PERM for op1 -> replace with N12 (12h); Dec 8 is RIP so rest is preserved
            ShiftOverride(
                dateISO = "2026-12-07",
                operatorId = op1.id,
                code = ShiftCode.N12,
                customStart = "18:00",
                customEnd = "06:00",
                customHours = 12,
                note = "Notte 12h",
            ),
            // Jolly works custom EXTRA 14:00-20:00 (6h)
            ShiftOverride(
                dateISO = "2026-12-10",
                operatorId = jolly.id,
                code = ShiftCode.EXTRA,
                customStart = "14:00",
                customEnd = "20:00",
                customHours = 6,
                note = "Supporto pomeridiano",
            ),
        )
        val config = base.copy(overrides = overrides)
        val grid = ShiftEngine.buildMonthlyGrid(config, 2026, 12)
        val op1Summary = grid.summaries.first { it.operator.id == op1.id }
        val jollySummary = grid.summaries.first { it.operator.id == jolly.id }

        assertEquals(1, op1Summary.d12Count)
        assertEquals(1, op1Summary.n12Count)
        assertEquals(1, jollySummary.extraCount)
        assertEquals(6, jollySummary.extraHours)
        assertEquals(6, jollySummary.totalHours)

        val expectedOp1Hours =
            op1Summary.morningHours + op1Summary.afternoonHours + op1Summary.nightHours + op1Summary.extraHours
        assertEquals(expectedOp1Hours, op1Summary.totalHours)
        assertEquals((op1Summary.morningCount - 1) * 8 + 12, op1Summary.morningHours)
        assertEquals((op1Summary.nightCount - 1) * 8 + 12, op1Summary.nightHours)

        val opReport = com.example.export.ExportUtils.buildOperatorPdfReportData(
            year = 2026,
            month = 12,
            operator = op1,
            anchorISO = config.anchorISO,
            overrides = overrides,
        )
        assertEquals(op1Summary.totalHours, opReport.summary.totalHours)
        assertEquals(op1Summary.morningHours, opReport.morningHours)
        assertEquals(op1Summary.nightHours, opReport.nightHours)
        assertEquals("06:00-18:00 (12h)", opReport.rows[5].timeRangeText)
        assertEquals("18:00-06:00 (12h)", opReport.rows[6].timeRangeText)

        val teamReport = com.example.export.ExportUtils.buildTeamPdfReportData(
            year = 2026,
            month = 12,
            operators = grid.activeOperators,
            anchorISO = config.anchorISO,
            overrides = overrides,
        )
        assertEquals(
            teamReport.rows.sumOf { it.totalHours },
            teamReport.totals.totalHours,
        )
        assertEquals(
            6,
            teamReport.rows.first { it.operator.id == jolly.id }.totalHours,
        )

        val html = com.example.export.ExportUtils.buildMonthPrintHTML(
            year = 2026,
            month = 12,
            operators = grid.activeOperators,
            anchorISO = config.anchorISO,
            overrides = overrides,
        )
        assertTrue(html.contains("border:3px double"))
        assertTrue(html.contains("D12*"))
        assertTrue(html.contains("N12*"))
    }
}



