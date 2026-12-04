// ReHeinz338 - JNI-Bruecke und Oboe-Audioausgabe (Stereo, Float, niedrige Latenz)
#include <android/log.h>
#include <jni.h>
#include <oboe/Oboe.h>

#include <cstring>
#include <memory>
#include <mutex>

#include "engine.h"

#define LOG_TAG "ReHeinz338"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

namespace {

class AudioOut : public oboe::AudioStreamDataCallback, public oboe::AudioStreamErrorCallback {
public:
    bool start() {
        std::lock_guard<std::mutex> lk(mu_);
        return open();
    }
    void stop() {
        std::lock_guard<std::mutex> lk(mu_);
        if (stream_) {
            stream_->stop();
            stream_->close();
            stream_.reset();
        }
    }
    rh::Engine* engine() { return engine_.get(); }
    int sampleRate() const { return static_cast<int>(engineRate_); }

    oboe::DataCallbackResult onAudioReady(oboe::AudioStream*, void* data, int32_t frames) override {
        if (engine_) engine_->render(static_cast<float*>(data), frames);
        return oboe::DataCallbackResult::Continue;
    }
    // Ausgabegeraet gewechselt (z. B. Kopfhoerer abgezogen): neu oeffnen
    void onErrorAfterClose(oboe::AudioStream*, oboe::Result r) override {
        if (r == oboe::Result::ErrorDisconnected) {
            std::lock_guard<std::mutex> lk(mu_);
            stream_.reset();
            open();
        }
    }

private:
    bool open() {
        if (stream_) return true;
        oboe::AudioStreamBuilder b;
        b.setDirection(oboe::Direction::Output)
            ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
            ->setSharingMode(oboe::SharingMode::Exclusive)
            ->setFormat(oboe::AudioFormat::Float)
            ->setChannelCount(2)
            ->setUsage(oboe::Usage::Media)
            ->setDataCallback(this)
            ->setErrorCallback(this);
        if (b.openStream(stream_) != oboe::Result::OK) {
            LOGI("openStream fehlgeschlagen");
            stream_.reset();
            return false;
        }
        const float sr = static_cast<float>(stream_->getSampleRate());
        if (!engine_ || engineRate_ != sr) {
            engine_ = std::make_unique<rh::Engine>(sr);
            engineRate_ = sr;
        }
        stream_->setBufferSizeInFrames(stream_->getFramesPerBurst() * 2);
        LOGI("Audio: %d Hz, Burst %d", stream_->getSampleRate(), stream_->getFramesPerBurst());
        return stream_->requestStart() == oboe::Result::OK;
    }

    std::mutex mu_;
    std::shared_ptr<oboe::AudioStream> stream_;
    std::unique_ptr<rh::Engine> engine_;
    float engineRate_ = 0.f;
};

AudioOut g;

}  // namespace

