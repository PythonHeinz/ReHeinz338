package de.heinz.reheinz338

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Projektzustand (alles, was Klang und Ablauf bestimmt) als JSON; Ablage in Music/ReHeinz338/Songs. */
object Project {
    private const val VERSION = 1
    const val DIR_MUSIC = "Music/ReHeinz338/Songs/"
    const val DIR_DOCS = "Documents/ReHeinz338/Songs/"
    private const val FX_COUNT = 22
    private const val DRUM_VOICES = 11

    /** Start-Verhalten wird nur einmal je Prozess angewendet (die Engine lebt weiter, wenn die App im Hintergrund war). */
    var bootDone = false
    /** Automatische Wiederherstellung nur einmal je Prozess (nach dem Neustart der App, nicht beim Zurueckkehren aus dem Hintergrund). */
    var autoDone = false

    private fun autoFile(ctx: Context) = File(ctx.filesDir, "autosave.json")

    /** Schreibt den Text atomar (erst temporaer, dann umbenennen), damit ein Abbruch keine halbe Datei hinterlaesst. */
    fun writeAuto(ctx: Context, json: String) {
        try {
            val f = autoFile(ctx)
            val t = File(f.parentFile, "autosave.tmp")
            t.writeText(json)
            if (!t.renameTo(f)) { f.delete(); t.renameTo(f) }
        } catch (_: Exception) { /* Sicherung ist best effort */ }
    }

    fun autoSave(ctx: Context, st: Studio) {
        try { writeAuto(ctx, snapshot(st)) } catch (_: Exception) { }
    }

    /** Stellt den zuletzt automatisch gesicherten Stand her; false, wenn es keinen gibt oder er unbrauchbar ist. */
    fun autoLoad(ctx: Context, st: Studio): Boolean {
        val f = autoFile(ctx)
        if (!f.exists()) return false
        return try { restore(st, f.readText()); true } catch (_: Exception) { demo(st); false }
    }

    private fun arr(vararg v: Int) = JSONArray().also { a -> v.forEach { a.put(it) } }
    private fun farr(n: Int, f: (Int) -> Float) = JSONArray().also { a -> for (i in 0 until n) a.put(f(i).toDouble()) }
    private fun iarr(n: Int, f: (Int) -> Int) = JSONArray().also { a -> for (i in 0 until n) a.put(f(i)) }
    private fun barr(n: Int, f: (Int) -> Boolean) = JSONArray().also { a -> for (i in 0 until n) a.put(f(i)) }

    fun snapshot(st: Studio): String {
        val o = JSONObject()
        o.put("v", VERSION)
        o.put("bpm", st.bpm.toDouble())
        o.put("shuffle", st.shuffle.toDouble())
        o.put("flam", Native.getFlam().toDouble())
        o.put("accent", Native.getAccentLevel().toDouble())
        o.put("songMode", Native.songMode())
        o.put("songLen", Native.songLen())
        o.put("loop", arr(if (Native.loopOn()) 1 else 0, Native.loopStart(), Native.loopLen()))
        o.put("fx", farr(FX_COUNT) { Native.getFx(it) })
        o.put("compMaster", Native.getCompMaster())
        o.put("vintage", Native.vintage())
        o.put("racks", JSONArray().also { a ->
            for (r in 0 until 4) a.put(JSONObject().apply {
                put("sel", Native.selectedPattern(r)); put("len", Native.stepLen(r))
                put("gain", Native.getGain(r).toDouble()); put("pan", Native.getPan(r).toDouble())
                put("dly", Native.getDelaySend(r).toDouble())
                put("flags", barr(6) { when (it) { 0 -> Native.getMute(r); 1 -> Native.getSolo(r); 2 -> Native.getPcfSend(r); 3 -> Native.getDistSend(r); 4 -> Native.getCompSend(r); else -> Native.shuffleRack(r) } })
            })
        })
        o.put("bass", JSONArray().also { a ->
            for (b in 0 until 2) a.put(JSONObject().apply {
                put("params", farr(8) { Native.getBassParam(b, it) })
                put("pats", JSONArray().also { pa -> for (p in 0 until 32) pa.put(iarr(16) { s -> Native.getPatBass(b, p, s) }) })
            })
        })
        o.put("drums", JSONArray().also { a ->
            for (m in 0 until 2) a.put(JSONObject().apply {
                if (m == 0) put("alt", iarr(DRUM_VOICES) { v -> if (Native.getDrumAlt(v)) 1 else 0 })
                put("params", JSONArray().also { pa -> for (v in 0 until DRUM_VOICES) pa.put(farr(6) { i -> Native.getDrumParam(m, v, i) }) })
                put("pats", JSONArray().also { pa -> for (p in 0 until 32) pa.put(iarr(DRUM_VOICES + 1) { v -> Native.getPatDrum(m, p, v) }) })
            })
        })
        o.put("song", JSONArray().also { a ->
            for (bar in 0 until Native.songLen()) a.put(iarr(4) { r -> Native.songPattern(bar, r) })
        })
        // Song-Automation: flach als Tripel Position, Schluessel, Float-Bits
        o.put("auto", JSONArray().also { a ->
            val buf = IntArray(3)
            for (i in 0 until Native.autoCount()) if (Native.autoAt(i, buf)) { a.put(buf[0]); a.put(buf[1]); a.put(buf[2]) }
        })
        return o.toString()
    }

