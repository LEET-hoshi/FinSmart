package ru.finsmart.server.recommendations

import ru.finsmart.server.analytics.AnalyticsService
import ru.finsmart.server.common.transaction
import java.math.BigDecimal
import java.time.YearMonth
import java.util.UUID
import javax.sql.DataSource

class RecommendationService(
    private val analyticsService: AnalyticsService,
    private val goalProgressService: GoalProgressService,
    private val provider: RecommendationProvider,
) {
    suspend fun recommendation(
        userId: UUID,
        month: YearMonth
    ): RecommendationResponse {
        val analytics = analyticsService.summary(userId, month)

        val input = RecommendationInput(
            totalExpense = analytics.totalExpense,
            previousTotalExpense = analytics.previousTotalExpense,
            changePercent = analytics.changePercent,
            topCategory = analytics.topCategory,
            goalProgressPercent = goalProgressService.forMonth(userId, month),
            categories = analytics.categories.map {
                CategoryChange(it.category, BigDecimal(it.amount).subtract(BigDecimal(it.previousAmount)))
            },
        )

        return provider.recommend(input)
    }
}

/**
 * Supplies one concise saving-goal signal to a provider. It uses only stored amounts
 * of saving goals, never spending limits, transactions or CSV text.
 */
class GoalProgressService(
    private val dataSource: DataSource,
) {
    suspend fun forMonth(userId: UUID, month: YearMonth): Double? {
        val goals = dataSource.transaction { connection ->
            connection.prepareStatement(
                "SELECT target_amount, current_amount FROM goals " +
                    "WHERE user_id = ? AND type = 'saving' AND deleted_at IS NULL",
            ).use { statement ->
                statement.setObject(1, userId)
                statement.executeQuery().use { result ->
                    buildList {
                        while (result.next()) {
                            val target = result.getBigDecimal("target_amount")
                            val current = result.getBigDecimal("current_amount")
                            add(current.multiply(BigDecimal(100)).divide(target, 1, java.math.RoundingMode.HALF_UP).toDouble().coerceAtMost(100.0))
                        }
                    }
                }
            }
        }
        // The goal closest to completion is the clearest single progress signal for one card.
        return goals.maxOrNull()
    }
}
