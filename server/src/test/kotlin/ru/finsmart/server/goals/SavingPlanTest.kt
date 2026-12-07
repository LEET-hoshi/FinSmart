package ru.finsmart.server.goals

import java.time.LocalDate
import kotlin.test.*

class SavingPlanTest {
    private val today = LocalDate.of(2026,1,31)
    private val deadline = today.plusMonths(9)
    private val profile = BudgetProfile("variable","under18","48000","43000","2000")
    private fun plan(p: BudgetProfile = profile, due: LocalDate? = deadline, saved: String = "15000") =
        calculatePlan("60000".toBigDecimal(),saved.toBigDecimal(),due,today,p)

    @Test fun plannedAndAffordableContributionsAreDifferent() {
        val result = plan()
        assertEquals("5000.00",result.needed)
        assertEquals("3000.00",result.available)
        assertEquals(15L,result.monthsAtAvailable)
        assertEquals("shortfall",result.status)
        assertEquals("on_track",plan(profile.copy(incomeType="regular",income="50000")).status)
        assertEquals(result.available,plan(profile.copy(ageGroup=null)).available)
    }
    @Test fun quickStartAndMissingInputs() {
        assertEquals("no_budget",plan(BudgetProfile()).status)
        assertEquals("5000.00",plan(BudgetProfile()).needed)
        assertNull(plan(BudgetProfile()).available)
        assertNull(plan(due=null).needed)
        assertEquals("expired",plan(due=today.minusDays(1)).status)
        assertNull(plan(profile.copy(income="0")).monthsAtAvailable)
        assertEquals("complete",plan(saved="61000").status)
        assertEquals("22500.00",plan(due=today.plusMonths(2)).needed)
    }
}
