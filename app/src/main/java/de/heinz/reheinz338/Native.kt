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
    external fun getBpm(): Float
    external fun autoRev(): Int
    external fun setShuffle(v: Float)
    external fun setGain(ch: Int, v: Float)
    external fun currentStep(): Int

    external fun setBassStep(bass: Int, step: Int, packed: Int)
    external fun getBassStep(bass: Int, step: Int): Int
    external fun setBassParam(bass: Int, id: Int, v: Float)
    external fun getBassParam(bass: Int, id: Int): Float
    external fun previewBass(bass: Int, note: Int)

    /** machine: 0 = 808, 1 = 909 */
    external fun setDrumStep(machine: Int, voice: Int, step: Int, on: Boolean)
    external fun getDrumStep(machine: Int, voice: Int, step: Int): Boolean
    external fun setDrumAccent(machine: Int, step: Int, on: Boolean)
    external fun getDrumAccent(machine: Int, step: Int): Boolean
    external fun setDrumParam(machine: Int, voice: Int, id: Int, v: Float)
    external fun previewDrum(machine: Int, voice: Int)

    external fun setFx(id: Int, v: Float)
    external fun getFx(id: Int): Float
    external fun meter(ch: Int): Float
    external fun fxLevel(i: Int): Float

    /** rack: 0 = 303 A, 1 = 303 B, 2 = 808, 3 = 909; Pattern-Index = Bank * 8 + Nr (0..31) */
    external fun selectPattern(rack: Int, idx: Int)
    external fun selectedPattern(rack: Int): Int
    external fun playingPattern(rack: Int): Int
    external fun clearPattern(rack: Int)
    external fun copyPattern(rack: Int, dst: Int)
    external fun setMute(ch: Int, on: Boolean)
    external fun setSolo(ch: Int, on: Boolean)
    external fun setPcfSend(ch: Int, on: Boolean)
    external fun getMute(ch: Int): Boolean
    external fun getSolo(ch: Int): Boolean
    external fun getPcfSend(ch: Int): Boolean
    external fun startRecord(bars: Int): Boolean
    external fun cancelRecord()
    external fun recState(): Int
    external fun recFrames(): Int
    external fun sampleRate(): Int
    external fun recCopy(dst: FloatArray): Int
    external fun setPan(ch: Int, v: Float)
    external fun getPan(ch: Int): Float
    external fun setDelaySend(ch: Int, v: Float)
    external fun getDelaySend(ch: Int): Float
    external fun setDistSend(ch: Int, on: Boolean)
    external fun getDistSend(ch: Int): Boolean
    external fun setCompSend(ch: Int, on: Boolean)
    external fun setCompMaster(on: Boolean)
    external fun getCompMaster(): Boolean
    external fun getCompSend(ch: Int): Boolean
    external fun gainReduction(): Float
    external fun setPcfPattern(i: Int)
    external fun getPcfPattern(): Int
    external fun pcfNumber(): Int
    // Song-Automation (REC) und Muster-Werkzeuge
    external fun setRecAuto(on: Boolean)
    external fun recAuto(): Boolean
    external fun autoCount(): Int
    external fun autoAt(i: Int, out: IntArray): Boolean   // out = Position, Schluessel, Float-Bits
    external fun autoAdd(pos: Int, key: Int, v: Float)
    external fun autoClear()
    external fun editShift(rack: Int, dir: Int): Boolean
    external fun editTranspose(rack: Int, semis: Int): Boolean
    external fun editRandom(rack: Int): Boolean
    external fun editAlter(rack: Int): Boolean
    external fun editCopy(rack: Int): Boolean
    external fun editCut(rack: Int): Boolean
    external fun editPaste(rack: Int): Boolean
    external fun editHasClip(rack: Int): Boolean
    external fun songInitFromPattern()
    external fun copyTouched(): Int
    external fun loopInitFromPattern(): Int
    external fun setVintage(on: Boolean)
    external fun vintage(): Boolean
    external fun tapRecord(rack: Int, voice: Int)
    external fun setShuffleRack(rack: Int, on: Boolean)
    external fun shuffleRack(rack: Int): Boolean
    external fun editUndo(): Boolean
    external fun editCanUndo(): Boolean   // Nummer laut Handbuch (0-45, 47-54)
    external fun delaySteps(): Int

    external fun setStepLen(rack: Int, n: Int)
    external fun stepLen(rack: Int): Int
    external fun currentRackStep(rack: Int): Int
    external fun setSongMode(on: Boolean)
    external fun songMode(): Boolean
    external fun setSongPattern(bar: Int, rack: Int, pat: Int)
    external fun songPattern(bar: Int, rack: Int): Int
    external fun songFromSelection(bar: Int)
    external fun setSongLen(n: Int)
    external fun songLen(): Int
    external fun setLoop(on: Boolean, start: Int, len: Int)
    external fun loopOn(): Boolean
    external fun loopStart(): Int
    external fun loopLen(): Int
    external fun setBar(bar: Int)
    external fun songBar(): Int
    /** Drum-Parameter: 0 LEVEL, 1 TUNE, 2 DECAY, 3 SNAPPY, 4 ATT, 5 TONE */
    external fun getDrumParam(machine: Int, voice: Int, id: Int): Float
    external fun getGain(ch: Int): Float

    /** Beliebiges Pattern lesen/schreiben (Projekt speichern/laden). Drum: voice 0..10 = Schrittmaske, 11 = Accent-Maske. */
    external fun getPatBass(bass: Int, pat: Int, step: Int): Int
    external fun setPatBass(bass: Int, pat: Int, step: Int, packed: Int)
    external fun getPatDrum(machine: Int, pat: Int, voice: Int): Int
    external fun setPatDrum(machine: Int, pat: Int, voice: Int, mask: Int)
    external fun setAccentLevel(v: Float)
    external fun getAccentLevel(): Float
    /** DRUM 1: 0 LT/LC, 1 MT/MC, 2 HT/HC (Stimmen 2..4), RS/CL (5), CP/MA (6): true = Alternativ-Stimme. */
    external fun setDrumAlt(voice: Int, on: Boolean)
    external fun getDrumAlt(voice: Int): Boolean
    external fun setFlam(v: Float)
    external fun getFlam(): Float
    external fun channelLevel(ch: Int): Float
    external fun resetProject()
    external fun loadDemoProject()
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

/** Reihenfolge wie enum FxParam in effects.h */
object Fx {
    const val PCF_ON = 0; const val PCF_FREQ = 1; const val PCF_RESO = 2; const val PCF_DEPTH = 3; const val PCF_DECAY = 4
    const val DIST_ON = 5; const val DIST_DRIVE = 6; const val DIST_SHAPE = 7; const val DIST_MIX = 8
    const val DLY_ON = 9; const val DLY_TIME = 10; const val DLY_FB = 11; const val DLY_MIX = 12
    const val COMP_ON = 13; const val COMP_THR = 14; const val COMP_RATIO = 15; const val COMP_MAKEUP = 16
    const val MASTER = 17
    const val PCF_MODE = 18; const val PCF_PATTERN = 19; const val DLY_MODE = 20; const val DLY_PAN = 21
}