    /** Wirft bei kaputten Dateien eine Exception; dann bleibt der Zustand teilweise geladen, der Aufrufer meldet den Fehler. */
    fun restore(st: Studio, text: String) {
        val o = JSONObject(text)
        require(o.optInt("v", 0) in 1..VERSION) { "Unbekanntes Dateiformat" }
        Native.resetProject()
        st.bpm = o.getDouble("bpm").toFloat().coerceIn(20f, 500f); Native.setBpm(st.bpm)
        st.shuffle = o.getDouble("shuffle").toFloat().coerceIn(0f, 1f); Native.setShuffle(st.shuffle)
        Native.setFlam(o.optDouble("flam", 0.0).toFloat())
        Native.setAccentLevel(o.optDouble("accent", 1.0).toFloat())
        val fx = o.getJSONArray("fx")
        for (i in 0 until minOf(FX_COUNT, fx.length())) Native.setFx(i, fx.getDouble(i).toFloat())
        val bass = o.getJSONArray("bass")
        for (b in 0 until 2) {
            val bo = bass.getJSONObject(b)
            val pr = bo.getJSONArray("params")
            for (i in 0 until minOf(8, pr.length())) Native.setBassParam(b, i, pr.getDouble(i).toFloat())
            val pats = bo.getJSONArray("pats")
            for (p in 0 until minOf(32, pats.length())) {
                val row = pats.getJSONArray(p)
                for (s in 0 until minOf(16, row.length())) Native.setPatBass(b, p, s, row.getInt(s))
            }
        }
        val drums = o.getJSONArray("drums")
        for (m in 0 until 2) {
            val dobj = drums.getJSONObject(m)
            if (m == 0) dobj.optJSONArray("alt")?.let { a -> for (v in 0 until minOf(DRUM_VOICES, a.length())) Native.setDrumAlt(v, a.getInt(v) == 1) }
            val pr = dobj.getJSONArray("params")
            for (v in 0 until minOf(DRUM_VOICES, pr.length())) {
                val row = pr.getJSONArray(v)
                for (i in 0 until minOf(6, row.length())) Native.setDrumParam(m, v, i, row.getDouble(i).toFloat())
            }
            val pats = dobj.getJSONArray("pats")
            for (p in 0 until minOf(32, pats.length())) {
                val row = pats.getJSONArray(p)
                for (v in 0 until minOf(DRUM_VOICES + 1, row.length())) Native.setPatDrum(m, p, v, row.getInt(v))
            }
        }
        val racks = o.getJSONArray("racks")
        for (r in 0 until minOf(4, racks.length())) {
            val ro = racks.getJSONObject(r)
            Native.selectPattern(r, ro.getInt("sel").coerceIn(0, 31))
            Native.setStepLen(r, ro.getInt("len"))
            Native.setGain(r, ro.getDouble("gain").toFloat()); Native.setPan(r, ro.getDouble("pan").toFloat())
            Native.setDelaySend(r, ro.getDouble("dly").toFloat())
            val f = ro.getJSONArray("flags")
            Native.setMute(r, f.getBoolean(0)); Native.setSolo(r, f.getBoolean(1)); Native.setPcfSend(r, f.getBoolean(2))
            Native.setDistSend(r, f.getBoolean(3)); Native.setCompSend(r, f.getBoolean(4))
            if (f.length() > 5) Native.setShuffleRack(r, f.getBoolean(5))
        }
        // Kompressor: nur ein Rack oder der Master. Alte Staende ohne Angabe: Master, wenn kein Rack ihn nutzt.
        if (o.has("compMaster")) { if (o.getBoolean("compMaster")) Native.setCompMaster(true) }
        else if ((0 until 4).none { Native.getCompSend(it) }) Native.setCompMaster(true)
        Native.setVintage(o.optBoolean("vintage", false))
        val song = o.getJSONArray("song")
        for (bar in 0 until minOf(999, song.length())) {
            val row = song.getJSONArray(bar)
            for (r in 0 until minOf(4, row.length())) Native.setSongPattern(bar, r, row.getInt(r))
        }
        o.optJSONArray("auto")?.let { a ->
            var i = 0
            while (i + 2 < a.length()) { Native.autoAdd(a.getInt(i), a.getInt(i + 1), java.lang.Float.intBitsToFloat(a.getInt(i + 2))); i += 3 }
        }
        Native.setSongLen(o.getInt("songLen"))
        val lp = o.getJSONArray("loop")
        Native.setLoop(lp.getInt(0) == 1, lp.getInt(1), lp.getInt(2))
        Native.setSongMode(o.getBoolean("songMode"))
        Native.setBar(0)
        syncStudio(st)
    }

