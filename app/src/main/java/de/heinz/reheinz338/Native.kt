package de.heinz.reheinz338

/** JNI-Bruecke zur C++-Engine. Funktionsnamen muessen zu jni.cpp passen. */
object Native {
    init {
        System.loadLibrary("reheinz338")
    }

    external fun start(): Boolean
    external fun stop()
    external fun setPlaying(on: Boolean)
    external fun setBpm(v: Float)
    external fun setShuffle(v: Float)
    external fun setGain(ch: Int, v: Float)
    external fun currentStep(): Int

    external fun setBassStep(bass: Int, step: Int, packed: Int)
    external fun getBassStep(bass: Int, step: Int): Int
    external fun setBassParam(bass: Int, id: Int, v: Float)
    external fun getBassParam(bass: Int, id: Int): Float
    external fun previewBass(bass: Int, note: Int)

    external fun setDrumStep(voice: Int, step: Int, on: Boolean)
    external fun getDrumStep(voice: Int, step: Int): Boolean
    external fun setDrumAccent(step: Int, on: Boolean)
    external fun getDrumAccent(step: Int): Boolean
    external fun setDrumParam(voice: Int, id: Int, v: Float)
    external fun previewDrum(voice: Int)
}

/** 303-Schritt: Bit0 Gate, Bit1 Accent, Bit2 Slide, Bit8-14 MIDI-Note (wie packStep in engine.h). */
data class BassStep(val gate: Boolean, val accent: Boolean, val slide: Boolean, val note: Int) {
    fun pack(): Int =
        (if (gate) 1 else 0) or (if (accent) 2 else 0) or (if (slide) 4 else 0) or ((note and 0x7F) shl 8)

    companion object {
        fun unpack(v: Int) = BassStep(v and 1 != 0, v and 2 != 0, v and 4 != 0, (v shr 8) and 0x7F)
    }
}

val DRUM_NAMES = listOf("BD", "SD", "LT", "MT", "HT", "RS", "CP", "CB", "CY", "OH", "CH")
val NOTE_NAMES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
fun noteName(n: Int) = NOTE_NAMES[n % 12] + (n / 12 - 1)
