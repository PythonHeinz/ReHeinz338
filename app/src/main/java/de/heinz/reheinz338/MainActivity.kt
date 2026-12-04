package de.heinz.reheinz338

import android.content.res.Configuration
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Native.start()
        setContent { ReHeinzApp() }
    }

    override fun onStart() {
        super.onStart()
        Native.start()
    }

    override fun onStop() {
        // Stand sichern, damit er nach dem Beenden der App durch das System wieder da ist
        saveHook?.invoke()
        // Im Hintergrund kein Ton und kein Stream
        Native.setPlaying(false)
        Native.stop()
        super.onStop()
    }

    companion object {
        /** Wird von der Oberflaeche gesetzt und sichert den aktuellen Stand (siehe Project.autoSave). */
        @Volatile var saveHook: (() -> Unit)? = null
    }
}

@Composable
private fun ReHeinzApp() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("ui", 0) }
    if (!Project.bootDone) {
        Project.bootDone = true
        if (prefs.getString("start", "demo") == "init") Native.resetProject() else Native.loadDemoProject()
    }
    val st = remember {
        Studio().apply {
            bpm = Native.getBpm()
            songLen = Native.songLen(); loopStart = Native.loopStart(); loopLen = Native.loopLen()
            loopOn = Native.loopOn(); songMode = Native.songMode()
            wall = prefs.getBoolean("wall", false)
        }
    }
    if (!Project.autoDone) { Project.autoDone = true; Project.autoLoad(ctx, st) }
    DisposableEffect(st) {
        MainActivity.saveHook = { Project.autoSave(ctx, st) }
        onDispose { MainActivity.saveHook = null }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            val json = Project.snapshot(st)
            withContext(Dispatchers.IO) { Project.writeAuto(ctx, json) }
        }
    }
    var showUpdate by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    LaunchedEffect(Unit) {
        while (true) {
            st.step = Native.currentStep()
            for (r in 0 until 4) st.rackStep[r] = Native.currentRackStep(r)
            st.meterL = Native.meter(0)
            st.meterR = Native.meter(1)
            for (c in 0 until 4) st.chLevel[c] = Native.channelLevel(c)
            for (i in 0 until 4) st.fxLvl[i] = Native.fxLevel(i)
            st.gr = Native.gainReduction()
            st.recOn = Native.recAuto()
            // Song-Wiedergabe: Pattern-Anzeige und Regler folgen dem Song (nur bei echten Aenderungen neu zeichnen)
            val ar = Native.autoRev()
            var changed = false
            if (ar != st.lastAutoRev) { st.lastAutoRev = ar; st.autoTick++; changed = true }
            for (r in 0 until 4) {
                val pv = Native.selectedPattern(r) * 64 + Native.playingPattern(r)
                if (pv != st.lastPat[r]) { st.lastPat[r] = pv; changed = true }
            }
            if (changed) st.bump()
            if (st.songMode) st.bar = Native.songBar()   // im Pattern-Modus bleibt die Taktanzeige stehen
            delay(30)
        }
    }

    val toggleWall = {
        st.wall = !st.wall
        st.zoom = null
        prefs.edit().putBoolean("wall", st.wall).apply()
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalAutoTick provides st.autoTick) {
        Box(Modifier.fillMaxSize().background(HW.C.appBackground).safeDrawingPadding()) {
            if (landscape) LandscapeStudio(st, toggleWall, { showUpdate = true }, { showExport = true })
            else PortraitStudio(st, { showUpdate = true }, { showExport = true })
        }
    }
    if (showUpdate) UpdateDialog { showUpdate = false }
    if (showExport) ExportDialog(st) { showExport = false }
    if (st.showSet) SetDialog(st, prefs) { st.showSet = false }
    if (st.showEdit) PatternEditDialog(st) { st.showEdit = false }
}

