package com.seudominio.binancemargin.services

import android.content.Context
import android.graphics.Color
import android.util.Log
import androidx.wear.watchface.complications.data.*
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.seudominio.binancemargin.R
import com.seudominio.binancemargin.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MarginLevelComplicationService : SuspendingComplicationDataSourceService() {

    private val tag = "MarginComplicationService"
    private lateinit var dataManager: com.seudominio.binancemargin.data.MarginDataManager
    private lateinit var prefsManager: PreferencesManager

    override fun onCreate() {
        super.onCreate()
        dataManager = com.seudominio.binancemargin.data.MarginDataManager.getInstance(this)
        prefsManager = PreferencesManager(this)

        // Registrar para updates automáticos
        dataManager.registerComplication("MarginLevelComplication", MarginLevelComplicationService::class.java)

        Log.d(tag, "MarginLevelComplicationService created with centralized data manager")
    }

    // Classe auxiliar para guardar o status completo
    data class MarginStatus(
        val text: String,
        val color: Int,
        val riskLevel: RiskLevel
    )

    enum class RiskLevel {
        SAFE, MODERATE, HIGH, CRITICAL, LIQUIDATION, ERROR, LOADING
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        Log.d(tag, "Getting preview data for type: $type")
        // Preview showing moderate risk scenario with trend
        return createComplicationData(
            marginData = MarginData(value = 1.85f, timestamp = System.currentTimeMillis()),
            complicationType = type,
            context = this,
            trend = Constants.TREND_UP,
            isPreview = true
        )
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        return withContext(Dispatchers.IO) {
            try {
                Log.d(tag, "=== COMPLICATION REQUEST START ===")
                Log.d(tag, "Request type: ${request.complicationType}")
                Log.d(tag, "Cache age: ${prefsManager.getDataAgeMinutes()}min")
                Log.d(tag, "Cache expired: ${prefsManager.isCacheExpired()}")
                Log.d(tag, "Has cached data: ${prefsManager.hasCachedData()}")

                // Usar dados do gerenciador centralizado
                val currentData = dataManager.getCurrentData()

                when {
                    currentData != null && currentData.marginData.value > 0f -> {
                        Log.d(tag, "✅ SUCCESS: margin=${currentData.marginData.value}, trend=${currentData.trend}")
                        createComplicationData(
                            currentData.marginData,
                            request.complicationType,
                            this@MarginLevelComplicationService,
                            currentData.trend
                        )
                    }
                    currentData?.error != null -> {
                        Log.w(tag, "❌ FAILED: ${currentData.error}")
                        createErrorComplicationData(request.complicationType, this@MarginLevelComplicationService, currentData.error)
                    }
                    else -> {
                        Log.w(tag, "⏳ No data available, triggering refresh...")
                        dataManager.refreshData()
                        createErrorComplicationData(request.complicationType, this@MarginLevelComplicationService, "Carregando...")
                    }
                }
            } catch (e: Exception) {
                Log.e(tag, "💥 EXCEPTION in onComplicationRequest", e)
                createErrorComplicationData(request.complicationType, this@MarginLevelComplicationService, "Erro interno")
            } finally {
                Log.d(tag, "=== COMPLICATION REQUEST END ===")
            }
        }
    }

    // --- FUNÇÃO PRINCIPAL DE LÓGICA E ESTILO ---
    private fun createComplicationData(
        marginData: MarginData,
        complicationType: ComplicationType,
        context: Context,
        trend: String = "",
        isPreview: Boolean = false
    ): ComplicationData? {

        val marginValue = marginData.value
        val status = getMarginStatus(marginValue, context)

        // Format value with appropriate precision
        val formattedValue = prefsManager.formatValue(marginValue)
        val trendIndicator = if (trend.isNotEmpty() && !isPreview) " $trend" else ""

        // Create different text components based on context
        val shortText = "$formattedValue$trendIndicator"
        val longText = "$formattedValue$trendIndicator ${status.text}"
        val titleText = status.text

        // Add data age indicator for cached data
        val dataAge = if (marginData.isFromCache && marginData.dataAgeMinutes > 0) {
            " (${marginData.dataAgeMinutes}min)"
        } else ""

        val fullDescription = "Margem: $longText$dataAge"

        return when (complicationType) {
            // --- RANGED_VALUE: Ideal para slot central retangular ---
            ComplicationType.RANGED_VALUE -> {
                val progressValue = calculateProgressValue(marginValue)
                RangedValueComplicationData.Builder(
                    value = progressValue,
                    min = 0f,
                    max = 100f,
                    contentDescription = PlainComplicationText.Builder(fullDescription).build()
                )
                    .setText(PlainComplicationText.Builder(shortText).build())
                    .setTitle(PlainComplicationText.Builder("$titleText$trendIndicator").build())
                    .setColorRamp(ColorRamp(intArrayOf(status.color), false))
                    .setTapAction(com.seudominio.binancemargin.UpdateComplicationActivity.createPendingIntent(context))
                    .build()
            }

            // --- SHORT_TEXT: Ideal para slots redondos pequenos ---
            ComplicationType.SHORT_TEXT -> {
                ShortTextComplicationData.Builder(
                    text = PlainComplicationText.Builder(shortText).build(),
                    contentDescription = PlainComplicationText.Builder(fullDescription).build()
                )
                    .setTitle(PlainComplicationText.Builder(titleText).build())
                    .setTapAction(com.seudominio.binancemargin.UpdateComplicationActivity.createPendingIntent(context))
                    .build()
            }

            // --- LONG_TEXT: Slot central com mais informações ---
            ComplicationType.LONG_TEXT -> {
                val detailedText = if (marginData.isFromCache) {
                    "Margem: $shortText$trendIndicator\n${status.text}$dataAge"
                } else {
                    "Margem: $shortText$trendIndicator\n${status.text}"
                }

                LongTextComplicationData.Builder(
                    text = PlainComplicationText.Builder(detailedText).build(),
                    contentDescription = PlainComplicationText.Builder(fullDescription).build()
                )
                    .setTitle(PlainComplicationText.Builder("Binance").build())
                    .setTapAction(com.seudominio.binancemargin.UpdateComplicationActivity.createPendingIntent(context))
                    .build()
            }

            // --- GOAL_PROGRESS: Para barras curvas laterais ---
            ComplicationType.GOAL_PROGRESS -> {
                val progress = calculateGoalProgress(marginValue)
                val target = prefsManager.getSafeThreshold()

                GoalProgressComplicationData.Builder(
                    value = progress,
                    targetValue = 100f,
                    contentDescription = PlainComplicationText.Builder(fullDescription).build()
                )
                    .setText(PlainComplicationText.Builder(shortText).build())
                    .setTitle(PlainComplicationText.Builder("→ ${prefsManager.formatValue(target)}").build())
                    .setColorRamp(ColorRamp(intArrayOf(status.color), false))
                    .setTapAction(com.seudominio.binancemargin.UpdateComplicationActivity.createPendingIntent(context))
                    .build()
            }

            // --- SMALL_IMAGE: Temporariamente removido devido a problemas de compatibilidade ---
            // ComplicationType.SMALL_IMAGE -> { ... }

            // --- WEIGHTED_ELEMENTS: Temporariamente removido devido a problemas de compatibilidade ---
            // ComplicationType.WEIGHTED_ELEMENTS -> { ... }

            else -> {
                Log.w(tag, "Unsupported complication type: $complicationType")
                null
            }
        }
    }

    private fun createErrorComplicationData(
        complicationType: ComplicationType,
        context: Context,
        error: String?
    ): ComplicationData? {
        val errorStatus = MarginStatus("Erro", Color.GRAY, RiskLevel.ERROR)
        val errorText = error?.take(10) ?: "Erro"

        return when (complicationType) {
            ComplicationType.SHORT_TEXT -> {
                ShortTextComplicationData.Builder(
                    text = PlainComplicationText.Builder(errorText).build(),
                    contentDescription = PlainComplicationText.Builder("Erro na API: $error").build()
                ).build()
            }
            ComplicationType.LONG_TEXT -> {
                LongTextComplicationData.Builder(
                    text = PlainComplicationText.Builder("Erro API\n$errorText").build(),
                    contentDescription = PlainComplicationText.Builder("Erro na API: $error").build()
                ).build()
            }
            ComplicationType.RANGED_VALUE -> {
                RangedValueComplicationData.Builder(
                    value = 0f,
                    min = 0f,
                    max = 100f,
                    contentDescription = PlainComplicationText.Builder("Erro na API: $error").build()
                )
                    .setText(PlainComplicationText.Builder(errorText).build())
                    .setTitle(PlainComplicationText.Builder("Erro").build())
                    .setColorRamp(ColorRamp(intArrayOf(Color.GRAY), false))
                    .build()
            }
            else -> null
        }
    }

    // --- FUNÇÕES AUXILIARES ---

    private fun getMarginStatus(value: Float, context: Context): MarginStatus {
        val safeThreshold = prefsManager.getSafeThreshold()
        val moderateThreshold = prefsManager.getModerateThreshold()
        val highThreshold = prefsManager.getHighThreshold()
        val criticalThreshold = prefsManager.getCriticalThreshold()

        return when {
            value >= safeThreshold -> MarginStatus(
                text = context.getString(R.string.status_safe),
                color = Color.parseColor("#4CAF50"), // Verde
                riskLevel = RiskLevel.SAFE
            )
            value >= moderateThreshold -> MarginStatus(
                text = context.getString(R.string.status_moderate),
                color = Color.parseColor("#FFC107"), // Amarelo
                riskLevel = RiskLevel.MODERATE
            )
            value >= highThreshold -> MarginStatus(
                text = context.getString(R.string.status_high),
                color = Color.parseColor("#FF9800"), // Laranja
                riskLevel = RiskLevel.HIGH
            )
            value >= criticalThreshold -> MarginStatus(
                text = context.getString(R.string.status_very_high),
                color = Color.parseColor("#F44336"), // Vermelho
                riskLevel = RiskLevel.CRITICAL
            )
            value == 0.0f -> MarginStatus(
                text = "Erro",
                color = Color.GRAY,
                riskLevel = RiskLevel.ERROR
            )
            else -> MarginStatus(
                text = context.getString(R.string.status_liquidation),
                color = Color.parseColor("#D32F2F"), // Vermelho escuro
                riskLevel = RiskLevel.LIQUIDATION
            )
        }
    }

    private fun calculateProgressValue(marginValue: Float): Float {
        val max = prefsManager.getSafeThreshold() * 1.5f // 150% of safe threshold as max
        val min = Constants.RiskThresholds.LIQUIDATION_LEVEL
        return ((marginValue - min) / (max - min) * 100f).coerceIn(0f, 100f)
    }

    private fun calculateGoalProgress(marginValue: Float): Float {
        val target = prefsManager.getSafeThreshold()
        val min = Constants.RiskThresholds.LIQUIDATION_LEVEL
        return ((marginValue - min) / (target - min) * 100f).coerceIn(0f, 100f)
    }

    // Removed helper methods for unsupported complication types
}
