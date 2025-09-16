package com.seudominio.binancemargin.services

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import androidx.wear.watchface.complications.data.*
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.seudominio.binancemargin.R
import com.seudominio.binancemargin.data.*
import com.seudominio.binancemargin.graphics.ComplicationImageCache
import com.seudominio.binancemargin.graphics.MarginGraphRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Serviço avançado de complication com suporte a gráficos históricos
 * Otimizado para o "Quadro de Informações Ultra" do Galaxy Watch 7
 */
class EnhancedMarginComplicationService : SuspendingComplicationDataSourceService() {

    private val tag = "EnhancedMarginService"
    private lateinit var dataManager: com.seudominio.binancemargin.data.MarginDataManager
    private lateinit var prefsManager: PreferencesManager
    private lateinit var historyManager: MarginHistoryManager
    private lateinit var graphRenderer: MarginGraphRenderer
    private lateinit var imageCache: ComplicationImageCache

    override fun onCreate() {
        super.onCreate()
        dataManager = com.seudominio.binancemargin.data.MarginDataManager.getInstance(this)
        prefsManager = PreferencesManager(this)
        historyManager = MarginHistoryManager(this)
        graphRenderer = MarginGraphRenderer(this)
        imageCache = ComplicationImageCache(this)

        // Registrar para updates automáticos
        dataManager.registerComplication("EnhancedMarginComplication", EnhancedMarginComplicationService::class.java)

        Log.d(tag, "Enhanced MarginLevelComplicationService created with centralized data manager")
    }

    // Enums e data classes
    enum class RiskLevel {
        SAFE, MODERATE, HIGH, CRITICAL, LIQUIDATION, ERROR, LOADING
    }

    data class MarginStatus(
        val text: String,
        val color: Int,
        val riskLevel: RiskLevel
    )

    data class ComplicationRenderContext(
        val marginData: MarginData,
        val historyData: List<MarginHistoryManager.MarginDataPoint>,
        val trendAnalysis: MarginHistoryManager.TrendAnalysis,
        val status: MarginStatus,
        val dataAge: String,
        val isPreview: Boolean = false
    )

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        Log.d(tag, "Getting preview data for type: $type")

        // Popular dados de teste se necessário para preview
        if (!prefsManager.hasCachedData()) {
            historyManager.populateTestData()
        }

        val testMarginData = MarginData(value = 1.85f, timestamp = System.currentTimeMillis())
        val testHistory = historyManager.getInterpolatedData(24)
        val testTrend = MarginHistoryManager.TrendAnalysis(Constants.TREND_UP, 0.7f, "Subindo 12%")

        val context = ComplicationRenderContext(
            marginData = testMarginData,
            historyData = testHistory,
            trendAnalysis = testTrend,
            status = getMarginStatus(1.85f, this),
            dataAge = "Preview",
            isPreview = true
        )

