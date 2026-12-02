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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

/** Gebuerstete Gehaeuseflaeche einer Zone mit dunkler Stahlkante. */
fun Modifier.zoneBg(z: Zone): Modifier =
    this.background(HW.brushedBrush(z)).border(HW.G.bevelWidthDp.dp, HW.C.steelFrame)

/** Holzwange mit Maserung. */
@Composable
fun WoodCheek(width: Dp) {
    Canvas(Modifier.width(width).fillMaxHeight()) {
        drawRect(HW.woodBrush)
        var y = 3f
        var k = 0
        while (y < size.height) {
            drawLine(if (k % 3 == 0) HW.C.woodGrainDark else HW.C.woodGrainLight, Offset(size.width * 0.15f, y), Offset(size.width * 0.85f, y + (k % 5) - 2f), 1f)
            y += 6f + (k % 4) * 3f
            k++
        }
        drawRect(HW.C.woodShadow, style = Stroke(2f))
    }
}

@Composable
fun Label(text: String, color: Color, size: Int = HW.S.label, modifier: Modifier = Modifier) {
    Text(text, color = color, fontSize = (size * HW.G.fontScale).sp, textAlign = TextAlign.Center, maxLines = 1, modifier = modifier)
}

/** Titelbalken (PATTERN, MIX, PCF ...) mit optionaler Status-LED rechts. */
@Composable
fun TitleBar(text: String, color: Color, modifier: Modifier = Modifier, led: Boolean? = null) {
    Row(
        modifier.fillMaxWidth().height(HW.S.titleBar).background(color).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = HW.C.titleText, fontSize = (HW.S.title * HW.G.fontScale).sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
        if (led != null) Led(led, HW.C.ledGreen, 6.dp)
    }
}

@Composable
fun Led(on: Boolean, color: Color, size: Dp = 7.dp) {
    Box(Modifier.size(size).background(if (on) color else HW.C.ledOffDark, CircleShape).border(1.dp, HW.C.steelShadow, CircleShape))
}

internal fun knobColors(s: KnobStyle): Pair<Color, Color> = when (s) {
    KnobStyle.SILVER -> HW.C.knobSilverTop to HW.C.knobSilverBottom
    KnobStyle.DARK -> HW.C.knobDarkTop to HW.C.knobDarkBottom
    KnobStyle.RED -> HW.C.knobRedTop to HW.C.knobRedBottom
    KnobStyle.BLACK -> HW.C.knobBlackTop to HW.C.knobBlackBottom
}

/** Drehregler: senkrecht ziehen, Doppeltipp = Grundwert. Wert 0..1. Skalenstriche und weisser Zeiger. */
@Composable
fun Knob(label: String, value: Float, def: Float, size: Dp, zone: Zone, style: KnobStyle = zone.knob, onChange: (Float) -> Unit) {
    val state = remember { mutableFloatStateOf(value) }
    LaunchedEffect(value) { state.floatValue = value }
    var v by state
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 2.dp)) {
        Canvas(
            Modifier.size(size + 6.dp)
                .pointerInput(Unit) {
                    detectVerticalDragGestures { _, dy ->
                        v = (v - dy / 260f).coerceIn(0f, 1f)
                        onChange(v)
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { v = def; onChange(v) })
                }
        ) {
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            val outer = this.size.minDimension / 2f
            val r = outer * 0.78f
            // Skalenstriche
            for (i in 0..10) {
                val a = Math.toRadians(135.0 + 270.0 * i / 10.0)
                val ca = cos(a).toFloat(); val sa = sin(a).toFloat()
                drawLine(zone.tick, Offset(c.x + outer * 0.84f * ca, c.y + outer * 0.84f * sa), Offset(c.x + outer * ca, c.y + outer * sa), 1.2f)
            }
            val (top, bot) = knobColors(style)
            drawCircle(HW.C.knobShadow, r + 1.5f, Offset(c.x, c.y + 1.5f))
            drawCircle(Brush.verticalGradient(listOf(top, bot), c.y - r, c.y + r), r, c)
            drawCircle(HW.C.steelShadow, r, c, style = Stroke(1f))
            val a = Math.toRadians(135.0 + 270.0 * v)
            val p0 = Offset(c.x + r * 0.2f * cos(a).toFloat(), c.y + r * 0.2f * sin(a).toFloat())
            val p1 = Offset(c.x + r * 0.9f * cos(a).toFloat(), c.y + r * 0.9f * sin(a).toFloat())
            drawLine(HW.C.knobPointerUnder, p0, p1, r * 0.22f, StrokeCap.Round)
            drawLine(HW.C.knobPointer, p0, p1, r * 0.13f, StrokeCap.Round)
        }
        if (label.isNotEmpty()) Label(label, zone.label)
    }
}

