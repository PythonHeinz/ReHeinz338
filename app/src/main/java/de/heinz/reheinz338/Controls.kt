package de.heinz.reheinz338

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Radialer Gluehkern, dezentriert (Hinterleuchtung von Pattern-, Bank-Tasten und Statusfenstern). */
fun Modifier.backlight(core: Color, edge: Color): Modifier = this.drawBehind {
    drawRect(
        Brush.radialGradient(
            listOf(core, edge),
            center = Offset(size.width * HW.G.backlightOffsetX, size.height * HW.G.backlightOffsetY),
            radius = size.maxDimension * 0.9f
        )
    )
}

/** Kleines Statusfenster (Titelbalken) mit dezentriertem Gluehkern. */
@Composable
fun StatusWindow(on: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(2.dp)
    Box(
        modifier.size(12.dp, 7.dp).clip(shape)
            .then(if (on) Modifier.backlight(HW.C.backlightPatternCore, HW.C.backlightPatternEdge) else Modifier.background(HW.C.ledOffDark))
            .border(1.dp, HW.C.steelShadow, shape)
    )
}

/** Metall-Kippschalter: runder Hebel in senkrechtem Schlitz; 'on' = Hebel oben. */
@Composable
fun ToggleSwitch(on: Boolean, zone: Zone, modifier: Modifier = Modifier, onToggle: () -> Unit) {
    Canvas(modifier.size(16.dp, 28.dp).clickable(onClick = onToggle)) {
        val w = size.width; val h = size.height
        val slotW = w * 0.42f
        drawRoundRect(HW.C.shaft, Offset((w - slotW) / 2f, 1f), Size(slotW, h - 2f), CornerRadius(slotW / 2f))
        val r = w * 0.40f
        val cy = if (on) r + 1f else h - r - 1f
        drawCircle(HW.C.knobShadow.copy(alpha = 0.4f), r, Offset(w / 2f + 1.5f, cy + 2f))
        drawCircle(Brush.radialGradient(listOf(HW.C.knobSilverTop, HW.C.knobSilverBottom), Offset(w / 2f - r * 0.3f, cy - r * 0.3f), r * 1.5f), r, Offset(w / 2f, cy))
        drawCircle(HW.C.steelShadow, r, Offset(w / 2f, cy), style = Stroke(1f))
    }
}

/** Waagerechter Schiebeschalter mit geriffeltem Schieber; links/rechts je ein gezeichnetes Symbol. */
@Composable
fun SlideSwitch(right: Boolean, zone: Zone, modifier: Modifier = Modifier, leftIcon: @Composable () -> Unit, rightIcon: @Composable () -> Unit, onToggle: () -> Unit) {
    Row(modifier.clickable(onClick = onToggle), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        leftIcon()
        Canvas(Modifier.size(HW.G.slideSwitchWidthDp.dp, 14.dp)) {
            val w = size.width; val h = size.height
            drawRoundRect(HW.C.slideSwitchBody, Offset(0f, h * 0.3f), Size(w, h * 0.4f), CornerRadius(h * 0.2f))
            val kw = w * 0.5f
            val x = if (right) w - kw else 0f
            drawRoundRect(Brush.verticalGradient(listOf(HW.C.knobSilverTop, HW.C.knobSilverBottom)), Offset(x, 0f), Size(kw, h), CornerRadius(2.5f))
            drawRoundRect(HW.C.steelShadow, Offset(x, 0f), Size(kw, h), CornerRadius(2.5f), style = Stroke(1f))
            val n = HW.G.slideSwitchGrooves
            for (i in 0 until n) {
                val gx = x + kw * (i + 1) / (n + 1)
                drawLine(HW.C.slideSwitchGroove, Offset(gx, h * 0.15f), Offset(gx, h * 0.85f), 1.2f)
            }
        }
        rightIcon()
    }
}

