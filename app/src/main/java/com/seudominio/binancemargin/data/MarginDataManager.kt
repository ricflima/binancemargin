package com.seudominio.binancemargin.data

import android.content.Context
import android.util.Log
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.concurrent.ConcurrentHashMap

/**
 * 🎯 GERENCIADOR CENTRALIZADO DE DADOS DE MARGEM
 *
 * ✨ Funcionalidades:
 * - 📡 Uma única consulta API para todos os componentes
 * - 🔄 Observer pattern com coroutines e Flow
 * - 💾 Cache inteligente compartilhado
 * - ⚡ Atualizações automáticas e síncronas
 * - 🎯 Notificação de complications e tiles automaticamente
 */
class MarginDataManager private constructor(private val context: Context) {

    private val tag = "MarginDataManager"

    // Dependências
    private val repository: BinanceRepository = BinanceRepositoryCompat.getInstance(context)
    private val preferencesManager = PreferencesManager(context)

    // Coroutine scope para operações assíncronas
    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    // Flow para emitir dados atualizados para todos os observadores
    private val _marginDataFlow = MutableSharedFlow<MarginUpdate>(
        replay = 1 // Sempre mantém o último valor
    )
    val marginDataFlow: SharedFlow<MarginUpdate> = _marginDataFlow.asSharedFlow()

    // Cache de dados atual
    @Volatile
    private var cachedData: MarginUpdate? = null

    // Controle de fetch em progresso
    @Volatile
    private var isFetching = false

    // Jobs ativas
    private var periodicFetchJob: Job? = null

    // Lista de complications registradas para update automático
    private val registeredComplications = ConcurrentHashMap<String, Class<*>>()

