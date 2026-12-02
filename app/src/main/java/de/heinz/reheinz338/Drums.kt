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
private class D1Col(val name: String, val full: String, val voice: Int, val k2: Pair<String, Int>? = null, val k3: Pair<String, Int>? = null, val alt: String? = null)

private val D1_COLS = listOf(
    D1Col("AC", "ACCENT", -1),
    D1Col("BD", "BASS DRUM", 0, "TONE" to P_TUNE, "DECAY" to P_DECAY),
    D1Col("SD", "SNARE DRUM", 1, "TUNE" to P_TUNE, "SNAPPY" to P_SNAP),
    D1Col("LT", "LOW TOM", 2, "TUNE" to P_TUNE, alt = "LC"),
    D1Col("MT", "MID TOM", 3, "TUNE" to P_TUNE, alt = "MC"),
    D1Col("HT", "HI TOM", 4, "TUNE" to P_TUNE, alt = "HC"),
    D1Col("RS", "RIM SHOT", 5, alt = "CL"),
    D1Col("CP", "HAND CLAP", 6, alt = "MA"),
    D1Col("CB", "COWBELL", 7),
    D1Col("CY", "CYMBAL", 8, "TONE" to P_TUNE, "DECAY" to P_DECAY),
    D1Col("OH", "OPEN HAT", 9, "DECAY" to P_DECAY),
    D1Col("CH", "CLOSED HAT", 10),
)

private const val LBL = 5.6f

