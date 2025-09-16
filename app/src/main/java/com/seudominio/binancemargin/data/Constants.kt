package com.seudominio.binancemargin.data

object Constants {
    // API Configuration
    const val BASE_URL = "https://api.binance.com"
    const val MARGIN_ENDPOINT = "/sapi/v1/margin/account"
    const val RECV_WINDOW = 60000L
    const val API_TIMEOUT_SECONDS = 10L
    const val MAX_RETRY_ATTEMPTS = 3
    const val RETRY_DELAY_MS = 1000L

    // Risk Thresholds (default values)
    object RiskThresholds {
        const val SAFE_LEVEL = 2.0f
        const val MODERATE_LEVEL = 1.5f
        const val HIGH_LEVEL = 1.25f
        const val CRITICAL_LEVEL = 1.1f
        const val LIQUIDATION_LEVEL = 1.0f
    }

    // Complication Configuration - Sincronizado com MarginDataManager
    const val UPDATE_INTERVAL_SECONDS = 60   // 1 minuto para sincronização total
    const val CACHE_VALIDITY_MINUTES = 1     // Compatibilidade com MarginDataManager (90s)
    // Thresholds para precisão decimal
    const val SAFE_PRECISION_THRESHOLD = 1.5f     // >= 1.5: 2 casas
    const val MODERATE_PRECISION_THRESHOLD = 1.3f // >= 1.3: 3 casas
    // < 1.3: 4 casas (alta precisão)

    // SharedPreferences Keys
    object PrefsKeys {
        const val LAST_MARGIN_VALUE = "last_margin_value"
        const val LAST_UPDATE_TIMESTAMP = "last_update_timestamp"
        const val PREVIOUS_MARGIN_VALUE = "previous_margin_value"
        const val SAFE_THRESHOLD = "safe_threshold"
        const val MODERATE_THRESHOLD = "moderate_threshold"
        const val HIGH_THRESHOLD = "high_threshold"
        const val CRITICAL_THRESHOLD = "critical_threshold"
        const val API_KEY = "api_key"
        const val SECRET_KEY = "secret_key"
    }

    // Display Configuration - Precisão baseada no risco
    const val SAFE_DECIMAL_PLACES = 2        // >= 1.5: 2 casas
    const val MODERATE_DECIMAL_PLACES = 3    // >= 1.3: 3 casas
    const val HIGH_PRECISION_DECIMAL_PLACES = 4  // < 1.3: 4 casas
    const val MAX_DATA_AGE_MINUTES = 15

    // Trend indicators
    const val TREND_UP = "↗️"
    const val TREND_DOWN = "↘️"
    const val TREND_STABLE = "→"
    const val TREND_THRESHOLD = 0.01f // Minimum change to consider as trend

    // Default API Keys (for testing - should be moved to secure storage in production)
    const val DEFAULT_API_KEY = "YOUR_BINANCE_API_KEY_HERE"
    const val DEFAULT_SECRET_KEY = "YOUR_BINANCE_SECRET_KEY_HERE"
}