    companion object {
        @Volatile
        private var INSTANCE: MarginDataManager? = null

        fun getInstance(context: Context): MarginDataManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: MarginDataManager(context.applicationContext).also { INSTANCE = it }
            }
        }

        const val UPDATE_INTERVAL_MS = 60_000L // 1 minuto - API fetch
        const val CACHE_VALIDITY_MS = 90_000L // 1.5 minutos - Cache válido
    }

    /**
     * Data class para representar uma atualização de dados
     */
    data class MarginUpdate(
        val marginData: MarginData,
        val trend: String,
        val status: String,
        val riskLevel: String,
        val timestamp: Long = System.currentTimeMillis(),
        val isFromCache: Boolean = false,
        val error: String? = null
    )

    init {
        Log.d(tag, "🎯 MarginDataManager initialized")

        // Carregar dados do cache na inicialização
        loadCachedData()

        // Iniciar fetch periódico
        startPeriodicFetching()
    }

    /**
     * 📊 Obter dados atuais (sícrono, retorna cache se disponível)
     */
    fun getCurrentData(): MarginUpdate? {
        return cachedData ?: run {
            val lastValue = preferencesManager.getLastMarginValue()
            if (lastValue > 0f) {
                createMarginUpdate(
                    MarginData(lastValue, preferencesManager.getLastUpdateTimestamp(), true),
                    isFromCache = true
                )
            } else null
        }
    }

    /**
     * 🔄 Forçar atualização de dados (assíncrono)
     */
    fun refreshData() {
        Log.d(tag, "🔄 Manual refresh requested")
        serviceScope.launch {
            fetchMarginData(forceRefresh = true)
        }
    }

    /**
     * 📋 Registrar complication para updates automáticos
     */
    fun registerComplication(id: String, serviceClass: Class<*>) {
        registeredComplications[id] = serviceClass
        Log.d(tag, "📋 Registered complication: $id")
    }

    /**
     * 🗑️ Desregistrar complication
     */
    fun unregisterComplication(id: String) {
        registeredComplications.remove(id)
        Log.d(tag, "🗑️ Unregistered complication: $id")
    }

    /**
     * 🔍 Verificar se dados estão atualizados
     */
    fun isDataFresh(): Boolean {
        val lastUpdate = preferencesManager.getLastUpdateTimestamp()
        return (System.currentTimeMillis() - lastUpdate) < CACHE_VALIDITY_MS
    }

    /**
     * 📡 Buscar dados da API (método principal)
     */
    private suspend fun fetchMarginData(forceRefresh: Boolean = false) {
        if (isFetching && !forceRefresh) {
            Log.d(tag, "⏳ Fetch already in progress, skipping...")
            return
        }

        if (!forceRefresh && isDataFresh()) {
            Log.d(tag, "✅ Data is fresh, using cache")
            return
        }

        isFetching = true
        Log.d(tag, "📡 Fetching margin data from API...")

        try {
            val result = repository.fetchMarginData()

            when {
                result.isSuccess && result.data != null -> {
                    Log.d(tag, "✅ API fetch successful: ${result.data.value}")

                    // Salvar no cache local
                    preferencesManager.saveMarginData(result.data.value, result.data.timestamp)

                    // Criar update e emitir para observadores
                    val update = createMarginUpdate(result.data)
                    cachedData = update

                    // Emitir para todos os observadores
                    _marginDataFlow.emit(update)

                    // Notificar complications
                    notifyComplications()

                    Log.d(tag, "🔄 Data distributed to all components")
                }

                result.error != null -> {
                    Log.e(tag, "❌ API error: ${result.error}")

                    // Emitir erro mantendo dados anteriores se disponível
                    val errorUpdate = cachedData?.copy(
                        error = result.error,
                        timestamp = System.currentTimeMillis()
                    ) ?: MarginUpdate(
                        marginData = MarginData(0f, System.currentTimeMillis()),
                        trend = Constants.TREND_STABLE,
                        status = "Erro API",
                        riskLevel = "ERROR",
                        error = result.error
                    )

                    _marginDataFlow.emit(errorUpdate)
                }
            }

        } catch (e: Exception) {
            Log.e(tag, "💥 Unexpected error fetching data", e)

            val errorUpdate = MarginUpdate(
                marginData = MarginData(0f, System.currentTimeMillis()),
                trend = Constants.TREND_STABLE,
                status = "Erro",
                riskLevel = "ERROR",
                error = e.message
            )

            _marginDataFlow.emit(errorUpdate)
        } finally {
            isFetching = false
        }
    }

    /**
     * 🏗️ Criar MarginUpdate a partir de MarginData
     */
    private fun createMarginUpdate(marginData: MarginData, isFromCache: Boolean = false): MarginUpdate {
        val trend = preferencesManager.getTrend()
        val status = preferencesManager.getRiskLevelText(marginData.value)
        val riskLevel = when {
            marginData.value >= 2.0f -> "SAFE"
            marginData.value >= 1.5f -> "MODERATE"
            marginData.value >= 1.25f -> "HIGH"
            marginData.value >= 1.1f -> "CRITICAL"
            marginData.value > 0f -> "LIQUIDATION"
            else -> "ERROR"
        }

        return MarginUpdate(
            marginData = marginData,
            trend = trend,
            status = status,
            riskLevel = riskLevel,
            isFromCache = isFromCache
        )
    }

    /**
     * 📂 Carregar dados do cache na inicialização
     */
    private fun loadCachedData() {
        val lastValue = preferencesManager.getLastMarginValue()
        if (lastValue > 0f) {
            val marginData = MarginData(
                value = lastValue,
                timestamp = preferencesManager.getLastUpdateTimestamp(),
                isFromCache = true
            )

            cachedData = createMarginUpdate(marginData, isFromCache = true)
            Log.d(tag, "📂 Loaded cached data: $lastValue")

            // Emitir dados do cache imediatamente
            serviceScope.launch {
                cachedData?.let { _marginDataFlow.emit(it) }
            }
        }
    }

    /**
     * ⏰ Iniciar fetch periódico automático
     */
    private fun startPeriodicFetching() {
        periodicFetchJob?.cancel()

        periodicFetchJob = serviceScope.launch {
            while (isActive) {
                try {
                    fetchMarginData()
                    delay(UPDATE_INTERVAL_MS)
                } catch (e: Exception) {
                    Log.e(tag, "⚠️ Error in periodic fetch", e)
                    delay(UPDATE_INTERVAL_MS) // Continuar tentando
                }
            }
        }

        Log.d(tag, "⏰ Started periodic fetching every ${UPDATE_INTERVAL_MS}ms")
    }

    /**
     * 🔔 Notificar todas as complications registradas
     */
    private fun notifyComplications() {
        Log.d(tag, "🔔 Notifying ${registeredComplications.size} complications...")

        registeredComplications.forEach { (id, serviceClass) ->
            try {
                val requester = ComplicationDataSourceUpdateRequester.create(
                    context = context,
                    complicationDataSourceComponent = android.content.ComponentName(context, serviceClass)
                )
                requester.requestUpdateAll()
                Log.d(tag, "✅ Notified complication: $id")
            } catch (e: Exception) {
                Log.e(tag, "❌ Failed to notify complication $id", e)
            }
        }
    }

    /**
     * 🛑 Parar o serviço
     */
    fun shutdown() {
        Log.d(tag, "🛑 Shutting down MarginDataManager")
        periodicFetchJob?.cancel()
        serviceScope.cancel()
    }
}