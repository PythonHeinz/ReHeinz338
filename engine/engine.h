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
constexpr int kPatterns = 32;  // 8 Pattern x 4 Baenke (A-D): Index = Bank*8 + Nr
enum Rack { RACK_BASS_A = 0, RACK_BASS_B, RACK_808, RACK_909, RACK_COUNT };
enum Channel { CH_BASS_A = 0, CH_BASS_B, CH_808, CH_909, CH_COUNT };

// 303-Schritt, in 16 Bit gepackt: Bit0 Gate, Bit1 Accent, Bit2 Slide, Bit8-14 MIDI-Note
inline uint16_t packStep(bool gate, bool accent, bool slide, int note) {
    return static_cast<uint16_t>((gate ? 1 : 0) | (accent ? 2 : 0) | (slide ? 4 : 0) | ((note & 0x7F) << 8));
}

struct DrumPattern {
    std::atomic<uint16_t> steps[D_COUNT];
    std::atomic<uint16_t> accent{0};
    DrumPattern() { for (auto& s : steps) s.store(0); }
    void clear() { for (auto& s : steps) s.store(0); accent.store(0); }
    void copyFrom(const DrumPattern& o) {
        for (int i = 0; i < D_COUNT; ++i) steps[i].store(o.steps[i].load());
        accent.store(o.accent.load());
    }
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
            for (auto& p : a)
                for (auto& s : p) s.store(packStep(false, false, false, 36));
        for (int r = 0; r < RACK_COUNT; ++r) { selPat_[r].store(0); playPat_[r].store(0); mute_[r].store(false); solo_[r].store(false); pcfSend_[r].store(true); }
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
    // Bearbeitet wird immer das gewaehlte Pattern (selPat) des jeweiligen Racks
    void setBassStep(int bass, int step, uint16_t packed) {
        if (bass < 0 || bass > 1 || step < 0 || step >= kSteps) return;
        bassSteps_[bass][selPat_[bass].load()][step].store(packed);
    }
    uint16_t bassStep(int bass, int step) const { return bassSteps_[bass & 1][selPat_[bass & 1].load()][step & 15].load(); }
    // machine: 0 = 808, 1 = 909
    void setDrumStep(int machine, int voice, int step, bool on) {
        if (machine < 0 || machine > 1 || voice < 0 || voice >= D_COUNT || step < 0 || step >= kSteps) return;
        auto& a = pat_[machine][selPat_[2 + machine].load()].steps[voice];
        uint16_t m = a.load();
        a.store(on ? (m | (1u << step)) : (m & ~(1u << step)));
    }
    bool drumStep(int machine, int voice, int step) const { return (pat_[machine & 1][selPat_[2 + (machine & 1)].load()].steps[voice].load() >> step) & 1; }
    void setDrumAccent(int machine, int step, bool on) {
        if (machine < 0 || machine > 1 || step < 0 || step >= kSteps) return;
        auto& a = pat_[machine][selPat_[2 + machine].load()].accent;
        uint16_t m = a.load();
        a.store(on ? (m | (1u << step)) : (m & ~(1u << step)));
    }
    bool drumAccentStep(int machine, int step) const { return (pat_[machine & 1][selPat_[2 + (machine & 1)].load()].accent.load() >> step) & 1; }
    void setDrumParam(int machine, int voice, int id, float v) { if (machine == 0) d808_.setParam(voice, id, v); else d909_.setParam(voice, id, v); }
    float drumParam(int machine, int voice, int id) const { return machine == 0 ? d808_.param(voice, id) : d909_.param(voice, id); }

    // Pattern: Auswahl wirkt beim naechsten Taktanfang (Schritt 1); steht der Takt, sofort.
    void selectPattern(int rack, int idx) {
        if (rack < 0 || rack >= RACK_COUNT || idx < 0 || idx >= kPatterns) return;
        selPat_[rack].store(idx);
        if (!playing_.load()) playPat_[rack].store(idx);
    }
    int selectedPattern(int rack) const { return selPat_[rack & 3].load(); }
    int playingPattern(int rack) const { return playPat_[rack & 3].load(); }
    void clearPattern(int rack) {
        if (rack < 2) { for (auto& s : bassSteps_[rack][selPat_[rack].load()]) s.store(packStep(false, false, false, 36)); }
        else pat_[rack - 2][selPat_[rack].load()].clear();
    }
    void copyPattern(int rack, int dst) {
        if (dst < 0 || dst >= kPatterns) return;
        const int src = selPat_[rack & 3].load();
        if (rack < 2) { for (int i = 0; i < kSteps; ++i) bassSteps_[rack][dst][i].store(bassSteps_[rack][src][i].load()); }
        else pat_[rack - 2][dst].copyFrom(pat_[rack - 2][src]);
    }
    void setMute(int ch, bool on) { if (ch >= 0 && ch < CH_COUNT) mute_[ch].store(on); }
    void setSolo(int ch, bool on) { if (ch >= 0 && ch < CH_COUNT) solo_[ch].store(on); }
    void setPcfSend(int ch, bool on) { if (ch >= 0 && ch < CH_COUNT) pcfSend_[ch].store(on); }
    bool mute(int ch) const { return mute_[ch & 3].load(); }
    bool solo(int ch) const { return solo_[ch & 3].load(); }
    bool pcfSend(int ch) const { return pcfSend_[ch & 3].load(); }
    // ---- Aufnahme (fuer den WAV-Export): beginnt am naechsten Taktanfang, endet nach 'bars' Takten ----
    // UI-Thread: startRecord reserviert den Speicher. Zustand: 0 leer, 1 bereit, 2 nimmt auf, 3 fertig.
    bool startRecord(int bars) {
        const int st = recState_.load();
        if (st == 1 || st == 2) return false;
        bars = std::min(8, std::max(1, bars));
        const size_t perBar = static_cast<size_t>(sr_ * 60.0 / 60.0 / 4.0 * kSteps) + 64;  // Takt bei 60 BPM = Obergrenze
        recBars_ = bars;
        rec_.assign((perBar * bars + 4096) * 2, 0.f);
        recWrite_ = 0;
        recBarCount_ = 0;
        recState_.store(1);
        if (!playing_.load()) setPlaying(true);
        return true;
    }
    void cancelRecord() { recState_.store(0); }
    int recState() const { return recState_.load(); }
    int recFrames() const { return recState_.load() == 3 ? static_cast<int>(recWrite_ / 2) : 0; }
    const float* recData() const { return rec_.data(); }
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
                for (int r = 0; r < RACK_COUNT; ++r) playPat_[r].store(selPat_[r].load());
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

