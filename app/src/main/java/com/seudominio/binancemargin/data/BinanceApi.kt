package com.seudominio.binancemargin.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

// --- Classes para receber a resposta da Binance ---
data class MarginAccountResponse(val marginLevel: String?)

// --- Custom Exceptions ---
sealed class BinanceApiException(message: String) : Exception(message) {
    class NetworkError(message: String) : BinanceApiException(message)
    class AuthError(message: String) : BinanceApiException(message)
    class DataError(message: String) : BinanceApiException(message)
    class TimeoutError(message: String) : BinanceApiException(message)
}

// --- Data classes for better structured responses ---
data class MarginData(
    val value: Float,
    val timestamp: Long,
    val isFromCache: Boolean = false,
    val dataAgeMinutes: Int = 0
)

data class ApiResult<T>(
    val data: T? = null,
    val error: String? = null,
    val isSuccess: Boolean = data != null
)

// --- Interface que define como chamar a API usando Retrofit ---
interface BinanceApiService {
    @GET(Constants.MARGIN_ENDPOINT)
    suspend fun getMarginAccountDetails(
        @Query("timestamp") timestamp: Long,
        @Query("signature") signature: String,
        @Header("X-MBX-APIKEY") apiKey: String,
        @Query("recvWindow") recvWindow: Long = Constants.RECV_WINDOW
    ): MarginAccountResponse
}

// --- Repository refatorado com cache, retry e validação ---
class BinanceRepository(context: Context) {

    private val prefsManager = PreferencesManager(context)
    private val tag = "BinanceRepository"

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(Constants.API_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(Constants.API_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(Constants.API_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()

    private val retrofit = Retrofit.Builder()
        .baseUrl(Constants.BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    private val service: BinanceApiService = retrofit.create(BinanceApiService::class.java)

    suspend fun fetchMarginData(): ApiResult<MarginData> {
        // Check if cached data is still valid (within 2 minutes)
        val dataAge = prefsManager.getDataAgeMinutes()
        val isCacheValid = prefsManager.hasCachedData() && dataAge < Constants.CACHE_VALIDITY_MINUTES

        // Always try fresh data if cache is expired OR if no cache exists
        if (!isCacheValid) {
            Log.d(tag, "Cache expired or missing (age: ${dataAge}min), fetching fresh data")
            val freshDataResult = fetchFreshData()

            if (freshDataResult.isSuccess) {
                return freshDataResult
            }

            Log.w(tag, "Fresh data failed: ${freshDataResult.error}")
        } else {
            Log.d(tag, "Using valid cached data (age: ${dataAge}min)")
        }

        // Use cached data as fallback (even if expired) or primary if valid
        if (prefsManager.hasCachedData()) {
            val cachedValue = prefsManager.getLastMarginValue()
            val timestamp = prefsManager.getLastUpdateTimestamp()
            val ageMinutes = prefsManager.getDataAgeMinutes()

            return ApiResult(
                data = MarginData(
                    value = cachedValue,
                    timestamp = timestamp,
                    isFromCache = true,
                    dataAgeMinutes = ageMinutes
                )
            )
        }

        // No fresh data and no cache at all
        return ApiResult(error = "Erro API - sem dados")
    }

    private suspend fun fetchFreshData(): ApiResult<MarginData> {
        var lastException: Exception? = null

        repeat(Constants.MAX_RETRY_ATTEMPTS) { attempt ->
            try {
                Log.d(tag, "Fetching margin data (attempt ${attempt + 1})")

                val timestamp = System.currentTimeMillis()
                val queryString = "timestamp=$timestamp&recvWindow=${Constants.RECV_WINDOW}"
                val signature = createSignature(queryString, prefsManager.getSecretKey())

                val response = service.getMarginAccountDetails(
                    timestamp = timestamp,
                    signature = signature,
                    apiKey = prefsManager.getApiKey()
                )

                // Validate response
                val marginLevelString = response.marginLevel
                if (marginLevelString.isNullOrBlank()) {
                    throw BinanceApiException.DataError("Margin level is null or empty")
                }

                val marginValue = marginLevelString.toFloatOrNull()
                if (marginValue == null || marginValue < 0f) {
                    throw BinanceApiException.DataError("Invalid margin value: $marginLevelString")
                }

                // Sanity check - margin level should be reasonable
                if (marginValue > 100f) {
                    Log.w(tag, "Unusually high margin level: $marginValue")
                }

                // Cache the successful result
                prefsManager.saveMarginData(marginValue, timestamp)
                Log.d(tag, "Successfully fetched margin data: $marginValue")

                return ApiResult(
                    data = MarginData(
                        value = marginValue,
                        timestamp = timestamp,
                        isFromCache = false,
                        dataAgeMinutes = 0
                    )
                )

            } catch (e: Exception) {
                lastException = e
                val errorMessage = when (e) {
                    is BinanceApiException.DataError -> "Dados inválidos: ${e.message}"
                    is java.net.SocketTimeoutException -> "Timeout de conexão"
                    is java.net.UnknownHostException -> "Sem conexão com internet"
                    is retrofit2.HttpException -> {
                        when (e.code()) {
                            401 -> "Chaves API inválidas"
                            429 -> "Muitas requisições"
                            else -> "Erro HTTP ${e.code()}"
                        }
                    }
                    else -> "Erro de rede: ${e.message}"
                }

                Log.w(tag, "Attempt ${attempt + 1} failed: $errorMessage", e)

                // Don't wait after the last attempt
                if (attempt < Constants.MAX_RETRY_ATTEMPTS - 1) {
                    delay(Constants.RETRY_DELAY_MS * (attempt + 1)) // Exponential backoff
                }
            }
        }

        val finalError = "Falha após ${Constants.MAX_RETRY_ATTEMPTS} tentativas: ${lastException?.message}"
        Log.e(tag, finalError, lastException)
        return ApiResult(error = finalError)
    }

    // Legacy method for backward compatibility
    @Deprecated("Use fetchMarginData() instead", ReplaceWith("fetchMarginData()"))
    suspend fun fetchMarginLevel(): String {
        val result = fetchMarginData()
        return when {
            result.isSuccess -> {
                val data = result.data!!
                if (data.isFromCache && data.dataAgeMinutes > 0) {
                    "${prefsManager.formatValue(data.value)} (${data.dataAgeMinutes}min)"
                } else {
                    prefsManager.formatValue(data.value)
                }
            }
            else -> result.error ?: "Erro API"
        }
    }

    private fun createSignature(data: String, secret: String): String {
        return try {
            val sha256Hmac = Mac.getInstance("HmacSHA256")
            val secretKey = SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256")
            sha256Hmac.init(secretKey)
            sha256Hmac.doFinal(data.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            Log.e(tag, "Failed to create signature", e)
            throw BinanceApiException.AuthError("Falha na assinatura: ${e.message}")
        }
    }
}

// --- Singleton for backward compatibility ---
object BinanceRepositoryCompat {
    @Volatile
    private var instance: BinanceRepository? = null

    fun getInstance(context: Context): BinanceRepository {
        return instance ?: synchronized(this) {
            instance ?: BinanceRepository(context.applicationContext).also { instance = it }
        }
    }
}