/** Querformat: Transport oben; darunter WAND (ganze Maschine, Zoom-Panels) oder FOKUS (Rack-Leiste + ein Rack in voller Hoehe). */
@Composable
private fun LandscapeStudio(st: Studio, onToggleWall: () -> Unit, onUpdate: () -> Unit, onExport: () -> Unit) {
    Row(Modifier.fillMaxSize()) {
        WoodCheek(HW.S.woodWidth)
        Column(Modifier.weight(1f).padding(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Transport(st, false, onToggleWall, onUpdate, onExport)
            if (st.wall) {
                WallStudio(st, Modifier.weight(1f))
            } else {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    RackRail(st, Modifier.width(HW.G.railWidthDp.dp).fillMaxHeight())
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        when (st.focus) {
                            0 -> BassRack(st, 0, false)
                            1 -> BassRack(st, 1, false)
                            2 -> DrumRack(st, 0, false)
                            3 -> DrumRack(st, 1, false)
                            else -> FxColumns(st, fxDim(false), Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
        WoodCheek(HW.S.woodWidth)
    }
}

/** Hochformat: feste Transportleiste, Reiter, darunter je ein Rack in voller Hoehe (wischen oder antippen). */
@Composable
private fun PortraitStudio(st: Studio, onUpdate: () -> Unit, onExport: () -> Unit) {
    val pager = rememberPagerState(initialPage = st.focus, pageCount = { 5 })
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager.currentPage) { st.focus = pager.currentPage }
    Column(Modifier.fillMaxSize().padding(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Transport(st, true, {}, onUpdate, onExport)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (i in 0 until 5) Btn(HW.T.tabs[i], pager.currentPage == i, HW.Transport, Modifier.weight(1f), HW.C.keyActive, 34.dp, fill = true) { scope.launch { pager.animateScrollToPage(i) } }
        }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page ->
            when (page) {
                0 -> BassRack(st, 0, true)
                1 -> BassRack(st, 1, true)
                2 -> DrumRack(st, 0, true)
                3 -> DrumRack(st, 1, true)
                else -> Column(Modifier.fillMaxSize().background(HW.C.chassisBg).verticalScroll(rememberScrollState())) { FxTower(st, true) }
            }
        }
    }
}

@Composable
private fun Stepper(label: String, text: String, z: Zone, onMinus: () -> Unit, onPlus: () -> Unit, wing: Boolean = false) {
    Column(Modifier.width(IntrinsicSize.Max), horizontalAlignment = Alignment.CenterHorizontally) {
        if (wing) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(Modifier.weight(1f).height(1.dp).background(z.label))
                Label(label, z.label)
                Box(Modifier.weight(1f).height(1.dp).background(z.label))
            }
        } else Label(label, z.label)
        HRow(2.dp) {
            Btn("-", false, z, Modifier.width(19.dp), h = 24.dp, repeat = true) { onMinus() }
            SevenSeg(text, 17.dp)
            Btn("+", false, z, Modifier.width(19.dp), h = 24.dp, repeat = true) { onPlus() }
        }
    }
}

/** Schwarze Systemtaste mit weisser, zweizeiliger Beschriftung. */
@Composable
private fun SysKey(label: String, on: Boolean, w: Dp, onClick: () -> Unit) {
    val shape = RoundedCornerShape(3.dp)
    Box(Modifier.width(w).height(30.dp).clip(shape).background(HW.C.sysKeyBg, shape)
        .border(1.dp, if (on) HW.C.ledAmber else HW.C.sysKeyEdge, shape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = HW.C.titleText, fontSize = 8.sp, lineHeight = 9.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

/** Transportleiste in einer Zeile: SHUFFLE, TEMPO, PATTERN/SONG MODE, Tasten, BAR, LOOP, START, LENGTH, Namensschild + Menue. */
@Composable
private fun Transport(st: Studio, portrait: Boolean, onToggleWall: () -> Unit, onUpdate: () -> Unit, onExport: () -> Unit) {
    val z = HW.Transport
    val h = 32.dp
    val ctx = androidx.compose.ui.platform.LocalContext.current
    fun applyLoop() { Native.setLoop(st.loopOn, st.loopStart, st.loopLen) }
    var armInit by remember { mutableStateOf(false) }
    LaunchedEffect(armInit) { if (armInit) { delay(3000); armInit = false } }
    val kw = if (portrait) 22.dp else 24.dp
    val fShuffle: @Composable () -> Unit = { HFader(HW.T.shuffle, st.shuffle, 0f, z) { st.shuffle = it; Native.setShuffle(it) } }
    val fTempo: @Composable () -> Unit = {
        Stepper(HW.T.tempo, "%03d".format(st.bpm.toInt()), z,
            { st.bpm = (st.bpm - 1f).coerceAtLeast(20f); Native.setBpm(st.bpm) },
            { st.bpm = (st.bpm + 1f).coerceAtMost(500f); Native.setBpm(st.bpm) })
    }
    val fMode: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(if (portrait) 2.dp else 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Label(HW.T.patternLong, z.label, if (portrait) 7f else HW.G.silkscreenTextSize)
                Led(!st.songMode, HW.C.ledGreen)
                Led(st.songMode, HW.C.ledAmber)
                Label(HW.T.songModeLong, z.label, if (portrait) 7f else HW.G.silkscreenTextSize)
            }
            ToggleSwitch(st.songMode, z) { st.songMode = !st.songMode; Native.setSongMode(st.songMode) }
        }
    }
    val fKeys: @Composable () -> Unit = {
        Row(Modifier.background(HW.C.shaft, RoundedCornerShape(4.dp)).padding(2.dp), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
            TransportKey(TKind.PLAY, z, Modifier.width(if (portrait) 26.dp else 28.dp), h) { st.playing = true; Native.setPlaying(true) }
            // Wie ReBirth: Rewind / Vorlauf springen im Song um 10 Takte; Stop: 1. Klick Stopp, 2. Klick zum Loop-Start, 3. Klick zu Takt 1
            TransportKey(TKind.REW, z, Modifier.width(kw), h) { if (!st.songMode) return@TransportKey; val n = (st.bar - 10).coerceAtLeast(0); Native.setBar(n); st.bar = n }
            TransportKey(TKind.STOP, z, Modifier.width(kw), h) {
                if (st.playing) { st.playing = false; Native.setPlaying(false) }
                else if (st.songMode) {
                    val n = if (st.bar > st.loopStart) st.loopStart else 0
                    Native.setBar(n); st.bar = n
                }
            }
            TransportKey(TKind.FF, z, Modifier.width(kw), h) { if (!st.songMode) return@TransportKey; val n = (st.bar + 10).coerceAtMost(st.songLen - 1); Native.setBar(n); st.bar = n }
            // Wie ReBirth: REC nimmt im SONG-Modus Pattern-Wechsel und Reglerbewegungen auf (Einstanzen beim Beruehren)
            TransportKey(TKind.REC, z, Modifier.width(kw), h, on = st.recOn) {
                if (!st.songMode) android.widget.Toast.makeText(ctx, HW.T.recNeedSong, android.widget.Toast.LENGTH_SHORT).show()
                else { Native.setRecAuto(!Native.recAuto()); st.recOn = Native.recAuto() }
            }
        }
    }
    val fBar: @Composable () -> Unit = {
        Stepper(HW.T.bar, "%03d".format(st.bar + 1), z,
            { val n = (st.bar - 1).coerceAtLeast(0); Native.setBar(n); st.bar = n },
            { val n = (st.bar + 1).coerceAtMost(st.songLen - 1); Native.setBar(n); st.bar = n })
    }
    val fLoop: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                Label(HW.T.loop, z.label)
                Led(st.loopOn, HW.C.ledGreen)
            }
            ToggleSwitch(st.loopOn, z) { st.loopOn = !st.loopOn; applyLoop() }
        }
    }
    val fStart: @Composable () -> Unit = {
        Stepper(HW.T.start, "%03d".format(st.loopStart + 1), z,
            { st.loopStart = (st.loopStart - 1).coerceAtLeast(0); applyLoop() },
            { st.loopStart = (st.loopStart + 1).coerceAtMost(998); applyLoop() }, wing = true)
    }
    val fLen: @Composable () -> Unit = {
        Stepper(HW.T.length, "%03d".format(st.loopLen), z,
            { st.loopLen = (st.loopLen - 1).coerceAtLeast(1); applyLoop() },
            { st.loopLen = (st.loopLen + 1).coerceAtMost(999); applyLoop() }, wing = true)
    }
    val fPlate: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.background(HW.C.plateBg, RoundedCornerShape(3.dp)).padding(horizontal = 4.dp, vertical = 2.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (portrait) Canvas(Modifier.size(12.dp, 10.dp)) {
                        val r = size.height * 0.28f
                        for (i in 0..2) drawCircle(HW.C.plateText, r, androidx.compose.ui.geometry.Offset(r + i * (size.width - 2 * r) / 2f, size.height / 2f))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(HW.T.brand1, color = HW.C.plateText, fontSize = 10.sp, fontWeight = FontWeight.Bold, lineHeight = 12.sp)
                        Text(HW.T.brand2, color = HW.C.plateText, fontSize = 8.sp, fontWeight = FontWeight.Bold, lineHeight = 10.sp)
                    }
                }
            }
            Btn(HW.T.menu, st.songOpen, z, Modifier.width(30.dp), HW.C.ledAmber, h) { st.songOpen = !st.songOpen }
        }
    }
    Column(Modifier.fillMaxWidth().zoneBg(z).padding(horizontal = 4.dp, vertical = 3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (portrait) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                fShuffle(); fTempo(); fMode(); fPlate()
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                fKeys(); fBar(); fLoop(); fStart(); fLen()
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                    fShuffle(); fTempo(); fMode(); fKeys(); fBar(); fLoop(); fStart(); fLen()
                }
                fPlate()
            }
        }
        if (st.songOpen) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                SysKey(HW.T.songEdit, st.songEdit, 56.dp) { st.songEdit = !st.songEdit }
                SysKey(HW.T.setMods, st.showSet, 56.dp) { st.showSet = true }
                SysKey(HW.T.wall, st.wall, 56.dp) { onToggleWall() }
                SysKey(HW.T.update, false, 56.dp) { onUpdate() }
                SysKey(HW.T.wavExp, false, 56.dp) { onExport() }
                SysKey(HW.T.patEdit, st.showEdit, 56.dp) { st.showEdit = true }
                // TAP REC wie ReBirth: Rhythmus antippen setzt nur Noten bzw. Drum-Schritte (Pattern-Modus, Wiedergabe laeuft), Ziel ist das Rack im Fokus
                SysKey(HW.T.tapRec, false, 56.dp) {
                    val f = st.focus
                    val msg = when {
                        st.songMode -> "TAP REC: nur im PATTERN-Modus"
                        !st.playing -> "TAP REC: erst Play starten"
                        f > 3 -> "TAP REC: erst ein Rack öffnen (BASS oder DRUM)"
                        f >= 2 && st.tapVoice[f - 2] == -2 -> "TAP REC: Drum-Stimme erst einmal wählen"
                        else -> null
                    }
                    if (msg != null) android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show()
                    else { Native.tapRecord(f, if (f < 2) 0 else st.tapVoice[f - 2].let { if (it < 0) 11 else it }); st.bump() }
                }
                Spacer(Modifier.weight(1f))
                MiniStereoLeds(st.meterL, st.meterR, Modifier.width(30.dp).height(30.dp))
            }
            if (st.songEdit) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Btn(HW.T.setBar, false, z, Modifier.width(46.dp), h = 26.dp) { Native.songFromSelection(st.bar); st.bump() }
                    // wie ReBirth (Edit-Menue): Song aus dem Pattern-Modus neu aufsetzen; beruehrte Regler als feste Werte in Loop/Song schreiben
                    SysKey(if (armInit) HW.T.initSure else HW.T.initSong, armInit, 56.dp) {
                        if (!armInit) armInit = true
                        else { armInit = false; Native.songInitFromPattern(); st.bump(); android.widget.Toast.makeText(ctx, "Song aus Pattern-Modus initialisiert", android.widget.Toast.LENGTH_SHORT).show() }
                    }
                    SysKey(HW.T.initLoop, false, 56.dp) {
                        val n = Native.loopInitFromPattern()
                        android.widget.Toast.makeText(ctx, if (n < 0) "LOOP ist aus" else "$n Takte im Loop aus dem Pattern-Modus gesetzt", android.widget.Toast.LENGTH_SHORT).show()
                        st.bump()
                    }
                    SysKey(HW.T.copyTouched, false, 64.dp) {
                        val n = Native.copyTouched()
                        android.widget.Toast.makeText(ctx, if (n < 0) "REC muss aktiv sein" else "$n berührte Regler/Racks in ${if (st.loopOn) "den Loop" else "den Song"} kopiert", android.widget.Toast.LENGTH_SHORT).show()
                        st.bump()
                    }
                    Stepper(HW.T.songLen, "%03d".format(st.songLen), z, { st.songLen = (st.songLen - 1).coerceAtLeast(1); Native.setSongLen(st.songLen) }, { st.songLen = (st.songLen + 1).coerceAtMost(999); Native.setSongLen(st.songLen) })
                }
            }
        }
    }
}