/** Gezeichnetes Saegezahn- bzw. Rechteck-Symbol. */
@Composable
fun WaveIcon(square: Boolean, color: Color) {
    Canvas(Modifier.size(14.dp, 10.dp)) {
        val w = size.width; val h = size.height
        val p = androidx.compose.ui.graphics.Path()
        if (square) { p.moveTo(0f, h); p.lineTo(0f, 0f); p.lineTo(w / 2f, 0f); p.lineTo(w / 2f, h); p.lineTo(w, h); p.lineTo(w, 0f) }
        else { p.moveTo(0f, h); p.lineTo(w / 2f, 0f); p.lineTo(w / 2f, h); p.lineTo(w, 0f) }
        drawPath(p, color, style = Stroke(1.6f))
    }
}

/** Zweigeteilter Wippschalter (z. B. LP / BP, Triole / Achtel). 'right' = rechte Haelfte aktiv. */
@Composable
fun Rocker(leftText: String, rightText: String, right: Boolean, zone: Zone, modifier: Modifier = Modifier, h: Dp = HW.S.keyHeight, onToggle: () -> Unit) {
    Row(modifier.height(h).background(HW.C.shaft, RoundedCornerShape(3.dp)).padding(HW.G.buttonInsetPadding.dp).clickable(onClick = onToggle)) {
        for (side in 0..1) {
            val active = (side == 1) == right
            val shape = if (side == 0) RoundedCornerShape(topStart = 2.dp, bottomStart = 2.dp) else RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp)
            Box(
                Modifier.weight(1f).fillMaxHeight().background(HW.keyBrush(zone, active), shape).border(HW.G.bevelWidthDp.dp, if (active) HW.C.bevelShadow else HW.C.bevelLight, shape),
                contentAlignment = Alignment.Center
            ) {
                Text(if (side == 0) leftText else rightText, color = zone.keyText, fontSize = (HW.S.key * HW.G.fontScale).sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Waagerechter Fader (Shuffle). */
@Composable
fun HFader(label: String, value: Float, def: Float, zone: Zone, modifier: Modifier = Modifier, onChange: (Float) -> Unit) {
    val state = remember { mutableFloatStateOf(value) }
    LaunchedEffect(value) { state.floatValue = value }
    var v by state
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (label.isNotEmpty()) Label(label, zone.label)
        Canvas(
            Modifier.size(52.dp, 24.dp)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { o -> v = (o.x / size.width).coerceIn(0f, 1f); onChange(v) },
                        onDrag = { c, _ -> v = (c.position.x / size.width).coerceIn(0f, 1f); onChange(v) }
                    )
                }
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { v = def; onChange(v) }) }
        ) {
            val capW = 12.dp.toPx()
            val travel = size.width - capW
            for (i in 0..8) {
                val tx = capW / 2f + travel * i / 8f
                drawLine(zone.tick, Offset(tx, 0f), Offset(tx, 4.dp.toPx()), 1.2f)
            }
            drawRoundRect(HW.C.faderSlot, Offset(0f, size.height / 2f - 2f), Size(size.width, 4f), CornerRadius(2f))
            val x = travel * v
            drawRect(HW.C.faderCap, Offset(x, 5.dp.toPx()), Size(capW, size.height - 10.dp.toPx()))
            drawLine(HW.C.faderCapLine, Offset(x + capW / 2f, 1f), Offset(x + capW / 2f, size.height - 1f), 1.5f)
        }
    }
}

