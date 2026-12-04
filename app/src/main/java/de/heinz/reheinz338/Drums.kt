package de.heinz.reheinz338

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Drum-Parameter-IDs der Engine
private const val P_LEVEL = 0
private const val P_TUNE = 1
private const val P_DECAY = 2
private const val P_SNAP = 3
private const val P_ATT = 4
private const val P_TONE = 5

/** Eine Potispalte von DRUM 1. voice -1 = AC. k2/k3 = weisse Potis (Beschriftung, Parameter). alt = Name der Alternativstimme (Schiebeschalter). */
private class D1Col(val name: String, val voice: Int, val k2: Pair<String, Int>? = null, val k3: Pair<String, Int>? = null, val alt: String? = null)

private val D1_COLS = listOf(
    D1Col("AC", -1),
    D1Col("BD", 0, "TONE" to P_TUNE, "DECAY" to P_DECAY),
    D1Col("SD", 1, "TUNE" to P_TUNE, "SNAPPY" to P_SNAP),
    D1Col("LT", 2, "TUNE" to P_TUNE, alt = "LC"),
    D1Col("MT", 3, "TUNE" to P_TUNE, alt = "MC"),
    D1Col("HT", 4, "TUNE" to P_TUNE, alt = "HC"),
    D1Col("RS", 5, alt = "CL"),
    D1Col("CP", 6, alt = "MA"),
    D1Col("CB", 7),
    D1Col("CY", 8, "TONE" to P_TUNE, "DECAY" to P_DECAY),
    D1Col("OH", 9, null, "DECAY" to P_DECAY),
    D1Col("CH", 10),
)

private const val LBL = 6.2f
private const val LBL2 = 5.6f   // DRUM 2: engere Zellen, Beschriftungen duerfen nicht zusammenlaufen

