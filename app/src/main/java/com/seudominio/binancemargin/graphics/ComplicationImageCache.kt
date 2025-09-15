package com.seudominio.binancemargin.graphics

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import android.util.LruCache
import com.seudominio.binancemargin.data.PreferencesManager
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Sistema de cache inteligente para imagens de complications
 * Otimizado para performance e uso eficiente de memória/storage
 */
class ComplicationImageCache(private val context: Context) {

    private val prefsManager = PreferencesManager(context)
    private val tag = "ComplicationImageCache"

    // Cache em memória (LRU)
    private val memoryCache: LruCache<String, Bitmap>
    private val maxMemorySize = (Runtime.getRuntime().maxMemory() / 8).toInt() // 1/8 da memória disponível

    // Diretório de cache em disco
    private val cacheDir = File(context.cacheDir, "complication_graphs")

    companion object {
        private const val MAX_CACHE_AGE_MS = 5 * 60 * 1000L // 5 minutos
        private const val MAX_DISK_CACHE_SIZE = 50 * 1024 * 1024L // 50MB
        private const val CACHE_VERSION = "v1.2"

        // Tipos de cache
        const val CACHE_TYPE_GRAPH = "graph"
        const val CACHE_TYPE_SIMPLE = "simple"
        const val CACHE_TYPE_PREVIEW = "preview"
    }

    init {
        // Configurar cache em memória
        memoryCache = object : LruCache<String, Bitmap>(maxMemorySize) {
            override fun sizeOf(key: String, value: Bitmap): Int {
                return value.byteCount
            }

            override fun entryRemoved(evicted: Boolean, key: String, oldValue: Bitmap?, newValue: Bitmap?) {
                if (evicted && oldValue != null && !oldValue.isRecycled) {
                    Log.d(tag, "Bitmap evicted from memory cache: $key")
                }
            }
        }

        // Criar diretório de cache se não existir
        if (!cacheDir.exists()) {
            cacheDir.mkdirs()
            Log.d(tag, "Created cache directory: ${cacheDir.absolutePath}")
        }

        // Limpeza inicial de arquivos antigos
        cleanOldCacheFiles()
    }

    /**
     * Gera uma chave única baseada nos parâmetros da complication
     */
    fun generateCacheKey(
        type: String,
        currentValue: Float,
        trend: String,
        dataAge: Int,
        historySize: Int = 0,
        themeHash: Int = 0
    ): String {
        val baseString = "${type}_${currentValue}_${trend}_${dataAge}_${historySize}_${themeHash}_$CACHE_VERSION"
        return hashString(baseString)
    }

    /**
     * Recupera bitmap do cache (memória primeiro, depois disco)
     */
    fun getBitmap(cacheKey: String): Bitmap? {
        // Tentar cache em memória primeiro
        val memoryBitmap = memoryCache.get(cacheKey)
        if (memoryBitmap != null && !memoryBitmap.isRecycled) {
            Log.d(tag, "Cache HIT (memory): $cacheKey")
            return memoryBitmap
        }

        // Tentar cache em disco
        val diskBitmap = loadFromDisk(cacheKey)
        if (diskBitmap != null) {
            // Recarregar no cache de memória
            memoryCache.put(cacheKey, diskBitmap)
            Log.d(tag, "Cache HIT (disk): $cacheKey")
            return diskBitmap
        }

        Log.d(tag, "Cache MISS: $cacheKey")
        return null
    }

    /**
     * Salva bitmap no cache (memória e disco)
     */
    fun putBitmap(cacheKey: String, bitmap: Bitmap) {
        if (bitmap.isRecycled) {
            Log.w(tag, "Attempted to cache recycled bitmap: $cacheKey")
            return
        }

        try {
            // Salvar no cache de memória
            memoryCache.put(cacheKey, bitmap)

            // Salvar no cache de disco (assíncrono)
            saveToDisk(cacheKey, bitmap)

            // Atualizar timestamp do cache
            prefsManager.setLastGraphCacheTime(System.currentTimeMillis())

            Log.d(tag, "Bitmap cached: $cacheKey (size: ${bitmap.byteCount} bytes)")

        } catch (e: Exception) {
            Log.e(tag, "Error caching bitmap: $cacheKey", e)
        }
    }

    /**
     * Verifica se um cache é válido (não expirado)
     */
    fun isCacheValid(cacheKey: String): Boolean {
        val file = File(cacheDir, "$cacheKey.png")
        if (!file.exists()) return false

        val ageMs = System.currentTimeMillis() - file.lastModified()
        val isValid = ageMs < MAX_CACHE_AGE_MS

        Log.d(tag, "Cache validity check: $cacheKey -> $isValid (age: ${ageMs / 1000}s)")
        return isValid
    }

    /**
     * Limpa cache expirado
     */
    fun cleanExpiredCache() {
        try {
            val now = System.currentTimeMillis()
            var cleanedCount = 0

            // Limpar memória - LruCache já gerencia isso automaticamente

            // Limpar disco
            cacheDir.listFiles()?.forEach { file ->
                if (file.isFile && file.extension == "png") {
                    val ageMs = now - file.lastModified()
                    if (ageMs > MAX_CACHE_AGE_MS) {
                        if (file.delete()) {
                            cleanedCount++
                        }
                    }
                }
            }

            if (cleanedCount > 0) {
                Log.d(tag, "Cleaned $cleanedCount expired cache files")
            }

        } catch (e: Exception) {
            Log.e(tag, "Error cleaning expired cache", e)
        }
    }