/** Geriffelter Drehwahlschalter mit ringfoermig angeordneten Kuerzeln (Position 0 oben, im Uhrzeigersinn). */
@Composable
fun RotarySelector(labels: List<String>, sel: Int, zone: Zone, body: Dp = HW.G.drum1SelectorDp.dp, onSelect: (Int) -> Unit) {
    val n = labels.size
    val ring = body / 2 + 17.dp
    val total = ring * 2 + 18.dp
    val cb by rememberUpdatedState(onSelect)
    fun idxAt(o: Offset, size: androidx.compose.ui.unit.IntSize): Int {
        val a = Math.toDegrees(atan2((o.x - size.width / 2f).toDouble(), -(o.y - size.height / 2f).toDouble()))
        return (Math.round(((a + 360.0) % 360.0) / (360.0 / n)).toInt()) % n
    }
    Box(Modifier.size(total).pointerInput(n) {
        detectTapGestures { o -> cb(idxAt(o, size)) }
    }.pointerInput(n) {
        detectDragGestures(onDragStart = { o -> cb(idxAt(o, size)) }, onDrag = { c, _ -> cb(idxAt(c.position, size)) })
    }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(body + 6.dp)) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = size.minDimension / 2f - 1f
            drawCircle(HW.C.knobShadow.copy(alpha = 0.55f), r, Offset(c.x + 3f, c.y + 4f))
            drawCircle(Brush.radialGradient(listOf(HW.C.knobBlackTop, HW.C.knobBlackBottom), Offset(c.x - r * 0.3f, c.y - r * 0.3f), r * 1.5f), r, c)
            for (i in 0 until 36) {
                val a = Math.toRadians(i * 10.0)
                drawLine(Color.White.copy(alpha = 0.16f), Offset(c.x + r * 0.86f * cos(a).toFloat(), c.y + r * 0.86f * sin(a).toFloat()), Offset(c.x + r * cos(a).toFloat(), c.y + r * sin(a).toFloat()), 1.4f)
            }
            drawCircle(HW.C.steelShadow, r, c, style = Stroke(1f))
            val a = Math.toRadians(-90.0 + 360.0 * sel / n)
            drawLine(HW.C.ledRed, Offset(c.x + r * 0.35f * cos(a).toFloat(), c.y + r * 0.15f * sin(a).toFloat()), Offset(c.x + r * 0.85f * cos(a).toFloat(), c.y + r * 0.85f * sin(a).toFloat()), r * 0.14f, StrokeCap.Round)
        }
        for (i in 0 until n) {
            val a = Math.toRadians(-90.0 + 360.0 * i / n)
            val ox = (ring.value * cos(a)).toFloat(); val oy = (ring.value * sin(a)).toFloat()
            val bs = RoundedCornerShape(3.dp)
            Box(Modifier.offset((ox - 8f).dp, (oy - 6f).dp).size(16.dp, 12.dp).background(HW.C.drum1LabelBadgeBg, bs)
                .border(if (i == sel) 1.5.dp else 0.dp, if (i == sel) HW.C.d2Pointer else Color.Transparent, bs), contentAlignment = Alignment.Center) {
                Text(labels[i], color = HW.C.drum1LabelBadgeText, fontSize = (6.5f * HW.G.fontScale).sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Senkrechter Schiebeschalter mit geriffeltem Schieber; 'up' = Schieber oben. */
@Composable
fun SlideSwitchV(up: Boolean, modifier: Modifier = Modifier, onToggle: () -> Unit) {
    Canvas(modifier.size(14.dp, HW.G.slideSwitchWidthDp.dp).clickable(onClick = onToggle)) {
        val w = size.width; val h = size.height
        drawRoundRect(HW.C.slideSwitchBody, Offset(w * 0.3f, 0f), Size(w * 0.4f, h), CornerRadius(w * 0.2f))
        val kh = h * 0.5f
        val y = if (up) 0f else h - kh
        drawRoundRect(Brush.verticalGradient(listOf(HW.C.slideSwitchCapTop, HW.C.slideSwitchCapBottom), y, y + kh), Offset(0f, y), Size(w, kh), CornerRadius(2.5f))
        drawRoundRect(HW.C.steelShadow, Offset(0f, y), Size(w, kh), CornerRadius(2.5f), style = Stroke(1f))
        val n = HW.G.slideSwitchGrooves
        for (i in 0 until n) {
            val gy = y + kh * (i + 1) / (n + 1)
            drawLine(HW.C.slideSwitchGroove, Offset(w * 0.15f, gy), Offset(w * 0.85f, gy), 1.2f)
        }
    }
}

/** Cremefarbenes Instrumenten-Schildchen (DRUM 1). */
@Composable
fun Badge(text: String, modifier: Modifier = Modifier, selected: Boolean = false, h: Dp = 16.dp, onClick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(2.dp)
    Box(
        modifier.padding(horizontal = 1.dp).fillMaxWidth().height(h).background(HW.C.drum1LabelBadgeBg, shape)
            .border(if (selected) 1.5.dp else 0.dp, if (selected) HW.C.d2Pointer else Color.Transparent, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = HW.C.drum1LabelBadgeText, fontSize = (7.5f * HW.G.fontScale).sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}

/** Kanal-Pegel als kurze LED-Kette (gruen/gelb/rot), z. B. im MIX-Titelbalken. */
@Composable
fun LevelChain(level: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.size(40.dp, 7.dp)) {
        val n = 6
        val w = size.width / n
        for (i in 0 until n) {
            val th = listOf(0.02f, 0.07f, 0.16f, 0.32f, 0.6f, 0.9f)[i]
            val col = if (i >= 5) HW.C.ledRed else if (i >= 4) HW.C.ledAmber else HW.C.ledGreen
            drawRect(if (level >= th) col else HW.C.ledOffDark, Offset(i * w + 1f, 0f), Size(w - 2f, size.height))
        }
    }
}

/** Zweispurige Stereo-LED-Kette: CLIP, -6, -12, -24, -36 dB (oben links, unten rechts). */
@Composable
fun StereoLedChain(l: Float, r: Float, zone: Zone, modifier: Modifier = Modifier) {
    val th = listOf(0.0158f, 0.063f, 0.25f, 0.5f, 0.98f)       // -36, -24, -12, -6, CLIP
    val names = listOf("-36", "-24", "-12", "-6", "CLIP")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        for (ch in 0..1) {
            val v = if (ch == 0) l else r
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (i in th.indices) Box(Modifier.size(11.dp, 6.dp).background(if (v >= th[i]) (if (i == 4) HW.C.ledRed else if (i == 3) HW.C.ledAmber else HW.C.ledGreen) else HW.C.ledOffDark, RoundedCornerShape(1.dp)))
            }
            Spacer(Modifier.height(2.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (n in names) Box(Modifier.width(11.dp), contentAlignment = Alignment.Center) { Label(n, zone.label, 5.5f, Modifier.wrapContentWidth(unbounded = true)) }
        }
    }
}

/** Skala unter der GR-Kette: Striche alle 2 dB, Zahlen bei 0, 10, 20 dB. */
@Composable
fun GrScale(zone: Zone, modifier: Modifier = Modifier) {
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(5.dp)) {
            for (i in 0..10) {
                val x = size.width * i / 10f
                drawLine(zone.tick, Offset(x, 0f), Offset(x, if (i % 5 == 0) size.height else size.height * 0.6f), 1.2f)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (t in listOf("0", "10", "20")) Label(t, zone.label, 6f)
        }
    }
}

/** Kleine Stereo-LED-Kette (L/R, zwei senkrechte Spuren, gruen/gelb/rot) fuer die Transportleiste. */
@Composable
fun MiniStereoLeds(l: Float, r: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.background(HW.C.meterBg, RoundedCornerShape(2.dp))) {
        val n = 8
        val segH = size.height / n
        val th = floatArrayOf(0.003f, 0.01f, 0.03f, 0.08f, 0.18f, 0.35f, 0.6f, 0.95f)
        for (ch in 0..1) {
            val v = if (ch == 0) l else r
            val x = size.width * (0.12f + 0.46f * ch)
            for (i in 0 until n) {
                val col = if (i >= 7) HW.C.ledRed else if (i >= 5) HW.C.ledAmber else HW.C.ledGreen
                drawRect(if (v >= th[i]) col else HW.C.ledOffDark, Offset(x, size.height - (i + 1) * segH + 1f), Size(size.width * 0.34f, segH - 1.5f))
            }
        }
    }
}

/** Breiter, rot hinterleuchteter Power-/Bypass-Taster fuer die Titelbalken. */
@Composable
fun PowerKey(on: Boolean, width: Dp = 30.dp, tall: Boolean = false, onClick: () -> Unit) {
    if (tall) {
        val sh = RoundedCornerShape(5.dp)
        Box(Modifier.size(width = width, height = 12.dp).clip(sh)
            .background(if (on) Brush.verticalGradient(listOf(Color(0xFFFF6A5A), Color(0xFFD42A1E), Color(0xFFA81810))) else Brush.verticalGradient(listOf(Color(0xFF5A1C18), Color(0xFF3A100E))), sh)
            .border(1.dp, HW.C.steelShadow, sh).clickable(onClick = onClick))
        return
    }
    val shape = RoundedCornerShape(3.dp)
    Box(
        Modifier.size(width = width, height = 14.dp).clip(shape)
            .then(if (on) Modifier.background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(HW.C.ledRed, HW.C.backlightPatternEdge))) else Modifier.background(Color(0xFF4A1616)))
            .border(1.dp, HW.C.steelShadow, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(6.dp).background(if (on) Color(0xFFFFB4A8) else Color(0xFF2A0C0C), CircleShape).border(0.5.dp, HW.C.steelShadow, CircleShape))
    }
}

