package de.heinz.reheinz338

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

/** Eigene Farbwelt: dunkles Metall, Holzwangen, rote 7-Segment-Anzeigen, Bernstein-LEDs. */
object Pal {
    val Bg = Color(0xFF15110E)
    val PanelTop = Color(0xFF3A352F)
    val PanelBottom = Color(0xFF27231F)
    val Edge = Color(0xFF574F46)
    val Amber = Color(0xFFFFB020)
    val Red = Color(0xFFFF3B2A)
    val RedDim = Color(0xFF3A0F0A)
    val Txt = Color(0xFFE8DCCB)
    val TxtDim = Color(0xFF8D8272)
    val Pad = Color(0xFF3A3029)
    val Green = Color(0xFF58D26B)
    val WoodLight = Color(0xFF8A5A33)
    val WoodDark = Color(0xFF55331B)
}

fun Modifier.metalPanel(): Modifier =
    this.background(Brush.verticalGradient(listOf(Pal.PanelTop, Pal.PanelBottom)), RoundedCornerShape(4.dp))
        .border(1.dp, Pal.Edge, RoundedCornerShape(4.dp))

@Composable
fun WoodCheek(width: Dp) {
    Box(
        Modifier.width(width).fillMaxHeight()
            .background(Brush.horizontalGradient(listOf(Pal.WoodDark, Pal.WoodLight, Pal.WoodDark)))
            .border(1.dp, Color(0xFF2A190D))
    )
}

@Composable
fun Label(text: String, color: Color = Pal.TxtDim, size: Int = 9, modifier: Modifier = Modifier) {
    Text(text, color = color, fontSize = size.sp, textAlign = TextAlign.Center, maxLines = 1, modifier = modifier)
}

/** Drehregler: senkrecht ziehen, Doppeltipp = Grundwert. Wert 0..1. */
@Composable
fun Knob(label: String, value: Float, def: Float, size: Dp, onChange: (Float) -> Unit) {
    val state = remember { mutableFloatStateOf(value) }
    LaunchedEffect(value) { state.floatValue = value }
    var v by state
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 2.dp)) {
        Canvas(
            Modifier.size(size)
                .pointerInput(Unit) {
                    detectVerticalDragGestures { _, dy ->
                        v = (v - dy / 260f).coerceIn(0f, 1f)
                        onChange(v)
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = {
                        v = def
                        onChange(v)
                    })
                }
        ) {
            val r = this.size.minDimension / 2f
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            drawCircle(Color(0xFF16120F), r)
            drawCircle(Brush.radialGradient(listOf(Color(0xFF5A5149), Color(0xFF2B2622)), c, r), r * 0.8f, c)
            drawArc(Pal.RedDim, 135f, 270f, false, Offset(c.x - r * 0.92f, c.y - r * 0.92f), Size(r * 1.84f, r * 1.84f), style = Stroke(r * 0.12f, cap = StrokeCap.Round))
            drawArc(Pal.Amber, 135f, 270f * v, false, Offset(c.x - r * 0.92f, c.y - r * 0.92f), Size(r * 1.84f, r * 1.84f), style = Stroke(r * 0.12f, cap = StrokeCap.Round))
            val a = Math.toRadians((135.0 + 270.0 * v))
            drawLine(Pal.Txt, Offset(c.x + (r * 0.25f) * cos(a).toFloat(), c.y + (r * 0.25f) * sin(a).toFloat()), Offset(c.x + (r * 0.72f) * cos(a).toFloat(), c.y + (r * 0.72f) * sin(a).toFloat()), r * 0.14f, StrokeCap.Round)
        }
        Label(label)
    }
}

private val SEG = mapOf(
    '0' to "abcdef", '1' to "bc", '2' to "abdeg", '3' to "abcdg", '4' to "bcfg", '5' to "acdfg",
    '6' to "acdefg", '7' to "abc", '8' to "abcdefg", '9' to "abcdfg", '-' to "g", ' ' to "",
    'A' to "abcefg", 'B' to "cdefg", 'C' to "adef", 'D' to "bcdeg", 'E' to "adefg", 'F' to "aefg", 'P' to "abefg", 'S' to "acdfg"
)

/** Rote 7-Segment-Anzeige. */
@Composable
fun SevenSeg(text: String, height: Dp) {
    val cell = height * 0.6f
    Canvas(Modifier.width(cell * text.length).height(height)) {
        val cw = this.size.width / text.length
        val h = this.size.height
        val sw = h * 0.1f
        for ((i, ch) in text.withIndex()) {
            val on = SEG[ch.uppercaseChar()] ?: ""
            val x0 = i * cw
            fun seg(k: Char, a: Offset, b: Offset) {
                drawLine(if (on.contains(k)) Pal.Red else Pal.RedDim, Offset(x0 + a.x, a.y), Offset(x0 + b.x, b.y), sw, StrokeCap.Round)
            }
            val l = cw * 0.18f
            val rr = cw * 0.82f
            val t = h * 0.08f
            val m = h * 0.5f
            val bt = h * 0.92f
            seg('a', Offset(l + sw, t), Offset(rr - sw, t))
            seg('b', Offset(rr, t + sw), Offset(rr, m - sw * 0.6f))
            seg('c', Offset(rr, m + sw * 0.6f), Offset(rr, bt - sw))
            seg('d', Offset(l + sw, bt), Offset(rr - sw, bt))
            seg('e', Offset(l, m + sw * 0.6f), Offset(l, bt - sw))
            seg('f', Offset(l, t + sw), Offset(l, m - sw * 0.6f))
            seg('g', Offset(l + sw, m), Offset(rr - sw, m))
        }
    }
}

