package com.seudominio.binancemargin.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

/**
 * Gerencia histórico de dados de margem para gráficos 24h
 * Armazena até 24 pontos de dados (1 por hora) das últimas 24 horas
 */
class MarginHistoryManager(context: Context) {
    private val prefsManager = PreferencesManager(context)
    private val tag = "MarginHistoryManager"
    private val mutex = Mutex()

    data class MarginDataPoint(
        val timestamp: Long,
        val value: Float,
        val hour: Int // 0-23 para facilitar indexação
    ) {
        fun getFormattedTime(): String {
            val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
            return formatter.format(Date(timestamp))
        }

        fun isStale(maxAgeHours: Int = 25): Boolean {
            val ageHours = (System.currentTimeMillis() - timestamp) / (60 * 60 * 1000)
            return ageHours > maxAgeHours
        }
    }

    data class TrendAnalysis(
        val direction: String, // Constants.TREND_UP, TREND_DOWN, TREND_STABLE
        val strength: Float,   // 0.0 to 1.0 - quão forte é a tendência
        val description: String
    )

    companion object {
        private const val PREF_HISTORY_DATA = "margin_history_data"
        private const val MAX_HISTORY_POINTS = 24
        private const val TREND_ANALYSIS_HOURS = 3 // Analisa últimas 3 horas para tendência
        private const val SIGNIFICANT_CHANGE_THRESHOLD = 0.05f // 5% change
    }

    suspend fun addDataPoint(value: Float, timestamp: Long = System.currentTimeMillis()) {
        mutex.withLock {
        try {
            val calendar = Calendar.getInstance().apply {
                timeInMillis = timestamp
            }
            val currentHour = calendar.get(Calendar.HOUR_OF_DAY)

            val dataPoint = MarginDataPoint(
                timestamp = timestamp,
                value = value,
                hour = currentHour
            )

            val currentHistory = getHistoryData().toMutableList()

            // Remove pontos antigos da mesma hora (mantém só o mais recente por hora)
            currentHistory.removeAll { it.hour == currentHour }

            // Adiciona novo ponto
            currentHistory.add(dataPoint)

            // Remove pontos muito antigos (>24h)
            val validHistory = currentHistory.filter { !it.isStale() }

            // Limita a 24 pontos máximo
            val finalHistory = if (validHistory.size > MAX_HISTORY_POINTS) {
                validHistory.sortedByDescending { it.timestamp }
                    .take(MAX_HISTORY_POINTS)
            } else {
                validHistory
            }

            saveHistoryData(finalHistory)

            Log.d(tag, "Added data point: $value at hour $currentHour. Total points: ${finalHistory.size}")

        } catch (e: Exception) {
            Log.e(tag, "Error adding data point", e)
        }
        }
    }

    fun getHistoryData(): List<MarginDataPoint> {
        return try {
            val historyString = prefsManager.prefs.getString(PREF_HISTORY_DATA, "[]") ?: "[]"
            parseHistoryData(historyString)
        } catch (e: Exception) {
            Log.e(tag, "Error loading history data", e)
            emptyList()
        }
    }

    fun getLast24Hours(): List<MarginDataPoint> {
        return getHistoryData()
            .filter { !it.isStale() }
            .sortedBy { it.timestamp }
    }

    fun getTrendAnalysis(): TrendAnalysis {
        val recentData = getHistoryData()
            .filter { !it.isStale(TREND_ANALYSIS_HOURS) }
            .sortedBy { it.timestamp }

        if (recentData.size < 2) {
            return TrendAnalysis(
                direction = Constants.TREND_STABLE,
                strength = 0f,
                description = "Dados insuficientes"
            )
        }

        val oldest = recentData.first().value
        val newest = recentData.last().value
        val change = newest - oldest
        val percentChange = abs(change / oldest)

        val direction = when {
            change > SIGNIFICANT_CHANGE_THRESHOLD -> Constants.TREND_UP
            change < -SIGNIFICANT_CHANGE_THRESHOLD -> Constants.TREND_DOWN
            else -> Constants.TREND_STABLE
        }

        val strength = (percentChange * 2f).coerceIn(0f, 1f) // Normaliza para 0-1

        val description = when (direction) {
            Constants.TREND_UP -> "Subindo ${String.format("%.1f", percentChange * 100)}%"
            Constants.TREND_DOWN -> "Descendo ${String.format("%.1f", percentChange * 100)}%"
            else -> "Estável"
        }

        return TrendAnalysis(direction, strength, description)
    }

