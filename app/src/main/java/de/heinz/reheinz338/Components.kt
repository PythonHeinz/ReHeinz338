package de.heinz.reheinz338

import androidx.compose.ui.draw.clip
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
import androidx.compose.foundation.layout.wrapContentWidth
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
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.drawText
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

/** Gebuerstete Gehaeuseflaeche einer Zone mit dunkler Stahlkante. */
fun Modifier.zoneBg(z: Zone): Modifier = this.drawBehind {
    drawRect(HW.brushedBrush(z))
    val step = HW.G.grainStepDp.dp.toPx()
    var y = 0f
    var k = 0
    while (y < size.height) {
        drawLine(if (k % 2 == 0) HW.C.grainLight else HW.C.grainDark, Offset(0f, y), Offset(size.width, y), 1f)
        y += step
        k++
    }
}

/** Eingelassene Wanne: dunkler Boden, dunkle Kante oben/links, feine Lichtkante unten/rechts. */
fun Modifier.well(fill: Color = HW.C.wellFill, r: Dp = 2.dp): Modifier = this.drawBehind {
    val rp = r.toPx()
    val w = HW.G.wellEdgeDp.dp.toPx()
    drawRoundRect(fill, cornerRadius = CornerRadius(rp))
    drawLine(HW.C.bevelShadow, Offset(rp, w / 2), Offset(size.width, w / 2), w)
    drawLine(HW.C.bevelShadow, Offset(w / 2, rp), Offset(w / 2, size.height), w)
    drawLine(HW.C.bevelLight, Offset(0f, size.height - w / 2), Offset(size.width, size.height - w / 2), w)
    drawLine(HW.C.bevelLight, Offset(size.width - w / 2, 0f), Offset(size.width - w / 2, size.height), w)
}

/** Vier Schlitzschrauben in den Ecken (ueber dem Inhalt gezeichnet). */
fun Modifier.screws(): Modifier = this.drawWithContent {
    drawContent()
    val r = HW.G.screwDp.dp.toPx() / 2f
    val inset = r + 3.dp.toPx()
    val pts = listOf(Offset(inset, inset), Offset(size.width - inset, inset), Offset(inset, size.height - inset), Offset(size.width - inset, size.height - inset))
    val angles = doubleArrayOf(20.0, -35.0, 60.0, -10.0)
    for ((i, p) in pts.withIndex()) {
        drawCircle(HW.C.knobShadow, r + 0.8f, Offset(p.x + 0.8f, p.y + 1.2f))
        drawCircle(Brush.verticalGradient(listOf(HW.C.screwTop, HW.C.screwBottom), p.y - r, p.y + r), r, p)
        val a = Math.toRadians(angles[i])
        val dx = (r * 0.8f * cos(a)).toFloat(); val dy = (r * 0.8f * sin(a)).toFloat()
        drawLine(HW.C.screwSlot, Offset(p.x - dx, p.y - dy), Offset(p.x + dx, p.y + dy), 1.2f, StrokeCap.Round)
    }
}

/** Feine Siebdruck-Trennlinie innerhalb einer Frontplatte. */
@Composable
fun Silk(z: Zone) {
    Box(Modifier.fillMaxWidth().height(HW.G.silkLineDp.dp).background(z.label.copy(alpha = 0.5f)))
}

@Composable
fun LedDot(on: Boolean, color: Color) {
    val s = HW.G.ledDotSize.dp
    Box(Modifier.size(s).background(if (on) color else HW.C.ledOffDark, CircleShape))
}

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
fun Label(text: String, color: Color, size: Float = HW.G.silkscreenTextSize, modifier: Modifier = Modifier) {
    Text(text, color = color, fontSize = (size * HW.G.fontScale).sp, letterSpacing = (if (size < 7f) 0.1f else HW.G.silkLetterSpacing).sp, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, modifier = modifier)
}

