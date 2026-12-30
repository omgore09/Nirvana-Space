package com.omgore.nirvanaspace.domain.usecase

enum class BatteryHealthTier {
    CRITICAL,
    LOW,
    MODERATE,
    GOOD,
    UNKNOWN
}

object BatteryHealthEvaluator {

    fun sanitizePercent(raw: Int?): Int? {
        if (raw == null || raw < 0 || raw > 100) return null
        return raw
    }

    fun evaluate(percent: Int?): BatteryHealthTier {
        val valid = sanitizePercent(percent) ?: return BatteryHealthTier.UNKNOWN
        return when {
            valid <= 15 -> BatteryHealthTier.CRITICAL
            valid <= 30 -> BatteryHealthTier.LOW
            valid <= 60 -> BatteryHealthTier.MODERATE
            else -> BatteryHealthTier.GOOD
        }
    }

    fun formatLabel(percent: Int?, unavailableText: String = "Unavailable"): String {
        val valid = sanitizePercent(percent) ?: return unavailableText
        return "$valid%"
    }
}
