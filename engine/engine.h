// ReHeinz338 - Engine: sample-genauer Taktgeber (16 Schritte, Shuffle), 2x Bass, 2x Drums, Effekte, Mixer
// Header-only, keine Android-Abhaengigkeit. Wird vom Oboe-Callback (jni) und von den Host-Tests benutzt.
#pragma once
#include <atomic>
#include <cstdint>
#include <vector>

#include "drum808.h"
#include "drum909.h"
#include "dsp.h"
#include "effects.h"
#include "synth303.h"

namespace rh {

constexpr int kSteps = 16;
enum Channel { CH_BASS_A = 0, CH_BASS_B, CH_808, CH_909, CH_COUNT };

// 303-Schritt, in 16 Bit gepackt: Bit0 Gate, Bit1 Accent, Bit2 Slide, Bit8-14 MIDI-Note
inline uint16_t packStep(bool gate, bool accent, bool slide, int note) {
    return static_cast<uint16_t>((gate ? 1 : 0) | (accent ? 2 : 0) | (slide ? 4 : 0) | ((note & 0x7F) << 8));
}

struct DrumPattern {
    std::atomic<uint16_t> steps[D_COUNT];
    std::atomic<uint16_t> accent{0};
    DrumPattern() { for (auto& s : steps) s.store(0); }
};

class Engine {
public:
    explicit Engine(float sampleRate = 48000.f) : sr_(sampleRate) {
        for (auto& s : bass_) s.init(sr_);
        d808_.init(sr_);
        d909_.init(sr_);
        fx_.init(sr_);
        bpm_.store(124.f);
        shuffle_.store(0.f);
        for (int i = 0; i < CH_COUNT; ++i) gain_[i].store(0.8f);
        for (auto& a : bassSteps_)
            for (auto& s : a) s.store(packStep(false, false, false, 36));
        loadDemo();
    }

    // ---- UI-Thread ----
    void setPlaying(bool on) {
        if (on) startReq_.store(true);
        else stopReq_.store(true);
    }
    bool playing() const { return playing_.load(); }
    void setBpm(float b) { bpm_.store(std::min(180.f, std::max(60.f, b))); }
    void setShuffle(float v01) { shuffle_.store(std::min(1.f, std::max(0.f, v01)) * 0.34f); }
    void setGain(int ch, float v) { if (ch >= 0 && ch < CH_COUNT) gain_[ch].store(std::min(1.f, std::max(0.f, v))); }
    float gain(int ch) const { return gain_[ch].load(); }
    void setBassStep(int bass, int step, uint16_t packed) {
        if (bass < 0 || bass > 1 || step < 0 || step >= kSteps) return;
        bassSteps_[bass][step].store(packed);
    }
    uint16_t bassStep(int bass, int step) const { return bassSteps_[bass][step].load(); }
    // machine: 0 = 808, 1 = 909
    void setDrumStep(int machine, int voice, int step, bool on) {
        if (machine < 0 || machine > 1 || voice < 0 || voice >= D_COUNT || step < 0 || step >= kSteps) return;
        auto& a = pat_[machine].steps[voice];
        uint16_t m = a.load();
        a.store(on ? (m | (1u << step)) : (m & ~(1u << step)));
    }
    bool drumStep(int machine, int voice, int step) const { return (pat_[machine & 1].steps[voice].load() >> step) & 1; }
    void setDrumAccent(int machine, int step, bool on) {
        if (machine < 0 || machine > 1 || step < 0 || step >= kSteps) return;
        auto& a = pat_[machine].accent;
        uint16_t m = a.load();
        a.store(on ? (m | (1u << step)) : (m & ~(1u << step)));
    }
    bool drumAccentStep(int machine, int step) const { return (pat_[machine & 1].accent.load() >> step) & 1; }
    void setDrumParam(int machine, int voice, int id, float v) { if (machine == 0) d808_.setParam(voice, id, v); else d909_.setParam(voice, id, v); }
    int currentStep() const { return curStep_.load(); }
    Synth303& bass(int i) { return bass_[i & 1]; }
    EffectsRack& fx() { return fx_; }

    // Vorhoeren ohne Sequencer
    void previewBass(int bass, int note) { bass_[bass & 1].noteOn(note, false, false); previewOff_[bass & 1] = static_cast<int64_t>(sr_ * 0.25f); }
    void previewDrum(int machine, int voice) { if (machine == 0) d808_.trigger(voice, 0.9f); else d909_.trigger(voice, 0.9f); }

