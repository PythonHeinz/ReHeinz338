package de.heinz.reheinz338

import android.content.res.Configuration
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
        // Im Hintergrund kein Ton und kein Stream
        Native.setPlaying(false)
        Native.stop()
        super.onStop()
    }
}

@Composable
private fun ReHeinzApp() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("ui", 0) }
    if (!Project.bootDone) {
        Project.bootDone = true
        if (prefs.getString("start", "demo") == "init") Native.resetProject()
    }
    val st = remember {
        Studio().apply {
            bpm = 124f
            songLen = Native.songLen(); loopStart = Native.loopStart(); loopLen = Native.loopLen()
            loopOn = Native.loopOn(); songMode = Native.songMode()
            wall = prefs.getBoolean("wall", false)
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
            if (st.songMode) st.bar = Native.songBar()   // im Pattern-Modus bleibt die Taktanzeige stehen
            delay(30)
        }
    }

    val toggleWall = {
        st.wall = !st.wall
        st.zoom = null
        prefs.edit().putBoolean("wall", st.wall).apply()
    }
    Box(Modifier.fillMaxSize().background(HW.C.appBackground).safeDrawingPadding()) {
        if (landscape) LandscapeStudio(st, toggleWall, { showUpdate = true }, { showExport = true })
        else PortraitStudio(st, { showUpdate = true }, { showExport = true })
    }
    if (showUpdate) UpdateDialog { showUpdate = false }
    if (showExport) ExportDialog(st) { showExport = false }
    if (st.showSet) SetDialog(st, prefs) { st.showSet = false }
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
                else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { FxTower(st, true) }
            }
        }
    }
}

@Composable
private fun Stepper(label: String, text: String, z: Zone, onMinus: () -> Unit, onPlus: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Label(label, z.label)
        HRow(2.dp) {
            Btn("-", false, z, Modifier.width(26.dp), h = 26.dp) { onMinus() }
            SevenSeg(text, 20.dp)
            Btn("+", false, z, Modifier.width(26.dp), h = 26.dp) { onPlus() }
        }
    }
}

@Composable
private fun RowScope.TBtns(st: Studio, z: Zone, h: Dp, wide: Boolean, onExport: () -> Unit) {
    fun m(w: Int) = if (wide) Modifier.weight(1f) else Modifier.width(w.dp)
    TransportKey(TKind.PLAY, z, m(48), h) { st.playing = true; Native.setPlaying(true) }
    TransportKey(TKind.REW, z, m(36), h) { Native.setBar(0); st.bar = 0 }
    TransportKey(TKind.STOP, z, m(36), h) { st.playing = false; Native.setPlaying(false) }
    TransportKey(TKind.FF, z, m(36), h) { val n = (st.bar + 1).coerceAtMost(st.songLen - 1); Native.setBar(n); st.bar = n }
    TransportKey(TKind.REC, z, m(36), h) { onExport() }
}