private val SEG = mapOf(
    '0' to "abcdef", '1' to "bc", '2' to "abdeg", '3' to "abcdg", '4' to "bcfg", '5' to "acdfg",
    '6' to "acdefg", '7' to "abc", '8' to "abcdefg", '9' to "abcdfg", '-' to "g", ' ' to "",
    'A' to "abcefg", 'B' to "cdefg", 'C' to "adef", 'D' to "bcdeg", 'E' to "adefg", 'F' to "aefg", 'P' to "abefg", 'S' to "acdfg"
)

/** Rote 7-Segment-Anzeige in vertiefter dunkler Mulde, mit Leuchthof. */
@Composable
fun SevenSeg(text: String, height: Dp) {
    val cell = height * 0.6f
    Canvas(
        Modifier.width(cell * text.length + 6.dp).height(height + 6.dp)
            .background(HW.C.ledWell, RoundedCornerShape(2.dp)).border(1.dp, HW.C.steelShadow, RoundedCornerShape(2.dp))
    ) {
        val pad = 3.dp.toPx()
        val cw = (this.size.width - 2 * pad) / text.length
        val h = this.size.height - 2 * pad
        val sw = h * 0.1f
        for ((i, ch) in text.withIndex()) {
            val on = SEG[ch.uppercaseChar()] ?: ""
            val x0 = pad + i * cw
            fun seg(k: Char, a: Offset, b: Offset) {
                val lit = on.contains(k)
                val pa = Offset(x0 + a.x, pad + a.y)
                val pb = Offset(x0 + b.x, pad + b.y)
                if (lit) drawLine(HW.C.ledGlow, pa, pb, sw * 2.2f, StrokeCap.Round)
                drawLine(if (lit) HW.C.ledOn else HW.C.ledOff, pa, pb, sw, StrokeCap.Round)
            }
            val l = cw * 0.18f; val rr = cw * 0.82f
            val t = h * 0.08f; val m = h * 0.5f; val bt = h * 0.92f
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

/** Metalltaster; leuchtet im 'on'-Zustand in der uebergebenen LED-Farbe. */
@Composable
fun Btn(text: String, on: Boolean, zone: Zone, modifier: Modifier = Modifier, onColor: Color = HW.C.keyActive, h: Dp = HW.S.keyHeight, onClick: () -> Unit) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        (if (h.isSpecified) modifier.height(h) else modifier)
            .background(if (on) Brush.verticalGradient(listOf(onColor, onColor)) else HW.keyBrush(zone), shape)
            .border(HW.G.bevelWidthDp.dp, HW.C.keyBorder, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (on) HW.C.titleText else zone.keyText, fontSize = (HW.S.key * HW.G.fontScale).sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
}

/** Gummi-Schritttaster. 'offColor'/'onColor' kommen aus dem Theme der aufrufenden Zone. */
@Composable
fun Pad(on: Boolean, playhead: Boolean, selected: Boolean, label: String, offColor: Color, onColor: Color, modifier: Modifier, led: Boolean = false, onClick: () -> Unit) {
    val color = when {
        on && playhead -> HW.C.bassPadPlay
        on -> onColor
        else -> offColor
    }
    val shape = RoundedCornerShape(3.dp)
    Box(
        modifier.background(color, shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) HW.C.selection else HW.C.keyBorder, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (label.isNotEmpty()) Text(label, color = HW.C.selection, fontSize = HW.S.note.sp, maxLines = 1)
        if (led) Box(Modifier.align(Alignment.TopCenter).padding(top = 2.dp)) { Led(on || playhead, if (playhead) HW.C.ledAmber else HW.C.d2PadLed, 5.dp) }
    }
}

/** Senkrechter Balken fuer die 16 PCF-Stufen. */
@Composable
fun BarSlider(value: Float, modifier: Modifier, onChange: (Float) -> Unit) {
    var v by remember { mutableFloatStateOf(value) }
    Box(
        modifier.background(HW.C.pcfBarBg, RoundedCornerShape(2.dp))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { o -> v = (1f - o.y / size.height).coerceIn(0f, 1f); onChange(v) },
                    onDrag = { c, _ -> v = (1f - c.position.y / size.height).coerceIn(0f, 1f); onChange(v) }
                )
            }
            .pointerInput(Unit) { detectTapGestures { o -> v = (1f - o.y / size.height).coerceIn(0f, 1f); onChange(v) } }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(HW.C.pcfBar, Offset(0f, this.size.height * (1f - v)), Size(this.size.width, this.size.height * v))
        }
    }
}

