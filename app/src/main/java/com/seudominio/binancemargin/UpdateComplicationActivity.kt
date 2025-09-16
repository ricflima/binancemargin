package com.seudominio.binancemargin

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.seudominio.binancemargin.data.PreferencesManager
import com.seudominio.binancemargin.services.EnhancedMarginComplicationService
import com.seudominio.binancemargin.services.MarginLevelComplicationService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Activity responsável por forçar atualização dos complications quando o usuário toca
 */
class UpdateComplicationActivity : ComponentActivity() {

    companion object {
        private const val TAG = "UpdateComplicationActivity"
        const val ACTION_UPDATE_COMPLICATION = "com.seudominio.binancemargin.UPDATE_COMPLICATION"

        fun createPendingIntent(context: Context): android.app.PendingIntent {
            val intent = Intent(context, UpdateComplicationActivity::class.java).apply {
                action = ACTION_UPDATE_COMPLICATION
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }

            return android.app.PendingIntent.getActivity(
                context,
                0,
                intent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Log.d(TAG, "UpdateComplicationActivity triggered - forcing complication update")

        // Forçar invalidação do cache para garantir dados frescos
        val prefsManager = PreferencesManager(this)
        prefsManager.forceDataRefresh()
        Log.d(TAG, "Cache invalidated - forcing fresh API call")

        // Forçar atualização imediata dos complications
        CoroutineScope(Dispatchers.Main).launch {
            try {
                // Atualizar serviço básico
                val basicComponent = ComponentName(
                    this@UpdateComplicationActivity,
                    MarginLevelComplicationService::class.java
                )
                val basicRequester = ComplicationDataSourceUpdateRequester.create(
                    this@UpdateComplicationActivity,
                    basicComponent
                )
                basicRequester.requestUpdateAll()

                // Atualizar serviço avançado
                val enhancedComponent = ComponentName(
                    this@UpdateComplicationActivity,
                    EnhancedMarginComplicationService::class.java
                )
                val enhancedRequester = ComplicationDataSourceUpdateRequester.create(
                    this@UpdateComplicationActivity,
                    enhancedComponent
                )
                enhancedRequester.requestUpdateAll()

                Log.d(TAG, "Complication update requested successfully")

            } catch (e: Exception) {
                Log.e(TAG, "Error requesting complication update", e)
            }

            // Fechar activity imediatamente
            finish()
        }
    }
}