package com.seudominio.binancemargin.presentation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlinx.coroutines.delay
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
    var marginValue by remember { mutableStateOf(0f) }
    var lastUpdate by remember { mutableStateOf("Carregando...") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var trend by remember { mutableStateOf(Constants.TREND_STABLE) }
    val autoUpdateEnabled = true // Sempre ativo

    // Função para buscar dados
    suspend fun fetchData() {
        isLoading = true
        errorMessage = null
        try {
            val result = repository.fetchMarginData()
            if (result.isSuccess) {
                val data = result.data!!
                marginValue = data.value
                currentMargin = prefsManager.formatValue(data.value)
                trend = prefsManager.getTrend()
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

    // Auto-update a cada 30 segundos - sempre ativo
    LaunchedEffect(Unit) {
        while (true) {
            fetchData()
            delay(30000) // 30 segundos
        }
    }

    // Load inicial
    LaunchedEffect(Unit) {
        if (prefsManager.hasCachedData()) {
            marginValue = prefsManager.getLastMarginValue()
            currentMargin = prefsManager.formatValue(marginValue)
            trend = prefsManager.getTrend()
            val age = prefsManager.getDataAgeMinutes()
            lastUpdate = if (age > 0) "${age}min atrás" else "Agora"
        }
        // Buscar dados frescos imediatamente
        fetchData()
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
            top = 20.dp,
            start = 8.dp,
            end = 8.dp,
            bottom = 20.dp
        )
    ) {
        // HEADER PRINCIPAL - Status do Margin
        item {
            ModernMarginCard(
                marginValue = marginValue,
                marginText = currentMargin,
                trend = trend,
                lastUpdate = lastUpdate,
                isLoading = isLoading,
                errorMessage = errorMessage,
                prefsManager = prefsManager,
                onRefreshClick = {
                    coroutineScope.launch {
                        fetchData()
                    }
                }
            )
        }


        // CONFIGURAÇÕES DE LIMITE
        item {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "⚙️ Configurações",
                style = MaterialTheme.typography.title3,
                color = MaterialTheme.colors.onSurface.copy(alpha = 0.8f),
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        val thresholdItems = listOf(
            "🟢 Seguro" to prefsManager.getSafeThreshold(),
            "🟡 Moderado" to prefsManager.getModerateThreshold(),
            "🟠 Alto" to prefsManager.getHighThreshold(),
            "🔴 Crítico" to prefsManager.getCriticalThreshold()
        )

        itemsIndexed(thresholdItems) { index, (label, currentValue) ->
            ModernThresholdCard(
                label = label,
                value = currentValue,
                prefsManager = prefsManager
            )
        }

        // INFORMAÇÕES DO APP
        item {
            Spacer(modifier = Modifier.height(16.dp))
            Card(
                onClick = { },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                backgroundPainter = CardDefaults.cardBackgroundPainter(
                    startBackgroundColor = MaterialTheme.colors.primary.copy(alpha = 0.1f),
                    endBackgroundColor = MaterialTheme.colors.primary.copy(alpha = 0.05f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "💡 Como Usar",
                        style = MaterialTheme.typography.body1,
                        color = MaterialTheme.colors.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Adicione 'Binance Margin (Ultra Board)' na complication grande do Quadro de Informações Ultra",
                        style = MaterialTheme.typography.caption1,
                        color = MaterialTheme.colors.onSurface.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center,
                        lineHeight = 14.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "• Auto-atualização: 30s\n• Complications: 5min",
                        style = MaterialTheme.typography.caption2,
                        color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // LIMPAR CACHE
        item {
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = {
                    prefsManager.clearCache()
                    currentMargin = "--"
                    marginValue = 0f
                    lastUpdate = "Cache limpo"
                    errorMessage = null
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    backgroundColor = MaterialTheme.colors.error.copy(alpha = 0.2f)
                )
            ) {
                Text(
                    text = "🗑️ Limpar Cache",
                    style = MaterialTheme.typography.body2,
                    color = MaterialTheme.colors.error,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
}

@Composable
private fun ModernMarginCard(
    marginValue: Float,
    marginText: String,
    trend: String,
    lastUpdate: String,
    isLoading: Boolean,
    errorMessage: String?,
    prefsManager: PreferencesManager,
    onRefreshClick: () -> Unit
) {
    val marginColor = getColorForMargin(marginValue, prefsManager)
    val statusText = getStatusText(marginValue, prefsManager)

    // Animações
    val scale by animateFloatAsState(
        targetValue = if (isLoading) 0.95f else 1f,
        animationSpec = tween(300)
    )

    val rotation by animateFloatAsState(
        targetValue = if (isLoading) 360f else 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        )
    )

    Card(
        onClick = onRefreshClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .scale(scale),
        backgroundPainter = CardDefaults.cardBackgroundPainter(
            startBackgroundColor = marginColor.copy(alpha = 0.1f),
            endBackgroundColor = marginColor.copy(alpha = 0.05f)
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Status Badge
                Box(
                    modifier = Modifier
                        .background(
                            color = marginColor.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.caption1,
                        color = marginColor,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Valor Principal
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = marginText,
                        style = MaterialTheme.typography.display1.copy(fontSize = 28.sp),
                        color = marginColor,
                        fontWeight = FontWeight.Bold
                    )

                    if (!isLoading) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when (trend) {
                                Constants.TREND_UP -> "📈"
                                Constants.TREND_DOWN -> "📉"
                                else -> "➡️"
                            },
                            style = MaterialTheme.typography.body1
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Status de atualização
                Text(
                    text = if (isLoading) "🔄 Atualizando..." else "🕐 $lastUpdate",
                    style = MaterialTheme.typography.caption1,
                    color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f)
                )

                // Erro se houver
                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "⚠️ $errorMessage",
                        style = MaterialTheme.typography.caption2,
                        color = MaterialTheme.colors.error,
                        textAlign = TextAlign.Center
                    )
                }

                // Instrução para atualizar
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "👆 Clique para atualizar",
                    style = MaterialTheme.typography.caption2,
                    color = MaterialTheme.colors.onSurface.copy(alpha = 0.5f),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun ModernThresholdCard(
    label: String,
    value: Float,
    prefsManager: PreferencesManager
) {
    Card(
        onClick = { },
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        backgroundPainter = CardDefaults.cardBackgroundPainter(
            startBackgroundColor = MaterialTheme.colors.surface.copy(alpha = 0.6f),
            endBackgroundColor = MaterialTheme.colors.surface.copy(alpha = 0.4f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.body2,
                color = MaterialTheme.colors.onSurface
            )

            Box(
                modifier = Modifier
                    .background(
                        color = MaterialTheme.colors.primary.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = prefsManager.formatValue(value),
                    style = MaterialTheme.typography.body1,
                    color = MaterialTheme.colors.primary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}


@Composable
private fun getColorForMargin(marginValue: Float, prefsManager: PreferencesManager): Color {
    if (marginValue <= 0f) return MaterialTheme.colors.onSurface

    return when {
        marginValue >= prefsManager.getSafeThreshold() -> Color(0xFF4CAF50) // Verde
        marginValue >= prefsManager.getModerateThreshold() -> Color(0xFFFFC107) // Amarelo
        marginValue >= prefsManager.getHighThreshold() -> Color(0xFFFF9800) // Laranja
        marginValue >= prefsManager.getCriticalThreshold() -> Color(0xFFF44336) // Vermelho
        else -> Color(0xFFD32F2F) // Vermelho escuro
    }
}

@Composable
private fun getStatusText(marginValue: Float, prefsManager: PreferencesManager): String {
    if (marginValue <= 0f) return "ERRO"

    return when {
        marginValue >= prefsManager.getSafeThreshold() -> "SEGURO"
        marginValue >= prefsManager.getModerateThreshold() -> "MODERADO"
        marginValue >= prefsManager.getHighThreshold() -> "ALTO"
        marginValue >= prefsManager.getCriticalThreshold() -> "CRÍTICO"
        else -> "LIQUIDAÇÃO!"
    }
}

@Preview(device = WearDevices.SMALL_ROUND, showSystemUi = true)
@Composable
fun DefaultPreview() {
    BinancemarginTheme {
        WearApp()
    }
}