    /** Oberflaechenzustand aus der Engine nachziehen (nach INIT, DEMO oder LADEN). */
    fun syncStudio(st: Studio) {
        st.songLen = Native.songLen(); st.loopOn = Native.loopOn(); st.loopStart = Native.loopStart(); st.loopLen = Native.loopLen()
        st.songMode = Native.songMode(); st.bar = 0
        st.bump()
    }

    fun init(st: Studio) { Native.resetProject(); st.bpm = 124f; st.shuffle = 0f; Native.setBpm(124f); Native.setShuffle(0f); syncStudio(st) }
    fun demo(st: Studio) { Native.loadDemoProject(); st.bpm = 124f; st.shuffle = 0f; Native.setBpm(124f); Native.setShuffle(0f); syncStudio(st) }

    // ---- Ablage ----
    class Entry(val name: String, val uri: Uri?, val file: File?)

    private fun localDir(ctx: Context): File = File(ctx.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: ctx.filesDir, "Songs").also { it.mkdirs() }
    private fun safeName(n: String): String {
        val b = n.trim().replace(Regex("[^A-Za-z0-9_\\-äöüÄÖÜß ]"), "_").ifBlank { "Song" }.take(40)
        return if (b.endsWith(".json")) b else "$b.json"
    }

    fun list(ctx: Context): List<Entry> {
        if (Build.VERSION.SDK_INT < 29) return (localDir(ctx).listFiles { f -> f.name.endsWith(".json") } ?: emptyArray()).sortedBy { it.name }.map { Entry(it.name, null, it) }
        val out = ArrayList<Entry>()
        val coll = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        ctx.contentResolver.query(
            coll, arrayOf(MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.DISPLAY_NAME),
            "(${MediaStore.Files.FileColumns.RELATIVE_PATH} = ? OR ${MediaStore.Files.FileColumns.RELATIVE_PATH} = ?) AND ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?",
            arrayOf(DIR_MUSIC, DIR_DOCS, "%.json"), "${MediaStore.Files.FileColumns.DISPLAY_NAME} ASC"
        )?.use { c ->
            while (c.moveToNext()) out.add(Entry(c.getString(1), ContentUris.withAppendedId(coll, c.getLong(0)), null))
        }
        return out
    }

    /** Liefert den Ablageort als Text. */
    fun save(ctx: Context, name: String, json: String): String {
        val fn = safeName(name)
        if (Build.VERSION.SDK_INT < 29) {
            File(localDir(ctx), fn).writeText(json)
            return "${localDir(ctx).absolutePath}/$fn"
        }
        list(ctx).filter { it.name == fn }.forEach { delete(ctx, it) }
        val coll = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        var lastErr: Exception? = null
        for (dir in listOf(DIR_MUSIC, DIR_DOCS)) {
            try {
                val values = ContentValues().apply {
                    put(MediaStore.Files.FileColumns.DISPLAY_NAME, fn)
                    put(MediaStore.Files.FileColumns.MIME_TYPE, "application/json")
                    put(MediaStore.Files.FileColumns.RELATIVE_PATH, dir)
                    put(MediaStore.Files.FileColumns.IS_PENDING, 1)
                }
                val uri = ctx.contentResolver.insert(coll, values) ?: error("Speichern nicht möglich")
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) } ?: error("Datei konnte nicht geschrieben werden")
                ctx.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Files.FileColumns.IS_PENDING, 0) }, null, null)
                return "$dir$fn"
            } catch (e: Exception) { lastErr = e }
        }
        throw lastErr ?: IllegalStateException("Speichern nicht möglich")
    }

    fun read(ctx: Context, e: Entry): String =
        if (e.file != null) e.file.readText()
        else ctx.contentResolver.openInputStream(e.uri!!)?.use { String(it.readBytes()) } ?: error("Datei nicht lesbar")

    fun delete(ctx: Context, e: Entry) {
        if (e.file != null) e.file.delete() else ctx.contentResolver.delete(e.uri!!, null, null)
    }
}