/** Dunkler Dialog im Hardware-Stil. */
@Composable
private fun HwDialog(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit, buttons: @Composable RowScope.() -> Unit) {
    val z = HW.Transport
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth(0.9f).widthIn(max = 420.dp).zoneBg(z)) {
            TitleBar(title, HW.C.steelFrame)
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                content()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)) { buttons() }
            }
        }
    }
}

@Composable
private fun DText(t: String) = Text(t, color = HW.C.dialogText, fontSize = (13 * HW.G.fontScale).sp)

@Composable
private fun UpdateDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("Installiert: Build ${Updater.installedBuild(ctx)}") }
    var busy by remember { mutableStateOf(false) }
    HwDialog("UPDATE", onClose, {
        DText(status + "\nDas Netzwerk wird nur bei diesem Knopf genutzt.")
    }) {
        Btn("Schließen", false, HW.Transport, Modifier.width(90.dp), h = 34.dp) { onClose() }
        Btn("Nach Update suchen", false, HW.Transport, Modifier.width(150.dp), HW.C.keyActive, 34.dp) {
            if (!busy) {
                busy = true
                status = "Prüfe …"
                scope.launch {
                    try {
                        val info = withContext(Dispatchers.IO) { Updater.fetchLatest() }
                        val mine = Updater.installedBuild(ctx)
                        if (info.build <= mine) {
                            status = "Aktuell (Build $mine)"
                        } else {
                            status = "Lade Build ${info.build} …"
                            val f = withContext(Dispatchers.IO) { Updater.download(ctx, info) { p -> status = "Lade Build ${info.build}: $p %" } }
                            status = if (Updater.install(ctx, f)) "Installer geöffnet (Build ${info.build})"
                            else "Bitte „Installieren aus dieser Quelle“ erlauben und noch einmal drücken"
                        }
                    } catch (e: Exception) {
                        status = "Fehler: ${e.message}"
                    }
                    busy = false
                }
            }
        }
    }
}