    // ---- Audio-Thread ----
    // out: interleaved Stereo float, 'frames' Frames
    void render(float* out, int frames) {
        fx_.setTempo(bpm_.load(std::memory_order_relaxed));
        for (int i = 0; i < frames; ++i) {
            if (startReq_.exchange(false)) {
                playing_.store(true);
                step_ = 0;
                nextAt_ = static_cast<double>(pos_);
                slidePending_[0] = slidePending_[1] = false;
            }
            if (stopReq_.exchange(false)) {
                playing_.store(false);
                bass_[0].noteOff();
                bass_[1].noteOff();
                curStep_.store(-1);
            }
            if (playing_.load(std::memory_order_relaxed)) {
                while (static_cast<double>(pos_) >= nextAt_) fireStep();
                for (int b = 0; b < 2; ++b)
                    if (gateOffAt_[b] >= 0 && pos_ >= gateOffAt_[b]) {
                        bass_[b].noteOff();
                        gateOffAt_[b] = -1;
                    }
            }
            for (int b = 0; b < 2; ++b)
                if (previewOff_[b] > 0 && --previewOff_[b] == 0) bass_[b].noteOff();

            const float a = bass_[0].process() * gain_[CH_BASS_A].load(std::memory_order_relaxed);
            const float b = bass_[1].process() * gain_[CH_BASS_B].load(std::memory_order_relaxed);
            const float d8 = d808_.process() * gain_[CH_808].load(std::memory_order_relaxed);
            const float d9 = d909_.process() * gain_[CH_909].load(std::memory_order_relaxed);
            // leichte Verteilung: Bass A links, Bass B rechts, Drums Mitte
            float l = a * 0.8f + b * 0.35f + (d8 + d9) * 0.7f;
            float r = a * 0.35f + b * 0.8f + (d8 + d9) * 0.7f;
            fx_.process(l, r);
            out[2 * i] = l;
            out[2 * i + 1] = r;
            ++pos_;
        }
    }

    // Test: Zeitpunkte (Sample-Position) der gefeuerten Schritte mitschreiben
    std::vector<int64_t>* stepLog = nullptr;

private:
    void fireStep() {
        const int s = step_;
        curStep_.store(s);
        fx_.setStep(s);
        if (stepLog) stepLog->push_back(static_cast<int64_t>(nextAt_ + 0.5));
        const double base = sr_ * 60.0 / (static_cast<double>(bpm_.load()) * 4.0);
        const double sh = shuffle_.load();
        const double len = (s % 2 == 0) ? base * (1.0 + sh) : base * (1.0 - sh);
        const int64_t start = static_cast<int64_t>(nextAt_ + 0.5);

        for (int b = 0; b < 2; ++b) {
            const uint16_t v = bassSteps_[b][s].load();
            const bool gate = v & 1, acc = v & 2, slide = v & 4;
            const int note = (v >> 8) & 0x7F;
            if (gate) {
                bass_[b].noteOn(note, acc, slidePending_[b]);
                gateOffAt_[b] = slide ? -1 : start + static_cast<int64_t>(len * 0.5);
            } else {
                bass_[b].noteOff();
                gateOffAt_[b] = -1;
            }
            slidePending_[b] = gate && slide;
        }
        for (int m = 0; m < 2; ++m) {
            const bool accent = (pat_[m].accent.load() >> s) & 1;
            for (int d = 0; d < D_COUNT; ++d)
                if ((pat_[m].steps[d].load() >> s) & 1) {
                    if (m == 0) d808_.trigger(d, accent ? 1.0f : 0.72f);
                    else d909_.trigger(d, accent ? 1.0f : 0.72f);
                }
        }
        nextAt_ += len;
        step_ = (step_ + 1) % kSteps;
    }

    void loadDemo() {
        // 808: Snare/Clap/Hats; 909: Bassdrum vier auf den Boden und offene Hats
        for (int s : {4, 12}) setDrumStep(0, D_SD, s, true);
        for (int s : {0, 4, 8, 12}) setDrumStep(0, D_CH, s, true);
        setDrumStep(0, D_CP, 12, true);
        setDrumAccent(0, 8, true);
        for (int s : {0, 4, 8, 12}) setDrumStep(1, D_BD, s, true);
        for (int s : {2, 6, 10, 14}) setDrumStep(1, D_OH, s, true);
        setDrumAccent(1, 0, true);
        setDrumAccent(1, 8, true);
        const int notesA[kSteps] = {33, 33, 45, 33, 36, 33, 48, 33, 33, 45, 33, 40, 36, 33, 43, 45};
        for (int s = 0; s < kSteps; ++s) {
            const bool gate = !(s == 3 || s == 7 || s == 11);
            setBassStep(0, s, packStep(gate, s == 0 || s == 6 || s == 12, s == 5 || s == 13, notesA[s]));
        }
        const int notesB[kSteps] = {57, 0, 0, 60, 0, 0, 57, 0, 55, 0, 0, 52, 0, 0, 55, 0};
        for (int s = 0; s < kSteps; ++s) setBassStep(1, s, packStep(notesB[s] != 0, s == 3, false, notesB[s]));
        bass_[1].setParam(P303_WAVE, 1.f);
        bass_[1].setParam(P303_CUTOFF, 0.5f);
        bass_[1].setParam(P303_VOLUME, 0.5f);
    }

    float sr_;
    Synth303 bass_[2];
    Drum808 d808_;
    Drum909 d909_;
    EffectsRack fx_;
    std::atomic<uint16_t> bassSteps_[2][kSteps];
    DrumPattern pat_[2];
    std::atomic<float> bpm_{124.f}, shuffle_{0.f}, gain_[CH_COUNT];
    std::atomic<bool> startReq_{false}, stopReq_{false}, playing_{false};
    std::atomic<int> curStep_{-1};
    // nur Audio-Thread
    int64_t pos_ = 0;
    double nextAt_ = 0.0;
    int step_ = 0;
    int64_t gateOffAt_[2] = {-1, -1};
    int64_t previewOff_[2] = {0, 0};
    bool slidePending_[2] = {false, false};
};

}  // namespace rh
