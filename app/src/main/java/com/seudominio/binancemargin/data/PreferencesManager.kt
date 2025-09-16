package com.seudominio.binancemargin.data

import android.content.Context
import android.content.SharedPreferences
import com.seudominio.binancemargin.data.Constants.PrefsKeys

class PreferencesManager(context: Context) {
    val prefs: SharedPreferences = context.getSharedPreferences("binance_margin_prefs", Context.MODE_PRIVATE)

    // Cache management
    fun saveMarginData(value: Float, timestamp: Long) {
        val previousValue = getLastMarginValue()
        prefs.edit()
            .putFloat(PrefsKeys.LAST_MARGIN_VALUE, value)
            .putLong(PrefsKeys.LAST_UPDATE_TIMESTAMP, timestamp)
            .putFloat(PrefsKeys.PREVIOUS_MARGIN_VALUE, previousValue)
            .apply()
    }

    fun getLastMarginValue(): Float = prefs.getFloat(PrefsKeys.LAST_MARGIN_VALUE, 0f)

    fun getLastUpdateTimestamp(): Long = prefs.getLong(PrefsKeys.LAST_UPDATE_TIMESTAMP, 0L)

    fun getPreviousMarginValue(): Float = prefs.getFloat(PrefsKeys.PREVIOUS_MARGIN_VALUE, 0f)

    fun isDataStale(maxAgeMinutes: Int = Constants.MAX_DATA_AGE_MINUTES): Boolean {
        val lastUpdate = getLastUpdateTimestamp()
        val now = System.currentTimeMillis()
        val ageMinutes = (now - lastUpdate) / (60 * 1000)
        return ageMinutes > maxAgeMinutes
    }

    fun getDataAgeMinutes(): Int {
        val lastUpdate = getLastUpdateTimestamp()
        val now = System.currentTimeMillis()
        return ((now - lastUpdate) / (60 * 1000)).toInt()
    }

    // Threshold configuration
    fun getSafeThreshold(): Float = prefs.getFloat(PrefsKeys.SAFE_THRESHOLD, Constants.RiskThresholds.SAFE_LEVEL)
    fun getModerateThreshold(): Float = prefs.getFloat(PrefsKeys.MODERATE_THRESHOLD, Constants.RiskThresholds.MODERATE_LEVEL)
    fun getHighThreshold(): Float = prefs.getFloat(PrefsKeys.HIGH_THRESHOLD, Constants.RiskThresholds.HIGH_LEVEL)
    fun getCriticalThreshold(): Float = prefs.getFloat(PrefsKeys.CRITICAL_THRESHOLD, Constants.RiskThresholds.CRITICAL_LEVEL)

    fun setSafeThreshold(value: Float) = prefs.edit().putFloat(PrefsKeys.SAFE_THRESHOLD, value).apply()
    fun setModerateThreshold(value: Float) = prefs.edit().putFloat(PrefsKeys.MODERATE_THRESHOLD, value).apply()
    fun setHighThreshold(value: Float) = prefs.edit().putFloat(PrefsKeys.HIGH_THRESHOLD, value).apply()
    fun setCriticalThreshold(value: Float) = prefs.edit().putFloat(PrefsKeys.CRITICAL_THRESHOLD, value).apply()

    // API Keys (secure storage should be implemented in production)
    fun getApiKey(): String = prefs.getString(PrefsKeys.API_KEY, Constants.DEFAULT_API_KEY) ?: Constants.DEFAULT_API_KEY
    fun getSecretKey(): String = prefs.getString(PrefsKeys.SECRET_KEY, Constants.DEFAULT_SECRET_KEY) ?: Constants.DEFAULT_SECRET_KEY

    fun setApiKey(key: String) = prefs.edit().putString(PrefsKeys.API_KEY, key).apply()
    fun setSecretKey(key: String) = prefs.edit().putString(PrefsKeys.SECRET_KEY, key).apply()

    // Graph and History Configuration
    fun getGraphMode(): String = prefs.getString("graph_mode", "24h") ?: "24h"
    fun setGraphMode(mode: String) = prefs.edit().putString("graph_mode", mode).apply()

    fun isGraphAnimationEnabled(): Boolean = prefs.getBoolean("graph_animation", true)
    fun setGraphAnimationEnabled(enabled: Boolean) = prefs.edit().putBoolean("graph_animation", enabled).apply()

    fun getGraphDensity(): Int = prefs.getInt("graph_density", 24) // Pontos por período
    fun setGraphDensity(density: Int) = prefs.edit().putInt("graph_density", density).apply()

    fun isAutoUpdateEnabled(): Boolean = prefs.getBoolean("auto_update", true)
    fun setAutoUpdateEnabled(enabled: Boolean) = prefs.edit().putBoolean("auto_update", enabled).apply()

    fun getUpdateIntervalMinutes(): Int = prefs.getInt("update_interval", 1)
    fun setUpdateIntervalMinutes(interval: Int) = prefs.edit().putInt("update_interval", interval).apply()

    fun getNotificationThreshold(): Float = prefs.getFloat("notification_threshold", 1.3f)
    fun setNotificationThreshold(threshold: Float) = prefs.edit().putFloat("notification_threshold", threshold).apply()

