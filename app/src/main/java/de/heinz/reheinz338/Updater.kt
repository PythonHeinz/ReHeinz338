package de.heinz.reheinz338

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Update ueber das GitHub-Release "latest". Netzwerk nur, wenn der Nutzer den Knopf drueckt. */
object Updater {
    private const val API = "https://api.github.com/repos/PythonHeinz/ReHeinz338/releases/tags/latest"

    data class Info(val build: Int, val url: String, val size: Long)

    fun installedBuild(ctx: Context): Int =
        @Suppress("DEPRECATION") ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionCode

    private fun open(u: String): HttpURLConnection {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 10000
        c.readTimeout = 20000
        c.setRequestProperty("User-Agent", "ReHeinz338")
        c.instanceFollowRedirects = true
        return c
    }

    /** Blockierend (nicht im UI-Thread aufrufen). */
    fun fetchLatest(): Info {
        val c = open(API)
        c.setRequestProperty("Accept", "application/vnd.github+json")
        if (c.responseCode != 200) error("GitHub: HTTP ${c.responseCode}")
        val j = JSONObject(c.inputStream.bufferedReader().readText())
        val body = j.optString("body")
        val build = Regex("build=(\\d+)").find(body)?.groupValues?.get(1)?.toInt() ?: error("Keine Build-Nummer im Release")
        val assets = j.getJSONArray("assets")
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            if (a.getString("name").endsWith(".apk")) return Info(build, a.getString("browser_download_url"), a.optLong("size"))
        }
        error("Keine APK im Release")
    }

    /** Blockierend. Laedt die APK in den Cache und gibt die Datei zurueck. */
    fun download(ctx: Context, info: Info, progress: (Int) -> Unit): File {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        val f = File(dir, "update.apk")
        val c = open(info.url)
        if (c.responseCode != 200) error("Download: HTTP ${c.responseCode}")
        val total = if (c.contentLengthLong > 0) c.contentLengthLong else info.size
        c.inputStream.use { inp ->
            f.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                var done = 0L
                while (true) {
                    val n = inp.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    done += n
                    if (total > 0) progress((done * 100 / total).toInt())
                }
            }
        }
        return f
    }

    /** Oeffnet den Android-Installer. Liefert false, wenn zuerst die Erlaubnis noetig ist. */
    fun install(ctx: Context, f: File): Boolean {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return false
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return true
    }
}
