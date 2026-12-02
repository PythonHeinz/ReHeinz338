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
@Composable
fun Knob(label: String, value: Float, def: Float, size: Dp, zone: Zone, style: KnobStyle = zone.knob, labelSize: Float = HW.G.silkscreenTextSize, onChange: (Float) -> Unit) {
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
                drawLine(zone.tick, Offset(c.x + outer * 0.80f * ca, c.y + outer * 0.80f * sa), Offset(c.x + outer * ca, c.y + outer * sa), 2.1f, StrokeCap.Round)
            }
            val (top, bot) = knobColors(style)
            val dx = HW.G.knobShadowDx.dp.toPx(); val dy = HW.G.knobShadowDy.dp.toPx()
            drawCircle(HW.C.knobShadow.copy(alpha = 0.22f), r + 3f, Offset(c.x + dx, c.y + dy))
            drawCircle(HW.C.knobShadow.copy(alpha = 0.35f), r + 1.2f, Offset(c.x + dx * 0.6f, c.y + dy * 0.6f))
            val hi = lerp(top, Color.White, HW.G.knobGloss)
            drawCircle(Brush.radialGradient(listOf(hi, top, bot), Offset(c.x - r * 0.3f, c.y - r * 0.35f), r * 1.5f), r, c)
            drawCircle(HW.C.steelShadow, r, c, style = Stroke(1f))
            val a = Math.toRadians(135.0 + 270.0 * v)
            val p0 = Offset(c.x + r * 0.2f * cos(a).toFloat(), c.y + r * 0.2f * sin(a).toFloat())
            val p1 = Offset(c.x + r * 0.9f * cos(a).toFloat(), c.y + r * 0.9f * sin(a).toFloat())
            drawLine(HW.C.knobPointerUnder, p0, p1, r * 0.22f, StrokeCap.Round)
            drawLine(HW.C.knobPointer, p0, p1, r * 0.13f, StrokeCap.Round)
        }
        if (label.isNotEmpty()) Label(label, zone.label, labelSize, Modifier.wrapContentWidth(unbounded = true))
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
fun Btn(text: String, on: Boolean, zone: Zone, modifier: Modifier = Modifier, onColor: Color = HW.C.keyActive, h: Dp = HW.S.keyHeight, fill: Boolean = false, textSize: Float = HW.S.key.toFloat(), glow: Pair<Color, Color>? = null, glowText: Color? = null, onClick: () -> Unit) {
    val inset = HW.G.buttonInsetPadding.dp
    val outer = if (h.isSpecified) modifier.height(h) else modifier
    Box(outer.background(HW.C.shaft, RoundedCornerShape(3.dp)).clickable(onClick = onClick).padding(inset)) {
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
        modifier.background(color, shape)
            .border(if (selected) 2.dp else HW.G.bevelWidthDp.dp, if (selected) HW.C.selection else if (on) HW.C.bevelLight else HW.C.bevelShadow, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (label.isNotEmpty()) Text(label, color = HW.C.selection, fontSize = (HW.S.note * HW.G.fontScale).sp, maxLines = 1, softWrap = false)
        if (ledColor != null && ledBar) {
            Box(Modifier.align(Alignment.TopCenter).padding(top = 3.dp).fillMaxWidth(ledBarFrac).height(5.dp)
                .background(if (on) ledColor else if (playhead) HW.C.ledAmber else HW.C.ledOffDark, RoundedCornerShape(1.5.dp))
                .border(1.dp, HW.C.steelShadow, RoundedCornerShape(1.5.dp)))
        } else if (ledColor != null) Box(Modifier.align(Alignment.TopCenter).padding(top = 3.dp)) { Led(on || playhead, if (on) ledColor else HW.C.ledAmber, 6.dp) }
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

/** Klaviertastatur: 'whites' weisse Tasten ab 'baseNote' (C). 'active' = hervorgehobene MIDI-Note oder -1. */
@Composable
fun Piano(baseNote: Int, whites: Int, lit: Int, litColor: Color, modifier: Modifier, onKey: (Int) -> Unit) {
    val cb by rememberUpdatedState(onKey)
    fun whiteNote(i: Int) = baseNote + (i / 7) * 12 + WHITE_SEMI[i % 7]
    Canvas(
        modifier.well(HW.C.pianoWell).padding(2.dp).pointerInput(baseNote, whites) {
            // Nur der silberne Stiel (grosszuegig) loest aus
            detectTapGestures { o ->
                val w = size.width / whites.toFloat()
                val h = size.height.toFloat()
                var hit = -1
                for (i in 0 until whites) {
                    if (hasBlackAfter(i, whites) && kotlin.math.abs(o.x - (i + 1) * w) <= w * 0.24f && o.y in h * 0.55f * 0.12f..h * 0.55f * 0.96f) { hit = whiteNote(i) + 1; break }
                }
                if (hit < 0) for (i in 0 until whites) {
                    if (kotlin.math.abs(o.x - (i + 0.5f) * w) <= w * 0.24f && o.y >= h * 0.58f) { hit = whiteNote(i); break }
                }
                if (hit >= 0) cb(hit)
            }
        }
    ) {
        val w = this.size.width / whites
        val h = this.size.height
        val cr = HW.G.pianoKeyCornerDp.dp.toPx()
        val stemW = HW.G.pianoStemWidthDp.dp.toPx()
        fun key(x: Float, kw: Float, kh: Float, base: Color, on: Boolean, stemColor: Color, black: Boolean = false) {
            val col = if (on && black) androidx.compose.ui.graphics.lerp(base, litColor, 0.5f) else base
            val p = androidx.compose.ui.graphics.Path().apply {
                addRoundRect(androidx.compose.ui.geometry.RoundRect(x, 0f, x + kw, kh, CornerRadius(0f), CornerRadius(0f), CornerRadius(cr), CornerRadius(cr)))
            }
            drawPath(p, col)
            // weisse Taste: nur der sichtbare Teil unterhalb der schwarzen Tasten wird getoent
            if (on && !black) drawRect(androidx.compose.ui.graphics.lerp(base, litColor, 0.4f), Offset(x, kh * 0.55f), Size(kw, kh * 0.45f - cr))
            val cx = x + kw / 2f
            val ly = if (black) kh * 0.2f else kh * 0.62f
            drawCircle(if (on) litColor else HW.C.ledOffDark, 2.6.dp.toPx(), Offset(cx, ly))
            drawCircle(HW.C.knobSilverBottom, 2.6.dp.toPx(), Offset(cx, ly), style = Stroke(1f))
            val sy = if (black) kh * 0.42f else kh * 0.70f
            val sh = if (black) kh * 0.30f else kh * 0.24f
            val sw = if (black) stemW * 1.8f else stemW
            drawRect(Brush.horizontalGradient(listOf(HW.C.knobSilverBottom, HW.C.knobSilverTop, HW.C.knobSilverBottom), cx - sw / 2f, cx + sw / 2f), Offset(cx - sw / 2f, sy), Size(sw, sh))
        }
        for (i in 0 until whites) key(i * w + 1f, w - 2f, h, HW.C.pianoWhite, whiteNote(i) == lit, HW.C.knobSilverTop)
        for (i in 0 until whites) if (hasBlackAfter(i, whites))
            key((i + 1) * w - w * 0.3f, w * 0.6f, h * 0.55f, HW.C.pianoBlack, whiteNote(i) + 1 == lit, HW.C.knobSilverTop, true)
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
