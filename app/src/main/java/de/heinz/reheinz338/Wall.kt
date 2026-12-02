package de.heinz.reheinz338

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ZOOM_OF_RACK = arrayOf(Zoom.BASS_A, Zoom.BASS_B, Zoom.DRUM_1, Zoom.DRUM_2)

private fun zoneOfRack(r: Int) = when (r) { 0, 1 -> HW.Bass; 2 -> HW.Drum1; else -> HW.Drum2 }
private fun zoomZone(z: Zoom) = when (z) { Zoom.BASS_A, Zoom.BASS_B -> HW.Bass; Zoom.DRUM_1 -> HW.Drum1; Zoom.DRUM_2 -> HW.Drum2; Zoom.FX -> HW.Fx }
private fun zoomName(z: Zoom) = HW.T.tabs[z.ordinal]
private fun zoomColor(z: Zoom) = when (z) { Zoom.FX -> HW.C.fxTitle; Zoom.DRUM_2 -> HW.C.drum2Head; else -> HW.C.steelFrame }

private fun sp(v: Float) = (v * HW.G.fontScale).sp

/** WAND (Querformat): die ganze Maschine auf einem Bildschirm. Pattern-Wahl und Mix direkt bedienbar,
 *  Regler- und FX-Bereiche oeffnen per Tipp ein vergroessertes Zoom-Panel. */
@Composable
fun WallStudio(st: Studio, modifier: Modifier) {
    val sc = HW.G.wandScaleFactor
    val rects = remember { HashMap<Zoom, Rect>() }
    var areaPos by remember { mutableStateOf(Offset.Zero) }
    Row(modifier.fillMaxWidth().background(HW.C.steelFrame), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Column(Modifier.width((HW.G.wallPatternDp * sc).dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (r in 0 until 4) WallPattern(st, r, Modifier.weight(1f))
        }
        Box(Modifier.weight(1f).fillMaxHeight().onGloballyPositioned { areaPos = it.positionInRoot() }) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (r in 0 until 4) Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        ZoneBox(ZOOM_OF_RACK[r], rects, st, Modifier.weight(1f).fillMaxHeight()) { WallRackContent(st, r) }
                        WallMix(st, r, Modifier.width((HW.G.wallMixDp * sc).dp).fillMaxHeight())
                    }
                }
                ZoneBox(Zoom.FX, rects, st, Modifier.width((HW.G.wallFxDp * sc).dp).fillMaxHeight()) { WallFx(st) }
            }
            st.zoom?.let { z -> ZoomOverlay(st, z, rects, areaPos) }
        }
    }
}

/** Antippbarer Bereich: ein Tipp oeffnet/wechselt das Zoom-Panel, die Elemente darunter reagieren nicht. */
@Composable
private fun ZoneBox(z: Zoom, rects: HashMap<Zoom, Rect>, st: Studio, modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.onGloballyPositioned { rects[z] = it.boundsInRoot() }) {
        content()
        Box(Modifier.matchParentSize().pointerInput(z) { detectTapGestures { st.zoom = if (st.zoom == z) null else z } })
    }
}

@Composable
private fun WallPattern(st: Studio, rack: Int, modifier: Modifier) {
    st.track()
    val z = HW.PatternCol
    val sel = Native.selectedPattern(rack)
    val playing = Native.playingPattern(rack)
    val bank = sel / 8
    Column(modifier.zoneBg(z).padding(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (b in 0 until 4) Btn("ABCD"[b].toString(), bank == b, z, Modifier.weight(1f).fillMaxHeight(), h = Dp.Unspecified) { Native.selectPattern(rack, b * 8 + sel % 8); st.bump() }
        }
        for (rowIdx in 0 until 2) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (k in 0 until 4) {
                    val idx = bank * 8 + rowIdx * 4 + k
                    Btn("${rowIdx * 4 + k + 1}", sel == idx, z, Modifier.weight(1f).fillMaxHeight(), if (playing == idx && sel != idx) HW.C.ledGreen else HW.C.keyActive, Dp.Unspecified) {
                        Native.selectPattern(rack, idx); st.bump()
                    }
                }
            }
        }
    }
}

