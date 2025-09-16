package com.seudominio.binancemargin.graphics

import android.content.Context
import android.graphics.*
import android.util.Log
import com.seudominio.binancemargin.data.MarginHistoryManager
import com.seudominio.binancemargin.data.PreferencesManager
import kotlin.math.max
import kotlin.math.min

/**
 * Renderiza gráficos personalizados para complications de margem
 * Otimizado para o slot retangular do "Quadro de Informações Ultra"
 */
class MarginGraphRenderer(private val context: Context) {

    private val prefsManager = PreferencesManager(context)
    private val tag = "MarginGraphRenderer"

    companion object {
        private const val GRAPH_WIDTH = 400
        private const val GRAPH_HEIGHT = 200
        private const val PADDING = 20f
        private const val TEXT_SIZE_LARGE = 24f
        private const val TEXT_SIZE_MEDIUM = 16f
        private const val TEXT_SIZE_SMALL = 12f
        private const val LINE_WIDTH = 3f
        private const val POINT_RADIUS = 4f
        private const val CORNER_RADIUS = 12f
    }

    data class GraphStyle(
        val backgroundColor: Int = Color.parseColor("#1A1A1A"),
        val surfaceColor: Int = Color.parseColor("#2D2D2D"),
        val primaryTextColor: Int = Color.WHITE,
        val secondaryTextColor: Int = Color.parseColor("#CCCCCC"),
        val gridColor: Int = Color.parseColor("#404040"),
        val safeZoneColor: Int = Color.parseColor("#1B4332"),
        val moderateZoneColor: Int = Color.parseColor("#FFB300"),
        val highZoneColor: Int = Color.parseColor("#F57C00"),
        val criticalZoneColor: Int = Color.parseColor("#C62828")
    )

    fun renderMarginGraph(
        historyData: List<MarginHistoryManager.MarginDataPoint>,
        currentValue: Float,
        trend: String,
        dataAge: Int,
        styling: GraphStyle = GraphStyle()
    ): Bitmap {

        val bitmap = Bitmap.createBitmap(GRAPH_WIDTH, GRAPH_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        try {
            // Limpar canvas
            canvas.drawColor(styling.backgroundColor)

            // Configurar paints
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeWidth = LINE_WIDTH
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }

            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
            }

            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = styling.primaryTextColor
                textAlign = Paint.Align.LEFT
            }

            // Calcular área do gráfico
            val graphRect = RectF(
                PADDING,
                PADDING,
                GRAPH_WIDTH - PADDING,
                GRAPH_HEIGHT - PADDING
            )

            // Determinar range de valores
            var minValue = 0.9f
            var maxValue = 2.5f

            if (historyData.isNotEmpty()) {
                val values = historyData.map { it.value }
                minValue = min(minValue, values.minOrNull() ?: 0.9f)
                maxValue = max(maxValue, values.maxOrNull() ?: 2.5f)

                // Adicionar padding aos valores
                val padding = (maxValue - minValue) * 0.1f
                minValue -= padding
                maxValue += padding
            }

            // Desenhar background zones
            drawRiskZones(canvas, graphRect, minValue, maxValue, fillPaint, styling)

            // Desenhar linha de dados se disponível
            if (historyData.isNotEmpty()) {
                drawDataLine(canvas, graphRect, historyData, minValue, maxValue, linePaint, styling)
            }

            // Desenhar informações do valor atual
            drawCurrentInfo(canvas, currentValue, trend, dataAge, textPaint, styling)