/** Transportleiste. Reihenfolge: SHUFFLE, TEMPO, PATTERN/SONG-Kippschalter, Transporttasten, BAR, LOOP, START. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Transport(st: Studio, portrait: Boolean, onToggleWall: () -> Unit, onUpdate: () -> Unit, onExport: () -> Unit) {
    val z = HW.Transport
    val h = if (portrait) 34.dp else 28.dp
    val knob = if (portrait) 28.dp else 26.dp
    fun applyLoop() { Native.setLoop(st.loopOn, st.loopStart, st.loopLen) }
    val secA: @Composable RowScope.() -> Unit = {
        HFader(HW.T.shuffle, st.shuffle, 0f, z) { st.shuffle = it; Native.setShuffle(it) }
        Btn("-", false, z, Modifier.width(22.dp), h = 26.dp) { st.bpm = (st.bpm - 1f).coerceAtLeast(60f); Native.setBpm(st.bpm) }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label(HW.T.tempo, z.label)
            SevenSeg("%03d".format(st.bpm.toInt()), 20.dp)
        }
        Btn("+", false, z, Modifier.width(22.dp), h = 26.dp) { st.bpm = (st.bpm + 1f).coerceAtMost(180f); Native.setBpm(st.bpm) }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { Led(!st.songMode, HW.C.ledGreen); Led(st.songMode, HW.C.ledAmber) }
            ToggleSwitch(st.songMode, z) { st.songMode = !st.songMode; Native.setSongMode(st.songMode) }
            Label(if (st.songMode) HW.T.song else HW.T.ptrn, z.label, 5.6f)
        }
    }
    val secB: @Composable RowScope.() -> Unit = {
        Stepper(HW.T.bar, "%03d".format(st.bar + 1), z, { val n = (st.bar - 1).coerceAtLeast(0); Native.setBar(n); st.bar = n }, { val n = (st.bar + 1).coerceAtMost(st.songLen - 1); Native.setBar(n); st.bar = n })
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ToggleSwitch(st.loopOn, z) { st.loopOn = !st.loopOn; applyLoop() }
            Label(HW.T.loop, z.label)
        }
        Stepper("\u2500 ${HW.T.start} \u2500", "%03d".format(st.loopStart + 1), z, { st.loopStart = (st.loopStart - 1).coerceAtLeast(0); applyLoop() }, { st.loopStart = (st.loopStart + 1).coerceAtMost(63); applyLoop() })
    }
    Column(Modifier.fillMaxWidth().zoneBg(z).padding(horizontal = 4.dp, vertical = 3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (portrait) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                secA()
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                TBtns(st, z, h, true, onExport)
                Btn(HW.T.songMenu, st.songOpen, z, Modifier.width(54.dp), HW.C.ledAmber, h) { st.songOpen = !st.songOpen }
                Btn(HW.T.update, false, z, Modifier.width(40.dp), h = h) { onUpdate() }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { secB() }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                secA()
                TBtns(st, z, h, false, onExport)
                secB()
                Btn(HW.T.songMenu, st.songOpen, z, Modifier.width(54.dp), HW.C.ledAmber, h) { st.songOpen = !st.songOpen }
                Spacer(Modifier.weight(1f))
                MiniStereoLeds(st.meterL, st.meterR, Modifier.width(30.dp).height(36.dp))
                Knob(HW.T.vol, Native.getFx(Fx.MASTER), 0.85f, knob, z) { Native.setFx(Fx.MASTER, it) }
                Btn(HW.T.wall, st.wall, z, Modifier.width(52.dp), HW.C.ledAmber, h) { onToggleWall() }
                Btn(HW.T.update, false, z, Modifier.width(38.dp), h = h) { onUpdate() }
            }
        }
        if (st.songOpen) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Btn(HW.T.set, st.showSet, z, Modifier.width(40.dp), HW.C.ledAmber, 26.dp) { st.showSet = true }
                Btn(HW.T.setBar, false, z, Modifier.width(46.dp), h = 26.dp) { Native.songFromSelection(st.bar); st.bump() }
                Stepper(HW.T.songLen, "%02d".format(st.songLen), z, { st.songLen = (st.songLen - 1).coerceAtLeast(1); Native.setSongLen(st.songLen) }, { st.songLen = (st.songLen + 1).coerceAtMost(64); Native.setSongLen(st.songLen) })
                Stepper(HW.T.length, "%02d".format(st.loopLen), z, { st.loopLen = (st.loopLen - 1).coerceAtLeast(1); applyLoop() }, { st.loopLen = (st.loopLen + 1).coerceAtMost(64); applyLoop() })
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
            for (n in listOf(1, 2, 4, 8, 16)) Btn("$n", bars == n, HW.Transport, Modifier.width(38.dp), HW.C.keyActive, 30.dp, fill = true) { if (!busy) bars = n }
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
    var status by remember { mutableStateOf("Songs liegen in Music/ReHeinz338/Songs und überleben jedes UPD.") }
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
