package de.heinz.reheinz338

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** WAV-Export: 16 Bit, Stereo, in den gemeinsamen Musikordner (Music/ReHeinz338). */
object Exporter {
    fun wavBytes(data: FloatArray, frames: Int, sampleRate: Int): ByteArray {
        val dataLen = frames * 4
        val bb = ByteBuffer.allocate(44 + dataLen).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("RIFF".toByteArray()).putInt(36 + dataLen).put("WAVE".toByteArray())
        bb.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(2).putInt(sampleRate).putInt(sampleRate * 4).putShort(4).putShort(16)
        bb.put("data".toByteArray()).putInt(dataLen)
        for (i in 0 until frames * 2) {
            val v = (data[i].coerceIn(-1f, 1f) * 32767f).toInt()
            bb.putShort(v.toShort())
        }
        return bb.array()
    }

    /** Liefert den Ablageort als Text. */
    fun save(ctx: Context, name: String, data: FloatArray, frames: Int, sampleRate: Int): String {
        val bytes = wavBytes(data, frames, sampleRate)
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, name)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/ReHeinz338")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = ctx.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: error("Speichern nicht moeglich")
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("Datei konnte nicht geschrieben werden")
            val done = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
            ctx.contentResolver.update(uri, done, null, null)
            return "Music/ReHeinz338/$name"
        }
        val dir = ctx.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: ctx.filesDir
        val f = File(dir, name)
        f.writeBytes(bytes)
        return f.absolutePath
    }
}