            float c[CH_COUNT];
            c[CH_BASS_A] = bass_[0].process();
            c[CH_BASS_B] = bass_[1].process();
            c[CH_808] = d808_.process();
            c[CH_909] = d909_.process();
            bool anySolo = false;
            for (int k = 0; k < CH_COUNT; ++k) anySolo = anySolo || solo_[k].load(std::memory_order_relaxed);
            float dryL = 0.f, dryR = 0.f, wetL = 0.f, wetR = 0.f;
            // leichte Verteilung: Bass A links, Bass B rechts, Drums Mitte
            static const float pl[CH_COUNT] = {0.8f, 0.35f, 0.7f, 0.7f};
            static const float pr[CH_COUNT] = {0.35f, 0.8f, 0.7f, 0.7f};
            for (int k = 0; k < CH_COUNT; ++k) {
                const bool audible = anySolo ? solo_[k].load(std::memory_order_relaxed) : !mute_[k].load(std::memory_order_relaxed);
                if (!audible) continue;
                const float x = c[k] * gain_[k].load(std::memory_order_relaxed);
                if (pcfSend_[k].load(std::memory_order_relaxed)) { wetL += x * pl[k]; wetR += x * pr[k]; }
                else { dryL += x * pl[k]; dryR += x * pr[k]; }
            }
            fx_.pcf(wetL, wetR);
            float l = dryL + wetL, r = dryR + wetR;
            fx_.process(l, r);
            out[2 * i] = l;
            out[2 * i + 1] = r;
            if (recState_.load(std::memory_order_relaxed) == 2 && recWrite_ + 2 <= rec_.size()) {
                rec_[recWrite_++] = l;
                rec_[recWrite_++] = r;
            }
            ++pos_;
        }
    }

    // Test: Zeitpunkte (Sample-Position) der gefeuerten Schritte mitschreiben
    std::vector<int64_t>* stepLog = nullptr;

private:
    void fireStep() {
        const int s = step_;
        if (s == 0) for (int r = 0; r < RACK_COUNT; ++r) playPat_[r].store(selPat_[r].load());
        curStep_.store(s);
        fx_.setStep(s);
        if (s == 0) {
            const int rs = recState_.load(std::memory_order_relaxed);
            if (rs == 1) { recState_.store(2); recBarCount_ = 0; recWrite_ = 0; }
            else if (rs == 2 && ++recBarCount_ >= recBars_) recState_.store(3);
        }
        if (stepLog) stepLog->push_back(static_cast<int64_t>(nextAt_ + 0.5));
        const double base = sr_ * 60.0 / (static_cast<double>(bpm_.load()) * 4.0);
        const double sh = shuffle_.load();
        const double len = (s % 2 == 0) ? base * (1.0 + sh) : base * (1.0 - sh);
        const int64_t start = static_cast<int64_t>(nextAt_ + 0.5);

        for (int b = 0; b < 2; ++b) {
            const uint16_t v = bassSteps_[b][playPat_[b].load()][s].load();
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
            const DrumPattern& dp = pat_[m][playPat_[2 + m].load()];
            const bool accent = (dp.accent.load() >> s) & 1;
            for (int d = 0; d < D_COUNT; ++d)
                if ((dp.steps[d].load() >> s) & 1) {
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
    std::atomic<uint16_t> bassSteps_[2][kPatterns][kSteps];
    DrumPattern pat_[2][kPatterns];
    std::atomic<int> selPat_[RACK_COUNT], playPat_[RACK_COUNT];
    std::atomic<bool> mute_[RACK_COUNT], solo_[RACK_COUNT], pcfSend_[RACK_COUNT];
    std::atomic<float> bpm_{124.f}, shuffle_{0.f}, gain_[CH_COUNT];
    std::atomic<bool> startReq_{false}, stopReq_{false}, playing_{false};
    std::atomic<int> curStep_{-1};
    std::vector<float> rec_;
    std::atomic<int> recState_{0};
    int recBars_ = 1, recBarCount_ = 0;
    size_t recWrite_ = 0;
    // nur Audio-Thread
    int64_t pos_ = 0;
    double nextAt_ = 0.0;
    int step_ = 0;
    int64_t gateOffAt_[2] = {-1, -1};
    int64_t previewOff_[2] = {0, 0};
    bool slidePending_[2] = {false, false};
};

}  // namespace rh