/** Titelbalken (PATTERN, MIX, PCF ...) mit optionaler Status-LED rechts. */
@Composable
fun TitleBar(text: String, color: Color, modifier: Modifier = Modifier, led: Boolean? = null, inset: Dp = HW.G.titleInsetDp.dp, textSize: Float = HW.S.title.toFloat(), trailing: (@Composable RowScope.() -> Unit)? = null, leading: (@Composable RowScope.() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().height(HW.S.titleBar).background(color).padding(start = inset, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) { leading(); androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp)) }
        Text(text, color = HW.C.titleText, fontSize = (textSize * HW.G.fontScale).sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f))
        if (trailing != null) trailing()
        if (led != null) StatusWindow(led)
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
    KnobStyle.WHITE -> HW.C.knobWhiteTop to HW.C.knobWhiteBottom
}

/** Drehregler: senkrecht ziehen, Doppeltipp = Grundwert. Wert 0..1. Skalenstriche und weisser Zeiger. */
/** Zaehler der Song-Automation: wer ihn liest, wird bei jedem Automationsereignis neu gezeichnet und liest seine Reglerwerte neu aus der Engine. */
val LocalAutoTick = androidx.compose.runtime.compositionLocalOf { 0 }

@Composable
fun Knob(label: String, value: Float, def: Float, size: Dp, zone: Zone, style: KnobStyle = zone.knob, labelSize: Float = HW.G.silkscreenTextSize, ticks: Boolean = true, pointerColor: Color? = null, knurl: Boolean = false, labelAbove: Boolean = false, onChange: (Float) -> Unit) {
    val state = remember { mutableFloatStateOf(value) }
    LaunchedEffect(value) { state.floatValue = value }
    var v by state
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 2.dp)) {
        if (labelAbove && label.isNotEmpty()) Label(label, zone.label, labelSize, Modifier.wrapContentWidth(unbounded = true))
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
            if (ticks) for (i in 0..10) {
                val a = Math.toRadians(135.0 + 270.0 * i / 10.0)
                val ca = cos(a).toFloat(); val sa = sin(a).toFloat()
                drawLine(zone.tick, Offset(c.x + outer * 0.80f * ca, c.y + outer * 0.80f * sa), Offset(c.x + outer * ca, c.y + outer * sa), 2.1f, StrokeCap.Round)
            }
            val (top, bot) = knobColors(style)
            val dx = HW.G.knobShadowDx.dp.toPx(); val dy = HW.G.knobShadowDy.dp.toPx()
            drawCircle(HW.C.knobShadow.copy(alpha = 0.22f), r + 3f, Offset(c.x + dx, c.y + dy))
            drawCircle(HW.C.knobShadow.copy(alpha = 0.35f), r + 1.2f, Offset(c.x + dx * 0.6f, c.y + dy * 0.6f))
            val hi = lerp(top, Color.White, HW.G.knobGloss)
            drawCircle(Brush.radialGradient(listOf(hi, top, bot), Offset(c.x - r * 0.3f, c.y - r * 0.35f), r * 1.5f), r, c)
            if (knurl) for (i in 0 until 28) {
                val ka = Math.toRadians(i * 360.0 / 28)
                drawLine(Color.White.copy(alpha = 0.14f), Offset(c.x + r * 0.84f * cos(ka).toFloat(), c.y + r * 0.84f * sin(ka).toFloat()), Offset(c.x + r * 0.97f * cos(ka).toFloat(), c.y + r * 0.97f * sin(ka).toFloat()), 1.2f)
            }
            drawCircle(HW.C.steelShadow, r, c, style = Stroke(1f))
            val a = Math.toRadians(135.0 + 270.0 * v)
            val p0 = Offset(c.x + r * 0.2f * cos(a).toFloat(), c.y + r * 0.2f * sin(a).toFloat())
            val p1 = Offset(c.x + r * 0.9f * cos(a).toFloat(), c.y + r * 0.9f * sin(a).toFloat())
            drawLine(HW.C.knobPointerUnder, p0, p1, r * 0.22f, StrokeCap.Round)
            drawLine(pointerColor ?: HW.C.knobPointer, p0, p1, r * 0.13f, StrokeCap.Round)
        }
        if (!labelAbove && label.isNotEmpty()) Label(label, zone.label, labelSize, Modifier.wrapContentWidth(unbounded = true))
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
        Modifier.width(cell * text.length + 6.dp).height(height + 6.dp).well(HW.C.ledWell)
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

