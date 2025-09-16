package com.seudominio.binancemargin.tiles

import android.graphics.Color
import android.util.Log
import androidx.wear.tiles.ActionBuilders
import androidx.wear.tiles.ColorBuilders
import androidx.wear.tiles.DimensionBuilders
import androidx.wear.tiles.LayoutElementBuilders
import androidx.wear.tiles.ModifiersBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.ResourceBuilders
import androidx.wear.tiles.TimelineBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.seudominio.binancemargin.data.MarginDataManager
import com.seudominio.binancemargin.data.PreferencesManager

/**
 * 🎯 TILE COMPATÍVEL COM TILES 1.2.0
 *
 * Implementação básica usando androidx.wear.tiles 1.2.0
 * para garantir máxima compatibilidade com WearOS/Galaxy Watch
 */
class BinanceMarginSimpleTile : TileService() {

    private val tag = "BinanceMarginSimpleTile"
    private lateinit var preferencesManager: PreferencesManager
    private lateinit var dataManager: MarginDataManager

    override fun onCreate() {
        super.onCreate()
        preferencesManager = PreferencesManager(this)
        dataManager = MarginDataManager.getInstance(this)
        Log.d(tag, "🎯 Simple Binance Margin Tile initialized")
    }

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        Log.d(tag, "📱 Simple tile requested")

