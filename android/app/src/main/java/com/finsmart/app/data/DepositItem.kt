package com.finsmart.app.data

data class DepositBounds(val min: Double, val max: Double?)
data class DepositItem(
    val sourceId: String, val title: String, val bank: String, val currency: String,
    val amount: DepositBounds, val termDays: DepositBounds, val ratePercent: DepositBounds,
    val effectiveRatePercent: Double?, val url: String, val checkedAt: String
)