/** Senkrechte 5-teilige Pegelkette (CLIP oben bis -36 unten), optional mit Beschriftung links. */
@Composable
fun VLedChain(level: Float, zone: Zone, labelSide: Int) {
    val th = listOf(0.0158f, 0.063f, 0.25f, 0.5f, 0.98f)
    val names = listOf("-36", "-24", "-12", "-6", "CLIP")
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        for (i in th.indices.reversed()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (labelSide == 0) { Box(Modifier.width(18.dp), contentAlignment = Alignment.CenterEnd) { Label(names[i], zone.label, 5.5f, Modifier.wrapContentWidth(unbounded = true)) }; Box(Modifier.width(4.dp).height(1.dp).background(zone.tick)) }
            Box(Modifier.size(14.dp, 7.dp).background(if (level >= th[i]) (if (i == 4) HW.C.ledRed else if (i == 3) HW.C.ledAmber else HW.C.ledGreen) else HW.C.ledOffDark, RoundedCornerShape(1.dp)))
            if (labelSide == 1) { Box(Modifier.width(4.dp).height(1.dp).background(zone.tick)); Box(Modifier.width(18.dp), contentAlignment = Alignment.CenterStart) { Label(names[i], zone.label, 5.5f, Modifier.wrapContentWidth(unbounded = true)) } }
        }
    }
}