@Composable
private fun Slot(h: androidx.compose.ui.unit.Dp, content: @Composable () -> Unit) {
    Box(Modifier.height(h), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun VLine(z: Zone) {
    Box(Modifier.width(0.8.dp).fillMaxHeight().background(z.label.copy(alpha = 0.35f)))
}

/**
 * DRUM 1: 12 Spalten, durch Siebdruck-Linien getrennt. Oben rotes LEVEL, darunter weisse Potis,
 * dann (nur LT/MT/HT/RS/CP) Doppelschildchen mit senkrechtem Schiebeschalter, ganz unten das Schildchen (waehlt die Spur).
 * sel = Spaltenindex (0 = AC) oder -1. scroll = feste Spaltenbreite, seitlich verschiebbar.
 */
@Composable
fun Drum1Field(sel: Int, onSel: (Int) -> Unit, z: Zone, scroll: Boolean, modifier: Modifier = Modifier,
                kd: androidx.compose.ui.unit.Dp = HW.G.drum1MiniKnobDp.dp, slotH: androidx.compose.ui.unit.Dp = 36.dp, colW: androidx.compose.ui.unit.Dp = 40.dp) {
    val swH = 44.dp
    val mod = if (scroll) modifier.horizontalScroll(rememberScrollState()) else modifier
    Row(mod.height(slotH * 3 + swH + 36.dp)) {
        for ((i, c) in D1_COLS.withIndex()) {
            if (i > 0) VLine(z)
            val cm = if (scroll) Modifier.width(colW) else Modifier.weight(1f)
            Column(cm.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                val v = c.voice
                Box(Modifier.height(16.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(c.full, color = z.label, fontSize = (5.6f * HW.G.fontScale).sp, lineHeight = (6.2f * HW.G.fontScale).sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
                }
                Slot(slotH) {
                    if (v < 0) Knob("LEVEL", Native.getAccentLevel(), 1f, kd, z, KnobStyle.RED, LBL) { Native.setAccentLevel(it) }
                    else Knob("LEVEL", Native.getDrumParam(0, v, P_LEVEL), 0.8f, kd, z, KnobStyle.RED, LBL) { Native.setDrumParam(0, v, P_LEVEL, it) }
                }
                Slot(slotH) { c.k2?.let { (n, id) -> Knob(n, Native.getDrumParam(0, v, id), 0.5f, kd, z, KnobStyle.WHITE, LBL) { Native.setDrumParam(0, v, id, it) } } }
                Slot(slotH) { c.k3?.let { (n, id) -> Knob(n, Native.getDrumParam(0, v, id), 0.5f, kd, z, KnobStyle.WHITE, LBL) { Native.setDrumParam(0, v, id, it) } } }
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
private class KRef(val label: String, val voice: Int, val param: Int)
private const val ACC = -1
private const val FLAM = -2

private val ORANGE_TITLE get() = HW.C.d2BlockTitle

@Composable
private fun D2Knob(k: KRef?, kd: androidx.compose.ui.unit.Dp, slotH: androidx.compose.ui.unit.Dp, z: Zone, modifier: Modifier) {
    Box(modifier.height(slotH), contentAlignment = Alignment.Center) {
        if (k != null) when (k.param) {
            ACC -> Knob(k.label, Native.getAccentLevel(), 1f, kd, z, labelSize = LBL) { Native.setAccentLevel(it) }
            else -> Knob(k.label, Native.getDrumParam(1, k.voice, k.param), if (k.param == P_LEVEL) 0.8f else 0.5f, kd, z, labelSize = LBL) { Native.setDrumParam(1, k.voice, k.param, it) }
        }
    }
}

/** Ein Block der 9-Block-Matrix: Titelbalken, 2 Poti-Reihen a 2 Zellen, darunter eingerahmte Auswahlfelder (je Titel eines). */
@Composable
private fun RowScope.D2Block(titles: List<String>, rows: List<List<KRef?>>, selIdx: List<Int>, selLabels: List<String>, sel: Int, onSel: (Int) -> Unit,
                    z: Zone, scroll: Boolean, kd: androidx.compose.ui.unit.Dp, slotH: androidx.compose.ui.unit.Dp, unit: androidx.compose.ui.unit.Dp, extra: (@Composable ColumnScope.() -> Unit)? = null) {
    val bm = if (scroll) Modifier.width(unit * 2) else Modifier.weight(2f)
    Column(bm.padding(horizontal = 1.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth()) {
            for (t in titles) Box(Modifier.weight(1f).height(16.dp).background(HW.C.d2BlockBar).border(0.5.dp, HW.C.steelShadow), contentAlignment = Alignment.Center) {
                Text(t, color = ORANGE_TITLE, fontSize = (7.5f * HW.G.fontScale).sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
        for (r in rows) Row(Modifier.fillMaxWidth()) {
            for (c in 0 until 2) D2Knob(r.getOrNull(c), kd, slotH, z, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
            for ((n, idx) in selIdx.withIndex()) {
                val shape = RoundedCornerShape(2.dp)
                val on = sel == idx
                Row(Modifier.weight(1f).padding(horizontal = 1.dp).height(17.dp)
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
fun Drum2Field(sel: Int, onSel: (Int) -> Unit, z: Zone, scroll: Boolean, modifier: Modifier = Modifier,
                kd: androidx.compose.ui.unit.Dp = HW.G.drum2MiniKnobDp.dp, slotH: androidx.compose.ui.unit.Dp = 31.dp, unit: androidx.compose.ui.unit.Dp = HW.G.drum2UnitDp.dp) {
    val mod = if (scroll) modifier.horizontalScroll(rememberScrollState()) else modifier
    Row(mod.height(IntrinsicSize.Min)) {
        D2Block(listOf("AC"), listOf(listOf(KRef("LEVEL", -1, ACC))), listOf(0), listOf("AC"), sel, onSel, z, scroll, kd, slotH, unit) {
            Box(Modifier.fillMaxWidth().height(0.8.dp).background(z.label.copy(alpha = 0.35f)))
            Box(Modifier.fillMaxWidth().height(16.dp).background(HW.C.d2BlockBar), contentAlignment = Alignment.Center) {
                Text("FLAM", color = ORANGE_TITLE, fontSize = (7.5f * HW.G.fontScale).sp, fontWeight = FontWeight.Bold)
            }
            var flamOn by remember { mutableStateOf(Native.getFlam() > 0.01f) }
            var flamVal by remember { mutableFloatStateOf(Native.getFlam().let { if (it > 0.01f) it else 0.4f }) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(20.dp).background(HW.C.shaft, RoundedCornerShape(3.dp)).padding(2.dp).clickable { flamOn = !flamOn; Native.setFlam(if (flamOn) flamVal else 0f) }) {
                        Box(Modifier.fillMaxSize().background(HW.keyBrush(z, flamOn), RoundedCornerShape(2.dp)).border(1.dp, if (flamOn) HW.C.ledRed else HW.C.bevelShadow, RoundedCornerShape(2.dp)))
                    }
                }
                Box(Modifier.weight(1f).height(slotH), contentAlignment = Alignment.Center) {
                    Knob("FLAM", flamVal, 0.4f, kd, z, labelSize = LBL) { flamVal = it; if (flamOn) Native.setFlam(it) }
                }
            }
        }
        VLine(z)
        D2Block(listOf("BD"), listOf(listOf(KRef("TUNE", 0, P_TUNE), KRef("LEVEL", 0, P_LEVEL)), listOf(KRef("ATT", 0, P_ATT), KRef("DEC", 0, P_DECAY))), listOf(1), listOf("BASS"), sel, onSel, z, scroll, kd, slotH, unit)
        VLine(z)
        D2Block(listOf("SD"), listOf(listOf(KRef("TUNE", 1, P_TUNE), KRef("LEVEL", 1, P_LEVEL)), listOf(KRef("TONE", 1, P_TONE), KRef("SNAP", 1, P_SNAP))), listOf(2), listOf("SNARE"), sel, onSel, z, scroll, kd, slotH, unit)
        for ((i, p) in listOf(Triple("LT", 3, "LO TOM"), Triple("MT", 4, "MID TOM"), Triple("HT", 5, "HI TOM")).withIndex()) {
            VLine(z)
            val v = D2_VOICES[p.second]
            D2Block(listOf(p.first), listOf(listOf(KRef("TUNE", v, P_TUNE), KRef("LEVEL", v, P_LEVEL)), listOf(KRef("DEC", v, P_DECAY))), listOf(p.second), listOf(p.third), sel, onSel, z, scroll, kd, slotH, unit)
        }
        VLine(z)
        D2Block(listOf("RS", "CP"), listOf(listOf(KRef("LEVEL", 5, P_LEVEL), KRef("LEVEL", 6, P_LEVEL))), listOf(6, 7), listOf("RS", "CP"), sel, onSel, z, scroll, kd, slotH, unit)
        VLine(z)
        D2Block(listOf("CH", "OH"), listOf(listOf(KRef("LEVEL", 10, P_LEVEL), KRef("LEVEL", 9, P_LEVEL)), listOf(KRef("DEC", 10, P_DECAY), KRef("DEC", 9, P_DECAY))), listOf(8, 9), listOf("CH", "OH"), sel, onSel, z, scroll, kd, slotH, unit)
        VLine(z)
        D2Block(listOf("CC", "RC"), listOf(listOf(KRef("LEVEL", 8, P_LEVEL), KRef("LEVEL", 7, P_LEVEL)), listOf(KRef("TUNE", 8, P_TUNE), KRef("TUNE", 7, P_TUNE))), listOf(10, 11), listOf("CC", "RC"), sel, onSel, z, scroll, kd, slotH, unit)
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
    RackFrame(st, rack, portrait, z, HW.T.rackNames[rack], if (machine == 0) HW.C.steelFrame else HW.C.drum2Head) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val H = maxHeight
            val W = maxWidth
            val stepsH = (H * 0.30f).coerceIn(44.dp, 96.dp)
            val fieldH = H - stepsH - 6.dp
            val body = (fieldH * 0.36f).coerceIn(HW.G.drum1SelectorDp.dp, 72.dp)
            val d1ColW = if (portrait) 52.dp else ((W - (body + 44.dp) - 8.dp) / 12)
            val d1Kd = minOf(44.dp, d1ColW - 8.dp)
            val d1Slot = ((fieldH - 44.dp - 36.dp) / 3).coerceIn(d1Kd + 16.dp, d1Kd + 44.dp)
            val d2Unit = if (portrait) 36.dp else (W / 18.2f)
            val d2Kd = minOf(34.dp, d2Unit - 3.dp)
            val d2Slot = ((fieldH - 3 * 17.dp - 6.dp) / 2).coerceIn(d2Kd + 14.dp, d2Kd + 40.dp)
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.fillMaxWidth().height(fieldH).verticalScroll(rememberScrollState())) {
                    if (machine == 0) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { Drum1Field(sel, { sel = it }, z, portrait, Modifier.fillMaxWidth(), d1Kd, d1Slot, d1ColW) }
                            val labels = HW.T.drum1Cols.drop(1) + HW.T.drum1Cols[0]
                            RotarySelector(labels, if (sel == 0) 11 else sel - 1, z, body) { i -> sel = if (i == 11) 0 else i + 1; val v = D1_COLS[sel].voice; if (v >= 0) Native.previewDrum(0, v) }
                        }
                    } else {
                        Drum2Field(sel, { sel = it }, z, portrait, Modifier.fillMaxWidth(), d2Kd, d2Slot, d2Unit)
                    }
                }
                if (machine == 0) {
                    Column(Modifier.fillMaxWidth().height(stepsH).well().padding(2.dp)) {
                        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (s in 0 until 16) {
                                val on = if (voice < 0) Native.getDrumAccent(machine, s) else Native.getDrumStep(machine, voice, s)
                                val g = HW.C.d1Group[s / 4]
                                Pad(on, cursor == s, false, "", g.copy(alpha = 0.75f), g, Modifier.weight(1f).fillMaxHeight(), HW.C.d1PadLed) {
                                    if (voice < 0) Native.setDrumAccent(machine, s, !on) else Native.setDrumStep(machine, voice, s, !on)
                                    st.bump()
                                }
                            }
                        }
                    }
                } else {
                    Column(Modifier.fillMaxWidth().height(stepsH).well().padding(2.dp)) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (s in 0 until 16) {
                                val on = if (voice < 0) Native.getDrumAccent(machine, s) else Native.getDrumStep(machine, voice, s)
                                Pad(on, cursor == s, false, "", HW.C.d2Pad, HW.C.d2PadOn, Modifier.weight(1f).fillMaxHeight(), HW.C.d2PadLed, ledBar = true, ledBarFrac = 0.4f) {
                                    if (voice < 0) Native.setDrumAccent(machine, s, !on) else Native.setDrumStep(machine, voice, s, !on)
                                    st.bump()
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 2.dp).background(HW.C.shaft), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (s in 1..16) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Text("$s", color = HW.C.dialogText, fontSize = (7 * HW.G.fontScale).sp, maxLines = 1, softWrap = false) }
                        }
                    }
                }
            }
        }
    }
}
