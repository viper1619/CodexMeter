package dev.viper.meter

import androidx.wear.protolayout.ActionBuilders.*
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders.*
import androidx.wear.protolayout.ModifiersBuilders.*
import androidx.wear.protolayout.ResourceBuilders.Resources
import androidx.wear.protolayout.TimelineBuilders.Timeline
import androidx.wear.tiles.RequestBuilders.*
import androidx.wear.tiles.TileBuilders.Tile
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

class MeterTile : TileService() {
    override fun onTileResourcesRequest(requestParams: ResourcesRequest): ListenableFuture<Resources> =
        Futures.immediateFuture(Resources.Builder().setVersion("1").build())

    override fun onTileRequest(requestParams: TileRequest): ListenableFuture<Tile> {
        val now = System.currentTimeMillis()
        val launch = LaunchAction.Builder().setAndroidActivity(AndroidActivity.Builder()
            .setPackageName(packageName).setClassName(Dashboard::class.java.name).build()).build()
        val click = Clickable.Builder().setId("open").setOnClick(launch).build()
        val column = Column.Builder().setModifiers(Modifiers.Builder().setClickable(click).build())
        fun line(value: String, color: Int, size: Float) {
            val font = FontStyle.Builder().setColor(argb(color)).setSize(sp(size)).build()
            column.addContent(Text.Builder().setText(value).setFontStyle(font).build())
        }
        val groups = readings().groupBy { it.provider }.toSortedMap(reverseOrder())
        if (groups.isEmpty()) line("Open CodexMeter", -1, 15f)
        groups.forEach { (provider, rows) ->
            line(provider, if (provider == "Codex") 0xFF69EDC9.toInt() else 0xFF91B7FF.toInt(), 15f)
            rows.take(2).forEach {
                val value = if (it.expired(now)) "—" else "${it.left}%"
                line(it.label.removePrefix("Gemini ") + "  " + value, -1, 13f)
            }
            if (rows.first().stale(now)) line("Stale", 0xFFFFCE68.toInt(), 11f)
        }
        val layout = Layout.Builder().setRoot(column.build()).build()
        return Futures.immediateFuture(Tile.Builder().setResourcesVersion("1")
            .setFreshnessIntervalMillis(300000).setTileTimeline(Timeline.fromLayoutElement(layout.root!!)).build())
    }
}
