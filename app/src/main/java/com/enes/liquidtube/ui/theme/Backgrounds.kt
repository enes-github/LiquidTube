package com.enes.liquidtube.ui.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** One painted layer of a background: an ellipse gradient or a straight one. */
class WashLayer(val radial: Boolean, val x: Float, val y: Float, val w: Float, val h: Float, val angle: Float, val stops: List<Triple<Float, String, Float>>)

class Wash(val id: String, val name: String, val group: String, val rank: Int, val tint: Color?, val layers: List<WashLayer>)

/**
 * The account backgrounds. The list lives on the server, so new ones appear without an app update; a copy
 * ships with the app and the last download is kept for offline use. Your choice is stored by its id.
 */
object Backgrounds {
    var list by mutableStateOf<List<Wash>>(emptyList())
        private set

    private fun cache(context: Context) = File(context.filesDir, "backgrounds.json")

    /** Reads what is on the phone, then asks the server for the current list. */
    fun load(context: Context) {
        val app = context.applicationContext
        val bundled = runCatching { parse(app.assets.open("backgrounds.json").bufferedReader().use { it.readText() }) }.getOrDefault(emptyList())
        val saved = runCatching { parse(cache(app).readText()) }.getOrDefault(emptyList())
        list = if (saved.size >= bundled.size) saved else bundled
        Thread {
            runCatching {
                val c = java.net.URL("https://yilansoft.com/yilansoft/api/v1/backgrounds").openConnection() as java.net.HttpURLConnection
                c.connectTimeout = 8000
                c.readTimeout = 8000
                val text = c.inputStream.bufferedReader().use { it.readText() }
                val fresh = parse(text)
                if (fresh.isNotEmpty()) {
                    cache(app).writeText(text)
                    list = fresh
                }
            }
        }.apply { isDaemon = true }.start()
    }

    /** Anything that can't be read is left out rather than breaking the page. */
    private fun parse(text: String): List<Wash> {
        val a = JSONArray(text)
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val layers = o.getJSONArray("layers")
            Wash(
                o.getString("id"), o.getString("name"), o.optString("group", "More"), o.optInt("rank", 9),
                if (o.isNull("tint")) null else color(o.getString("tint")),
                (0 until layers.length()).mapNotNull { layer(layers.getJSONObject(it)) },
            )
        }
    }

    private fun layer(o: JSONObject): WashLayer? = runCatching {
        val s = o.getJSONArray("stops")
        val stops = (0 until s.length()).map { i -> s.getJSONArray(i).let { Triple(it.getDouble(0).toFloat(), it.getString(1), it.getDouble(2).toFloat()) } }
        require(stops.size >= 2)
        WashLayer(
            o.getString("t") == "r",
            o.optDouble("x", 0.5).toFloat(), o.optDouble("y", 0.5).toFloat(),
            o.optDouble("w", 1.0).toFloat(), o.optDouble("h", 0.5).toFloat(),
            o.optDouble("angle", 180.0).toFloat(), stops,
        )
    }.getOrNull()

    private fun color(hex: String) = Color(android.graphics.Color.parseColor(hex))

    /** The page under the layers: the theme's background, tinted. */
    fun base(wash: Wash, background: Color, dark: Boolean): Color =
        wash.tint?.let { lerp(background, it, if (dark) 0.55f else 0.14f) } ?: background

    /** Paints the layers over [base]; light pages get about two thirds of their strength. */
    fun DrawScope.paint(wash: Wash, accent: Color, dark: Boolean) {
        val strength = if (dark) 1f else 0.65f
        for (layer in wash.layers) {
            val stops = layer.stops.map { (at, hex, alpha) ->
                at to (if (hex == "accent") accent else runCatching { color(hex) }.getOrDefault(accent)).copy(alpha = (alpha * strength).coerceIn(0f, 1f))
            }.toTypedArray()
            if (layer.radial) {
                val center = Offset(size.width * layer.x, size.height * layer.y)
                val rx = (size.width * layer.w).coerceAtLeast(1f)
                val ry = (size.height * layer.h).coerceAtLeast(1f)
                // An ellipse is a circle squeezed about its own centre.
                scale(1f, ry / rx, pivot = center) {
                    drawCircle(Brush.radialGradient(*stops, center = center, radius = rx), radius = rx, center = center)
                }
            } else {
                // The same direction and length CSS uses for an angle.
                val radians = layer.angle * PI.toFloat() / 180f
                val direction = Offset(sin(radians), -cos(radians))
                val half = (abs(size.width * sin(radians)) + abs(size.height * cos(radians))) / 2f
                val middle = Offset(size.width / 2f, size.height / 2f)
                drawRect(Brush.linearGradient(*stops, start = middle - direction * half, end = middle + direction * half))
            }
        }
    }
}
