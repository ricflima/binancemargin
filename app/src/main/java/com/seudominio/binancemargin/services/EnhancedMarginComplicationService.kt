package com.seudominio.binancemargin.services

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.Icon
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
    private lateinit var repository: BinanceRepository
    private lateinit var prefsManager: PreferencesManager
    private lateinit var historyManager: MarginHistoryManager
    private lateinit var graphRenderer: MarginGraphRenderer
    private lateinit var imageCache: ComplicationImageCache

    override fun onCreate() {
        super.onCreate()
        repository = BinanceRepositoryCompat.getInstance(this)
        prefsManager = PreferencesManager(this)
        historyManager = MarginHistoryManager(this)
        graphRenderer = MarginGraphRenderer(this)
        imageCache = ComplicationImageCache(this)

        Log.d(tag, "Enhanced MarginLevelComplicationService created with graphics support")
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

                // Buscar dados atuais
                val result = repository.fetchMarginData()

                when {
                    result.isSuccess -> {
                        val marginData = result.data!!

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
                    else -> {
                        Log.w(tag, "Failed to get margin data: ${result.error}")
                        createErrorComplicationData(request.complicationType, result.error)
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
            // LONG_TEXT: TIPO CORRETO para slot retangular central do Ultra Info Board
            ComplicationType.LONG_TEXT -> createEnhancedLongTextComplication(context)

            // MONOCHROMATIC_IMAGE: Para slot retangular grande alternativo
            ComplicationType.MONOCHROMATIC_IMAGE -> createGraphicalComplication(context, complicationType)

            // SMALL_IMAGE: Para slots de imagem menores
            ComplicationType.SMALL_IMAGE -> createGraphicalComplication(context, complicationType)

            // PHOTO_IMAGE: Fallback para outros watch faces
            ComplicationType.PHOTO_IMAGE -> createGraphicalComplication(context, complicationType)

            // RANGED_VALUE: Fallback com barra de progresso
            ComplicationType.RANGED_VALUE -> createRangedValueComplication(context)

            // LONG_TEXT: Padrão - não usado aqui, já tratado acima

            // SHORT_TEXT: Valor simples para slots pequenos
            ComplicationType.SHORT_TEXT -> createShortTextComplication(context)

            // GOAL_PROGRESS: Progresso para barras curvas
            ComplicationType.GOAL_PROGRESS -> createGoalProgressComplication(context)

            else -> {
                Log.w(tag, "Unsupported complication type: $complicationType")
                null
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
            // Para preview, usar versões simples sem gráficos
            ComplicationType.MONOCHROMATIC_IMAGE -> createLongTextComplication(context)
            ComplicationType.SMALL_IMAGE -> createLongTextComplication(context)
            ComplicationType.PHOTO_IMAGE -> createLongTextComplication(context)
            ComplicationType.RANGED_VALUE -> createRangedValueComplication(context)
            ComplicationType.LONG_TEXT -> createLongTextComplication(context)
            ComplicationType.SHORT_TEXT -> createShortTextComplication(context)
            ComplicationType.GOAL_PROGRESS -> createGoalProgressComplication(context)
            else -> {
                Log.w(tag, "Unsupported complication type: $complicationType")
                null
            }
        }
    }

    private suspend fun createGraphicalComplication(
        context: ComplicationRenderContext,
        complicationType: ComplicationType
    ): ComplicationData? {
        return try {
            val marginValue = context.marginData.value
            val trend = context.trendAnalysis.direction
            val dataAge = if (context.marginData.isFromCache) context.marginData.dataAgeMinutes else 0

            // Gerar chave de cache
            val cacheKey = imageCache.generateCacheKey(
                type = ComplicationImageCache.CACHE_TYPE_GRAPH,
                currentValue = marginValue,
                trend = trend,
                dataAge = dataAge,
                historySize = context.historyData.size,
                themeHash = prefsManager.getSafeThreshold().hashCode()
            )

            // Tentar obter do cache primeiro
            var bitmap = if (imageCache.isCacheValid(cacheKey)) {
                imageCache.getBitmap(cacheKey)
            } else null

            // Se não tem cache válido, gerar novo gráfico
            if (bitmap == null || context.isPreview) {
                Log.d(tag, "Generating new graph bitmap")

                bitmap = graphRenderer.renderMarginGraph(
                    historyData = context.historyData,
                    currentValue = marginValue,
                    trend = trend,
                    dataAge = dataAge
                )

                // Cachear o bitmap gerado
                if (!context.isPreview) {
                    imageCache.putBitmap(cacheKey, bitmap)
                }
            }

            // Criar complication com imagem baseado no tipo
            val description = PlainComplicationText.Builder(
                "Gráfico margem: ${prefsManager.formatValue(marginValue)} ${context.trendAnalysis.direction} ${context.status.text}"
            ).build()

            val result = when (complicationType) {
                ComplicationType.MONOCHROMATIC_IMAGE -> MonochromaticImageComplicationData.Builder(
                    monochromaticImage = MonochromaticImage.Builder(
                        image = Icon.createWithBitmap(bitmap)
                    ).build(),
                    contentDescription = description
                ).build()

                ComplicationType.SMALL_IMAGE -> SmallImageComplicationData.Builder(
                    smallImage = SmallImage.Builder(
                        image = Icon.createWithBitmap(bitmap),
                        type = SmallImageType.PHOTO
                    ).build(),
                    contentDescription = description
                ).build()

                ComplicationType.PHOTO_IMAGE -> PhotoImageComplicationData.Builder(
                    photoImage = Icon.createWithBitmap(bitmap),
                    contentDescription = description
                ).build()

                else -> {
                    Log.w(tag, "Unsupported graphical type: $complicationType, using PHOTO_IMAGE")
                    PhotoImageComplicationData.Builder(
                        photoImage = Icon.createWithBitmap(bitmap),
                        contentDescription = description
                    ).build()
                }
            }

            Log.d(tag, "Graph complication created successfully for type: $complicationType")
            result

        } catch (e: Exception) {
            Log.e(tag, "Error creating graphical complication", e)
            // Fallback para texto simples
            createSimpleTextFallback(context)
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

    private suspend fun createSimpleTextFallback(context: ComplicationRenderContext): ComplicationData {
        Log.d(tag, "Creating simple text fallback")

        val formattedValue = prefsManager.formatValue(context.marginData.value)
        val trend = context.trendAnalysis.direction

        // Tentar criar um bitmap simples como fallback
        val bitmap = try {
            graphRenderer.renderSimpleText(
                currentValue = context.marginData.value,
                trend = trend,
                dataAge = if (context.marginData.isFromCache) context.marginData.dataAgeMinutes else 0
            )
        } catch (e: Exception) {
            Log.e(tag, "Error creating simple text bitmap", e)
            null
        }

        return if (bitmap != null) {
            PhotoImageComplicationData.Builder(
                photoImage = Icon.createWithBitmap(bitmap),
                contentDescription = PlainComplicationText.Builder(
                    "Margem: $formattedValue $trend ${context.status.text}"
                ).build()
            ).build()
        } else {
            // Ultimate fallback - texto puro
            LongTextComplicationData.Builder(
                text = PlainComplicationText.Builder("Margem: $formattedValue\n${context.status.text}").build(),
                contentDescription = PlainComplicationText.Builder("Margem Binance").build()
            ).build()
        }
    }

    private fun createErrorComplicationData(complicationType: ComplicationType, error: String?): ComplicationData? {
        val errorText = error?.take(15) ?: "Erro API"

        return when (complicationType) {
            ComplicationType.MONOCHROMATIC_IMAGE -> {
                // Criar imagem monocromática de erro
                try {
                    val errorBitmap = graphRenderer.renderSimpleText(0f, "", 0)
                    MonochromaticImageComplicationData.Builder(
                        monochromaticImage = MonochromaticImage.Builder(
                            image = Icon.createWithBitmap(errorBitmap)
                        ).build(),
                        contentDescription = PlainComplicationText.Builder("Erro: $error").build()
                    ).build()
                } catch (e: Exception) {
                    createErrorTextComplication(errorText, error)
                }
            }
            ComplicationType.SMALL_IMAGE -> {
                // Criar imagem pequena de erro
                try {
                    val errorBitmap = graphRenderer.renderSimpleText(0f, "", 0)
                    SmallImageComplicationData.Builder(
                        smallImage = SmallImage.Builder(
                            image = Icon.createWithBitmap(errorBitmap),
                            type = SmallImageType.PHOTO
                        ).build(),
                        contentDescription = PlainComplicationText.Builder("Erro: $error").build()
                    ).build()
                } catch (e: Exception) {
                    createErrorTextComplication(errorText, error)
                }
            }
            ComplicationType.PHOTO_IMAGE -> {
                // Criar imagem de erro
                try {
                    val errorBitmap = graphRenderer.renderSimpleText(0f, "", 0)
                    PhotoImageComplicationData.Builder(
                        photoImage = Icon.createWithBitmap(errorBitmap),
                        contentDescription = PlainComplicationText.Builder("Erro: $error").build()
                    ).build()
                } catch (e: Exception) {
                    createErrorTextComplication(errorText, error)
                }
            }
            ComplicationType.SHORT_TEXT -> createErrorTextComplication(errorText, error)
            ComplicationType.LONG_TEXT -> createErrorLongTextComplication(errorText, error)
            ComplicationType.RANGED_VALUE -> createErrorRangedComplication(errorText, error)
            else -> createErrorTextComplication(errorText, error)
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