    fun getVolatility(): Float {
        val data = getLast24Hours()
        if (data.size < 3) return 0f

        val values = data.map { it.value }
        val mean = values.average().toFloat()
        val variance = values.map { (it - mean) * (it - mean) }.average().toFloat()

        return kotlin.math.sqrt(variance) // Standard deviation como medida de volatilidade
    }

    fun getMinMaxValues(): Pair<Float, Float> {
        val data = getLast24Hours()
        if (data.isEmpty()) return Pair(1.0f, 2.5f)

        val values = data.map { it.value }
        return Pair(values.minOrNull() ?: 1.0f, values.maxOrNull() ?: 2.5f)
    }

    /**
     * Retorna dados interpolados para gráfico suave
     * Se temos menos de 24 pontos, interpola para criar uma linha mais suave
     */
    fun getInterpolatedData(targetPoints: Int = 24): List<MarginDataPoint> {
        val rawData = getLast24Hours()
        if (rawData.size >= targetPoints) return rawData

        if (rawData.size < 2) return rawData

        val interpolated = mutableListOf<MarginDataPoint>()

        for (i in 0 until targetPoints) {
            val targetTimestamp = System.currentTimeMillis() - ((targetPoints - 1 - i) * 60 * 60 * 1000)

            // Encontra os pontos mais próximos para interpolação
            val nearest = rawData.minByOrNull { abs(it.timestamp - targetTimestamp) }

            if (nearest != null) {
                val calendar = Calendar.getInstance().apply { timeInMillis = targetTimestamp }
                interpolated.add(
                    MarginDataPoint(
                        timestamp = targetTimestamp,
                        value = nearest.value, // Interpolação simples - usa valor mais próximo
                        hour = calendar.get(Calendar.HOUR_OF_DAY)
                    )
                )
            }
        }

        return interpolated
    }

    private fun saveHistoryData(history: List<MarginDataPoint>) {
        try {
            val historyString = serializeHistoryData(history)
            prefsManager.prefs.edit()
                .putString(PREF_HISTORY_DATA, historyString)
                .apply()
        } catch (e: Exception) {
            Log.e(tag, "Error saving history data", e)
        }
    }

    private fun serializeHistoryData(history: List<MarginDataPoint>): String {
        // Formato simples: timestamp1:value1:hour1,timestamp2:value2:hour2,...
        return history.joinToString(",") { "${it.timestamp}:${it.value}:${it.hour}" }
    }

    private fun parseHistoryData(data: String): List<MarginDataPoint> {
        if (data == "[]" || data.isBlank()) return emptyList()

        return try {
            data.split(",")
                .mapNotNull { entry ->
                    val parts = entry.split(":")
                    if (parts.size == 3) {
                        MarginDataPoint(
                            timestamp = parts[0].toLong(),
                            value = parts[1].toFloat(),
                            hour = parts[2].toInt()
                        )
                    } else null
                }
        } catch (e: Exception) {
            Log.e(tag, "Error parsing history data: $data", e)
            emptyList()
        }
    }

    fun clearHistory() {
        prefsManager.prefs.edit()
            .remove(PREF_HISTORY_DATA)
            .apply()
        Log.d(tag, "History cleared")
    }

    // Função para popular dados de teste
    fun populateTestData() {
        val testData = mutableListOf<MarginDataPoint>()
        val now = System.currentTimeMillis()

        // Gera 24 pontos de teste com variação realística
        for (i in 0 until 24) {
            val timestamp = now - ((23 - i) * 60 * 60 * 1000) // 1 hora atrás por ponto
            val baseValue = 1.8f
            val variation = kotlin.math.sin(i * 0.5) * 0.3f + (Math.random() * 0.2f - 0.1f)
            val value = (baseValue + variation.toFloat()).coerceIn(1.1f, 2.5f)

            val calendar = Calendar.getInstance().apply { timeInMillis = timestamp }
            testData.add(
                MarginDataPoint(
                    timestamp = timestamp,
                    value = value,
                    hour = calendar.get(Calendar.HOUR_OF_DAY)
                )
            )
        }

        saveHistoryData(testData)
        Log.d(tag, "Test data populated with ${testData.size} points")
    }
}