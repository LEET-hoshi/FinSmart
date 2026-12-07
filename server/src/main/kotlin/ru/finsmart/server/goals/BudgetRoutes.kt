package ru.finsmart.server.goals

import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable
import ru.finsmart.server.auth.userId
import ru.finsmart.server.common.*
import java.math.BigDecimal
import java.math.RoundingMode
import java.sql.Connection
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.UUID
import javax.sql.DataSource

@Serializable
data class BudgetProfile(val incomeType: String? = null, val ageGroup: String? = null,
    val income: String? = null, val expenses: String? = null, val reserve: String? = null)

@Serializable
data class BudgetMonth(val month: String, val inflow: String, val outflow: String)

@Serializable
data class BudgetResponse(val profile: BudgetProfile, val months: List<BudgetMonth>, val editable: Boolean)

@Serializable
data class SavingPlan(val remaining: String, val needed: String?, val available: String?,
    val monthsAtAvailable: Long?, val status: String, val incomeType: String?, val ageGroup: String?)

internal fun calculatePlan(target: BigDecimal, saved: BigDecimal, deadline: LocalDate?, today: LocalDate,
    profile: BudgetProfile): SavingPlan {
    val remaining = (target - saved).max(BigDecimal.ZERO)
    val available = if (profile.income != null && profile.expenses != null)
        (BigDecimal(profile.income) - BigDecimal(profile.expenses) - BigDecimal(profile.reserve ?: "0")).max(BigDecimal.ZERO)
        else null
    // First contribution in one month; a closer deadline still needs one contribution.
    val periods = deadline?.takeIf { !it.isBefore(today) }?.let {
        val calendarMonths = ChronoUnit.MONTHS.between(YearMonth.from(today), YearMonth.from(it))
        (calendarMonths - if (today.plusMonths(calendarMonths).isAfter(it)) 1 else 0).coerceAtLeast(1)
    }
    val needed = periods?.let { remaining.divide(it.toBigDecimal(), 2, RoundingMode.CEILING) }
    val months = available?.takeIf { it.signum() > 0 }?.let { remaining.divide(it, 0, RoundingMode.CEILING).longValueExact() }
    val status = when {
        remaining.signum() == 0 -> "complete"
        deadline == null -> "no_deadline"
        periods == null -> "expired"
        available == null -> "no_budget"
        available.signum() == 0 -> "no_surplus"
        available < needed -> "shortfall"
        else -> "on_track"
    }
    return SavingPlan(remaining.toMoneyString(), needed?.toMoneyString(), available?.toMoneyString(), months,
        status, profile.incomeType, profile.ageGroup)
}

private fun Connection.profile(id: UUID): BudgetProfile =
    prepareStatement("SELECT income_type,age_group,income,expenses,reserve FROM budget_profiles WHERE user_id=?").use {
        it.setObject(1,id)
        it.executeQuery().use { r -> if (r.next()) BudgetProfile(r.getString(1),r.getString(2),
            r.getBigDecimal(3)?.toMoneyString(),r.getBigDecimal(4)?.toMoneyString(),r.getBigDecimal(5)?.toMoneyString()) else BudgetProfile() }
    }

private fun Connection.editable(id: UUID, demo: DemoAccountConfig): Boolean {
    if (!demo.enabled) return true
    return prepareStatement("SELECT lower(email) <> ? FROM users WHERE id=?").use {
        it.setString(1,demo.email.trim().lowercase()); it.setObject(2,id)
        it.executeQuery().use { r -> r.next() && r.getBoolean(1) }
    }
}

fun Route.budgetRoutes(ds: DataSource, demo: DemoAccountConfig) {
    get("/profile/budget") {
        val id = call.userId()
        val end = YearMonth.now(BUSINESS_ZONE).atDay(1)
        call.respond(ds.transaction { c ->
            val months = c.prepareStatement("""
                SELECT to_char(operation_date,'YYYY-MM') AS month,
                  coalesce(sum(amount) FILTER (WHERE amount>0),0),
                  coalesce(sum(-amount) FILTER (WHERE amount<0),0)
                FROM transactions WHERE user_id=? AND deleted_at IS NULL AND NOT is_internal_transfer
                  AND operation_date>=? AND operation_date<? GROUP BY 1 ORDER BY 1 DESC
            """.trimIndent()).use {
                it.setObject(1,id); it.setObject(2,end.minusMonths(3)); it.setObject(3,end)
                it.executeQuery().use { r -> r.mapAll { BudgetMonth(it.getString(1),
                    it.getBigDecimal(2).toMoneyString(),it.getBigDecimal(3).toMoneyString()) } }
            }
            BudgetResponse(c.profile(id), months, c.editable(id,demo))
        })
    }
    put("/profile/budget") {
        val id = call.userId()
        val data = call.receive<BudgetProfile>()
        if (data.ageGroup !in listOf(null,"under18","adult") || data.incomeType !in listOf(null,"regular","variable"))
            throw validationError("profile","Неизвестный вариант анкеты")
        fun money(value: String?, field: String) = value?.let { parseMoneyInput(it,field).also { n ->
            if (n.signum()<0) throw validationError(field,"Введите сумму от нуля")
        } }
        ds.transaction { c ->
            if (!c.editable(id,demo)) throw ApiException(HttpStatusCode.Forbidden,"shared_demo","Для личной анкеты войдите в свой аккаунт")
            c.prepareStatement("""
                INSERT INTO budget_profiles(user_id,income_type,age_group,income,expenses,reserve) VALUES (?,?,?,?,?,?)
                ON CONFLICT(user_id) DO UPDATE SET income_type=excluded.income_type,age_group=excluded.age_group,
                  income=excluded.income,expenses=excluded.expenses,reserve=excluded.reserve
            """.trimIndent()).use {
                it.setObject(1,id); it.setString(2,data.incomeType); it.setString(3,data.ageGroup)
                it.setBigDecimal(4,money(data.income,"income")); it.setBigDecimal(5,money(data.expenses,"expenses"))
                it.setBigDecimal(6,money(data.reserve,"reserve")); it.executeUpdate()
            }
        }
        call.respond(HttpStatusCode.NoContent)
    }
    get("/goals/{id}/plan") {
        val user = call.userId()
        val id = runCatching { UUID.fromString(call.parameters["id"]) }.getOrElse { throw notFound() }
        call.respond(ds.transaction { c ->
            val goal = c.lockGoal(user,id) ?: throw notFound()
            if (goal.type != TYPE_SAVING) throw validationError("type","План доступен для накоплений")
            calculatePlan(goal.target,goal.current,goal.deadline,LocalDate.now(BUSINESS_ZONE),c.profile(user))
        })
    }
}