extern "C" {

#define FN(name) Java_de_heinz_reheinz338_Native_##name

JNIEXPORT jboolean JNICALL FN(start)(JNIEnv*, jobject) { return g.start(); }
JNIEXPORT void JNICALL FN(stop)(JNIEnv*, jobject) { g.stop(); }

JNIEXPORT void JNICALL FN(setPlaying)(JNIEnv*, jobject, jboolean on) {
    if (auto* e = g.engine()) e->setPlaying(on);
}
JNIEXPORT void JNICALL FN(setBpm)(JNIEnv*, jobject, jfloat v) {
    if (auto* e = g.engine()) e->setBpm(v);
}
JNIEXPORT jint JNICALL FN(autoRev)(JNIEnv*, jobject) {
    if (auto* e = g.engine()) return static_cast<jint>(e->autoRev());
    return 0;
}
JNIEXPORT jfloat JNICALL FN(getBpm)(JNIEnv*, jobject) {
    if (auto* e = g.engine()) return e->bpm();
    return 124.f;
}
JNIEXPORT void JNICALL FN(setShuffle)(JNIEnv*, jobject, jfloat v) {
    if (auto* e = g.engine()) e->setShuffle(v);
}
JNIEXPORT void JNICALL FN(setGain)(JNIEnv*, jobject, jint ch, jfloat v) {
    if (auto* e = g.engine()) { e->setGain(ch, v); e->touch(rh::autoKey(rh::AK_GAIN, ch, 0), v); }
}
JNIEXPORT jint JNICALL FN(currentStep)(JNIEnv*, jobject) {
    auto* e = g.engine();
    return e ? e->currentStep() : -1;
}

JNIEXPORT void JNICALL FN(setBassStep)(JNIEnv*, jobject, jint bass, jint step, jint packed) {
    if (auto* e = g.engine()) e->setBassStep(bass, step, static_cast<uint16_t>(packed));
}
JNIEXPORT jint JNICALL FN(getBassStep)(JNIEnv*, jobject, jint bass, jint step) {
    auto* e = g.engine();
    return e ? e->bassStep(bass, step) : 0;
}
JNIEXPORT void JNICALL FN(setBassParam)(JNIEnv*, jobject, jint bass, jint id, jfloat v) {
    if (auto* e = g.engine()) { e->bass(bass).setParam(id, v); e->touch(rh::autoKey(rh::AK_BASS, bass, id), v); }
}
JNIEXPORT jfloat JNICALL FN(getBassParam)(JNIEnv*, jobject, jint bass, jint id) {
    auto* e = g.engine();
    return e ? e->bass(bass).param(id) : 0.f;
}
JNIEXPORT void JNICALL FN(previewBass)(JNIEnv*, jobject, jint bass, jint note) {
    if (auto* e = g.engine()) e->previewBass(bass, note);
}

JNIEXPORT void JNICALL FN(setDrumStep)(JNIEnv*, jobject, jint machine, jint voice, jint step, jboolean on) {
    if (auto* e = g.engine()) e->setDrumStep(machine, voice, step, on);
}
JNIEXPORT jboolean JNICALL FN(getDrumStep)(JNIEnv*, jobject, jint machine, jint voice, jint step) {
    auto* e = g.engine();
    return e ? e->drumStep(machine, voice, step) : false;
}
JNIEXPORT void JNICALL FN(setDrumAccent)(JNIEnv*, jobject, jint machine, jint step, jboolean on) {
    if (auto* e = g.engine()) e->setDrumAccent(machine, step, on);
}
JNIEXPORT jboolean JNICALL FN(getDrumAccent)(JNIEnv*, jobject, jint machine, jint step) {
    auto* e = g.engine();
    return e ? e->drumAccentStep(machine, step) : false;
}
JNIEXPORT void JNICALL FN(setDrumParam)(JNIEnv*, jobject, jint machine, jint voice, jint id, jfloat v) {
    if (auto* e = g.engine()) { e->setDrumParam(machine, voice, id, v); e->touch(rh::autoKey(rh::AK_DRUM, machine, (voice << 4) | id), v); }
}
JNIEXPORT void JNICALL FN(previewDrum)(JNIEnv*, jobject, jint machine, jint voice) {
    if (auto* e = g.engine()) e->previewDrum(machine, voice);
}

JNIEXPORT void JNICALL FN(setFx)(JNIEnv*, jobject, jint id, jfloat v) {
    if (auto* e = g.engine()) {
        e->fx().set(id, v);
        if (id != rh::FX_PCF_ON && id != rh::FX_DIST_ON && id != rh::FX_DLY_ON && id != rh::FX_COMP_ON) e->touch(rh::autoKey(rh::AK_FX, 0, id), v);
    }
}
JNIEXPORT jfloat JNICALL FN(getFx)(JNIEnv*, jobject, jint id) {
    auto* e = g.engine();
    return e ? e->fx().get(id) : 0.f;
}
JNIEXPORT jfloat JNICALL FN(meter)(JNIEnv*, jobject, jint ch) {
    auto* e = g.engine();
    return e ? (ch == 0 ? e->fx().meterL() : e->fx().meterR()) : 0.f;
}
JNIEXPORT jfloat JNICALL FN(fxLevel)(JNIEnv*, jobject, jint i) {
    auto* e = g.engine();
    return e ? e->fxLevel(i) : 0.f;
}
JNIEXPORT jfloat JNICALL FN(getGain)(JNIEnv*, jobject, jint ch) {
    auto* e = g.engine();
    return e ? e->gain(ch) : 0.f;
}

JNIEXPORT void JNICALL FN(selectPattern)(JNIEnv*, jobject, jint rack, jint idx) {
    if (auto* e = g.engine()) e->selectPattern(rack, idx);
}
JNIEXPORT jint JNICALL FN(selectedPattern)(JNIEnv*, jobject, jint rack) {
    auto* e = g.engine();
    return e ? e->selectedPattern(rack) : 0;
}
JNIEXPORT jint JNICALL FN(playingPattern)(JNIEnv*, jobject, jint rack) {
    auto* e = g.engine();
    return e ? e->playingPattern(rack) : 0;
}
JNIEXPORT void JNICALL FN(clearPattern)(JNIEnv*, jobject, jint rack) {
    if (auto* e = g.engine()) e->clearPattern(rack);
}
JNIEXPORT void JNICALL FN(copyPattern)(JNIEnv*, jobject, jint rack, jint dst) {
    if (auto* e = g.engine()) e->copyPattern(rack, dst);
}
JNIEXPORT void JNICALL FN(setMute)(JNIEnv*, jobject, jint ch, jboolean on) {
    if (auto* e = g.engine()) e->setMute(ch, on);   // wie ReBirth: Mute ist nicht Teil der Song-Automation
}
JNIEXPORT void JNICALL FN(setSolo)(JNIEnv*, jobject, jint ch, jboolean on) {
    if (auto* e = g.engine()) e->setSolo(ch, on);
}
JNIEXPORT void JNICALL FN(setPcfSend)(JNIEnv*, jobject, jint ch, jboolean on) {
    if (auto* e = g.engine()) e->setPcfSend(ch, on);
}
JNIEXPORT jboolean JNICALL FN(getMute)(JNIEnv*, jobject, jint ch) {
    auto* e = g.engine();
    return e ? e->mute(ch) : false;
}
JNIEXPORT jboolean JNICALL FN(getSolo)(JNIEnv*, jobject, jint ch) {
    auto* e = g.engine();
    return e ? e->solo(ch) : false;
}
JNIEXPORT jboolean JNICALL FN(getPcfSend)(JNIEnv*, jobject, jint ch) {
    auto* e = g.engine();
    return e ? e->pcfSend(ch) : false;
}
JNIEXPORT jfloat JNICALL FN(getDrumParam)(JNIEnv*, jobject, jint machine, jint voice, jint id) {
    auto* e = g.engine();
    return e ? e->drumParam(machine, voice, id) : 0.f;
}

JNIEXPORT jboolean JNICALL FN(startRecord)(JNIEnv*, jobject, jint bars) {
    auto* e = g.engine();
    return e ? e->startRecord(bars) : false;
}
JNIEXPORT void JNICALL FN(cancelRecord)(JNIEnv*, jobject) {
    if (auto* e = g.engine()) e->cancelRecord();
}
JNIEXPORT jint JNICALL FN(recState)(JNIEnv*, jobject) {
    auto* e = g.engine();
    return e ? e->recState() : 0;
}
JNIEXPORT jint JNICALL FN(recFrames)(JNIEnv*, jobject) {
    auto* e = g.engine();
    return e ? e->recFrames() : 0;
}
JNIEXPORT jint JNICALL FN(sampleRate)(JNIEnv*, jobject) { return g.sampleRate(); }
// Kopiert die Aufnahme (interleaved Stereo float) in ein Java-FloatArray
JNIEXPORT jint JNICALL FN(recCopy)(JNIEnv* env, jobject, jfloatArray dst) {
    auto* e = g.engine();
    if (!e) return 0;
    const int frames = e->recFrames();
    const jsize cap = env->GetArrayLength(dst);
    const jsize n = std::min<jsize>(cap, frames * 2);
    env->SetFloatArrayRegion(dst, 0, n, e->recData());
    return n / 2;
}

JNIEXPORT void JNICALL FN(setPan)(JNIEnv*, jobject, jint ch, jfloat v) {
    if (auto* e = g.engine()) { e->setPan(ch, v); e->touch(rh::autoKey(rh::AK_PAN, ch, 0), v); }
}
JNIEXPORT jfloat JNICALL FN(getPan)(JNIEnv*, jobject, jint ch) {
    auto* e = g.engine();
    return e ? e->pan(ch) : 0.5f;
}
JNIEXPORT void JNICALL FN(setDelaySend)(JNIEnv*, jobject, jint ch, jfloat v) {
    if (auto* e = g.engine()) { e->setDelaySend(ch, v); e->touch(rh::autoKey(rh::AK_DLYSEND, ch, 0), v); }
}
JNIEXPORT jfloat JNICALL FN(getDelaySend)(JNIEnv*, jobject, jint ch) {
    auto* e = g.engine();
    return e ? e->delaySend(ch) : 0.f;
}
JNIEXPORT void JNICALL FN(setDistSend)(JNIEnv*, jobject, jint ch, jboolean on) {
    if (auto* e = g.engine()) e->setDistSend(ch, on);
}
JNIEXPORT jboolean JNICALL FN(getDistSend)(JNIEnv*, jobject, jint ch) {
    auto* e = g.engine();
    return e ? e->distSend(ch) : false;
}
JNIEXPORT void JNICALL FN(setCompMaster)(JNIEnv*, jobject, jboolean on) {
    if (auto* e = g.engine()) e->setCompMaster(on);
}
JNIEXPORT jboolean JNICALL FN(getCompMaster)(JNIEnv*, jobject) {
    auto* e = g.engine();
    return e ? e->compMaster() : true;
}
JNIEXPORT void JNICALL FN(setCompSend)(JNIEnv*, jobject, jint ch, jboolean on) {
    if (auto* e = g.engine()) e->setCompSend(ch, on);
}
JNIEXPORT jboolean JNICALL FN(getCompSend)(JNIEnv*, jobject, jint ch) {
    auto* e = g.engine();
    return e ? e->compSend(ch) : false;
}
JNIEXPORT jfloat JNICALL FN(gainReduction)(JNIEnv*, jobject) {
    auto* e = g.engine();
    return e ? e->fx().gainReduction() : 0.f;
}
JNIEXPORT void JNICALL FN(setPcfPattern)(JNIEnv*, jobject, jint i) {
    if (auto* e = g.engine()) e->fx().setPcfPattern(i);
}
JNIEXPORT jint JNICALL FN(pcfNumber)(JNIEnv*, jobject) {
    auto* e = g.engine();
    return e ? e->fx().pcfNumber() : 0;
}
JNIEXPORT jint JNICALL FN(getPcfPattern)(JNIEnv*, jobject) {
    auto* e = g.engine();
    return e ? e->fx().pcfPattern() : 0;
}
JNIEXPORT jint JNICALL FN(delaySteps)(JNIEnv*, jobject) {
    auto* e = g.engine();
    return e ? e->fx().delaySteps() : 1;
}
JNIEXPORT void JNICALL FN(setStepLen)(JNIEnv*, jobject, jint rack, jint n) {
    if (auto* e = g.engine()) e->setStepLen(rack, n);
}
JNIEXPORT jint JNICALL FN(stepLen)(JNIEnv*, jobject, jint rack) {
    auto* e = g.engine();
    return e ? e->stepLen(rack) : 16;
}
JNIEXPORT jint JNICALL FN(currentRackStep)(JNIEnv*, jobject, jint rack) {
    auto* e = g.engine();
    return e ? e->currentStep(rack) : -1;
}
JNIEXPORT void JNICALL FN(setSongMode)(JNIEnv*, jobject, jboolean on) {
    if (auto* e = g.engine()) e->setSongMode(on);
}
JNIEXPORT jboolean JNICALL FN(songMode)(JNIEnv*, jobject) {
    auto* e = g.engine();
    return e ? e->songMode() : false;
}
JNIEXPORT void JNICALL FN(setSongPattern)(JNIEnv*, jobject, jint bar, jint rack, jint pat) {
    if (auto* e = g.engine()) e->setSongPattern(bar, rack, pat);
}
JNIEXPORT jint JNICALL FN(songPattern)(JNIEnv*, jobject, jint bar, jint rack) {
    auto* e = g.engine();
    return e ? e->songPattern(bar, rack) : 0;
}
JNIEXPORT void JNICALL FN(songFromSelection)(JNIEnv*, jobject, jint bar) {
    if (auto* e = g.engine()) e->songFromSelection(bar);
}
JNIEXPORT void JNICALL FN(setSongLen)(JNIEnv*, jobject, jint n) {
    if (auto* e = g.engine()) e->setSongLen(n);
}
JNIEXPORT jint JNICALL FN(songLen)(JNIEnv*, jobject) {
    auto* e = g.engine();
    return e ? e->songLen() : 1;
}
JNIEXPORT void JNICALL FN(setLoop)(JNIEnv*, jobject, jboolean on, jint start, jint len) {
    if (auto* e = g.engine()) e->setLoop(on, start, len);
}
JNIEXPORT jboolean JNICALL FN(loopOn)(JNIEnv*, jobject) {
    auto* e = g.engine();
    return e ? e->loopOn() : false;
}
JNIEXPORT jint JNICALL FN(loopStart)(JNIEnv*, jobject) {
    auto* e = g.engine();
    return e ? e->loopStart() : 0;
}
JNIEXPORT jint JNICALL FN(loopLen)(JNIEnv*, jobject) {
    auto* e = g.engine();
    return e ? e->loopLen() : 1;
}
JNIEXPORT void JNICALL FN(setBar)(JNIEnv*, jobject, jint bar) {
    if (auto* e = g.engine()) e->setBar(bar);
}
JNIEXPORT jint JNICALL FN(songBar)(JNIEnv*, jobject) {
    auto* e = g.engine();
    return e ? e->songBar() : 0;
}

JNIEXPORT jint JNICALL FN(getPatBass)(JNIEnv*, jobject, jint bass, jint pat, jint step) {
    auto* e = g.engine();
    return e ? e->patBass(bass, pat, step) : 0;
}
JNIEXPORT void JNICALL FN(setPatBass)(JNIEnv*, jobject, jint bass, jint pat, jint step, jint packed) {
    if (auto* e = g.engine()) e->setPatBass(bass, pat, step, packed);
}
JNIEXPORT jint JNICALL FN(getPatDrum)(JNIEnv*, jobject, jint machine, jint pat, jint voice) {
    auto* e = g.engine();
    return e ? e->patDrum(machine, pat, voice) : 0;
}
JNIEXPORT void JNICALL FN(setPatDrum)(JNIEnv*, jobject, jint machine, jint pat, jint voice, jint mask) {
    if (auto* e = g.engine()) e->setPatDrum(machine, pat, voice, mask);
}
JNIEXPORT void JNICALL FN(resetProject)(JNIEnv*, jobject) {
    if (auto* e = g.engine()) e->resetProject();
}
JNIEXPORT void JNICALL FN(loadDemoProject)(JNIEnv*, jobject) {
    if (auto* e = g.engine()) e->loadDemoProject();
}

JNIEXPORT void JNICALL FN(setAccentLevel)(JNIEnv*, jobject, jfloat v) {
    if (auto* e = g.engine()) e->setAccentLevel(v);
}
JNIEXPORT jfloat JNICALL FN(getAccentLevel)(JNIEnv*, jobject) {
    auto* e = g.engine();
    return e ? e->accentLevel01() : 1.f;
}

JNIEXPORT void JNICALL FN(setDrumAlt)(JNIEnv*, jobject, jint voice, jboolean on) {
    if (auto* e = g.engine()) { e->setDrumAlt(voice, on); e->touch(rh::autoKey(rh::AK_ALT, 0, voice), on ? 1.f : 0.f); }
}
JNIEXPORT jboolean JNICALL FN(getDrumAlt)(JNIEnv*, jobject, jint voice) {
    auto* e = g.engine();
    return e ? e->drumAlt(voice) : false;
}

JNIEXPORT void JNICALL FN(setFlam)(JNIEnv*, jobject, jfloat v) {
    if (auto* e = g.engine()) e->setFlam(v);
}
JNIEXPORT jfloat JNICALL FN(getFlam)(JNIEnv*, jobject) {
    auto* e = g.engine();
    return e ? e->flam() : 0.f;
}

JNIEXPORT jfloat JNICALL FN(channelLevel)(JNIEnv*, jobject, jint ch) {
    auto* e = g.engine();
    return e ? e->channelLevel(ch) : 0.f;
}


// ---- Song-Automation und Muster-Werkzeuge ----
JNIEXPORT void JNICALL FN(setRecAuto)(JNIEnv*, jobject, jboolean on) { if (auto* e = g.engine()) e->setRecAuto(on); }
JNIEXPORT jboolean JNICALL FN(recAuto)(JNIEnv*, jobject) { auto* e = g.engine(); return e && e->recAuto(); }
JNIEXPORT jint JNICALL FN(autoCount)(JNIEnv*, jobject) { auto* e = g.engine(); return e ? e->autoCount() : 0; }
/** out[0] = Position, out[1] = Schluessel, out[2] = Wert als Float-Bits. */
JNIEXPORT jboolean JNICALL FN(autoAt)(JNIEnv* env, jobject, jint i, jintArray out) {
    auto* e = g.engine();
    int pos; uint32_t key; float val;
    if (!e || !e->autoAt(i, pos, key, val)) return JNI_FALSE;
    int32_t b[3] = {pos, static_cast<int32_t>(key), 0};
    std::memcpy(&b[2], &val, sizeof(float));
    env->SetIntArrayRegion(out, 0, 3, b);
    return JNI_TRUE;
}
JNIEXPORT void JNICALL FN(autoAdd)(JNIEnv*, jobject, jint pos, jint key, jfloat val) { if (auto* e = g.engine()) e->autoAdd(pos, static_cast<uint32_t>(key), val); }
JNIEXPORT void JNICALL FN(autoClear)(JNIEnv*, jobject) { if (auto* e = g.engine()) e->autoClear(); }
JNIEXPORT jboolean JNICALL FN(editShift)(JNIEnv*, jobject, jint rack, jint dir) { auto* e = g.engine(); return e && e->editShift(rack, dir); }
JNIEXPORT jboolean JNICALL FN(editTranspose)(JNIEnv*, jobject, jint rack, jint semis) { auto* e = g.engine(); return e && e->editTranspose(rack, semis); }
JNIEXPORT jboolean JNICALL FN(editRandom)(JNIEnv*, jobject, jint rack) { auto* e = g.engine(); return e && e->editRandom(rack); }
JNIEXPORT jboolean JNICALL FN(editAlter)(JNIEnv*, jobject, jint rack) { auto* e = g.engine(); return e && e->editAlter(rack); }
JNIEXPORT jboolean JNICALL FN(editCopy)(JNIEnv*, jobject, jint rack) { auto* e = g.engine(); return e && e->editCopy(rack); }
JNIEXPORT jboolean JNICALL FN(editCut)(JNIEnv*, jobject, jint rack) { auto* e = g.engine(); return e && e->editCut(rack); }
JNIEXPORT jboolean JNICALL FN(editPaste)(JNIEnv*, jobject, jint rack) { auto* e = g.engine(); return e && e->editPaste(rack); }
JNIEXPORT jboolean JNICALL FN(editHasClip)(JNIEnv*, jobject, jint rack) { auto* e = g.engine(); return e && e->editHasClip(rack); }
JNIEXPORT void JNICALL FN(songInitFromPattern)(JNIEnv*, jobject) { if (auto* e = g.engine()) e->songInitFromPattern(); }
JNIEXPORT void JNICALL FN(setVintage)(JNIEnv*, jobject, jboolean on) { if (auto* e = g.engine()) e->setVintage(on); }
JNIEXPORT jboolean JNICALL FN(vintage)(JNIEnv*, jobject) { auto* e = g.engine(); return e && e->vintage(); }
JNIEXPORT void JNICALL FN(tapRecord)(JNIEnv*, jobject, jint rack, jint voice) { if (auto* e = g.engine()) e->tapRecord(rack, voice); }
JNIEXPORT jint JNICALL FN(loopInitFromPattern)(JNIEnv*, jobject) { auto* e = g.engine(); return e ? e->loopInitFromPattern() : -1; }
JNIEXPORT jint JNICALL FN(copyTouched)(JNIEnv*, jobject) { auto* e = g.engine(); return e ? e->copyTouched() : -1; }
JNIEXPORT void JNICALL FN(setShuffleRack)(JNIEnv*, jobject, jint rack, jboolean on) { if (auto* e = g.engine()) e->setShuffleRack(rack, on); }
JNIEXPORT jboolean JNICALL FN(shuffleRack)(JNIEnv*, jobject, jint rack) { auto* e = g.engine(); return !e || e->shuffleRack(rack); }
JNIEXPORT jboolean JNICALL FN(editUndo)(JNIEnv*, jobject) { auto* e = g.engine(); return e && e->editUndo(); }
JNIEXPORT jboolean JNICALL FN(editCanUndo)(JNIEnv*, jobject) { auto* e = g.engine(); return e && e->editCanUndo(); }

}  // extern "C"