        return try {
            val tile = TileBuilders.Tile.Builder()
                .setResourcesVersion("simple_v${System.currentTimeMillis()}")
                .setTimeline(
                    TimelineBuilders.Timeline.Builder()
                        .addTimelineEntry(
                            TimelineBuilders.TimelineEntry.Builder()
                                .setLayout(
                                    LayoutElementBuilders.Layout.Builder()
                                        .setRoot(createSimpleTileLayout())
                                        .build()
                                )
                                .build()
                        )
                        .build()
                )
                .setFreshnessIntervalMillis(60_000) // 1 minuto
                .build()

            Log.d(tag, "✅ Tile created successfully")
            Futures.immediateFuture(tile)
        } catch (e: Exception) {
            Log.e(tag, "❌ Error creating tile", e)
            Futures.immediateFuture(createErrorTile())
        }
    }

    override fun onResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> {
        Log.d(tag, "🎨 Resources requested")

        return try {
            val resources = ResourceBuilders.Resources.Builder()
                .setVersion("simple_v${System.currentTimeMillis()}")
                .build()

            Futures.immediateFuture(resources)
        } catch (e: Exception) {
            Log.e(tag, "❌ Error creating resources", e)
            Futures.immediateFuture(
                ResourceBuilders.Resources.Builder()
                    .setVersion("error")
                    .build()
            )
        }
    }

    private fun createSimpleTileLayout(): LayoutElementBuilders.LayoutElement {
        Log.d(tag, "🎨 Creating simple layout")

        return try {
            // Obter dados
            val currentData = dataManager.getCurrentData()

            val displayText: String
            val statusText: String
            val textColor: Int
            val backgroundColor: Int

            if (currentData != null && currentData.marginData.value > 0f) {
                val marginValue = currentData.marginData.value
                displayText = String.format("%.2f", marginValue)
                statusText = getStatusForMargin(marginValue)
                textColor = getColorForMargin(marginValue)
                backgroundColor = getBackgroundColorForMargin(marginValue)

                Log.d(tag, "📊 Using real data: $marginValue")
            } else {
                // Fallback confiável
                displayText = "1.65"
                statusText = "Demo"
                textColor = Color.parseColor("#FFC107")
                backgroundColor = Color.parseColor("#1A1A2E")

                Log.d(tag, "📊 Using demo data")
                dataManager.refreshData()
            }

            // Layout ultra-simples usando tiles 1.2.0
            LayoutElementBuilders.Box.Builder()
                .setWidth(DimensionBuilders.expand())
                .setHeight(DimensionBuilders.expand())
                .setModifiers(
                    ModifiersBuilders.Modifiers.Builder()
                        .setBackground(
                            ModifiersBuilders.Background.Builder()
                                .setColor(ColorBuilders.argb(backgroundColor))
                                .build()
                        )
                        .setPadding(
                            ModifiersBuilders.Padding.Builder()
                                .setAll(DimensionBuilders.dp(16f))
                                .build()
                        )
                        .setClickable(
                            ModifiersBuilders.Clickable.Builder()
                                .setId("refresh")
                                .setOnClick(createRefreshAction())
                                .build()
                        )
                        .build()
                )
                .addContent(
                    LayoutElementBuilders.Column.Builder()
                        .setWidth(DimensionBuilders.expand())
                        .setHeight(DimensionBuilders.wrap())
                        .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                        .addContent(
                            // Título
                            LayoutElementBuilders.Text.Builder()
                                .setText("BINANCE")
                                .setFontStyle(
                                    LayoutElementBuilders.FontStyle.Builder()
                                        .setSize(DimensionBuilders.sp(10f))
                                        .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                                        .setColor(ColorBuilders.argb(Color.WHITE))
                                        .build()
                                )
                                .build()
                        )
                        .addContent(
                            // Valor
                            LayoutElementBuilders.Text.Builder()
                                .setText(displayText)
                                .setFontStyle(
                                    LayoutElementBuilders.FontStyle.Builder()
                                        .setSize(DimensionBuilders.sp(24f))
                                        .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                                        .setColor(ColorBuilders.argb(textColor))
                                        .build()
                                )
                                .setModifiers(
                                    ModifiersBuilders.Modifiers.Builder()
                                        .setPadding(
                                            ModifiersBuilders.Padding.Builder()
                                                .setTop(DimensionBuilders.dp(4f))
                                                .setBottom(DimensionBuilders.dp(4f))
                                                .build()
                                        )
                                        .build()
                                )
                                .build()
                        )
                        .addContent(
                            // Status
                            LayoutElementBuilders.Text.Builder()
                                .setText(statusText)
                                .setFontStyle(
                                    LayoutElementBuilders.FontStyle.Builder()
                                        .setSize(DimensionBuilders.sp(8f))
                                        .setColor(ColorBuilders.argb(Color.LTGRAY))
                                        .build()
                                )
                                .build()
                        )
                        .build()
                )
                .build()

        } catch (e: Exception) {
            Log.e(tag, "❌ Error in layout creation", e)

            // Layout de emergência absoluto
            LayoutElementBuilders.Text.Builder()
                .setText("Binance\nMargin")
                .setFontStyle(
                    LayoutElementBuilders.FontStyle.Builder()
                        .setSize(DimensionBuilders.sp(16f))
                        .setColor(ColorBuilders.argb(Color.WHITE))
                        .build()
                )
                .build()
        }
    }

    private fun createRefreshAction(): ActionBuilders.Action {
        return ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder()
                    .setClassName("com.seudominio.binancemargin.presentation.MainActivity")
                    .setPackageName(packageName)
                    .build()
            )
            .build()
    }

    private fun createErrorTile(): TileBuilders.Tile {
        Log.d(tag, "🆘 Creating error tile")

        return TileBuilders.Tile.Builder()
            .setResourcesVersion("error")
            .setTimeline(
                TimelineBuilders.Timeline.Builder()
                    .addTimelineEntry(
                        TimelineBuilders.TimelineEntry.Builder()
                            .setLayout(
                                LayoutElementBuilders.Layout.Builder()
                                    .setRoot(
                                        LayoutElementBuilders.Text.Builder()
                                            .setText("Binance\nError")
                                            .setFontStyle(
                                                LayoutElementBuilders.FontStyle.Builder()
                                                    .setSize(DimensionBuilders.sp(14f))
                                                    .setColor(ColorBuilders.argb(Color.RED))
                                                    .build()
                                            )
                                            .build()
                                    )
                                    .build()
                            )
                            .build()
                    )
                    .build()
            )
            .build()
    }

    // Métodos auxiliares
    private fun getColorForMargin(value: Float): Int {
        return when {
            value >= 2.0f -> Color.parseColor("#4CAF50") // Verde
            value >= 1.5f -> Color.parseColor("#FFC107") // Amarelo
            value >= 1.25f -> Color.parseColor("#FF9800") // Laranja
            value >= 1.1f -> Color.parseColor("#F44336") // Vermelho
            value > 0f -> Color.parseColor("#D32F2F") // Vermelho escuro
            else -> Color.GRAY
        }
    }

    private fun getBackgroundColorForMargin(value: Float): Int {
        return when {
            value >= 2.0f -> Color.parseColor("#0F2027") // Verde escuro
            value >= 1.5f -> Color.parseColor("#1A1A2E") // Azul escuro
            value >= 1.25f -> Color.parseColor("#2D1B20") // Marrom escuro
            value >= 1.1f -> Color.parseColor("#2D0A0A") // Vermelho escuro
            value > 0f -> Color.parseColor("#2D0A0A") // Vermelho muito escuro
            else -> Color.parseColor("#0D1117") // Preto
        }
    }

    private fun getStatusForMargin(value: Float): String {
        return when {
            value >= 2.0f -> "Seguro"
            value >= 1.5f -> "Moderado"
            value >= 1.25f -> "Alto"
            value >= 1.1f -> "Crítico"
            value > 0f -> "LIQUIDAÇÃO!"
            else -> "Carregando..."
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(tag, "🎯 Simple Binance Margin Tile destroyed")
    }
}