@Composable
private fun Slot(h: androidx.compose.ui.unit.Dp, content: @Composable () -> Unit) {
    LocalAutoTick.current   // Song-Automation: Inhalt neu lesen
    Box(Modifier.height(h), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun VLine(z: Zone) {
    Box(Modifier.width(1.dp).fillMaxHeight().background(Color.White.copy(alpha = 0.35f)))
}

/**
 * DRUM 1: 12 Spalten, durch Siebdruck-Linien getrennt. Oben rotes LEVEL, darunter weisse Potis,
 * dann (nur LT/MT/HT/RS/CP) Doppelschildchen mit senkrechtem Schiebeschalter, ganz unten das Schildchen (waehlt die Spur).
 * sel = Spaltenindex (0 = AC) oder -1. scroll = feste Spaltenbreite, seitlich verschiebbar.
 */
@Composable
fun Drum1Field(sel: Int, onSel: (Int) -> Unit, z: Zone, scroll: Boolean, modifier: Modifier = Modifier, compact: Boolean = false) {
    val kd = (HW.G.drum1MiniKnobDp * (if (compact) 0.62f else 1f)).dp
    val ls = if (compact) 5.2f else LBL
    val slotH = 38.dp
    val swH = 44.dp
    val mod = if (scroll) modifier.horizontalScroll(rememberScrollState()) else modifier
    Row(mod.height(slotH * 3 + swH + 20.dp)) {
        for ((i, c) in D1_COLS.withIndex()) {
            if (i > 0) VLine(z)
            val cm = if (scroll) Modifier.width(40.dp) else Modifier.weight(1f)
            Column(cm.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                val v = c.voice
                Slot(slotH) {
                    if (v < 0) Knob(shortLbl("LEVEL", compact), Native.getAccentLevel(), 1f, kd, z, KnobStyle.RED, ls, ticks = false, labelAbove = true) { Native.setAccentLevel(it) }
                    else Knob(shortLbl("LEVEL", compact), Native.getDrumParam(0, v, P_LEVEL), 0.8f, kd, z, KnobStyle.RED, ls, ticks = false, labelAbove = true) { Native.setDrumParam(0, v, P_LEVEL, it) }
                }
                Slot(slotH) { c.k2?.let { (n, id) -> Knob(shortLbl(n, compact), Native.getDrumParam(0, v, id), 0.5f, kd, z, KnobStyle.WHITE, ls, ticks = false) { Native.setDrumParam(0, v, id, it) } } }
                Slot(slotH) { c.k3?.let { (n, id) -> Knob(shortLbl(n, compact), Native.getDrumParam(0, v, id), 0.5f, kd, z, KnobStyle.WHITE, ls, ticks = false) { Native.setDrumParam(0, v, id, it) } } }
                Box(Modifier.height(swH).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    if (c.alt != null) {
                        var alt by remember(v) { mutableStateOf(Native.getDrumAlt(v)) }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Badge(c.alt, selected = alt, h = 14.dp)
                            Spacer(Modifier.height(1.dp))
                            SlideSwitchV(alt) { alt = !alt; Native.setDrumAlt(v, alt); Native.previewDrum(0, v) }
                        }
                    }
                }
                Badge(c.name, selected = sel == i) { onSel(i); if (v >= 0) Native.previewDrum(0, v) }
            }
        }
    }
}

/** Spaltenindex (0 = AC) -> Stimme von DRUM 2. Die Auswahl-Felder verweisen auf diese Indizes. */
private val D2_VOICES = listOf(-1, 0, 1, 2, 3, 4, 5, 6, 10, 9, 8, 7)

/** Regler-Zelle: Beschriftung, Stimme, Parameter (ACC = Akzentpegel, FLAM = Flam). */
private class KRef(val label: String, val voice: Int, val param: Int, val also: Int = -1)
private const val ACC = -1
private const val FLAM = -2

/** Hochformat: engere Spalten, kleinere Regler/Beschriftungen. */
private val LocalCompact = androidx.compose.runtime.compositionLocalOf { false }
private fun shortLbl(n: String, c: Boolean) = if (!c) n else when (n) { "LEVEL" -> "LVL"; "DECAY" -> "DEC"; "SNAPPY" -> "SNP"; else -> n }

private val ORANGE_TITLE get() = HW.C.d2BlockTitle

@Composable
private fun D2Knob(k: KRef?, kd: androidx.compose.ui.unit.Dp, z: Zone, modifier: Modifier) {
    LocalAutoTick.current   // Song-Automation: Werte neu lesen
    val c = LocalCompact.current
    val kd = if (c) kd * 0.7f else kd
    val ls = if (c) 5f else LBL2
    Box(modifier.height(42.dp), contentAlignment = Alignment.Center) {
        if (k != null) when (k.param) {
            ACC -> Knob(shortLbl(k.label, c), Native.getAccentLevel(), 1f, kd, z, KnobStyle.BLACK, ls, false, HW.C.d2Pointer, true, true) { Native.setAccentLevel(it) }
            else -> Knob(shortLbl(k.label, c), Native.getDrumParam(1, k.voice, k.param), if (k.param == P_LEVEL) 0.8f else 0.5f, kd, z, KnobStyle.BLACK, ls, false, HW.C.d2Pointer, true, true) {
                Native.setDrumParam(1, k.voice, k.param, it)
                if (k.also >= 0) Native.setDrumParam(1, k.also, k.param, it)
            }
        }
    }
}

/** Ein Block der 9-Block-Matrix: Titelbalken, 2 Poti-Reihen a 2 Zellen, darunter eingerahmte Auswahlfelder (je Titel eines). */
@Composable
private fun RowScope.D2Block(titles: List<String>, rows: List<List<KRef?>>, selIdx: List<Int>, selLabels: List<String>, sel: Int, onSel: (Int) -> Unit,
                    z: Zone, scroll: Boolean, selAtBottom: Boolean = true, extra: (@Composable ColumnScope.() -> Unit)? = null) {
    val kd = HW.G.drum2MiniKnobDp.dp
    val bm = (if (scroll) Modifier.width(HW.G.drum2UnitDp.dp * 2) else Modifier.weight(2f)).fillMaxHeight()
    Column(bm.padding(horizontal = 1.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth()) {
            for (t in titles) Box(Modifier.weight(1f).height(16.dp).background(HW.C.d2BlockBar).border(0.5.dp, HW.C.steelShadow), contentAlignment = Alignment.Center) {
                Text(t, color = ORANGE_TITLE, fontSize = (7.5f * HW.G.fontScale).sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
        for (r in rows) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            D2Knob(r.getOrNull(0), kd, z, Modifier.weight(1f))
            Box(Modifier.width(0.5.dp).fillMaxHeight().padding(vertical = 4.dp).background(z.label.copy(alpha = 0.3f)))
            D2Knob(r.getOrNull(1), kd, z, Modifier.weight(1f))
        }
        if (selAtBottom) Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
            for ((n, idx) in selIdx.withIndex()) {
                val shape = androidx.compose.foundation.shape.CutCornerShape(topStart = 4.dp, topEnd = 4.dp)
                val on = sel == idx
                Row(Modifier.weight(1f).padding(horizontal = 1.dp).height(17.dp)
                    .background(if (on) Color.White.copy(alpha = 0.30f) else Color.Transparent, shape)
                    .border(if (on) 1.5.dp else 1.dp, if (on) HW.C.ledAmber else z.label.copy(alpha = 0.6f), shape)
                    .clickable { onSel(idx); val v = D2_VOICES[idx]; if (v >= 0) Native.previewDrum(1, v) },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    if (n == 0 || selIdx.size == 1) Box(Modifier.size(4.dp).background(if (on) HW.C.ledRed else HW.C.ledOffDark, androidx.compose.foundation.shape.CircleShape))
                    Spacer(Modifier.width(2.dp))
                    Label(selLabels[n], z.label, 6f, Modifier.wrapContentWidth(unbounded = true))
                    if (n == 1) { Spacer(Modifier.width(2.dp)); Box(Modifier.size(4.dp).background(if (on) HW.C.ledRed else HW.C.ledOffDark, androidx.compose.foundation.shape.CircleShape)) }
                }
            }
        }
        extra?.invoke(this)
    }
}

/** DRUM 2: 9 Bloecke durch Siebdruck-Linien getrennt (AC/FLAM, BD, SD, LT, MT, HT, RS CP, CH OH, CC RC). */
@Composable
fun Drum2Field(sel: Int, onSel: (Int) -> Unit, z: Zone, scroll: Boolean, modifier: Modifier = Modifier, compact: Boolean = false) {
  androidx.compose.runtime.CompositionLocalProvider(LocalCompact provides compact) {
    val mod = if (scroll) modifier.horizontalScroll(rememberScrollState()) else modifier
    Row(mod.height(IntrinsicSize.Min)) {
        D2Block(listOf("AC"), listOf(listOf(KRef("", -1, ACC))), listOf(0), listOf("AC"), sel, onSel, z, scroll, selAtBottom = false) {
            Box(Modifier.fillMaxWidth().height(0.8.dp).background(z.label.copy(alpha = 0.35f)))
            Box(Modifier.fillMaxWidth().height(16.dp).background(HW.C.d2BlockBar), contentAlignment = Alignment.Center) {
                Text("FLAM", color = ORANGE_TITLE, fontSize = (7.5f * HW.G.fontScale).sp, fontWeight = FontWeight.Bold)
            }
            var flamOn by remember { mutableStateOf(Native.getFlam() > 0.01f) }
            var flamVal by remember { mutableFloatStateOf(Native.getFlam().let { if (it > 0.01f) it else 0.4f }) }
            Box(Modifier.fillMaxWidth().height(42.dp), contentAlignment = Alignment.Center) {
                Knob("", flamVal, 0.4f, HW.G.drum2MiniKnobDp.dp, z, KnobStyle.BLACK, LBL2, false, HW.C.d2Pointer, true) { flamVal = it; if (flamOn) Native.setFlam(it) }
            }
            Spacer(Modifier.weight(1f))
            Box(Modifier.fillMaxWidth().padding(bottom = 0.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(22.dp).background(HW.C.shaft, RoundedCornerShape(3.dp)).padding(2.dp).clickable { flamOn = !flamOn; Native.setFlam(if (flamOn) flamVal else 0f) }) {
                    Box(Modifier.fillMaxSize().background(HW.keyBrush(z, flamOn), RoundedCornerShape(2.dp)).border(1.dp, if (flamOn) HW.C.ledRed else HW.C.bevelShadow, RoundedCornerShape(2.dp)))
                }
            }
        }
        VLine(z)
        D2Block(listOf("BD"), listOf(listOf(KRef("TUNE", 0, P_TUNE), KRef("LEVEL", 0, P_LEVEL)), listOf(KRef("ATT", 0, P_ATT), KRef("DEC", 0, P_DECAY))), listOf(1), listOf("BASS"), sel, onSel, z, scroll)
        VLine(z)
        D2Block(listOf("SD"), listOf(listOf(KRef("TUNE", 1, P_TUNE), KRef("LEVEL", 1, P_LEVEL)), listOf(KRef("TONE", 1, P_TONE), KRef("SNAP", 1, P_SNAP))), listOf(2), listOf("SNARE"), sel, onSel, z, scroll)
        for ((i, p) in listOf(Triple("LT", 3, "LO TOM"), Triple("MT", 4, "MID TOM"), Triple("HT", 5, "HI TOM")).withIndex()) {
            VLine(z)
            val v = D2_VOICES[p.second]
            D2Block(listOf(p.first), listOf(listOf(KRef("TUNE", v, P_TUNE), KRef("LEVEL", v, P_LEVEL)), listOf(KRef("DEC", v, P_DECAY))), listOf(p.second), listOf(p.third), sel, onSel, z, scroll)
        }
        VLine(z)
        D2Block(listOf("RS", "CP"), listOf(listOf(KRef("LEVEL", 5, P_LEVEL), KRef("LEVEL", 6, P_LEVEL))), listOf(6, 7), listOf("RS", "CP"), sel, onSel, z, scroll)
        VLine(z)
        D2Block(listOf("CH", "OH"), listOf(listOf(null, KRef("LEVEL", 9, P_LEVEL, also = 10)), listOf(KRef("DEC", 10, P_DECAY), KRef("DEC", 9, P_DECAY))), listOf(8, 9), listOf("CH", "OH"), sel, onSel, z, scroll)
        VLine(z)
        D2Block(listOf("CC", "RC"), listOf(listOf(KRef("LEVEL", 8, P_LEVEL), KRef("LEVEL", 7, P_LEVEL)), listOf(KRef("TUNE", 8, P_TUNE), KRef("TUNE", 7, P_TUNE))), listOf(10, 11), listOf("CC", "RC"), sel, onSel, z, scroll)
    }
  }
}

/** Quadratische 3D-Tastenkappe im vertieften Bett, schmaler LED-Schlitz im oberen Drittel (DRUM 2). */
@Composable
private fun KeyCap(on: Boolean, playhead: Boolean, accent: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val bed = RoundedCornerShape(3.dp)
    val cap = RoundedCornerShape(2.dp)
    val base = HW.C.d2Pad
    Box(modifier.background(HW.C.d2KeyBed, bed).border(1.dp, HW.C.steelShadow, bed).padding(2.dp).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxSize()
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(lerp(base, HW.C.d2KeyEdge, 0.55f), base, lerp(base, HW.C.d2KeyShade, 0.6f))), cap)
            .border(1.dp, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(HW.C.d2KeyEdge, HW.C.d2KeyShade)), cap)) {
            Box(Modifier.align(Alignment.TopCenter).padding(top = 4.dp).fillMaxWidth(0.45f).height(4.dp)
                .background(if (on) (if (accent) HW.C.ledAmber else HW.C.d2PadLed) else if (playhead) HW.C.ledAmber.copy(alpha = 0.6f) else HW.C.ledOffDark, RoundedCornerShape(1.dp))
                .border(0.5.dp, HW.C.steelShadow, RoundedCornerShape(1.dp)))
        }
    }
}