@Composable
private fun WallRackContent(st: Studio, r: Int) {
    val z = zoneOfRack(r)
    val gates = remember(st.rev, st.zoom) {
        BooleanArray(16) { s -> if (r < 2) BassStep.unpack(Native.getBassStep(r, s)).gate else (0 until 11).any { Native.getDrumStep(r - 2, it, s) } }
    }
    val kd = (HW.G.wallKnobDp * HW.G.wandScaleFactor).dp
    Column(Modifier.fillMaxSize().zoneBg(z).padding(3.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(HW.T.rackNames[r], modifier = Modifier.padding(start = 5.dp), color = z.label, fontSize = sp(HW.S.labelBig), fontWeight = FontWeight.Bold, maxLines = 1)
            Canvas(Modifier.weight(1f).height(8.dp)) {
                val cw = size.width / 16f
                for (s in 0 until 16) {
                    val c = if (st.rackStep[r] == s) HW.C.bassPadPlay else if (gates[s]) HW.C.bassPadOn else HW.C.bassPadOff
                    drawRect(c, Offset(s * cw + 1f, 0f), Size(cw - 2f, size.height))
                }
            }
        }
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            if (r < 2) {
                val ids = intArrayOf(6, 0, 1, 2, 3, 4)
                val vals = remember(st.rev, st.zoom) { FloatArray(6) { Native.getBassParam(r, ids[it]) } }
                for (i in 0 until 6) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    MiniKnob(vals[i], kd, z)
                    Text(HW.T.bassKnobs[i], color = z.label, fontSize = sp(7f), maxLines = 1)
                }
            } else {
                val m = r - 2
                val vals = remember(st.rev, st.zoom) { FloatArray(11) { Native.getDrumParam(m, it, 0) } }
                for (i in 0 until 11) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    MiniKnob(vals[i], kd, z)
                    Text(HW.T.drumNames[i], color = z.label, fontSize = sp(7f), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun WallMix(st: Studio, r: Int, modifier: Modifier) {
    st.track()
    val z = HW.Mix
    val mute = Native.getMute(r); val solo = Native.getSolo(r)
    val dist = Native.getDistSend(r); val pcf = Native.getPcfSend(r); val comp = Native.getCompSend(r)
    Row(modifier.zoneBg(z).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        Fader("", Native.getGain(r), 0.8f, z, Modifier.fillMaxHeight().width(24.dp)) { Native.setGain(r, it) }
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Btn(HW.T.mute, mute, z, Modifier.weight(1f).fillMaxHeight(), HW.C.ledRed, Dp.Unspecified, textSize = HW.G.wallKeyTextSize) { Native.setMute(r, !mute); st.bump() }
                Btn(HW.T.solo, solo, z, Modifier.weight(1f).fillMaxHeight(), HW.C.ledGreen, Dp.Unspecified, textSize = HW.G.wallKeyTextSize) { Native.setSolo(r, !solo); st.bump() }
            }
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Btn(HW.T.dist, dist, z, Modifier.weight(1f).fillMaxHeight(), HW.C.ledAmber, Dp.Unspecified, textSize = HW.G.wallKeyTextSize) { Native.setDistSend(r, !dist); st.bump() }
                Btn(HW.T.pcf, pcf, z, Modifier.weight(1f).fillMaxHeight(), HW.C.ledAmber, Dp.Unspecified, textSize = HW.G.wallKeyTextSize) { Native.setPcfSend(r, !pcf); st.bump() }
            }
            Btn(HW.T.comp, comp, z, Modifier.weight(1f).fillMaxWidth(), HW.C.ledAmber, Dp.Unspecified, textSize = HW.G.wallKeyTextSize) { Native.setCompSend(r, !comp); st.bump() }
        }
    }
}