@Composable
private fun ExportDialog(st: Studio, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var bars by remember { mutableStateOf(2) }
    var status by remember { mutableStateOf("Nimmt dein Muster ab dem nächsten Taktanfang auf und legt es als WAV in Music/ReHeinz338 ab.") }
    var busy by remember { mutableStateOf(false) }
    HwDialog("WAV-EXPORT", { if (!busy) onClose() }, {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            DText("Takte:")
            for (n in listOf(1, 2, 4, 8)) Btn("$n", bars == n, HW.Transport, Modifier.width(38.dp), HW.C.keyActive, 30.dp, fill = true) { if (!busy) bars = n }
        }
        DText(status)
    }) {
        Btn("Schließen", false, HW.Transport, Modifier.width(90.dp), h = 34.dp) { if (!busy) onClose() }
        Btn("Aufnehmen", false, HW.Transport, Modifier.width(110.dp), HW.C.recRed, 34.dp) {
            if (!busy) {
                busy = true
                status = "Nehme auf …"
                scope.launch {
                    try {
                        if (!Native.startRecord(bars)) error("Aufnahme läuft schon")
                        st.playing = true
                        var waited = 0
                        while (Native.recState() != 3) {
                            delay(100)
                            waited++
                            if (waited > 1500) error("Zeitüberschreitung")
                        }
                        val frames = Native.recFrames()
                        val buf = FloatArray(frames * 2)
                        Native.recCopy(buf)
                        val bpm = st.bpm.toInt()
                        val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date())
                        val name = "ReHeinz338_${bpm}bpm_${bars}bar_$stamp.wav"
                        val where = withContext(Dispatchers.IO) { Exporter.save(ctx, name, buf, frames, Native.sampleRate()) }
                        status = "Gespeichert: $where"
                    } catch (e: Exception) {
                        Native.cancelRecord()
                        status = "Fehler: ${e.message}"
                    }
                    busy = false
                }
            }
        }
    }
}