@Composable
fun DrumRack(st: Studio, machine: Int, portrait: Boolean) {
    st.track()
    val rack = 2 + machine
    val z = if (machine == 0) HW.Drum1 else HW.Drum2
    var sel by remember { mutableIntStateOf(1) }
    val voice = if (machine == 0) D1_COLS[sel.coerceIn(0, 11)].voice else D2_VOICES[sel.coerceIn(0, 11)]
    val cursor = st.rackStep[rack]
    androidx.compose.runtime.SideEffect { st.tapVoice[machine] = voice }
    val fields: @Composable () -> Unit = {
        if (machine == 0) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Drum1Field(sel, { sel = it }, z, false, Modifier.fillMaxWidth(), compact = portrait) }
                val labels = HW.T.drum1Cols.drop(1) + HW.T.drum1Cols[0]
                RotarySelector(labels, if (sel == 0) 11 else sel - 1, z) { i -> sel = if (i == 11) 0 else i + 1; val v = D1_COLS[sel].voice; if (v >= 0) Native.previewDrum(0, v) }
            }
        } else {
            Drum2Field(sel, { sel = it }, z, false, Modifier.fillMaxWidth(), compact = portrait)
        }
    }
    val steps: @Composable () -> Unit = {
        val frame = if (machine == 1) Modifier.background(HW.C.d2KeyBed, RoundedCornerShape(3.dp)) else Modifier.well()
        Column(Modifier.fillMaxWidth().then(frame).padding(2.dp)) {
            val rowMod = Modifier.fillMaxWidth().height(if (machine == 0) HW.S.pad1Height else if (portrait) HW.S.pad2Portrait else HW.S.pad2Landscape)
            Row(rowMod, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (s in 0 until 16) {
                    val on = if (voice < 0) Native.getDrumAccent(machine, s) else Native.getDrumStep(machine, voice, s)
                    val toggle = {
                        if (voice < 0) Native.setDrumAccent(machine, s, !on) else Native.setDrumStep(machine, voice, s, !on)
                        st.bump()
                    }
                    if (machine == 0) {
                        val g = HW.C.d1Group[s / 4]
                        Pad(on, cursor == s, false, "", g, g, Modifier.weight(1f).fillMaxHeight(), HW.C.d1PadLed) { toggle() }
                    } else {
                        KeyCap(on, cursor == s, voice < 0, Modifier.weight(1f).fillMaxHeight()) { toggle() }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 2.dp).height(HW.S.numberStripHeight).then(if (machine == 0) Modifier.background(HW.C.numberStrip) else Modifier), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                for (s in 1..16) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Text("$s", color = HW.C.dialogText, fontSize = (7.5f * HW.G.fontScale).sp, maxLines = 1, softWrap = false) }
            }
        }
    }
    if (machine == 1 || portrait) {
        // DRUM 2 (und DRUM 1 im Hochformat): Panel endet direkt unter den Step-Tastern, darunter Chassis
        RackFrame(st, rack, portrait, z, HW.T.rackNames[rack], if (machine == 1) HW.C.drum2Head else HW.C.steelFrame, chassisBelow = true, showTitle = false) {
            Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())) { fields() }
            steps()
        }
    } else {
        RackFrame(st, rack, portrait, z, HW.T.rackNames[rack], HW.C.steelFrame, showTitle = false) {
            Column(Modifier.weight(1f).fillMaxWidth().background(HW.C.chassisBg)) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().zoneBg(z)) {
                    val h = maxHeight
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = h), verticalArrangement = if (portrait) Arrangement.Top else Arrangement.Center) { fields() }
                }
                steps()
            }
        }
    }
}