    /**
     * Limpa todo o cache
     */
    fun clearAll() {
        try {
            // Limpar memória
            memoryCache.evictAll()

            // Limpar disco
            var deletedCount = 0
            cacheDir.listFiles()?.forEach { file ->
                if (file.delete()) {
                    deletedCount++
                }
            }

            Log.d(tag, "Cache cleared: $deletedCount files deleted")

        } catch (e: Exception) {
            Log.e(tag, "Error clearing cache", e)
        }
    }

    /**
     * Obtém estatísticas do cache
     */
    fun getCacheStats(): CacheStats {
        val memoryUsed = memoryCache.size()
        val memoryMax = memoryCache.maxSize()
        val memoryHitRate = if (memoryCache.hitCount() + memoryCache.missCount() > 0) {
            memoryCache.hitCount().toFloat() / (memoryCache.hitCount() + memoryCache.missCount())
        } else 0f

        var diskUsed = 0L
        var diskFiles = 0
        cacheDir.listFiles()?.forEach { file ->
            if (file.isFile && file.extension == "png") {
                diskUsed += file.length()
                diskFiles++
            }
        }

        return CacheStats(
            memoryUsedBytes = memoryUsed,
            memoryMaxBytes = memoryMax,
            memoryHitRate = memoryHitRate,
            diskUsedBytes = diskUsed,
            diskFiles = diskFiles,
            diskMaxBytes = MAX_DISK_CACHE_SIZE
        )
    }

    /**
     * Verifica se deve atualizar o cache baseado na configuração
     */
    fun shouldUpdateCache(): Boolean {
        return prefsManager.shouldUpdateGraphCache()
    }

    private fun loadFromDisk(cacheKey: String): Bitmap? {
        return try {
            val file = File(cacheDir, "$cacheKey.png")

            if (!file.exists() || !isCacheValid(cacheKey)) {
                return null
            }

            android.graphics.BitmapFactory.decodeFile(file.absolutePath)

        } catch (e: Exception) {
            Log.e(tag, "Error loading bitmap from disk: $cacheKey", e)
            null
        }
    }

    private fun saveToDisk(cacheKey: String, bitmap: Bitmap) {
        try {
            // Verificar espaço em disco
            if (getDiskCacheSize() > MAX_DISK_CACHE_SIZE) {
                cleanOldestFiles()
            }

            val file = File(cacheDir, "$cacheKey.png")
            val outputStream = FileOutputStream(file)

            bitmap.compress(Bitmap.CompressFormat.PNG, 90, outputStream)
            outputStream.flush()
            outputStream.close()

            Log.d(tag, "Bitmap saved to disk: ${file.absolutePath}")

        } catch (e: Exception) {
            Log.e(tag, "Error saving bitmap to disk: $cacheKey", e)
        }
    }

    private fun getDiskCacheSize(): Long {
        var size = 0L
        cacheDir.listFiles()?.forEach { file ->
            if (file.isFile) {
                size += file.length()
            }
        }
        return size
    }

    private fun cleanOldestFiles() {
        try {
            val files = cacheDir.listFiles()?.filter { it.isFile && it.extension == "png" }
                ?.sortedBy { it.lastModified() } // Mais antigos primeiro

            // Remove 25% dos arquivos mais antigos
            val toRemove = files?.take((files.size * 0.25).toInt()) ?: emptyList()
            var removedCount = 0

            toRemove.forEach { file ->
                if (file.delete()) {
                    removedCount++
                }
            }

            Log.d(tag, "Cleaned oldest cache files: $removedCount removed")

        } catch (e: Exception) {
            Log.e(tag, "Error cleaning oldest cache files", e)
        }
    }

    private fun cleanOldCacheFiles() {
        cleanExpiredCache()

        // Se ainda estiver acima do limite, limpar os mais antigos
        if (getDiskCacheSize() > MAX_DISK_CACHE_SIZE) {
            cleanOldestFiles()
        }
    }

    private fun hashString(input: String): String {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            val hash = digest.digest(input.toByteArray())
            hash.joinToString("") { "%02x".format(it) }.take(16) // Primeiros 16 caracteres
        } catch (e: Exception) {
            Log.e(tag, "Error hashing string", e)
            input.hashCode().toString()
        }
    }

    data class CacheStats(
        val memoryUsedBytes: Int,
        val memoryMaxBytes: Int,
        val memoryHitRate: Float,
        val diskUsedBytes: Long,
        val diskFiles: Int,
        val diskMaxBytes: Long
    ) {
        fun getMemoryUsageMB(): String = "%.1f MB / %.1f MB".format(
            memoryUsedBytes / (1024f * 1024f),
            memoryMaxBytes / (1024f * 1024f)
        )

        fun getDiskUsageMB(): String = "%.1f MB / %.1f MB".format(
            diskUsedBytes / (1024f * 1024f),
            diskMaxBytes / (1024f * 1024f)
        )

        fun getHitRatePercent(): String = "%.1f%%".format(memoryHitRate * 100)
    }

    /**
     * Pré-carrega dados de teste para demonstração
     */
    fun preloadTestCache() {
        Log.d(tag, "Preloading test cache data...")
        // Este método pode ser usado durante desenvolvimento para testar o cache
    }

    fun onTrimMemory(level: Int) {
        when (level) {
            android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN,
            android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> {
                // App foi para background, limpar cache de memória parcialmente
                memoryCache.trimToSize(memoryCache.size() / 2)
                Log.d(tag, "Memory trimmed due to background state")
            }
            android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE,
            android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> {
                // Pressão de memória, limpar cache completamente
                memoryCache.evictAll()
                Log.d(tag, "Memory cache cleared due to memory pressure")
            }
        }
    }
}