/** PATTERN EDIT: Muster-Werkzeuge (SHIFT, RANDOM, ALTER, TRANSPOSE, CUT/COPY/PASTE) auf das gewaehlte Pattern eines Racks; eine Stufe UNDO. */
@Composable
private fun PatternEditDialog(st: Studio, onClose: () -> Unit) {
    val z = HW.Transport
    st.track()
    val r = st.editRack
    val sel = Native.selectedPattern(r)
    var status by remember { mutableStateOf("Wirkt auf das gewählte Pattern des Racks. UNDO nimmt den letzten Schritt zurück. SHUFFLE schaltet das Mitschwingen dieses Racks mit dem globalen Regler.") }
    var armClear by remember { mutableStateOf(false) }
    fun done(name: String, ok: Boolean) {
        armClear = false
        st.bump()
        status = if (ok) "$name: ${HW.T.rackNames[r]} ${"ABCD"[sel / 8]}${sel % 8 + 1}" else "$name ist hier nicht möglich."
    }
    HwDialog("PATTERN EDIT", onClose, {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in 0 until 4) Btn(HW.T.rackNames[i], r == i, z, Modifier.weight(1f), HW.C.keyActive, 30.dp, fill = true, textSize = 9f) { st.editRack = i; armClear = false }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                DText("Pattern ${"ABCD"[sel / 8]}${sel % 8 + 1} · Länge ${Native.stepLen(r)}")
                Spacer(Modifier.weight(1f))
                Btn("SHUFFLE", Native.shuffleRack(r), z, Modifier.width(84.dp), HW.C.ledGreen, 28.dp, textSize = 9f) { Native.setShuffleRack(r, !Native.shuffleRack(r)); done("SHUFFLE ${if (Native.shuffleRack(r)) "an" else "aus"}", true) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Btn("SHIFT ◀", false, z, Modifier.weight(1f), h = 32.dp, repeat = true) { done("SHIFT ◀", Native.editShift(r, -1)) }
                Btn("SHIFT ▶", false, z, Modifier.weight(1f), h = 32.dp, repeat = true) { done("SHIFT ▶", Native.editShift(r, 1)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Btn("RANDOM", false, z, Modifier.weight(1f), HW.C.ledAmber, 32.dp) { done("RANDOM", Native.editRandom(r)) }
                Btn("ALTER", false, z, Modifier.weight(1f), HW.C.ledAmber, 32.dp) { done("ALTER", Native.editAlter(r)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                DText("TRANSP.")
                for (n in intArrayOf(-12, -1, 1, 12)) Btn(if (n > 0) "+$n" else "$n", false, z, Modifier.weight(1f), h = 32.dp, repeat = (n == 1 || n == -1)) { done("TRANSPOSE $n", Native.editTranspose(r, n)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Btn("CUT", false, z, Modifier.weight(1f), h = 32.dp) { done("CUT", Native.editCut(r)) }
                Btn("COPY", false, z, Modifier.weight(1f), h = 32.dp) { done("COPY", Native.editCopy(r)) }
                Btn("PASTE", false, z, Modifier.weight(1f), h = 32.dp) { done("PASTE", Native.editPaste(r)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Btn("UNDO", false, z, Modifier.weight(1f), HW.C.ledGreen, 32.dp) { done("UNDO", Native.editUndo()) }
                Btn("AUTO LÖSCHEN", armClear, z, Modifier.weight(1f), HW.C.ledRed, 32.dp, textSize = 9f) {
                    if (!armClear) { armClear = true; status = "Alle aufgenommenen Reglerbewegungen löschen? Nochmal drücken." }
                    else { Native.autoClear(); armClear = false; status = "Automation gelöscht." }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Btn("VINTAGE", Native.vintage(), z, Modifier.width(96.dp), HW.C.ledGreen, 30.dp, textSize = 9f) { Native.setVintage(!Native.vintage()); done("VINTAGE ${if (Native.vintage()) "an (Decay kürzer wie ReBirth 1.5)" else "aus (Decay wie ReBirth 2.0)"}", true) }
                DText("Bass-Decay wie ReBirth 1.5")
            }
            DText(status)
        }
    }) {
        Btn("Schließen", false, z, Modifier.width(90.dp), h = 34.dp) { onClose() }
    }
}

/** SET: Projektverwaltung (Start-Verhalten, INIT, DEMO, Speichern/Laden in Music/ReHeinz338/Songs). */
@Composable
private fun SetDialog(st: Studio, prefs: android.content.SharedPreferences, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val z = HW.Transport
    var start by remember { mutableStateOf(prefs.getString("start", "demo") ?: "demo") }
    var name by remember { mutableStateOf("Song") }
    var files by remember { mutableStateOf<List<Project.Entry>>(emptyList()) }
    var sel by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<String?>(null) }   // "init" | "demo" | "delete" | "load"
    var status by remember { mutableStateOf("Der letzte Stand wird beim Verlassen automatisch gesichert und beim nächsten Start geladen („Start mit“ gilt nur, solange es noch keinen gibt). Songs liegen in Music/ReHeinz338/Songs und überleben jedes UPD.") }
    fun refresh() { scope.launch { files = withContext(Dispatchers.IO) { try { Project.list(ctx) } catch (e: Exception) { emptyList() } } } }
    LaunchedEffect(Unit) { refresh() }
    val maxH = (LocalConfiguration.current.screenHeightDp * 0.62f).dp
    HwDialog("SET", onClose, {
        Column(Modifier.heightIn(max = maxH).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                DText("Start mit:")
                Btn("LEER (Init)", start == "init", z, Modifier.weight(1f), HW.C.keyActive, 30.dp, fill = true) { start = "init"; prefs.edit().putString("start", "init").apply() }
                Btn("DEMO", start == "demo", z, Modifier.weight(1f), HW.C.keyActive, 30.dp, fill = true) { start = "demo"; prefs.edit().putString("start", "demo").apply() }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Btn("INIT SONG", confirm == "init", z, Modifier.weight(1f), HW.C.ledRed, 32.dp) { confirm = "init" }
                Btn("DEMO LADEN", confirm == "demo", z, Modifier.weight(1f), HW.C.ledAmber, 32.dp) { confirm = "demo" }
            }
            Silk(z)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.text.BasicTextField(
                    name, { name = it.take(40) }, singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = HW.C.dialogText, fontSize = (13 * HW.G.fontScale).sp),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(HW.C.dialogText),
                    modifier = Modifier.weight(1f).height(32.dp).background(HW.C.shaft).padding(horizontal = 8.dp, vertical = 7.dp)
                )
                Btn("SPEICHERN", false, z, Modifier.width(96.dp), HW.C.ledGreen, 32.dp) {
                    scope.launch {
                        try {
                            val json = Project.snapshot(st)
                            val where = withContext(Dispatchers.IO) { Project.save(ctx, name, json) }
                            status = "Gespeichert: $where"
                            files = withContext(Dispatchers.IO) { Project.list(ctx) }
                        } catch (e: Exception) { status = "Fehler beim Speichern: ${e.message}" }
                    }
                }
            }
            if (files.isEmpty()) DText("Noch keine gespeicherten Songs.")
            for (f in files) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Btn(f.name.removeSuffix(".json"), sel == f.name, z, Modifier.weight(1f), HW.C.keyActive, 30.dp, fill = true) { sel = f.name; name = f.name.removeSuffix(".json") }
                }
            }
            if (files.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Btn("LADEN", confirm == "load", z, Modifier.weight(1f), HW.C.ledGreen, 32.dp) { if (sel != null) confirm = "load" else status = "Erst einen Song antippen." }
                Btn("LÖSCHEN", confirm == "delete", z, Modifier.weight(1f), HW.C.ledRed, 32.dp) { if (sel != null) confirm = "delete" else status = "Erst einen Song antippen." }
            }
            if (confirm != null) {
                DText(when (confirm) {
                    "init" -> "Alles leeren (32 Patterns, Song, Loop, Sends, Regler)? Nicht gespeicherte Änderungen gehen verloren."
                    "demo" -> "Demo laden? Der aktuelle Stand wird überschrieben."
                    "load" -> "„$sel“ laden? Der aktuelle Stand wird überschrieben."
                    else -> "„$sel“ endgültig löschen?"
                })
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Btn("JA", false, z, Modifier.weight(1f), HW.C.keyActive, 32.dp) {
                        val what = confirm; confirm = null
                        scope.launch {
                            try {
                                when (what) {
                                    "init" -> { Project.init(st); status = "Leeres Projekt." }
                                    "demo" -> { Project.demo(st); status = "Demo geladen." }
                                    "load" -> {
                                        val e = files.firstOrNull { it.name == sel }
                                        if (e != null) { val txt = withContext(Dispatchers.IO) { Project.read(ctx, e) }; Project.restore(st, txt); status = "Geladen: ${e.name}" }
                                    }
                                    else -> {
                                        val e = files.firstOrNull { it.name == sel }
                                        if (e != null) { withContext(Dispatchers.IO) { Project.delete(ctx, e) }; sel = null; files = withContext(Dispatchers.IO) { Project.list(ctx) }; status = "Gelöscht." }
                                    }
                                }
                            } catch (e: Exception) { status = "Fehler: ${e.message}" }
                        }
                    }
                    Btn("NEIN", false, z, Modifier.weight(1f), h = 32.dp) { confirm = null }
                }
            }
            DText(status)
        }
    }) {
        Btn("Schließen", false, z, Modifier.width(90.dp), h = 34.dp) { onClose() }
    }
}