/** Kleiner Schalter/Taster mit LED-Farbe. */
@Composable
fun Btn(text: String, on: Boolean, modifier: Modifier = Modifier, onColor: Color = Pal.Amber, onClick: () -> Unit) {
    Box(
        modifier.background(if (on) onColor else Pal.Pad, RoundedCornerShape(3.dp))
            .border(1.dp, Pal.Edge, RoundedCornerShape(3.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (on) Pal.Bg else Pal.Txt, fontSize = 10.sp, maxLines = 1) }
}

/** Ein Schritt-Taster mit Abspiel-LED. */
@Composable
fun StepPad(on: Boolean, playhead: Boolean, selected: Boolean, label: String, modifier: Modifier, onClick: () -> Unit) {
    val color = when {
        on && playhead -> Pal.Red
        on -> Pal.Amber
        playhead -> Color(0xFF6A4B3A)
        else -> Pal.Pad
    }
    Box(
        modifier.background(color, RoundedCornerShape(3.dp))
            .border(if (selected) 2.dp else 1.dp, if (selected) Pal.Txt else Pal.Edge, RoundedCornerShape(3.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { if (label.isNotEmpty()) Text(label, color = Pal.Bg, fontSize = 8.sp, maxLines = 1) }
}

/** Senkrechter Balken-Regler fuer die 16 PCF-Stufen. */
@Composable
fun BarSlider(value: Float, modifier: Modifier, onChange: (Float) -> Unit) {
    var v by remember { mutableFloatStateOf(value) }
    Box(
        modifier.background(Pal.Pad, RoundedCornerShape(2.dp))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { o -> v = (1f - o.y / size.height).coerceIn(0f, 1f); onChange(v) },
                    onDrag = { c, _ -> v = (1f - c.position.y / size.height).coerceIn(0f, 1f); onChange(v) }
                )
            }
            .pointerInput(Unit) {
                detectTapGestures { o -> v = (1f - o.y / size.height).coerceIn(0f, 1f); onChange(v) }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Pal.Amber, Offset(0f, this.size.height * (1f - v)), Size(this.size.width, this.size.height * v))
        }
    }
}

/** Stereo-Spitzenanzeige (zwei senkrechte Balken). */
@Composable
fun Meter(l: Float, r: Float, modifier: Modifier) {
    Canvas(modifier.background(Color(0xFF100D0B), RoundedCornerShape(2.dp))) {
        val w = this.size.width / 2f
        fun bar(i: Int, v: Float) {
            val h = this.size.height * v.coerceIn(0f, 1f)
            val col = if (v > 0.92f) Pal.Red else if (v > 0.7f) Pal.Amber else Pal.Green
            drawRect(col, Offset(i * w + 2f, this.size.height - h), Size(w - 4f, h))
        }
        bar(0, l)
        bar(1, r)
    }
}

@Composable
fun HRow(spacing: Dp = 4.dp, content: @Composable RowScope.() -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(spacing), verticalAlignment = Alignment.CenterVertically) { content() }
}

private val WHITE_SEMI = intArrayOf(0, 2, 4, 5, 7, 9, 11)

private fun hasBlackAfter(i: Int, whites: Int) = i < whites - 1 && (i % 7) in setOf(0, 1, 3, 4, 5)

/** Klaviertastatur: 'whites' weisse Tasten ab 'baseNote' (C). 'active' = MIDI-Note, die hervorgehoben wird (oder -1). */
@Composable
fun Piano(baseNote: Int, whites: Int, active: Int, modifier: Modifier, onKey: (Int) -> Unit) {
    val cb by rememberUpdatedState(onKey)
    fun whiteNote(i: Int) = baseNote + (i / 7) * 12 + WHITE_SEMI[i % 7]
    Canvas(
        modifier.pointerInput(baseNote, whites) {
            detectTapGestures { o ->
                val w = size.width / whites.toFloat()
                var hit = -1
                // schwarze Tasten zuerst
                if (o.y < size.height * 0.62f) {
                    for (i in 0 until whites) {
                        if (hasBlackAfter(i, whites) && kotlin.math.abs(o.x - (i + 1) * w) < w * 0.3f) { hit = whiteNote(i) + 1; break }
                    }
                }
                if (hit < 0) hit = whiteNote((o.x / w).toInt().coerceIn(0, whites - 1))
                cb(hit)
            }
        }
    ) {
        val w = this.size.width / whites
        val h = this.size.height
        for (i in 0 until whites) {
            drawRect(if (whiteNote(i) == active) Pal.Amber else Pal.Txt, Offset(i * w + 1f, 0f), Size(w - 2f, h))
        }
        for (i in 0 until whites) {
            if (hasBlackAfter(i, whites)) {
                drawRect(if (whiteNote(i) + 1 == active) Pal.Amber else Color(0xFF14100D), Offset((i + 1) * w - w * 0.3f, 0f), Size(w * 0.6f, h * 0.62f))
            }
        }
    }
}
