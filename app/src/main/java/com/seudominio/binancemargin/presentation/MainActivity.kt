package com.seudominio.binancemargin.presentation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.itemsIndexed
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.*
import androidx.wear.tooling.preview.devices.WearDevices
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.tooling.preview.Preview
import com.seudominio.binancemargin.data.BinanceRepositoryCompat
import com.seudominio.binancemargin.data.Constants
import com.seudominio.binancemargin.data.PreferencesManager
import com.seudominio.binancemargin.presentation.theme.BinancemarginTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        setTheme(android.R.style.Theme_DeviceDefault)

        setContent {
            BinancemarginTheme {
                WearApp()
            }
        }
    }
}

@Composable
fun WearApp() {
    val context = LocalContext.current
    val prefsManager = remember { PreferencesManager(context) }
    val repository = remember { BinanceRepositoryCompat.getInstance(context) }
    val coroutineScope = rememberCoroutineScope()

    var currentMargin by remember { mutableStateOf("--") }
    var lastUpdate by remember { mutableStateOf("Nunca") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Load current data on start
    LaunchedEffect(Unit) {
        if (prefsManager.hasCachedData()) {
            currentMargin = prefsManager.formatValue(prefsManager.getLastMarginValue())
            val age = prefsManager.getDataAgeMinutes()
            lastUpdate = if (age > 0) "${age}min atrás" else "Agora"
        }
    }

    val listState = rememberScalingLazyListState()
    val focusRequester = remember { FocusRequester() }

    ScalingLazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .onRotaryScrollEvent {
                coroutineScope.launch {
                    listState.scrollBy(it.verticalScrollPixels)
                }
                true
            }
            .focusRequester(focusRequester)
            .focusable(),
        state = listState,
        contentPadding = PaddingValues(
            top = 30.dp,
            start = 8.dp,
            end = 8.dp,
            bottom = 30.dp
        )
    ) {
        // Header with current status
        item {
            Card(
                onClick = { },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                backgroundPainter = CardDefaults.cardBackgroundPainter(
                    startBackgroundColor = MaterialTheme.colors.surface,
                    endBackgroundColor = MaterialTheme.colors.surface
                )
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Binance Margin",
                        style = MaterialTheme.typography.title3,
                        color = MaterialTheme.colors.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = currentMargin,
                        style = MaterialTheme.typography.display1,
                        color = getColorForMargin(currentMargin, prefsManager)
                    )
                    Text(
                        text = "Atualizado: $lastUpdate",
                        style = MaterialTheme.typography.caption2,
                        color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f)
                    )
                    if (errorMessage != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = errorMessage!!,
                            style = MaterialTheme.typography.caption2,
                            color = MaterialTheme.colors.error
                        )
                    }
                }
            }
        }

        // Refresh button
        item {
            CompactButton(
                onClick = {
                    coroutineScope.launch {
                        isLoading = true
                        errorMessage = null
                        try {
                            val result = repository.fetchMarginData()
                            if (result.isSuccess) {
                                val data = result.data!!
                                currentMargin = prefsManager.formatValue(data.value)
                                lastUpdate = if (data.isFromCache && data.dataAgeMinutes > 0) {
                                    "${data.dataAgeMinutes}min atrás"
                                } else {
                                    "Agora"
                                }
                                errorMessage = null
                            } else {
                                errorMessage = result.error
                            }
                        } catch (e: Exception) {
                            errorMessage = "Erro: ${e.message}"
                        } finally {
                            isLoading = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !isLoading
            ) {
                Text(
                    text = if (isLoading) "Atualizando..." else "Atualizar Dados",
                    textAlign = TextAlign.Center
                )
            }
        }

        // Threshold configuration buttons
        val thresholdItems = listOf(
            "Limite Seguro" to prefsManager.getSafeThreshold(),
            "Limite Moderado" to prefsManager.getModerateThreshold(),
            "Limite Alto" to prefsManager.getHighThreshold(),
            "Limite Crítico" to prefsManager.getCriticalThreshold()
        )

        itemsIndexed(thresholdItems) { index, (label, currentValue) ->
            Card(
                onClick = { },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                backgroundPainter = CardDefaults.cardBackgroundPainter(
                    startBackgroundColor = MaterialTheme.colors.surface.copy(alpha = 0.8f),
                    endBackgroundColor = MaterialTheme.colors.surface.copy(alpha = 0.8f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.body2,
                            color = MaterialTheme.colors.onSurface
                        )
                        Text(
                            text = prefsManager.formatValue(currentValue),
                            style = MaterialTheme.typography.body1,
                            color = MaterialTheme.colors.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Cache management
        item {
            CompactButton(
                onClick = {
                    prefsManager.clearCache()
                    currentMargin = "--"
                    lastUpdate = "Cache limpo"
                    errorMessage = null
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    backgroundColor = MaterialTheme.colors.error.copy(alpha = 0.3f)
                )
            ) {
                Text(
                    text = "Limpar Cache",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colors.error
                )
            }
        }

        // App info
        item {
            Card(
                onClick = { },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                backgroundPainter = CardDefaults.cardBackgroundPainter(
                    startBackgroundColor = MaterialTheme.colors.surface.copy(alpha = 0.5f),
                    endBackgroundColor = MaterialTheme.colors.surface.copy(alpha = 0.5f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "ℹ️ Para usar, adicione a complication no seu visor de relógio",
                        style = MaterialTheme.typography.caption2,
                        color = MaterialTheme.colors.onSurface.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Suporta: Quadro de Informações Ultra",
                        style = MaterialTheme.typography.caption2,
                        color = MaterialTheme.colors.primary.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
}

@Composable
private fun getColorForMargin(marginText: String, prefsManager: PreferencesManager): androidx.compose.ui.graphics.Color {
    val value = marginText.toFloatOrNull() ?: return MaterialTheme.colors.onSurface

    return when {
        value >= prefsManager.getSafeThreshold() -> androidx.compose.ui.graphics.Color(0xFF4CAF50) // Verde
        value >= prefsManager.getModerateThreshold() -> androidx.compose.ui.graphics.Color(0xFFFFC107) // Amarelo
        value >= prefsManager.getHighThreshold() -> androidx.compose.ui.graphics.Color(0xFFFF9800) // Laranja
        value >= prefsManager.getCriticalThreshold() -> androidx.compose.ui.graphics.Color(0xFFF44336) // Vermelho
        else -> androidx.compose.ui.graphics.Color(0xFFD32F2F) // Vermelho escuro
    }
}

@Preview(device = WearDevices.SMALL_ROUND, showSystemUi = true)
@Composable
fun DefaultPreview() {
    BinancemarginTheme {
        WearApp()
    }
}