            Log.d(tag, "Graph rendered successfully with ${historyData.size} data points")

        } catch (e: Exception) {
            Log.e(tag, "Error rendering graph", e)
            drawErrorState(canvas, styling)
        }

        return bitmap
    }

    private fun drawRiskZones(
        canvas: Canvas,
        rect: RectF,
        minValue: Float,
        maxValue: Float,
        paint: Paint,
        styling: GraphStyle
    ) {
        val safeThreshold = prefsManager.getSafeThreshold()
        val moderateThreshold = prefsManager.getModerateThreshold()
        val highThreshold = prefsManager.getHighThreshold()
        val criticalThreshold = prefsManager.getCriticalThreshold()

        val valueRange = maxValue - minValue
        val rectHeight = rect.height()

        // Zona crítica (bottom)
        if (criticalThreshold >= minValue) {
            val criticalTop = rect.bottom - ((criticalThreshold - minValue) / valueRange * rectHeight)
            paint.color = styling.criticalZoneColor
            paint.alpha = 30
            canvas.drawRect(rect.left, criticalTop.coerceAtLeast(rect.top), rect.right, rect.bottom, paint)
        }

        // Zona alta
        if (highThreshold >= minValue && moderateThreshold <= maxValue) {
            val highTop = rect.bottom - ((highThreshold - minValue) / valueRange * rectHeight)
            val highBottom = rect.bottom - ((moderateThreshold - minValue) / valueRange * rectHeight)
            paint.color = styling.highZoneColor
            paint.alpha = 30
            canvas.drawRect(rect.left, highTop.coerceAtLeast(rect.top), rect.right, highBottom.coerceAtMost(rect.bottom), paint)
        }

        // Zona moderada
        if (moderateThreshold >= minValue && safeThreshold <= maxValue) {
            val moderateTop = rect.bottom - ((safeThreshold - minValue) / valueRange * rectHeight)
            val moderateBottom = rect.bottom - ((moderateThreshold - minValue) / valueRange * rectHeight)
            paint.color = styling.moderateZoneColor
            paint.alpha = 30
            canvas.drawRect(rect.left, moderateTop.coerceAtLeast(rect.top), rect.right, moderateBottom.coerceAtMost(rect.bottom), paint)
        }

        // Zona segura (top)
        if (safeThreshold <= maxValue) {
            val safeBottom = rect.bottom - ((safeThreshold - minValue) / valueRange * rectHeight)
            paint.color = styling.safeZoneColor
            paint.alpha = 30
            canvas.drawRect(rect.left, rect.top, rect.right, safeBottom.coerceAtMost(rect.bottom), paint)
        }

        paint.alpha = 255 // Reset alpha
    }

    private fun drawDataLine(
        canvas: Canvas,
        rect: RectF,
        historyData: List<MarginHistoryManager.MarginDataPoint>,
        minValue: Float,
        maxValue: Float,
        linePaint: Paint,
        styling: GraphStyle
    ) {
        if (historyData.size < 2) return

        val sortedData = historyData.sortedBy { it.timestamp }
        val valueRange = maxValue - minValue
        val path = Path()

        // Calcular pontos do gráfico
        val points = sortedData.mapIndexed { index, dataPoint ->
            val x = rect.left + (index.toFloat() / (sortedData.size - 1)) * rect.width()
            val y = rect.bottom - ((dataPoint.value - minValue) / valueRange) * rect.height()
            PointF(x, y)
        }

        // Desenhar linha
        path.moveTo(points[0].x, points[0].y)
        for (i in 1 until points.size) {
            path.lineTo(points[i].x, points[i].y)
        }

        // Cor baseada no último valor
        linePaint.color = getRiskColor(sortedData.last().value, styling)
        linePaint.strokeWidth = LINE_WIDTH
        canvas.drawPath(path, linePaint)

        // Desenhar pontos
        val pointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        points.forEachIndexed { index, point ->
            val dataPoint = sortedData[index]
            pointPaint.color = getRiskColor(dataPoint.value, styling)
            canvas.drawCircle(point.x, point.y, POINT_RADIUS, pointPaint)
        }
    }

    private fun drawCurrentInfo(
        canvas: Canvas,
        currentValue: Float,
        trend: String,
        dataAge: Int,
        textPaint: Paint,
        styling: GraphStyle
    ) {
        // Valor atual (canto superior esquerdo)
        textPaint.textSize = TEXT_SIZE_LARGE
        textPaint.color = getRiskColor(currentValue, styling)
        textPaint.typeface = Typeface.DEFAULT_BOLD

        val formattedValue = prefsManager.formatValue(currentValue)
        val trendSymbol = when (trend) {
            "UP" -> " ↗"
            "DOWN" -> " ↘"
            else -> ""
        }

        canvas.drawText("$formattedValue$trendSymbol", PADDING, PADDING + TEXT_SIZE_LARGE, textPaint)

        // Status (canto inferior esquerdo)
        textPaint.textSize = TEXT_SIZE_MEDIUM
        textPaint.color = getRiskColor(currentValue, styling)

        val riskStatus = getRiskStatusText(currentValue)
        canvas.drawText(riskStatus, PADDING, GRAPH_HEIGHT - PADDING, textPaint)

        // Data age se necessário
        if (dataAge > 0) {
            textPaint.textSize = TEXT_SIZE_SMALL
            textPaint.color = styling.secondaryTextColor
            canvas.drawText("${dataAge}min", GRAPH_WIDTH - 60f, PADDING + TEXT_SIZE_SMALL, textPaint)
        }
    }

    private fun getRiskColor(value: Float, styling: GraphStyle): Int {
        return when {
            value >= prefsManager.getSafeThreshold() -> Color.parseColor("#4CAF50")
            value >= prefsManager.getModerateThreshold() -> Color.parseColor("#FFC107")
            value >= prefsManager.getHighThreshold() -> Color.parseColor("#FF9800")
            value >= prefsManager.getCriticalThreshold() -> Color.parseColor("#F44336")
            else -> Color.parseColor("#D32F2F")
        }
    }

    private fun getRiskStatusText(value: Float): String {
        return when {
            value >= prefsManager.getSafeThreshold() -> "Seguro"
            value >= prefsManager.getModerateThreshold() -> "Moderado"
            value >= prefsManager.getHighThreshold() -> "Alto"
            value >= prefsManager.getCriticalThreshold() -> "Muito Alto"
            else -> "LIQUIDAÇÃO!"
        }
    }

    private fun drawErrorState(canvas: Canvas, styling: GraphStyle) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = styling.criticalZoneColor
            style = Paint.Style.FILL
        }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = styling.primaryTextColor
            textAlign = Paint.Align.CENTER
            textSize = TEXT_SIZE_MEDIUM
        }

        canvas.drawText(
            "Erro ao carregar dados",
            GRAPH_WIDTH / 2f,
            GRAPH_HEIGHT / 2f,
            textPaint
        )
    }

    /**
     * Renderiza um gráfico vazio para quando não há dados (usado em Tiles)
     */
    fun renderEmptyGraph(width: Int = GRAPH_WIDTH, height: Int = GRAPH_HEIGHT): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Fundo escuro
        canvas.drawColor(Color.parseColor("#1E1E1E"))

        // Paint para texto
        val textPaint = Paint().apply {
            color = Color.GRAY
            textAlign = Paint.Align.CENTER
            textSize = TEXT_SIZE_MEDIUM
            isAntiAlias = true
        }

        // Desenhar ícone e texto de loading
        canvas.drawText("📈", width / 2f, height / 2f - 20, textPaint)
        canvas.drawText("Carregando...", width / 2f, height / 2f + 20, textPaint)

        return bitmap
    }

    fun renderSimpleText(
        currentValue: Float,
        trend: String,
        dataAge: Int,
        styling: GraphStyle = GraphStyle()
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(GRAPH_WIDTH, GRAPH_HEIGHT / 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        canvas.drawColor(styling.backgroundColor)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            color = getRiskColor(currentValue, styling)
            textSize = TEXT_SIZE_LARGE
        }

        val formattedValue = prefsManager.formatValue(currentValue)
        val trendSymbol = when (trend) {
            "UP" -> " ↗"
            "DOWN" -> " ↘"
            else -> ""
        }

        val text = "$formattedValue$trendSymbol"
        canvas.drawText(text, GRAPH_WIDTH / 2f, GRAPH_HEIGHT / 4f + TEXT_SIZE_LARGE / 2, textPaint)

        return bitmap
    }
}