/** Kompakter 3D-Taster in dunklem Schacht. Zustand 'on' = gedrueckt + LED-Punkt in 'onColor'; fill = Taster ganz einfaerben (Reiter, Auswahl). */
@Composable
fun Btn(text: String, on: Boolean, zone: Zone, modifier: Modifier = Modifier, onColor: Color = HW.C.keyActive, h: Dp = HW.S.keyHeight, fill: Boolean = false, textSize: Float = HW.S.key.toFloat(), glow: Pair<Color, Color>? = null, glowText: Color? = null, repeat: Boolean = false, onClick: () -> Unit) {
    val inset = HW.G.buttonInsetPadding.dp
    val outer = if (h.isSpecified) modifier.height(h) else modifier
    val click by rememberUpdatedState(onClick)
    val press = if (repeat) Modifier.pointerInput(Unit) {
        // Gedrueckt halten: erst ein Schritt, nach kurzer Pause immer schneller wiederholen
        detectTapGestures(onPress = {
            click()
            val job = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                kotlinx.coroutines.delay(400)
                var d = 150L
                while (true) { click(); kotlinx.coroutines.delay(d); d = (d - 12).coerceAtLeast(35) }
            }
            tryAwaitRelease()
            job.cancel()
        })
    } else Modifier.clickable(onClick = onClick)
    Box(outer.background(HW.C.shaft, RoundedCornerShape(3.dp)).then(press).padding(inset)) {
        val keyShape = RoundedCornerShape(2.dp)
        Box(
            Modifier.fillMaxSize().clip(keyShape)
                .then(if (glow != null && on) Modifier.backlight(glow.first, glow.second) else Modifier.background(if (fill && on) Brush.verticalGradient(listOf(onColor, onColor)) else HW.keyBrush(zone, on), keyShape))
                .border(HW.G.bevelWidthDp.dp, if (on) HW.C.bevelShadow else HW.C.bevelLight, keyShape),
            contentAlignment = Alignment.Center
        ) {
            Text(text, color = if (glow != null && on && glowText != null) glowText else if (fill && on) HW.C.titleText else zone.keyText, fontSize = (textSize * HW.G.fontScale).sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, modifier = Modifier.padding(horizontal = 1.dp))
            if (!fill) Box(Modifier.align(if (h.isSpecified && h >= 26.dp) Alignment.TopCenter else Alignment.TopEnd).padding(top = 1.5.dp, end = if (h.isSpecified && h >= 26.dp) 0.dp else 2.dp)) { LedDot(on, onColor) }
        }
    }
}