/** Senkrechter Fader mit Kappe (Lautstaerke, PCF-Regler, Shuffle). */
@Composable
fun Fader(label: String, value: Float, def: Float, zone: Zone, modifier: Modifier, onChange: (Float) -> Unit) {
    val state = remember { mutableFloatStateOf(value) }
    LaunchedEffect(value) { state.floatValue = value }
    var v by state
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier.weight(1f).width(22.dp)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { o -> v = (1f - o.y / size.height).coerceIn(0f, 1f); onChange(v) },
                        onDrag = { c, _ -> v = (1f - c.position.y / size.height).coerceIn(0f, 1f); onChange(v) }
                    )
                }
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { v = def; onChange(v) }) }
        ) {
            val cx = this.size.width / 2f
            val capH = 12.dp.toPx()
            val travel = this.size.height - capH
            drawRect(HW.C.faderSlot, Offset(cx - 2f, capH / 2f), Size(4f, travel))
            val y = travel * (1f - v)
            drawRect(HW.C.faderCap, Offset(1f, y), Size(this.size.width - 2f, capH))
            drawLine(HW.C.faderCapLine, Offset(1f, y + capH / 2f), Offset(this.size.width - 1f, y + capH / 2f), 1.5f)
        }
        if (label.isNotEmpty()) Label(label, zone.label)
    }
}

/** Stereo-Spitzenanzeige: zwei senkrechte Balken. */
@Composable
fun Meter(l: Float, r: Float, modifier: Modifier) {
    Canvas(modifier.background(HW.C.meterBg, RoundedCornerShape(2.dp))) {
        val w = this.size.width / 2f
        fun bar(i: Int, v: Float) {
            val h = this.size.height * v.coerceIn(0f, 1f)
            val col = if (v > 0.92f) HW.C.meterRed else if (v > 0.7f) HW.C.meterYellow else HW.C.meterGreen
            drawRect(col, Offset(i * w + 2f, this.size.height - h), Size(w - 4f, h))
        }
        bar(0, l); bar(1, r)
    }
}

/** Gain-Reduction-LED-Kette (waagerecht, 10 LEDs, 2 dB je LED). */
@Composable
fun GrChain(gr: Float, modifier: Modifier) {
    Canvas(modifier.background(HW.C.meterBg, RoundedCornerShape(2.dp))) {
        val n = 10
        val w = this.size.width / n
        for (i in 0 until n) {
            val on = gr >= (i + 1) * 2f - 1f
            val col = if (i >= 7) HW.C.ledRed else if (i >= 4) HW.C.ledAmber else HW.C.ledGreen
            drawRect(if (on) col else HW.C.ledOffDark, Offset(i * w + 2f, 3f), Size(w - 4f, this.size.height - 6f))
        }
    }
}

@Composable
fun HRow(spacing: Dp = 4.dp, content: @Composable RowScope.() -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(spacing), verticalAlignment = Alignment.CenterVertically) { content() }
}

private val WHITE_SEMI = intArrayOf(0, 2, 4, 5, 7, 9, 11)
private fun hasBlackAfter(i: Int, whites: Int) = i < whites - 1 && (i % 7) in setOf(0, 1, 3, 4, 5)

/** Klaviertastatur: 'whites' weisse Tasten ab 'baseNote' (C). 'active' = hervorgehobene MIDI-Note oder -1. */
@Composable
fun Piano(baseNote: Int, whites: Int, active: Int, modifier: Modifier, onKey: (Int) -> Unit) {
    val cb by rememberUpdatedState(onKey)
    fun whiteNote(i: Int) = baseNote + (i / 7) * 12 + WHITE_SEMI[i % 7]
    Canvas(
        modifier.background(HW.C.pianoWell).pointerInput(baseNote, whites) {
            detectTapGestures { o ->
                val w = size.width / whites.toFloat()
                var hit = -1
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
        for (i in 0 until whites) drawRect(if (whiteNote(i) == active) HW.C.pianoActive else HW.C.pianoWhite, Offset(i * w + 1f, 0f), Size(w - 2f, h))
        for (i in 0 until whites) if (hasBlackAfter(i, whites))
            drawRect(if (whiteNote(i) + 1 == active) HW.C.pianoActive else HW.C.pianoBlack, Offset((i + 1) * w - w * 0.3f, 0f), Size(w * 0.6f, h * 0.62f))
    }
}

/** Reiner Anzeige-Regler (ohne Bedienung) fuer die Wand. */
@Composable
fun MiniKnob(value: Float, size: Dp, zone: Zone, style: KnobStyle = zone.knob) {
    Canvas(Modifier.size(size)) {
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val r = this.size.minDimension / 2f
        val (top, bot) = knobColors(style)
        drawCircle(Brush.verticalGradient(listOf(top, bot), c.y - r, c.y + r), r, c)
        drawCircle(HW.C.steelShadow, r, c, style = Stroke(1f))
        val a = Math.toRadians(135.0 + 270.0 * value.coerceIn(0f, 1f))
        drawLine(HW.C.knobPointer, Offset(c.x + r * 0.15f * cos(a).toFloat(), c.y + r * 0.15f * sin(a).toFloat()),
            Offset(c.x + r * 0.9f * cos(a).toFloat(), c.y + r * 0.9f * sin(a).toFloat()), r * 0.18f, StrokeCap.Round)
    }
}