        return createPreviewComplicationData(type, context)
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        return withContext(Dispatchers.IO) {
            try {
                Log.d(tag, "Advanced complication request for type: ${request.complicationType}")

                // Usar dados do gerenciador centralizado
                val currentData = dataManager.getCurrentData()

                when {
                    currentData != null && currentData.marginData.value > 0f -> {
                        val marginData = currentData.marginData

                        // Adicionar ao histórico se for dado novo
                        if (!marginData.isFromCache) {
                            historyManager.addDataPoint(marginData.value, marginData.timestamp)
                        }

                        // Obter dados históricos e análise de tendência
                        val historyData = historyManager.getInterpolatedData(24)
                        val trendAnalysis = historyManager.getTrendAnalysis()
                        val status = getMarginStatus(marginData.value, this@EnhancedMarginComplicationService)

                        val dataAge = if (marginData.isFromCache && marginData.dataAgeMinutes > 0) {
                            "${marginData.dataAgeMinutes}min atrás"
                        } else {
                            "Agora"
                        }

                        val context = ComplicationRenderContext(
                            marginData = marginData,
                            historyData = historyData,
                            trendAnalysis = trendAnalysis,
                            status = status,
                            dataAge = dataAge
                        )

                        Log.d(tag, "Successfully prepared complication context with ${historyData.size} history points")
                        createAdvancedComplicationData(request.complicationType, context)
                    }
                    currentData?.error != null -> {
                        Log.w(tag, "Failed to get margin data: ${currentData.error}")
                        createErrorComplicationData(request.complicationType, currentData.error)
                    }
                    else -> {
                        Log.w(tag, "No data available, triggering refresh...")
                        dataManager.refreshData()
                        createErrorComplicationData(request.complicationType, "Carregando...")
                    }
                }

            } catch (e: Exception) {
                Log.e(tag, "Exception in onComplicationRequest", e)
                createErrorComplicationData(request.complicationType, "Erro interno")
            }
        }
    }

    private suspend fun createAdvancedComplicationData(
        complicationType: ComplicationType,
        context: ComplicationRenderContext
    ): ComplicationData? = withContext(Dispatchers.Default) {

        val marginValue = context.marginData.value
        val formattedValue = prefsManager.formatValue(marginValue)
        val trend = context.trendAnalysis.direction
        val trendText = when (trend) {
            Constants.TREND_UP -> "↗️"
            Constants.TREND_DOWN -> "↘️"
            else -> "→"
        }

        return@withContext when (complicationType) {
            // ICON: Obrigatório para compatibilidade Samsung Health pattern

            // LONG_TEXT: TIPO PRINCIPAL para slot retangular central do Ultra Info Board
            ComplicationType.LONG_TEXT -> createEnhancedLongTextComplication(context)

            // SHORT_TEXT: Valor simples para slots pequenos
            ComplicationType.SHORT_TEXT -> createShortTextComplication(context)

            // RANGED_VALUE: Barra de progresso com cores
            ComplicationType.RANGED_VALUE -> createRangedValueComplication(context)

            // GOAL_PROGRESS: Progresso para barras curvas
            ComplicationType.GOAL_PROGRESS -> createGoalProgressComplication(context)

            else -> {
                Log.w(tag, "Unsupported complication type: $complicationType")
                // Fallback para ICON (Samsung Health pattern)
                createLongTextComplication(context)
            }
        }
    }

    private fun createPreviewComplicationData(
        complicationType: ComplicationType,
        context: ComplicationRenderContext
    ): ComplicationData? {
        val marginValue = context.marginData.value
        val formattedValue = prefsManager.formatValue(marginValue)
        val trend = context.trendAnalysis.direction
        val trendText = when (trend) {
            Constants.TREND_UP -> "↗️"
            Constants.TREND_DOWN -> "↘️"
            else -> "→"
        }

        return when (complicationType) {
            // Preview para tipos suportados Samsung Health pattern
            ComplicationType.LONG_TEXT -> createLongTextComplication(context)
            ComplicationType.SHORT_TEXT -> createShortTextComplication(context)
            ComplicationType.RANGED_VALUE -> createRangedValueComplication(context)
            ComplicationType.GOAL_PROGRESS -> createGoalProgressComplication(context)
            else -> {
                Log.w(tag, "Unsupported preview complication type: $complicationType")
                // Fallback para ICON (Samsung Health pattern)
                createLongTextComplication(context)
            }
        }
    }


    private fun createRangedValueComplication(context: ComplicationRenderContext): ComplicationData {
        val progressValue = calculateProgressValue(context.marginData.value)
        val formattedValue = prefsManager.formatValue(context.marginData.value)
        val trendIndicator = context.trendAnalysis.direction

        return RangedValueComplicationData.Builder(
            value = progressValue,
            min = 0f,
            max = 100f,
            contentDescription = PlainComplicationText.Builder(
                "Margem: $formattedValue $trendIndicator ${context.status.text}"
            ).build()
        )
            .setText(PlainComplicationText.Builder(formattedValue).build())
            .setTitle(PlainComplicationText.Builder("${context.status.text} $trendIndicator").build())
            .setColorRamp(ColorRamp(intArrayOf(context.status.color), false))
            .setTapAction(com.seudominio.binancemargin.UpdateComplicationActivity.createPendingIntent(this@EnhancedMarginComplicationService))
            .build()
    }

    private fun createLongTextComplication(context: ComplicationRenderContext): ComplicationData {
        val formattedValue = prefsManager.formatValue(context.marginData.value)
        val trendText = context.trendAnalysis.description
        val ageText = if (context.dataAge != "Agora") " • ${context.dataAge}" else ""

        val detailedText = """
            📈 Margem: $formattedValue
            ${context.status.text} • $trendText$ageText
        """.trimIndent()

        return LongTextComplicationData.Builder(
            text = PlainComplicationText.Builder(detailedText).build(),
            contentDescription = PlainComplicationText.Builder("Binance Margin: $detailedText").build()
        )
            .setTitle(PlainComplicationText.Builder("Binance").build())
            .setTapAction(com.seudominio.binancemargin.UpdateComplicationActivity.createPendingIntent(this@EnhancedMarginComplicationService))
            .build()
    }

    private fun createEnhancedLongTextComplication(context: ComplicationRenderContext): ComplicationData {
        val formattedValue = prefsManager.formatValue(context.marginData.value)
        val trendSymbol = when (context.trendAnalysis.direction) {
            Constants.TREND_UP -> "↗️"
            Constants.TREND_DOWN -> "↘️"
            else -> "→"
        }
        val riskIcon = when (context.status.riskLevel) {
            RiskLevel.SAFE -> "🟢"
            RiskLevel.MODERATE -> "🟡"
            RiskLevel.HIGH -> "🟠"
            RiskLevel.CRITICAL -> "🔴"
            RiskLevel.LIQUIDATION -> "⚠️"
            else -> "⚪"
        }
        val ageText = if (context.dataAge != "Agora") " • ${context.dataAge}" else ""

        // Texto otimizado para slot retangular do Ultra Info Board
        val enhancedText = """
₿ MARGEM BINANCE
${riskIcon} $formattedValue $trendSymbol ${context.status.text}
📊 ${context.trendAnalysis.description}$ageText
        """.trimIndent()

        return LongTextComplicationData.Builder(
            text = PlainComplicationText.Builder(enhancedText).build(),
            contentDescription = PlainComplicationText.Builder("Binance Margin: $enhancedText").build()
        )
            .setTitle(PlainComplicationText.Builder("₿ BINANCE").build())
            .setTapAction(com.seudominio.binancemargin.UpdateComplicationActivity.createPendingIntent(this@EnhancedMarginComplicationService))
            .build()
    }

    private fun createShortTextComplication(context: ComplicationRenderContext): ComplicationData {
        val formattedValue = prefsManager.formatValue(context.marginData.value)
        val trendSymbol = when (context.trendAnalysis.direction) {
            Constants.TREND_UP -> "↗"
            Constants.TREND_DOWN -> "↘"
            else -> ""
        }

        return ShortTextComplicationData.Builder(
            text = PlainComplicationText.Builder("$formattedValue$trendSymbol").build(),
            contentDescription = PlainComplicationText.Builder(
                "Margem: $formattedValue ${context.status.text}"
            ).build()
        )
            .setTitle(PlainComplicationText.Builder(context.status.text).build())
            .setTapAction(com.seudominio.binancemargin.UpdateComplicationActivity.createPendingIntent(this@EnhancedMarginComplicationService))
            .build()
    }

    private fun createGoalProgressComplication(context: ComplicationRenderContext): ComplicationData {
        val progress = calculateGoalProgress(context.marginData.value)
        val target = prefsManager.getSafeThreshold()
        val formattedValue = prefsManager.formatValue(context.marginData.value)

        return GoalProgressComplicationData.Builder(
            value = progress,
            targetValue = 100f,
            contentDescription = PlainComplicationText.Builder(
                "Progresso até zona segura: ${progress.toInt()}%"
            ).build()
        )
            .setText(PlainComplicationText.Builder(formattedValue).build())
            .setTitle(PlainComplicationText.Builder("→${prefsManager.formatValue(target)}").build())
            .setColorRamp(ColorRamp(intArrayOf(context.status.color), false))
            .setTapAction(com.seudominio.binancemargin.UpdateComplicationActivity.createPendingIntent(this@EnhancedMarginComplicationService))
            .build()
    }


    private fun createErrorComplicationData(complicationType: ComplicationType, error: String?): ComplicationData? {
        val errorText = error?.take(15) ?: "Erro API"

        return when (complicationType) {
            ComplicationType.SHORT_TEXT -> createErrorTextComplication(errorText, error)
            ComplicationType.LONG_TEXT -> createErrorLongTextComplication(errorText, error)
            ComplicationType.RANGED_VALUE -> createErrorRangedComplication(errorText, error)
            ComplicationType.GOAL_PROGRESS -> createErrorRangedComplication(errorText, error)
            else -> {
                Log.w(tag, "Unsupported error complication type: $complicationType")
                createErrorTextComplication(errorText, error)
            }
        }
    }

    private fun createErrorTextComplication(errorText: String, fullError: String?): ComplicationData {
        return ShortTextComplicationData.Builder(
            text = PlainComplicationText.Builder(errorText).build(),
            contentDescription = PlainComplicationText.Builder("Erro na API: $fullError").build()
        ).build()
    }

    private fun createErrorLongTextComplication(errorText: String, fullError: String?): ComplicationData {
        return LongTextComplicationData.Builder(
            text = PlainComplicationText.Builder("Erro API\n$errorText").build(),
            contentDescription = PlainComplicationText.Builder("Erro na API: $fullError").build()
        ).build()
    }

    private fun createErrorRangedComplication(errorText: String, fullError: String?): ComplicationData {
        return RangedValueComplicationData.Builder(
            value = 0f,
            min = 0f,
            max = 100f,
            contentDescription = PlainComplicationText.Builder("Erro na API: $fullError").build()
        )
            .setText(PlainComplicationText.Builder(errorText).build())
            .setTitle(PlainComplicationText.Builder("Erro").build())
            .setColorRamp(ColorRamp(intArrayOf(Color.GRAY), false))
            .build()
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
                color = Color.parseColor("#4CAF50"),
                riskLevel = RiskLevel.SAFE
            )
            value >= moderateThreshold -> MarginStatus(
                text = context.getString(R.string.status_moderate),
                color = Color.parseColor("#FFC107"),
                riskLevel = RiskLevel.MODERATE
            )
            value >= highThreshold -> MarginStatus(
                text = context.getString(R.string.status_high),
                color = Color.parseColor("#FF9800"),
                riskLevel = RiskLevel.HIGH
            )
            value >= criticalThreshold -> MarginStatus(
                text = context.getString(R.string.status_very_high),
                color = Color.parseColor("#F44336"),
                riskLevel = RiskLevel.CRITICAL
            )
            value == 0.0f -> MarginStatus(
                text = "Erro",
                color = Color.GRAY,
                riskLevel = RiskLevel.ERROR
            )
            else -> MarginStatus(
                text = context.getString(R.string.status_liquidation),
                color = Color.parseColor("#D32F2F"),
                riskLevel = RiskLevel.LIQUIDATION
            )
        }
    }

    private fun calculateProgressValue(marginValue: Float): Float {
        val max = prefsManager.getSafeThreshold() * 1.5f
        val min = Constants.RiskThresholds.LIQUIDATION_LEVEL
        return ((marginValue - min) / (max - min) * 100f).coerceIn(0f, 100f)
    }

    private fun calculateGoalProgress(marginValue: Float): Float {
        val target = prefsManager.getSafeThreshold()
        val min = Constants.RiskThresholds.LIQUIDATION_LEVEL
        return ((marginValue - min) / (target - min) * 100f).coerceIn(0f, 100f)
    }


    override fun onDestroy() {
        super.onDestroy()
        // Limpar cache se necessário
        imageCache.cleanExpiredCache()
        Log.d(tag, "Enhanced MarginLevelComplicationService destroyed")
    }
}