/** Gummi-Schritttaster mit optionaler LED. 'offColor'/'onColor' kommen aus dem Theme der aufrufenden Zone. */
@Composable
fun Pad(on: Boolean, playhead: Boolean, selected: Boolean, label: String, offColor: Color, onColor: Color, modifier: Modifier, ledColor: Color? = null, ledBar: Boolean = false, ledBarFrac: Float = 0.78f, onClick: () -> Unit) {
    val color = when {
        on && playhead -> HW.C.bassPadPlay
        on -> onColor
        playhead -> lerp(offColor, Color.White, HW.C.padPlayLift)
        else -> offColor
    }
    val shape = RoundedCornerShape(3.dp)
    Box(
        modifier.background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(lerp(color, Color.White, 0.22f), color, lerp(color, Color.Black, 0.18f))), shape)
            .border(if (selected) 2.dp else HW.G.bevelWidthDp.dp, if (selected) HW.C.selection else if (on) HW.C.bevelLight else HW.C.bevelShadow, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (label.isNotEmpty()) Text(label, color = HW.C.selection, fontSize = (HW.S.note * HW.G.fontScale).sp, maxLines = 1, softWrap = false)
        if (ledColor != null && ledBar) {
            Box(Modifier.align(Alignment.TopCenter).padding(top = 3.dp).fillMaxWidth(ledBarFrac).height(5.dp)
                .background(if (on) ledColor else if (playhead) HW.C.ledAmber else HW.C.ledOffDark, RoundedCornerShape(1.5.dp))
                .border(1.dp, HW.C.steelShadow, RoundedCornerShape(1.5.dp)))
        } else if (ledColor != null) {
            Box(Modifier.align(Alignment.TopCenter).padding(top = 3.dp)) { Led(on || playhead, if (on) ledColor else HW.C.ledAmber, 6.dp) }
            Box(Modifier.align(Alignment.TopCenter).padding(top = 12.dp).fillMaxWidth(0.6f).height(1.5.dp).background(Color.Black.copy(alpha = 0.4f)))
        }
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
fun Fader(label: String, value: Float, def: Float, zone: Zone, modifier: Modifier, ticks: Boolean = false, onChange: (Float) -> Unit) {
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
            if (ticks) for (i in 0..10) {
                val ty = capH / 2f + travel * i / 10f
                val len = if (i % 5 == 0) 6.dp.toPx() else 4.dp.toPx()
                drawLine(zone.tick, Offset(cx - 4.dp.toPx() - len, ty), Offset(cx - 4.dp.toPx(), ty), 1.2f)
                drawLine(zone.tick, Offset(cx + 4.dp.toPx(), ty), Offset(cx + 4.dp.toPx() + len, ty), 1.2f)
            }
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
    Canvas(modifier.well(HW.C.meterBg)) {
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
    Canvas(modifier.well(HW.C.meterBg)) {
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

private val BLACK_AFTER = setOf(0, 1, 3, 4, 5)   // C#, D#, F#, G#, A# nach Taste 1,2,4,5,6

/**
 * BASS-Klaviatur: 12 weisse Tasten. Tasten 1-8 = Noten C..C (5 schwarze Halbtoene),
 * Tasten 9-12 = Funktionstasten DOWN/UP/ACCENT/SLIDE mit Funktionskasten darueber.
 * Ausgeloest wird nur ueber die stehenden Silber-Taster.
 */
@Composable
fun BassKeyboard(
    baseNote: Int, lit: Int, litColor: Color,
    fnLit: List<Boolean>, fnColor: List<Color>, noteLed: Boolean, restLed: Boolean,
    modifier: Modifier, onNote: (Int) -> Unit, onFn: (Int) -> Unit, onRest: () -> Unit
) {
    val cbN by rememberUpdatedState(onNote)
    val cbF by rememberUpdatedState(onFn)
    val cbR by rememberUpdatedState(onRest)
    val tm = androidx.compose.ui.text.rememberTextMeasurer()
    val cols = 12
    val blackH = 0.5f
    fun whiteNote(i: Int) = baseNote + (i / 7) * 12 + WHITE_SEMI[i % 7]
    val fnNames = listOf("DOWN", "UP", "ACCENT", "SLIDE")
    Canvas(
        modifier.background(HW.C.bassBlackField).pointerInput(baseNote) {
            detectTapGestures { o ->
                val w = size.width / cols.toFloat()
                val h = size.height.toFloat()
                // Pausen-Taster (rechtes Kaestchen); das Notenfeld links ist nur Anzeige (LED), wie bei ReBirth
                if (o.x >= 10.45f * w && o.x <= 11.95f * w && o.y <= h * 0.44f && o.y >= h * 0.1f) { cbR(); return@detectTapGestures }
                for (i in 0 until 7) {
                    if (i in BLACK_AFTER && kotlin.math.abs(o.x - (i + 1) * w) <= w * 0.28f && o.y in h * blackH * 0.1f..h * blackH * 0.98f) { cbN(whiteNote(i) + 1); return@detectTapGestures }
                }
                if (o.y >= h * 0.56f) {
                    val i = (o.x / w).toInt().coerceIn(0, cols - 1)
                    if (kotlin.math.abs(o.x - (i + 0.5f) * w) <= w * 0.32f) { if (i < 8) cbN(whiteNote(i)) else cbF(i - 8) }
                }
            }
        }
    ) {
        val w = size.width / cols
        val h = size.height
        val ledR = 2.75.dp.toPx()                       // 5,5 dp Durchmesser
        val line = HW.C.bassBlackField
        fun led(cx: Float, cy: Float, on: Boolean) {
            drawCircle(HW.C.ledWell, ledR + 1.6.dp.toPx(), Offset(cx, cy))
            drawCircle(if (on) HW.C.ledOn else HW.C.ledOff, ledR, Offset(cx, cy))
            if (on) drawCircle(Color.White.copy(alpha = 0.55f), ledR * 0.3f, Offset(cx - ledR * 0.3f, cy - ledR * 0.3f))
        }
        /** Metall-Tasterkappe im dunklen Einbauschacht mit heller Oberkante und Schatten unten. */
        fun cap(cx: Float, top: Float, cw: Float, ch: Float) {
            val x = cx - cw / 2f
            drawRoundRect(HW.C.ledWell, Offset(x - 1.5f, top - 1.5f), Size(cw + 3f, ch + 4.5f), CornerRadius(2.5.dp.toPx()))
            drawRoundRect(Brush.verticalGradient(listOf(HW.C.knobSilverTop, HW.C.knobSilverBottom), top, top + ch), Offset(x, top), Size(cw, ch), CornerRadius(2.dp.toPx()))
            drawLine(Color.White.copy(alpha = 0.8f), Offset(x + 2f, top + 1f), Offset(x + cw - 2f, top + 1f), 1.2f)
            drawLine(Color.Black.copy(alpha = 0.35f), Offset(x + 2f, top + ch - 1f), Offset(x + cw - 2f, top + ch - 1f), 1.5f)
        }
        val r4 = 4.dp.toPx()
        // weisse Tasten: untere Ecken abgerundet
        for (i in 0 until cols) {
            val x = i * w + 0.8f
            val kw = w - 1.6f
            val p = androidx.compose.ui.graphics.Path().apply {
                addRoundRect(androidx.compose.ui.geometry.RoundRect(x, 0f, x + kw, h - 1f, CornerRadius(0f), CornerRadius(0f), CornerRadius(r4), CornerRadius(r4)))
            }
            drawPath(p, HW.C.pianoWhite)
            val cx = i * w + w / 2f
            val on = i < 8 && whiteNote(i) == lit
            led(cx, h * 0.62f, if (i < 8) on else fnLit[i - 8])
            cap(cx, h * 0.68f, w * 0.48f, h * 0.30f)
        }
        // schwarze Halbtoene: rundum abgerundet, feine helle Innenkante
        for (i in BLACK_AFTER) {
            val cx = (i + 1) * w
            val kw = w * 0.62f
            val kh = h * blackH
            val on = whiteNote(i) + 1 == lit
            val rr = androidx.compose.ui.geometry.RoundRect(cx - kw / 2f, 0f, cx + kw / 2f, kh, CornerRadius(3.dp.toPx()))
            val p = androidx.compose.ui.graphics.Path().apply { addRoundRect(rr) }
            drawPath(p, HW.C.pianoBlack)
            drawRoundRect(Color.White.copy(alpha = 0.22f), Offset(cx - kw / 2f + 1.5f, 1.5f), Size(kw - 3f, kh - 3f), CornerRadius(2.dp.toPx()), style = Stroke(1f))
            led(cx, kh * 0.22f, on)
            cap(cx, kh * 0.46f, kw * 0.55f, kh * 0.34f)
        }
        // Funktionskasten ueber Taste 9-12
        val fx = 8 * w
        val boxH = h * 0.44f
        val barT = h * 0.46f
        val barH = h * 0.11f
        drawRect(HW.C.bassSilver, Offset(fx + 1.5f, 1f), Size(2 * w - 3f, boxH))
        drawRect(HW.C.bassSilver, Offset(fx + 2 * w + 1.5f, 1f), Size(2 * w - 3f, boxH))
        drawRect(HW.C.bassBlackField, Offset(fx, barT), Size(4 * w, barH))
        for (k in 0 until 4) {
            val m = tm.measure(fnNames[k], androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 5.sp, fontWeight = FontWeight.Bold), maxLines = 1, softWrap = false)
            drawText(m, topLeft = Offset(fx + k * w + (w - m.size.width) / 2f, barT + (barH - m.size.height) / 2f))
            if (k > 0) drawLine(Color.White.copy(alpha = 0.35f), Offset(fx + k * w, barT + 2f), Offset(fx + k * w, barT + barH - 2f), 1f)
        }
        val u = 1.dp.toPx()
        val frame = HW.C.bassBlackField
        // Rahmen beider Kaesten (1 dp schwarz), Teilung bei x = Mitte zwischen UP und ACCENT
        drawRect(frame, Offset(fx, 0f), Size(4 * w, boxH + 1f), style = Stroke(1.5f * u))
        drawLine(frame, Offset(fx + 2 * w, 0f), Offset(fx + 2 * w, boxH + 1f), 1.5f * u)
        // Sechzehntelnote (links): schraeger Notenkopf, Hals, zwei Faehnchen
        run {
            val hx = fx + w * 0.62f
            val hy = boxH * 0.76f
            rotate(-22f, Offset(hx, hy)) { drawOval(Color.Black, Offset(hx - 5.6f * u, hy - 4f * u), Size(11.2f * u, 8f * u)) }
            val sx = hx + 5f * u
            val top = boxH * 0.16f
            drawLine(Color.Black, Offset(sx, hy - 0.5f * u), Offset(sx, top), 2.4f * u)
            for (k in 0..1) {
                val y0 = top + k * 5.2f * u
                val p = androidx.compose.ui.graphics.Path().apply {
                    moveTo(sx, y0)
                    cubicTo(sx + 1f * u, y0 + 4f * u, sx + 9f * u, y0 + 3.5f * u, sx + 7f * u, y0 + 10f * u)
                    cubicTo(sx + 7.5f * u, y0 + 6f * u, sx + 3f * u, y0 + 5.5f * u, sx, y0 + 5.6f * u)
                    close()
                }
                drawPath(p, Color.Black)
            }
        }
        led(fx + w * 1.5f, boxH / 2f, noteLed)
        // Achtelpause (rechts): Schraegstrich, dicker Punkt, kurzer Bogen oben links
        run {
            val cx0 = fx + 2 * w + w * 0.5f
            val cy0 = boxH * 0.5f
            drawLine(Color.Black, Offset(cx0 + 3.5f * u, cy0 - 7 * u), Offset(cx0 - 3f * u, cy0 + 9 * u), 2.9f * u)
            val bow = androidx.compose.ui.graphics.Path().apply {
                moveTo(cx0 - 5.5f * u, cy0 - 3.8f * u)
                quadraticBezierTo(cx0 - 1.5f * u, cy0 - 3.2f * u, cx0 + 3.5f * u, cy0 - 7 * u)
            }
            drawPath(bow, Color.Black, style = Stroke(2.4f * u))
            drawCircle(Color.Black, 3.3f * u, Offset(cx0 - 5.5f * u, cy0 - 4.2f * u))
        }
        led(fx + 2 * w + w * 1.12f, boxH / 2f, restLed)
        // flacher Hardware-Taster: schwarzer Einbaurahmen, Metallflaeche, helle Oberkante
        run {
            val bx = fx + 2 * w + w * 1.42f
            val bw = w * 0.52f
            val by = boxH * 0.4f
            val bh = boxH * 0.22f
            drawRoundRect(frame, Offset(bx - 1.2f * u, by - 1.2f * u), Size(bw + 2.4f * u, bh + 2.4f * u), CornerRadius(2.dp.toPx()))
            drawRoundRect(Brush.verticalGradient(listOf(HW.C.knobSilverTop, HW.C.knobSilverBottom), by, by + bh), Offset(bx, by), Size(bw, bh), CornerRadius(1.5.dp.toPx()))
            drawLine(Color.White.copy(alpha = 0.85f), Offset(bx + 1.5f * u, by + 0.8f * u), Offset(bx + bw - 1.5f * u, by + 0.8f * u), 1.2f * u)
        }
        // schwarze Trennlinien
        for (i in 1 until cols) drawLine(line, Offset(i * w, if (i > 8) boxH + 1f else 0f), Offset(i * w, h), 1.5f)
        drawLine(line, Offset(fx, 0f), Offset(fx, h), 2f)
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