/** Senkrechte zweistufige Wippe: oben/unten. bottom = unterer Zustand aktiv. */
@Composable
fun RockerV(topText: String, bottomText: String, bottom: Boolean, zone: Zone, modifier: Modifier = Modifier, h: Dp = HW.S.keyHeight, topIcon: (@Composable () -> Unit)? = null, onToggle: () -> Unit) {
    Column(modifier.height(h).background(HW.C.shaft, RoundedCornerShape(3.dp)).padding(HW.G.buttonInsetPadding.dp).clickable(onClick = onToggle)) {
        for (side in 0..1) {
            val active = (side == 1) == bottom
            val shape = if (side == 0) RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp) else RoundedCornerShape(bottomStart = 2.dp, bottomEnd = 2.dp)
            val fill = if (active) Brush.verticalGradient(listOf(Color(0xFFF2FAFF), Color(0xFFA9D8F0))) else Brush.verticalGradient(listOf(Color(0xFF3C4147), Color(0xFF2B2F34)))
            Box(
                Modifier.weight(1f).fillMaxWidth().background(fill, shape).border(HW.G.bevelWidthDp.dp, if (active) Color.White else HW.C.bevelShadow, shape),
                contentAlignment = Alignment.Center
            ) {
                val tc = if (active) Color(0xFF10202A) else Color(0xFF9AA0A6)
                if (side == 0 && topIcon != null) topIcon()
                else Text(if (side == 0) topText else bottomText, color = tc, fontSize = (HW.S.key * HW.G.fontScale).sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Poti mit Skalenwerten (links/rechts) darunter. */
@Composable
fun ScaleKnob(label: String, value: Float, def: Float, size: Dp, zone: Zone, left: String, right: String, onChange: (Float) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Knob(label, value, def, size, zone, onChange = onChange)
        Row(Modifier.width(size + 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Label(left, zone.label, 6f); Label(right, zone.label, 6f)
        }
    }
}

/** 3-Segment-Signalpegel (gruen/gelb/rot) fuer Titelbalken. */
@Composable
fun Level3(level: Float) {
    Row(Modifier.padding(end = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        val th = listOf(0.02f, 0.2f, 0.7f)
        val cols = listOf(HW.C.ledGreen, HW.C.ledAmber, HW.C.ledRed)
        for (i in 0..2) Box(Modifier.size(9.dp, 8.dp).background(if (level >= th[i]) cols[i] else HW.C.ledOffDark, RoundedCornerShape(1.dp)))
    }
}

/** 9 runde LED-Punkte: Gain-Reduktion 0..20 dB (Skala 0/5/10/15/20). */
@Composable
fun GrDots(gr: Float, zone: Zone) {
    // 9 Punkte symmetrisch -40..+40 dB; die Engine meldet nur Pegelreduktion 0..40 dB (links der Mitte).
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (i in 0 until 9) {
                val on = i <= 4 && gr >= (4 - i) * 10f + 0.5f
                val c = if (i == 4) HW.C.ledGreen else if (i <= 1) HW.C.ledRed else HW.C.ledAmber
                Box(Modifier.size(9.dp).background(if (on) c else HW.C.ledOffDark, CircleShape).border(1.dp, HW.C.steelShadow, CircleShape))
            }
        }
        Box(Modifier.width(9.dp * 9 + 4.dp * 8)) {
            val labels = listOf("-40", "-20", "0", "+20", "+40")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (t in labels) Box(Modifier.width(9.dp * 1), contentAlignment = Alignment.Center) { Label(t, zone.label, 6f, Modifier.wrapContentWidth(unbounded = true)) }
            }
        }
    }
}

/** Kleiner Solo-Taster fuer den MIX-Balken. */
@Composable
fun SoloKey(on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(3.dp)
    Box(Modifier.size(16.dp, 14.dp).clip(shape).background(if (on) HW.C.ledGreen else HW.C.ledOffDark).border(1.dp, HW.C.steelShadow, shape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text("S", color = HW.C.titleText, fontSize = 8.sp, fontWeight = FontWeight.Bold)
    }
}

enum class TKind { REW, PLAY, STOP, FF, REC }

/** Transporttaste mit Piktogramm. PLAY gruen hinterlegt, REC mit rotem Punkt. */
@Composable
fun TransportKey(kind: TKind, zone: Zone, modifier: Modifier, h: Dp, on: Boolean = false, onClick: () -> Unit) {
    val inset = HW.G.buttonInsetPadding.dp
    val shape = RoundedCornerShape(2.dp)
    Box(modifier.height(h).background(HW.C.shaft, RoundedCornerShape(3.dp)).clickable(onClick = onClick).padding(inset)) {
        Box(Modifier.fillMaxSize().clip(shape)
            .background(if (kind == TKind.PLAY) androidx.compose.ui.graphics.Brush.verticalGradient(listOf(HW.C.playGreen, HW.C.playGreen)) else HW.keyBrush(zone, on), shape)
            .border(HW.G.bevelWidthDp.dp, if (on) HW.C.recRed else HW.C.bevelLight, shape), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(14.dp)) {
                val w = size.width; val hh = size.height
                val white = HW.C.titleText
                fun tri(x0: Float, right: Boolean) {
                    val p = androidx.compose.ui.graphics.Path()
                    if (right) { p.moveTo(x0, hh * 0.1f); p.lineTo(x0 + w * 0.5f, hh * 0.5f); p.lineTo(x0, hh * 0.9f) }
                    else { p.moveTo(x0 + w * 0.5f, hh * 0.1f); p.lineTo(x0, hh * 0.5f); p.lineTo(x0 + w * 0.5f, hh * 0.9f) }
                    p.close(); drawPath(p, white)
                }
                when (kind) {
                    TKind.PLAY -> tri(w * 0.25f, true)
                    TKind.REW -> { tri(0f, false); tri(w * 0.5f, false) }
                    TKind.FF -> { tri(0f, true); tri(w * 0.5f, true) }
                    TKind.STOP -> drawRect(white, Offset(w * 0.15f, hh * 0.15f), Size(w * 0.7f, hh * 0.7f))
                    TKind.REC -> drawCircle(HW.C.recRed, w * 0.38f, Offset(w / 2f, hh / 2f))
                }
            }
        }
    }
}
