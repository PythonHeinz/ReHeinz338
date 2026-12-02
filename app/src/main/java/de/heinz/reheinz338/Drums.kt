package de.heinz.reheinz338

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
    D1Col("OH", 9, "DECAY" to P_DECAY),
    D1Col("CH", 10),
)

private const val LBL = 6.2f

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
fun Drum1Field(sel: Int, onSel: (Int) -> Unit, z: Zone, scroll: Boolean, modifier: Modifier = Modifier) {
    val kd = HW.G.drum1MiniKnobDp.dp
    val slotH = 36.dp
    val swH = 44.dp
    val mod = if (scroll) modifier.horizontalScroll(rememberScrollState()) else modifier
    Row(mod.height(slotH * 3 + swH + 20.dp)) {
        for ((i, c) in D1_COLS.withIndex()) {
            if (i > 0) VLine(z)
            val cm = if (scroll) Modifier.width(40.dp) else Modifier.weight(1f)
            Column(cm.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                val v = c.voice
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

private class D2Col(val name: String, val voice: Int, val tune: Boolean = false, val s3: Pair<String, Int>? = null, val s4: Pair<String, Int>? = null)

private val D2_COLS = listOf(
    D2Col("AC", -1),
    D2Col("BD", 0, true, "ATT" to P_ATT, "DEC" to P_DECAY),
    D2Col("SD", 1, true, "TONE" to P_TONE, "SNAP" to P_SNAP),
    D2Col("LT", 2, true, null, "DEC" to P_DECAY),
    D2Col("MT", 3, true, null, "DEC" to P_DECAY),
    D2Col("HT", 4, true, null, "DEC" to P_DECAY),
    D2Col("RS", 5),
    D2Col("CP", 6),
    D2Col("CH", 10, false, null, "DEC" to P_DECAY),
    D2Col("OH", 9, false, null, "DEC" to P_DECAY),
    D2Col("CC", 8, true, null, "DEC" to P_DECAY),
    D2Col("RC", 7, true, null, "DEC" to P_DECAY),
)

/** Gruppen-Rahmen unter der Matrix: Name, Anzahl Spalten, Spaltenindizes. */
private val D2_GROUPS = listOf(
    Triple("BASS", 1, listOf(1)), Triple("SNARE", 1, listOf(2)), Triple("LO TOM", 1, listOf(3)),
    Triple("MID TOM", 1, listOf(4)), Triple("HI TOM", 1, listOf(5)),
    Triple("RS CP", 2, listOf(6, 7)), Triple("CH OH", 2, listOf(8, 9)), Triple("CC RC", 2, listOf(10, 11)),
)

/** DRUM 2: Terrakotta-Koepfe (waehlen die Spur), Poti-Matrix TUNE / LEVEL / ATT,TONE / DEC,SNAP, FLAM unter AC, Gruppenrahmen mit LED. */
@Composable
fun Drum2Field(sel: Int, onSel: (Int) -> Unit, z: Zone, scroll: Boolean, modifier: Modifier = Modifier) {
    val kd = HW.G.drum2MiniKnobDp.dp
    val slotH = 31.dp
    val colW = 38.dp
    val mod = if (scroll) modifier.horizontalScroll(rememberScrollState()) else modifier
    Column(mod, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row {
            for ((i, c) in D2_COLS.withIndex()) {
                val cm = if (scroll) Modifier.width(colW) else Modifier.weight(1f)
                val shape = RoundedCornerShape(2.dp)
                Box(cm.padding(horizontal = 1.dp).height(18.dp).background(HW.C.drum2Head, shape)
                    .border(if (sel == i) 1.5.dp else 0.dp, if (sel == i) HW.C.ledAmber else Color.Transparent, shape)
                    .clickable { onSel(i); if (c.voice >= 0) Native.previewDrum(1, c.voice) }, contentAlignment = Alignment.Center) {
                    Text(c.name, color = HW.C.titleText, fontSize = (7.5f * HW.G.fontScale).sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
        Row {
            for ((i, c) in D2_COLS.withIndex()) {
                if (i > 0) VLine(z)
                val cm = if (scroll) Modifier.width(colW) else Modifier.weight(1f)
                Column(cm, horizontalAlignment = Alignment.CenterHorizontally) {
                    val v = c.voice
                    Slot(slotH) { if (c.tune) Knob("TUNE", Native.getDrumParam(1, v, P_TUNE), 0.5f, kd, z, labelSize = LBL) { Native.setDrumParam(1, v, P_TUNE, it) } }
                    Slot(slotH) {
                        if (v < 0) Knob("LEVEL", Native.getAccentLevel(), 1f, kd, z, labelSize = LBL) { Native.setAccentLevel(it) }
                        else Knob("LEVEL", Native.getDrumParam(1, v, P_LEVEL), 0.8f, kd, z, labelSize = LBL) { Native.setDrumParam(1, v, P_LEVEL, it) }
                    }
                    Slot(slotH) {
                        if (v < 0) Knob("FLAM", Native.getFlam(), 0f, kd, z, labelSize = LBL) { Native.setFlam(it) }
                        else c.s3?.let { (n, id) -> Knob(n, Native.getDrumParam(1, v, id), 0.5f, kd, z, labelSize = LBL) { Native.setDrumParam(1, v, id, it) } }
                    }
                    Slot(slotH) { c.s4?.let { (n, id) -> Knob(n, Native.getDrumParam(1, v, id), 0.5f, kd, z, labelSize = LBL) { Native.setDrumParam(1, v, id, it) } } }
                }
            }
        }
        Row {
            Box(if (scroll) Modifier.width(colW) else Modifier.weight(1f))
            for ((name, span, idx) in D2_GROUPS) {
                val gm = if (scroll) Modifier.width(colW * span) else Modifier.weight(span.toFloat())
                val shape = RoundedCornerShape(2.dp)
                val active = sel in idx
                Row(gm.padding(horizontal = 1.dp).height(16.dp).border(1.dp, z.label.copy(alpha = 0.6f), shape), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Box(Modifier.size(4.dp).background(if (active) HW.C.ledRed else HW.C.ledOffDark, androidx.compose.foundation.shape.CircleShape))
                    Spacer(Modifier.width(2.dp))
                    Label(name, z.label, 6f, Modifier.wrapContentWidth(unbounded = true))
                }
            }
        }
    }
}

@Composable
fun DrumRack(st: Studio, machine: Int, portrait: Boolean) {
    st.track()
    val rack = 2 + machine
    val z = if (machine == 0) HW.Drum1 else HW.Drum2
    var sel by remember { mutableIntStateOf(1) }
    val voice = if (machine == 0) D1_COLS[sel.coerceIn(0, 11)].voice else D2_COLS[sel.coerceIn(0, 11)].voice
    val cursor = st.rackStep[rack]
    RackFrame(st, rack, portrait, z, HW.T.rackNames[rack], if (machine == 0) HW.C.steelFrame else HW.C.drum2Head) {
        if (machine == 0) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Drum1Field(sel, { sel = it }, z, portrait, Modifier.fillMaxWidth()) }
                // Wahlschalter: BD..CH, AC zuletzt
                val labels = HW.T.drum1Cols.drop(1) + HW.T.drum1Cols[0]
                RotarySelector(labels, if (sel == 0) 11 else sel - 1, z) { i -> sel = if (i == 11) 0 else i + 1; val v = D1_COLS[sel].voice; if (v >= 0) Native.previewDrum(0, v) }
            }
        } else {
            Drum2Field(sel, { sel = it }, z, portrait, Modifier.fillMaxWidth())
            Spacer(Modifier.weight(1f))
        }
        StepGrid(1, if (machine == 1) (if (portrait) HW.S.padPortrait else HW.S.pad2Landscape) else null, if (machine == 0) Modifier.weight(1f) else Modifier) { s ->
            val on = if (voice < 0) Native.getDrumAccent(machine, s) else Native.getDrumStep(machine, voice, s)
            val toggle = {
                if (voice < 0) Native.setDrumAccent(machine, s, !on) else Native.setDrumStep(machine, voice, s, !on)
                st.bump()
            }
            if (machine == 0) {
                val g = HW.C.d1Group[s / 4]
                Pad(on, cursor == s, false, "", lerp(Color.Black, g, 0.35f), g, Modifier.weight(1f).fillMaxHeight(), HW.C.padLed) { toggle() }
            } else {
                Pad(on, cursor == s, false, "", HW.C.d2Pad, HW.C.d2PadOn, Modifier.weight(1f).fillMaxHeight(), HW.C.d2PadLed, ledBar = true) { toggle() }
            }
        }
    }
}