@Composable
private fun WallFx(st: Studio) {
    val z = HW.Fx
    val kd = (HW.G.wallKnobDp * HW.G.wandScaleFactor).dp
    val info = remember(st.rev, st.zoom) {
        val pat = Native.getPcfPattern()
        Triple(floatArrayOf(Native.getFx(Fx.PCF_ON), Native.getFx(Fx.DLY_ON), Native.getFx(Fx.DIST_ON), Native.getFx(Fx.COMP_ON)),
            FloatArray(16) { Native.getPcfStep(it) }, Pair(pat, Native.getFx(Fx.MASTER)))
    }
    val names = listOf(HW.T.pcf, HW.T.delay, HW.T.dist, HW.T.comp)
    Column(Modifier.fillMaxSize().zoneBg(z).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text("FX", color = z.label, fontSize = sp(HW.S.labelBig), fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Meter(st.meterL, st.meterR, Modifier.width(26.dp).height(34.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                MiniKnob(info.third.second, kd, z)
                Text(HW.T.vol, color = z.label, fontSize = sp(7f))
            }
        }
        GrChain(st.gr, Modifier.fillMaxWidth().height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (i in 0 until 2) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Led(info.first[i] > 0.5f, HW.C.ledGreen, 6.dp); Text(names[i], color = z.label, fontSize = sp(8f))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (i in 2 until 4) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Led(info.first[i] > 0.5f, HW.C.ledGreen, 6.dp); Text(names[i], color = z.label, fontSize = sp(8f))
                }
            }
        }
        Text("PCF ${info.third.first + 1}", color = z.label, fontSize = sp(8f))
        Canvas(Modifier.fillMaxWidth().weight(1f).background(HW.C.pcfBarBg)) {
            val bw = size.width / 16f
            for (s in 0 until 16) {
                val h = size.height * info.second[s]
                drawRect(HW.C.pcfBar, Offset(s * bw + 1f, size.height - h), Size(bw - 2f, h))
            }
        }
    }
}

/** Zoom-Panel ueber der Wand. Antippen der abgedunkelten Flaeche: auf einen anderen Bereich = dorthin wechseln, sonst schliessen. */
@Composable
private fun ZoomOverlay(st: Studio, z: Zoom, rects: HashMap<Zoom, Rect>, areaPos: Offset) {
    val area by rememberUpdatedState(areaPos)
    val zone = zoomZone(z)
    val wide = z != Zoom.BASS_A && z != Zoom.BASS_B
    Box(
        Modifier.fillMaxSize().background(HW.C.scrim).pointerInput(Unit) {
            detectTapGestures { o ->
                val p = o + area
                val hit = rects.entries.firstOrNull { it.value.contains(p) }?.key
                st.zoom = if (hit == null || hit == st.zoom) null else hit
            }
        },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.fillMaxWidth(if (wide) 0.96f else 0.88f).then(if (z == Zoom.FX) Modifier.fillMaxHeight(0.98f) else Modifier)
                .zoneBg(zone).pointerInput(Unit) { detectTapGestures { } }
        ) {
            Row(Modifier.fillMaxWidth().background(zoomColor(z)).padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Spacer(Modifier.weight(1f))
                for (t in Zoom.values()) Btn(zoomName(t), t == z, HW.Transport, Modifier.width(62.dp), HW.C.keyActive, 22.dp, fill = true, textSize = 8.5f) { st.zoom = t }
                Btn(HW.T.close, false, HW.Transport, Modifier.width(30.dp), h = 22.dp) { st.zoom = null }
            }
            Column(Modifier.padding(6.dp).then(if (z == Zoom.FX) Modifier.weight(1f) else Modifier)) {
                when (z) {
                    Zoom.BASS_A, Zoom.BASS_B -> BassKnobs(z.ordinal, zoomDim().knob, zone)
                    Zoom.DRUM_1, Zoom.DRUM_2 -> DrumZoom(z.ordinal - 2, zone)
                    Zoom.FX -> FxColumns(st, zoomDim(0.85f), Modifier.fillMaxSize())
                }
            }
        }
    }
}

/** Alle 11 Instrumente nebeneinander: LEVEL, TUNE, DECAY. Antippen des Namens hoert das Instrument an. */
@Composable
private fun DrumZoom(m: Int, z: Zone) {
    val kd = (HW.G.zoomDrumKnobDp * HW.G.zoomPanelScale).dp
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Column(horizontalAlignment = Alignment.End) {
            Spacer(Modifier.height(22.dp))
            for (t in listOf(HW.T.level, HW.T.tune, HW.T.decay)) Box(Modifier.height(kd + 6.dp), contentAlignment = Alignment.CenterEnd) { Label(t, z.label) }
        }
        for (v in 0 until 11) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Btn(HW.T.drumNames[v], false, z, Modifier.fillMaxWidth().padding(horizontal = 1.dp), h = 22.dp) { Native.previewDrum(m, v) }
            Knob("", Native.getDrumParam(m, v, 0), 0.8f, kd, z) { Native.setDrumParam(m, v, 0, it) }
            Knob("", Native.getDrumParam(m, v, 1), 0.5f, kd, z) { Native.setDrumParam(m, v, 1, it) }
            Knob("", Native.getDrumParam(m, v, 2), 0.5f, kd, z) { Native.setDrumParam(m, v, 2, it) }
        }
    }
}