    // Cache Management for Graphics
    fun getLastGraphCacheTime(): Long = prefs.getLong("last_graph_cache", 0L)
    fun setLastGraphCacheTime(time: Long) = prefs.edit().putLong("last_graph_cache", time).apply()

    fun getGraphCacheKey(): String = prefs.getString("graph_cache_key", "") ?: ""
    fun setGraphCacheKey(key: String) = prefs.edit().putString("graph_cache_key", key).apply()

    fun shouldUpdateGraphCache(): Boolean {
        val lastCache = getLastGraphCacheTime()
        val now = System.currentTimeMillis()
        val cacheAge = (now - lastCache) / (60 * 1000) // em minutos
        return cacheAge >= getUpdateIntervalMinutes()
    }

    // Helper methods
    fun hasCachedData(): Boolean = getLastMarginValue() > 0f && getLastUpdateTimestamp() > 0L

    fun getTrend(): String {
        val current = getLastMarginValue()
        val previous = getPreviousMarginValue()

        if (previous <= 0f) return Constants.TREND_STABLE

        val difference = current - previous
        return when {
            difference > Constants.TREND_THRESHOLD -> Constants.TREND_UP
            difference < -Constants.TREND_THRESHOLD -> Constants.TREND_DOWN
            else -> Constants.TREND_STABLE
        }
    }

    fun getTrendWithStrength(): Pair<String, Float> {
        val current = getLastMarginValue()
        val previous = getPreviousMarginValue()

        if (previous <= 0f) return Pair(Constants.TREND_STABLE, 0f)

        val difference = current - previous
        val percentChange = kotlin.math.abs(difference / previous)

        val direction = when {
            difference > Constants.TREND_THRESHOLD -> Constants.TREND_UP
            difference < -Constants.TREND_THRESHOLD -> Constants.TREND_DOWN
            else -> Constants.TREND_STABLE
        }

        val strength = (percentChange * 2f).coerceIn(0f, 1f)
        return Pair(direction, strength)
    }

    fun getDecimalPlaces(value: Float): Int {
        return when {
            value >= Constants.SAFE_PRECISION_THRESHOLD -> Constants.SAFE_DECIMAL_PLACES        // >= 1.5: 2 casas
            value >= Constants.MODERATE_PRECISION_THRESHOLD -> Constants.MODERATE_DECIMAL_PLACES // >= 1.3: 3 casas
            value > 0f -> Constants.HIGH_PRECISION_DECIMAL_PLACES                               // < 1.3: 4 casas
            else -> Constants.SAFE_DECIMAL_PLACES // Erro ou valor inválido
        }
    }

    @Deprecated("Use getDecimalPlaces() instead")
    fun shouldUseHighPrecision(value: Float): Boolean {
        return value < Constants.MODERATE_PRECISION_THRESHOLD && value > 0f
    }

    fun formatValue(value: Float): String {
        val decimalPlaces = getDecimalPlaces(value)
        return String.format("%.${decimalPlaces}f", value)
    }

    fun formatValueWithTrend(value: Float): String {
        val formattedValue = formatValue(value)
        val trend = getTrend()
        return "$formattedValue $trend"
    }

    fun getRiskLevelText(value: Float): String {
        return when {
            value >= getSafeThreshold() -> "Seguro"
            value >= getModerateThreshold() -> "Moderado"
            value >= getHighThreshold() -> "Alto"
            value >= getCriticalThreshold() -> "Muito Alto"
            value == 0.0f -> "Erro"
            else -> "LIQUIDAÇÃO!"
        }
    }

    fun getRiskLevelColor(value: Float): Int {
        return when {
            value >= getSafeThreshold() -> android.graphics.Color.parseColor("#4CAF50")
            value >= getModerateThreshold() -> android.graphics.Color.parseColor("#FFC107")
            value >= getHighThreshold() -> android.graphics.Color.parseColor("#FF9800")
            value >= getCriticalThreshold() -> android.graphics.Color.parseColor("#F44336")
            value == 0.0f -> android.graphics.Color.GRAY
            else -> android.graphics.Color.parseColor("#D32F2F")
        }
    }

    fun getDataFreshnessDescription(): String {
        val ageMinutes = getDataAgeMinutes()
        return when {
            ageMinutes <= 2 -> "Dados atuais"
            ageMinutes <= 10 -> "Dados recentes"
            ageMinutes <= 30 -> "Dados de ${ageMinutes}min"
            ageMinutes <= 120 -> "Dados de ${ageMinutes / 60}h"
            else -> "Dados antigos"
        }
    }

    fun clearCache() {
        prefs.edit()
            .remove(PrefsKeys.LAST_MARGIN_VALUE)
            .remove(PrefsKeys.LAST_UPDATE_TIMESTAMP)
            .remove(PrefsKeys.PREVIOUS_MARGIN_VALUE)
            .apply()
    }

    // Force cache invalidation for debugging/forced updates
    fun isCacheExpired(): Boolean {
        return getDataAgeMinutes() >= Constants.CACHE_VALIDITY_MINUTES
    }

    fun forceDataRefresh() {
        // Mark timestamp as very old to force refresh
        prefs.edit()
            .putLong(PrefsKeys.LAST_UPDATE_TIMESTAMP, System.currentTimeMillis() - (Constants.CACHE_VALIDITY_MINUTES * 60 * 1000L) - 1000L)
            .apply()
    }
}