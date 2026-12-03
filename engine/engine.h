// ReHeinz338 - Engine: sample-genauer Taktgeber (Schritte, Shuffle, Pattern- und Song-Modus),
// 2x Bass, 2x Drums, Kanalzuege (Pan, Sends), Effekte, Aufnahme.
// Header-only, keine Android-Abhaengigkeit. Wird vom Oboe-Callback (jni) und von den Host-Tests benutzt.
#pragma once
#include <array>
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
constexpr int kSongBars = 64;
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
        for (auto& a : bassSteps_)
            for (auto& p : a)
                for (auto& s : p) s.store(packStep(false, false, false, 36));
        for (auto& b : song_) for (auto& x : b) x.store(0);
        static const float defPan[CH_COUNT] = {0.3f, 0.7f, 0.5f, 0.5f};
        for (int r = 0; r < RACK_COUNT; ++r) {
            selPat_[r].store(0); playPat_[r].store(0);
            stepLen_[r].store(16); curRack_[r].store(-1);
            mute_[r].store(false); solo_[r].store(false);
            pcfSend_[r].store(r == 0); distSend_[r].store(false); compSend_[r].store(false);
            delaySend_[r].store(0.f);
            gain_[r].store(0.8f);
            setPan(r, defPan[r]);
        }
        for (auto& m : chMeter_) m.store(0.f);
        loadDemo();
    }

    // ---- UI-Thread: Transport ----
    void setPlaying(bool on) {
        if (on) startReq_.store(true);
        else stopReq_.store(true);
    }
    bool playing() const { return playing_.load(); }
    float bpm() const { return bpm_.load(); }
    void setBpm(float b) { bpm_.store(std::min(500.f, std::max(20.f, b))); }
    void setShuffle(float v01) { shuffle_.store(std::min(1.f, std::max(0.f, v01)) * 0.34f); }

    /** Lautstaerke akzentuierter Drum-Schritte (0.72..1.0 -> Regler 0..1). */
    void setAccentLevel(float v01) { accentLevel_.store(0.72f + 0.28f * std::min(1.f, std::max(0.f, v01))); }
    float accentLevel01() const { return (accentLevel_.load() - 0.72f) / 0.28f; }

    // ---- Kanalzug ----
    void setGain(int ch, float v) { if (ch >= 0 && ch < CH_COUNT) gain_[ch].store(std::min(1.f, std::max(0.f, v))); }
    float gain(int ch) const { return gain_[ch & 3].load(); }
    void setPan(int ch, float v01) {
        if (ch < 0 || ch >= CH_COUNT) return;
        v01 = std::min(1.f, std::max(0.f, v01));
        pan_[ch].store(v01);
        panL_[ch].store(std::cos(v01 * kPi * 0.5f));
        panR_[ch].store(std::sin(v01 * kPi * 0.5f));
    }
    float pan(int ch) const { return pan_[ch & 3].load(); }
    void setDelaySend(int ch, float v) { if (ch >= 0 && ch < CH_COUNT) delaySend_[ch].store(std::min(1.f, std::max(0.f, v))); }
    float fxLevel(int i) const { return fxLvl_[i & 3].load(std::memory_order_relaxed); }
    float delaySend(int ch) const { return delaySend_[ch & 3].load(); }
    void setMute(int ch, bool on) { if (ch >= 0 && ch < CH_COUNT) mute_[ch].store(on); }
    void setSolo(int ch, bool on) { if (ch >= 0 && ch < CH_COUNT) solo_[ch].store(on); }
    /** PCF: nur ein Rack zur Zeit (wie im Original). Einschalten an einem Rack schaltet es an allen anderen aus. */
    void setPcfSend(int ch, bool on) {
        if (ch < 0 || ch >= CH_COUNT) return;
        if (on) for (int k = 0; k < CH_COUNT; ++k) pcfSend_[k].store(k == ch);
        else pcfSend_[ch].store(false);
    }
    void setDistSend(int ch, bool on) { if (ch >= 0 && ch < CH_COUNT) distSend_[ch].store(on); }
    /** Kompressor: nur ein Rack ODER der Master (Stereo). Einschalten an einem Rack nimmt ihn den anderen und dem Master weg. */
    void setCompSend(int ch, bool on) {
        if (ch < 0 || ch >= CH_COUNT) return;
        if (on) { for (int k = 0; k < CH_COUNT; ++k) compSend_[k].store(k == ch); compMaster_.store(false); }
        else compSend_[ch].store(false);
    }
    void setCompMaster(bool on) {
        if (on) for (int k = 0; k < CH_COUNT; ++k) compSend_[k].store(false);
        compMaster_.store(on);
    }
    bool compMaster() const { return compMaster_.load(); }
    bool mute(int ch) const { return mute_[ch & 3].load(); }
    bool solo(int ch) const { return solo_[ch & 3].load(); }
    bool pcfSend(int ch) const { return pcfSend_[ch & 3].load(); }
    bool distSend(int ch) const { return distSend_[ch & 3].load(); }
    bool compSend(int ch) const { return compSend_[ch & 3].load(); }

    // ---- Muster (bearbeitet wird immer das gewaehlte Pattern des Racks) ----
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
    void setFlam(float v) { d909_.setFlam(v); }
    float flam() const { return d909_.flam(); }
    void setDrumAlt(int voice, bool on) { d808_.setAlt(voice, on); }
    bool drumAlt(int voice) const { return d808_.alt(voice); }
    float drumParam(int machine, int voice, int id) const { return machine == 0 ? d808_.param(voice, id) : d909_.param(voice, id); }

    // Pattern-Auswahl wirkt im Pattern-Modus am Anfang des Racks-Durchlaufs; steht der Takt, sofort.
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
    // Pattern-Laenge pro Rack (1..16 Schritte); unterschiedliche Laengen ergeben Polymetrik
    void setStepLen(int rack, int n) { if (rack >= 0 && rack < RACK_COUNT) stepLen_[rack].store(std::min(16, std::max(1, n))); }
    int stepLen(int rack) const { return stepLen_[rack & 3].load(); }

    // ---- Song: pro Takt ein Pattern je Rack; Loop-Bereich; Takt-Sprung ----
    void setSongMode(bool on) { songMode_.store(on); }
    bool songMode() const { return songMode_.load(); }
    void setSongPattern(int bar, int rack, int pat) {
        if (bar < 0 || bar >= kSongBars || rack < 0 || rack >= RACK_COUNT || pat < 0 || pat >= kPatterns) return;
        song_[bar][rack].store(static_cast<uint8_t>(pat));
    }
    int songPattern(int bar, int rack) const { return song_[bar & (kSongBars - 1)][rack & 3].load(); }
    // uebernimmt die aktuell gewaehlten Pattern aller Racks in diesen Takt
    void songFromSelection(int bar) { for (int r = 0; r < RACK_COUNT; ++r) setSongPattern(bar, r, selPat_[r].load()); }
    void setSongLen(int n) { songLen_.store(std::min(kSongBars, std::max(1, n))); }
    int songLen() const { return songLen_.load(); }
    void setLoop(bool on, int start, int len) {
        loopStart_.store(std::min(kSongBars - 1, std::max(0, start)));
        loopLen_.store(std::min(kSongBars, std::max(1, len)));
        loopOn_.store(on);
    }
    bool loopOn() const { return loopOn_.load(); }
    int loopStart() const { return loopStart_.load(); }
    int loopLen() const { return loopLen_.load(); }
    // Takt anspringen: laeuft der Takt, beim naechsten Taktanfang; sonst als Startposition
    void setBar(int bar) {
        bar = std::min(kSongBars - 1, std::max(0, bar));
        if (playing_.load()) jumpReq_.store(bar);
        else { startBar_.store(bar); songBar_.store(bar); }
    }
    int songBar() const { return songBar_.load(); }

    int currentStep() const { return curStep_.load(); }                   // Taktschritt 0..15
    float channelLevel(int ch) const { return chMeter_[ch & 3].load(std::memory_order_relaxed); }
    int currentStep(int rack) const { return curRack_[rack & 3].load(); }  // Schritt im Rack (mit eigener Laenge)
    Synth303& bass(int i) { return bass_[i & 1]; }
    EffectsRack& fx() { return fx_; }

    // Vorhoeren ohne Sequencer
    void previewBass(int bass, int note) { bass_[bass & 1].noteOn(note, false, false); previewOff_[bass & 1] = static_cast<int64_t>(sr_ * 0.25f); }
    void previewDrum(int machine, int voice) { if (machine == 0) d808_.trigger(voice, 0.9f); else d909_.trigger(voice, 0.9f); }

    // ---- Aufnahme (fuer den WAV-Export): beginnt am naechsten Taktanfang, endet nach 'bars' Takten ----
    // Zustand: 0 leer, 1 bereit, 2 nimmt auf, 3 fertig.
    bool startRecord(int bars) {
        const int st = recState_.load();
        if (st == 1 || st == 2) return false;
        bars = std::min(8, std::max(1, bars));
        const double slow = std::min(60.0, static_cast<double>(bpm_.load()));   // langsamster zu erwartender Takt
        const size_t perBar = static_cast<size_t>(sr_ * 60.0 / slow / 4.0 * kSteps) + 64;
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

    // ---- Audio-Thread ----
    // out: interleaved Stereo float, 'frames' Frames
    void render(float* out, int frames) {
        fx_.setTempo(bpm_.load(std::memory_order_relaxed));
        for (int i = 0; i < frames; ++i) {
            if (startReq_.exchange(false)) {
                playing_.store(true);
                tick_ = 0;
                nextAt_ = static_cast<double>(pos_);
                slidePending_[0] = slidePending_[1] = false;
                for (int r = 0; r < RACK_COUNT; ++r) playPat_[r].store(selPat_[r].load());
            }
            if (stopReq_.exchange(false)) {
                playing_.store(false);
                bass_[0].noteOff();
                bass_[1].noteOff();
                curStep_.store(-1);
                for (auto& c : curRack_) c.store(-1);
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

            fx_.tick();
            float c[CH_COUNT];
            c[CH_BASS_A] = bass_[0].process();
            c[CH_BASS_B] = bass_[1].process();
            c[CH_808] = d808_.process();
            c[CH_909] = d909_.process();
            for (int k = 0; k < CH_COUNT; ++k) {
                const float a = std::fabs(c[k]) * gain_[k].load(std::memory_order_relaxed);
                chPk_[k] = std::max(a, chPk_[k] * 0.9997f);
                chMeter_[k].store(chPk_[k], std::memory_order_relaxed);
            }
            bool anySolo = false;
            for (int k = 0; k < CH_COUNT; ++k) anySolo = anySolo || solo_[k].load(std::memory_order_relaxed);
            float l = 0.f, r = 0.f, dlyL = 0.f, dlyR = 0.f;
            float fxIn[4] = {0.f, 0.f, 0.f, 0.f};   // Ausgangspegel je Effekt (PCF, DIST, COMP, DELAY)
            for (int k = 0; k < CH_COUNT; ++k) {
                const bool audible = anySolo ? solo_[k].load(std::memory_order_relaxed) : !mute_[k].load(std::memory_order_relaxed);
                if (!audible) continue;
                const float x = c[k] * gain_[k].load(std::memory_order_relaxed);
                float xl = x * panL_[k].load(std::memory_order_relaxed);
                float xr = x * panR_[k].load(std::memory_order_relaxed);
                if (pcfSend_[k].load(std::memory_order_relaxed)) { fx_.pcf(k, xl, xr); fxIn[0] = std::max(fxIn[0], std::max(std::fabs(xl), std::fabs(xr))); }
                if (distSend_[k].load(std::memory_order_relaxed)) { fx_.dist(k, xl, xr); fxIn[1] = std::max(fxIn[1], std::max(std::fabs(xl), std::fabs(xr))); }
                if (compSend_[k].load(std::memory_order_relaxed)) { fx_.comp(k, xl, xr); fxIn[2] = std::max(fxIn[2], std::max(std::fabs(xl), std::fabs(xr))); }
                l += xl;
                r += xr;
                const float ds = delaySend_[k].load(std::memory_order_relaxed);
                dlyL += xl * ds;
                dlyR += xr * ds;
            }
            float el, er;
            fx_.delay(dlyL, dlyR, el, er);
            fxIn[3] = std::max(std::fabs(el), std::fabs(er));
            for (int j = 0; j < 4; ++j) { fxPk_[j] = std::max(fxIn[j], fxPk_[j] * 0.9997f); fxLvl_[j].store(fxPk_[j], std::memory_order_relaxed); }
            l += el;
            r += er;
            fx_.master(l, r, compMaster_.load(std::memory_order_relaxed));
            out[2 * i] = l;
            out[2 * i + 1] = r;
            if (recState_.load(std::memory_order_relaxed) == 2 && recWrite_ + 2 <= rec_.size()) {
                rec_[recWrite_++] = l;
                rec_[recWrite_++] = r;
            }
            ++pos_;
        }
    }

    // Test: Zeitpunkte (Sample-Position) der gefeuerten Schritte und lokale Schrittnummern mitschreiben
    std::vector<int64_t>* stepLog = nullptr;
    std::vector<std::array<int, 4>>* localLog = nullptr;

private:
    // Wird am Anfang jedes Taktes (alle 16 Schritte) aufgerufen. true = Song zu Ende.
    bool onBar() {
        const int rs = recState_.load(std::memory_order_relaxed);
        if (rs == 1) { recState_.store(2); recBarCount_ = 0; recWrite_ = 0; }
        else if (rs == 2 && ++recBarCount_ >= recBars_) recState_.store(3);

        int bar = (tick_ == 0) ? startBar_.load() : bar_ + 1;
        const int jr = jumpReq_.exchange(-1);
        if (jr >= 0) bar = jr;
        bool ended = false;
        if (songMode_.load()) {
            if (loopOn_.load()) {
                const int ls = loopStart_.load(), ll = loopLen_.load();
                if (bar >= ls + ll) bar = ls;
            } else if (bar >= songLen_.load()) {
                ended = true;
            }
        }
        bar = std::min(kSongBars - 1, std::max(0, bar));
        bar_ = bar;
        songBar_.store(bar);
        if (ended) stopReq_.store(true);
        return ended;
    }

public:
    // ---- Projekt: Zugriff auf beliebige Patterns (Speichern/Laden) und Zuruecksetzen ----
    int patBass(int bass, int pat, int step) const {
        if (bass < 0 || bass > 1 || pat < 0 || pat >= kPatterns || step < 0 || step >= kSteps) return 0;
        return bassSteps_[bass][pat][step].load();
    }
    void setPatBass(int bass, int pat, int step, int packed) {
        if (bass < 0 || bass > 1 || pat < 0 || pat >= kPatterns || step < 0 || step >= kSteps) return;
        bassSteps_[bass][pat][step].store(static_cast<uint16_t>(packed));
    }
    /** voice 0..D_COUNT-1: Schrittmaske; voice == D_COUNT: Accent-Maske. */
    int patDrum(int machine, int pat, int voice) const {
        if (machine < 0 || machine > 1 || pat < 0 || pat >= kPatterns || voice < 0 || voice > D_COUNT) return 0;
        const DrumPattern& d = pat_[machine][pat];
        return voice == D_COUNT ? d.accent.load() : d.steps[voice].load();
    }
    void setPatDrum(int machine, int pat, int voice, int mask) {
        if (machine < 0 || machine > 1 || pat < 0 || pat >= kPatterns || voice < 0 || voice > D_COUNT) return;
        DrumPattern& d = pat_[machine][pat];
        if (voice == D_COUNT) d.accent.store(static_cast<uint16_t>(mask));
        else d.steps[voice].store(static_cast<uint16_t>(mask));
    }
    /** Leeres Projekt: alle Patterns, Song, Loop, Sends, Klang-, Mix- und FX-Regler auf Ausgangszustand. */
    void resetProject() {
        for (auto& a : bassSteps_) for (auto& p : a) for (auto& s : p) s.store(packStep(false, false, false, 36));
        for (auto& m : pat_) for (auto& p : m) p.clear();
        for (auto& b : song_) for (auto& x : b) x.store(0);
        static const float defPan[CH_COUNT] = {0.3f, 0.7f, 0.5f, 0.5f};
        for (int r = 0; r < RACK_COUNT; ++r) {
            selPat_[r].store(0); playPat_[r].store(0); stepLen_[r].store(16);
            mute_[r].store(false); solo_[r].store(false);
            pcfSend_[r].store(r == 0); distSend_[r].store(false); compSend_[r].store(false);
            delaySend_[r].store(0.f); gain_[r].store(0.8f); setPan(r, defPan[r]);
        }
        compMaster_.store(true);
        static const float b303[P303_COUNT] = {0.35f, 0.6f, 0.6f, 0.4f, 0.7f, 0.f, 0.5f, 0.8f};
        for (auto& s : bass_) for (int i = 0; i < P303_COUNT; ++i) s.setParam(i, b303[i]);
        for (int v = 0; v < D_COUNT; ++v) {
            d808_.setParam(v, DP_LEVEL, 0.8f); d808_.setParam(v, DP_TUNE, 0.5f); d808_.setParam(v, DP_DECAY, 0.5f); d808_.setParam(v, DP_SNAPPY, 0.5f); d808_.setAlt(v, false);
            d909_.setParam(v, DP_LEVEL, 0.8f); d909_.setParam(v, DP_TUNE, 0.5f); d909_.setParam(v, DP_DECAY, 0.5f); d909_.setParam(v, DP_SNAPPY, 0.5f); d909_.setParam(v, DP_ATT, 0.5f); d909_.setParam(v, DP_TONE, 0.5f);
            d808_.setParam(v, DP_ATT, 0.5f); d808_.setParam(v, DP_TONE, 0.5f);
        }
        fx_.resetParams();
        d909_.setFlam(0.f);
        bpm_.store(124.f); shuffle_.store(0.f); accentLevel_.store(1.f);
        songMode_.store(false); loopOn_.store(false); loopStart_.store(0); loopLen_.store(1); songLen_.store(4);
        setBar(0);
    }
    /** Eingebauter Demo-Track (setzt vorher alles zurueck). */
    void loadDemoProject() { resetProject(); loadDemo(); }

private:

    void fireStep() {
        const int64_t t = tick_;
        const int s16 = static_cast<int>(t % 16);
        curStep_.store(s16);
        fx_.setStep(t);
        if (stepLog) stepLog->push_back(static_cast<int64_t>(nextAt_ + 0.5));
        const bool ended = (s16 == 0) ? onBar() : false;

        int local[RACK_COUNT];
        for (int r = 0; r < RACK_COUNT; ++r) {
            local[r] = static_cast<int>(t % stepLen_[r].load());
            curRack_[r].store(local[r]);
            if (songMode_.load()) { if (s16 == 0) playPat_[r].store(song_[bar_][r].load()); }
            else if (local[r] == 0) playPat_[r].store(selPat_[r].load());
        }
        if (localLog) localLog->push_back({local[0], local[1], local[2], local[3]});

        const double base = sr_ * 60.0 / (static_cast<double>(bpm_.load()) * 4.0);
        const double sh = shuffle_.load();
        const double len = (t % 2 == 0) ? base * (1.0 + sh) : base * (1.0 - sh);
        const int64_t start = static_cast<int64_t>(nextAt_ + 0.5);

        if (!ended) {
            for (int b = 0; b < 2; ++b) {
                const uint16_t v = bassSteps_[b][playPat_[b].load()][local[b]].load();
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
                const int ls = local[2 + m];
                const bool accent = (dp.accent.load() >> ls) & 1;
                for (int d = 0; d < D_COUNT; ++d)
                    if ((dp.steps[d].load() >> ls) & 1) {
                        if (m == 0) d808_.trigger(d, accent ? accentLevel_.load() : 0.72f);
                        else d909_.trigger(d, accent ? accentLevel_.load() : 0.72f);
                    }
            }
        }
        nextAt_ += len;
        ++tick_;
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
        songLen_.store(4);
    }

    float sr_;
    Synth303 bass_[2];
    Drum808 d808_;
    Drum909 d909_;
    EffectsRack fx_;
    std::atomic<uint16_t> bassSteps_[2][kPatterns][kSteps];
    DrumPattern pat_[2][kPatterns];
    std::atomic<uint8_t> song_[kSongBars][RACK_COUNT];
    std::atomic<int> selPat_[RACK_COUNT], playPat_[RACK_COUNT], stepLen_[RACK_COUNT], curRack_[RACK_COUNT];
    float fxPk_[4] = {0.f, 0.f, 0.f, 0.f};
    std::atomic<float> fxLvl_[4] = {};
    std::atomic<bool> mute_[RACK_COUNT], solo_[RACK_COUNT], pcfSend_[RACK_COUNT], distSend_[RACK_COUNT], compSend_[RACK_COUNT];
    std::atomic<float> delaySend_[RACK_COUNT], gain_[RACK_COUNT], pan_[RACK_COUNT], panL_[RACK_COUNT], panR_[RACK_COUNT];
    std::atomic<float> chMeter_[CH_COUNT];
    std::atomic<bool> compMaster_{true};
    std::atomic<float> bpm_{124.f}, shuffle_{0.f}, accentLevel_{1.f};
    std::atomic<bool> startReq_{false}, stopReq_{false}, playing_{false};
    std::atomic<bool> songMode_{false}, loopOn_{false};
    std::atomic<int> curStep_{-1}, songBar_{0}, startBar_{0}, jumpReq_{-1}, songLen_{4}, loopStart_{0}, loopLen_{1};
    std::vector<float> rec_;
    std::atomic<int> recState_{0};
    int recBars_ = 1, recBarCount_ = 0;
    size_t recWrite_ = 0;
    // nur Audio-Thread
    int64_t pos_ = 0, tick_ = 0;
    int bar_ = 0;
    double nextAt_ = 0.0;
    float chPk_[CH_COUNT] = {};
    int64_t gateOffAt_[2] = {-1, -1};
    int64_t previewOff_[2] = {0, 0};
    bool slidePending_[2] = {false, false};
};

}  // namespace rh
