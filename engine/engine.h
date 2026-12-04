// ReHeinz338 - Engine: sample-genauer Taktgeber (Schritte, Shuffle, Pattern- und Song-Modus),
// 2x Bass, 2x Drums, Kanalzuege (Pan, Sends), Effekte, Aufnahme.
// Header-only, keine Android-Abhaengigkeit. Wird vom Oboe-Callback (jni) und von den Host-Tests benutzt.
#pragma once
#include <array>
#include <atomic>
#include <algorithm>
#include <cstdint>
#include <mutex>
#include <vector>

#include "drum808.h"
#include "drum909.h"
#include "dsp.h"
#include "effects.h"
#include "synth303.h"

namespace rh {

constexpr int kSteps = 16;
constexpr int kPatterns = 32;  // 8 Pattern x 4 Baenke (A-D): Index = Bank*8 + Nr
constexpr int kSongBars = 999;     // wie ReBirth: bis 999 Takte
constexpr int kGridPerBar = 32;     // Automations-Raster: 32tel
constexpr int kMaxAuto = 16384;     // Ereignisse im Song
enum AutoKind { AK_FX = 1, AK_BASS, AK_DRUM, AK_GAIN, AK_PAN, AK_DLYSEND, AK_MUTE, AK_ALT };   // AK_ALT: 808-Alternativschalter (b = Stimme)
/** Adresse eines automatisierbaren Reglers: Art, Rack/Kanal (a), Regler (b). */
inline uint32_t autoKey(int kind, int a, int b) { return (static_cast<uint32_t>(kind) << 16) | (static_cast<uint32_t>(a & 255) << 8) | static_cast<uint32_t>(b & 255); }
struct AutoEv { int pos; uint32_t key; float val; };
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
        loadStartPattern();
    }

    // ---- UI-Thread: Transport ----
    void setPlaying(bool on) {
        if (on) startReq_.store(true);
        else stopReq_.store(true);
    }
    bool playing() const { return playing_.load(); }
    float bpm() const { return bpm_.load(); }
    void setBpm(float b) { bpm_.store(std::min(500.f, std::max(20.f, b))); }
    /** Shuffle je Rack (wie ReBirth): nur Racks mit Shuffle an schwingen mit dem globalen Regler. */
    void setShuffleRack(int rack, bool on) { if (rack >= 0 && rack < RACK_COUNT) shufRack_[rack].store(on); }
    bool shuffleRack(int rack) const { return shufRack_[rack & 3].load(); }
    void setVintage(bool on) { for (auto& b : bass_) b.setVintage(on); }
    bool vintage() const { return bass_[0].vintage(); }
    /** TAP REC (Pattern-Modus, laeuft): setzt den naechstgelegenen 16tel-Schritt. Bass: Schritt wird Note; Drums: Stimme 0..D_COUNT-1, D_COUNT = Accent. */
    void tapRecord(int rack, int voice) { if (rack >= 0 && rack < RACK_COUNT) tapReq_.store(rack * 64 + std::min(63, std::max(0, voice))); }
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
        if (recAuto_.load() && songMode_.load()) punch_[rack].store(true);   // REC: Rack schreibt ab jetzt seine Pattern in den Song
        selPat_[rack].store(idx);
        if (!playing_.load()) playPat_[rack].store(idx);
    }
    int selectedPattern(int rack) const { return selPat_[rack & 3].load(); }
    int playingPattern(int rack) const { return playPat_[rack & 3].load(); }
    /** Zaehler: wird bei jedem angewendeten Automationsereignis erhoeht (die Oberflaeche liest daran ab, wann Regler neu zu lesen sind). */
    uint32_t autoRev() const { return autoRev_.load(std::memory_order_relaxed); }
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
    void setSongMode(bool on) { songMode_.store(on); if (!on) setRecAuto(false); }
    bool songMode() const { return songMode_.load(); }
    void setSongPattern(int bar, int rack, int pat) {
        if (bar < 0 || bar >= kSongBars || rack < 0 || rack >= RACK_COUNT || pat < 0 || pat >= kPatterns) return;
        song_[bar][rack].store(static_cast<uint8_t>(pat));
    }
    int songPattern(int bar, int rack) const { return song_[std::min(kSongBars - 1, std::max(0, bar))][rack & 3].load(); }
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


    // ---- Song-Automation (REC im Song-Modus) ----
    /** REC scharf schalten (nur im Song-Modus). Beim Ausschalten und bei Stopp endet das Einstanzen. */
    void setRecAuto(bool on) {
        if (on && !songMode_.load()) on = false;
        if (on && !recAuto_.load()) touched_.clear();   // neuer Aufnahmedurchgang
        recAuto_.store(on);
        if (!on) for (auto& p : punch_) p.store(false);
    }
    bool recAuto() const { return recAuto_.load(); }
    /** Vom UI-Thread bei jeder Reglerbewegung: wird im Audio-Thread auf das 32tel-Raster gelegt. */
    void touch(uint32_t key, float v) {
        if (recAuto_.load(std::memory_order_relaxed)) {   // auch im Stand (Schrittbetrieb): merken, was in diesem Durchgang beruehrt wurde
            bool found = false;
            for (auto& t : touched_) if (t.first == key) { t.second = v; found = true; break; }
            if (!found && touched_.size() < 512) touched_.emplace_back(key, v);
        }
        if (!playing_.load(std::memory_order_relaxed)) return;
        const unsigned h = touchHead_.load(std::memory_order_relaxed);
        if (h - touchTail_.load(std::memory_order_acquire) >= kTouchQ) return;
        touchQ_[h % kTouchQ] = {0, key, v};
        touchHead_.store(h + 1, std::memory_order_release);
    }
    int autoCount() { std::lock_guard<std::mutex> lk(autoMx_); return static_cast<int>(auto_.size()); }
    bool autoAt(int i, int& pos, uint32_t& key, float& val) {
        std::lock_guard<std::mutex> lk(autoMx_);
        if (i < 0 || i >= static_cast<int>(auto_.size())) return false;
        pos = auto_[i].pos; key = auto_[i].key; val = auto_[i].val;
        return true;
    }
    /** Ereignis einfuegen (Laden); haelt die Liste nach Position sortiert. */
    void autoAdd(int pos, uint32_t key, float val) {
        std::lock_guard<std::mutex> lk(autoMx_);
        autoInsert(pos, key, val);
    }
    void autoClear() { std::lock_guard<std::mutex> lk(autoMx_); auto_.clear(); }

    /** 'Initialize Song from Pattern mode': Song leeren, in allen Takten die gewaehlten Pattern eintragen, am Anfang alle Reglerstellungen als Startzustand setzen. */
    void songInitFromPattern() {
        for (int b = 0; b < kSongBars; ++b) for (int r = 0; r < RACK_COUNT; ++r) song_[b][r].store(static_cast<uint8_t>(selPat_[r].load()));
        std::lock_guard<std::mutex> lk(autoMx_);
        auto_.clear();
        forEachControl([&](uint32_t key, float v) { autoInsert(0, key, v); });
    }
    /** 'Initialize Loop from Pattern mode': Takte im Loop (ohne Loop: -1) mit den Pattern und Reglern des Pattern-Modus fuellen; danach gilt wieder der vorherige Wert. */
    int loopInitFromPattern() {
        if (!loopOn_.load()) return -1;
        const int b0 = loopStart_.load(), b1 = std::min(kSongBars, b0 + loopLen_.load());
        const int p0 = b0 * kGridPerBar, p1 = b1 * kGridPerBar;
        for (int b = b0; b < b1; ++b) for (int r = 0; r < RACK_COUNT; ++r) song_[b][r].store(static_cast<uint8_t>(selPat_[r].load()));
        std::lock_guard<std::mutex> lk(autoMx_);
        forEachControl([&](uint32_t key, float v) { staticRange(key, v, p0, p1, b1 < kSongBars); });
        return b1 - b0;
    }
    /**
     * 'Copy touched controls to Loop/Song': nur bei aktivem REC. Alle in diesem Durchgang beruehrten Regler werden im Loop-Bereich
     * (ohne Loop: im ganzen Song) auf ihren zuletzt beruehrten Wert gesetzt, ebenso die beruehrten Pattern-Waehler. Nach dem Bereich
     * gilt wieder der Wert, der dort vorher wirksam war. Liefert die Zahl der Regler und Racks, -1 wenn REC nicht aktiv ist.
     */
    template <class F> void forEachControl(F f) {
        for (int i = 0; i < FX_COUNT; ++i) {
            if (i == FX_PCF_ON || i == FX_DIST_ON || i == FX_DLY_ON || i == FX_COMP_ON) continue;
            f(autoKey(AK_FX, 0, i), fx_.get(i));
        }
        for (int b = 0; b < 2; ++b) for (int i = 0; i < P303_COUNT; ++i) f(autoKey(AK_BASS, b, i), bass_[b].param(i));
        for (int m = 0; m < 2; ++m) for (int v = 0; v < D_COUNT; ++v) for (int i = 0; i < DP_COUNT; ++i) f(autoKey(AK_DRUM, m, (v << 4) | i), drumParam(m, v, i));
        for (int c = 0; c < CH_COUNT; ++c) {
            f(autoKey(AK_GAIN, c, 0), gain_[c].load());
            f(autoKey(AK_PAN, c, 0), pan_[c].load());
            f(autoKey(AK_DLYSEND, c, 0), delaySend_[c].load());
        }
        for (int v = 0; v < D_COUNT; ++v) f(autoKey(AK_ALT, 0, v), d808_.alt(v) ? 1.f : 0.f);
    }
    /** Regler 'key' im Bereich [p0,p1) auf festen Wert setzen; mit 'restore' gilt danach wieder der vorher wirksame Wert. autoMx_ gehalten. */
    void staticRange(uint32_t key, float val, int p0, int p1, bool restore) {
        float endVal = 0.f; bool haveEnd = false, evAtEnd = false;
        for (const AutoEv& e : auto_) { if (e.key != key) continue; if (e.pos <= p1) { endVal = e.val; haveEnd = true; } if (e.pos == p1) evAtEnd = true; }
        auto_.erase(std::remove_if(auto_.begin(), auto_.end(), [&](const AutoEv& e) { return e.key == key && e.pos >= p0 && e.pos < p1; }), auto_.end());
        autoInsert(p0, key, val);
        if (restore && !evAtEnd && haveEnd) autoInsert(p1, key, endVal);
    }
    int copyTouched() {
        if (!recAuto_.load()) return -1;
        const int b0 = loopOn_.load() ? loopStart_.load() : 0;
        const int b1 = loopOn_.load() ? std::min(kSongBars, b0 + loopLen_.load()) : songLen_.load();
        const int p0 = b0 * kGridPerBar, p1 = b1 * kGridPerBar;
        int n = 0;
        {
            std::lock_guard<std::mutex> lk(autoMx_);
            for (const auto& t : touched_) {
                staticRange(t.first, t.second, p0, p1, loopOn_.load() && b1 < kSongBars);
                ++n;
            }
        }
        for (int r = 0; r < RACK_COUNT; ++r)
            if (punch_[r].load()) { for (int b = b0; b < b1; ++b) song_[b][r].store(static_cast<uint8_t>(selPat_[r].load())); ++n; }
        return n;
    }

    // ---- Muster-Werkzeuge (Edit-Menue): wirken auf das gewaehlte Pattern des Racks, eine Stufe Rueckgaengig ----
    bool editShift(int rack, int dir) {
        if (!rackOk(rack)) return false;
        snapshot(rack);
        const int n = stepLen_[rack].load();
        if (rack < 2) {
            auto& a = bassSteps_[rack][selPat_[rack].load()];
            uint16_t v[kSteps];
            for (int i = 0; i < n; ++i) v[(i + (dir > 0 ? 1 : n - 1)) % n] = a[i].load();
            for (int i = 0; i < n; ++i) a[i].store(v[i]);
        } else {
            DrumPattern& d = pat_[rack - 2][selPat_[rack].load()];
            for (int k = 0; k <= D_COUNT; ++k) {
                std::atomic<uint16_t>& m = (k == D_COUNT) ? d.accent : d.steps[k];
                m.store(rotMask(m.load(), n, dir));
            }
        }
        return true;
    }
    bool editTranspose(int rack, int semis) {
        if (rack < 0 || rack > 1) return false;
        snapshot(rack);
        for (auto& st : bassSteps_[rack][selPat_[rack].load()]) {
            const uint16_t v = st.load();
            const int note = std::min(96, std::max(12, ((v >> 8) & 0x7F) + semis));
            st.store(static_cast<uint16_t>((v & 0xFF) | (note << 8)));
        }
        return true;
    }
    bool editRandom(int rack) {
        if (!rackOk(rack)) return false;
        snapshot(rack);
        const int n = stepLen_[rack].load();
        if (rack < 2) {
            auto& a = bassSteps_[rack][selPat_[rack].load()];
            int root = 36;
            for (int i = 0; i < kSteps; ++i) { const uint16_t v = a[i].load(); if (v & 1) { root = (v >> 8) & 0x7F; break; } }
            root = std::min(60, std::max(24, root)) / 12 * 12 + (root % 12);
            static const int sc[5] = {0, 3, 5, 7, 10};
            for (int i = 0; i < kSteps; ++i) {
                const bool gate = i < n && rnd01() < 0.62f;
                int note = root + sc[rndInt(5)] + (rnd01() < 0.2f ? 12 : 0);
                note = std::min(96, std::max(12, note));
                a[i].store(packStep(gate, gate && rnd01() < 0.22f, gate && rnd01() < 0.14f, note));
            }
        } else {
            DrumPattern& d = pat_[rack - 2][selPat_[rack].load()];
            for (int v = 0; v < D_COUNT; ++v) {
                uint16_t m = 0;
                for (int i = 0; i < n; ++i) if (rnd01() < drumProb(v, i)) m |= static_cast<uint16_t>(1u << i);
                d.steps[v].store(m);
            }
            uint16_t acc = 0;
            for (int i = 0; i < n; ++i) if (rnd01() < 0.2f) acc |= static_cast<uint16_t>(1u << i);
            d.accent.store(acc);
        }
        return true;
    }
    /** Alter: veraendert das vorhandene Muster nur leicht (einige Schritte). */
    bool editAlter(int rack) {
        if (!rackOk(rack)) return false;
        snapshot(rack);
        const int n = stepLen_[rack].load();
        const int changes = 2 + rndInt(3);
        if (rack < 2) {
            auto& a = bassSteps_[rack][selPat_[rack].load()];
            for (int c = 0; c < changes; ++c) {
                const int i = rndInt(n);
                uint16_t v = a[i].load();
                const float r = rnd01();
                if (r < 0.30f) v ^= 1;
                else if (r < 0.65f) {
                    static const int d[8] = {-12, -7, -5, -3, 3, 5, 7, 12};
                    const int note = std::min(96, std::max(12, static_cast<int>((v >> 8) & 0x7F) + d[rndInt(8)]));
                    v = static_cast<uint16_t>((v & 0xFF) | (note << 8));
                } else if (r < 0.85f) v ^= 2;
                else v ^= 4;
                a[i].store(v);
            }
        } else {
            DrumPattern& d = pat_[rack - 2][selPat_[rack].load()];
            for (int c = 0; c < changes; ++c) {
                const int i = rndInt(n), v = rndInt(D_COUNT + 1);
                std::atomic<uint16_t>& m = (v == D_COUNT) ? d.accent : d.steps[v];
                m.store(static_cast<uint16_t>(m.load() ^ (1u << i)));
            }
        }
        return true;
    }
    bool editCopy(int rack) {
        if (!rackOk(rack)) return false;
        clipValid_ = true; clipBass_ = rack < 2;
        readPattern(rack, clip_);
        return true;
    }
    bool editCut(int rack) {
        if (!editCopy(rack)) return false;
        snapshot(rack);
        clearPattern(rack);
        return true;
    }
    bool editPaste(int rack) {
        if (!rackOk(rack) || !clipValid_ || clipBass_ != (rack < 2)) return false;
        snapshot(rack);
        writePattern(rack, selPat_[rack].load(), clip_);
        return true;
    }
    bool editHasClip(int rack) const { return clipValid_ && clipBass_ == (rack >= 0 && rack < 2); }
    bool editUndo() {
        if (!snap_.valid) return false;
        writePattern(snap_.rack, snap_.pat, snap_.d);
        snap_.valid = false;
        return true;
    }
    bool editCanUndo() const { return snap_.valid; }
    void setEditSeed(uint32_t s) { rng_ = s ? s : 1u; }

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
        { const int tr = tapReq_.exchange(-1); if (tr >= 0 && playing_.load() && !songMode_.load()) applyTap(tr / 64, tr % 64); }
        for (int i = 0; i < frames; ++i) {
            if (startReq_.exchange(false)) {
                playing_.store(true);
                tick_ = 0;
                nextAt_ = static_cast<double>(pos_);
                slidePending_[0] = slidePending_[1] = false;
                for (auto& pa : pendAt_) pa = -1;
                for (int r = 0; r < RACK_COUNT; ++r) playPat_[r].store(selPat_[r].load());
            }
            if (stopReq_.exchange(false)) {
                playing_.store(false);
                setRecAuto(false);
                for (auto& pa : pendAt_) pa = -1;
                bass_[0].noteOff();
                bass_[1].noteOff();
                curStep_.store(-1);
                for (auto& c : curRack_) c.store(-1);
            }
            if (playing_.load(std::memory_order_relaxed)) {
                for (int rk = 0; rk < RACK_COUNT; ++rk)
                    if (pendAt_[rk] >= 0 && pos_ >= pendAt_[rk]) { const int64_t at = pendAt_[rk]; pendAt_[rk] = -1; triggerRack(rk, pendLocal_[rk], at, pendLen_[rk]); }
                while (static_cast<double>(pos_) >= nextAt_) fireStep();
                if (halfPending_ && static_cast<double>(pos_) >= halfAt_) { halfPending_ = false; processGrid(bar_ * kGridPerBar + (static_cast<int>(tick_ - 1) % 16) * 2 + 1, false); }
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
        discont_ = (tick_ == 0) || jr >= 0 || bar != bar_ + 1;
        bar_ = bar;
        songBar_.store(bar);
        if (ended) stopReq_.store(true);
        else if (recAuto_.load(std::memory_order_relaxed) && songMode_.load())
            for (int r = 0; r < RACK_COUNT; ++r)
                if (punch_[r].load(std::memory_order_relaxed)) song_[bar_][r].store(static_cast<uint8_t>(selPat_[r].load()));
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
        setVintage(false);
        for (auto& x : shufRack_) x.store(true);
        autoClear(); setRecAuto(false); snap_.valid = false;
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

    /** Einen Schritt eines Racks ausloesen; 'onset' ist der Zeitpunkt in Samples, 'len' die (Shuffle-)Laenge fuer das Gate. */
    void applyTap(int rack, int voice) {
        const double base = sr_ * 60.0 / (static_cast<double>(bpm_.load()) * 4.0);
        const bool nextStep = (nextAt_ - static_cast<double>(pos_)) < base * 0.5;   // naeher am kommenden Schritt als am gerade gespielten
        int64_t target = nextStep ? tick_ : tick_ - 1;
        if (target < 0) target = 0;
        const int local = static_cast<int>(target % stepLen_[rack].load());
        if (rack < 2) {
            auto& st = bassSteps_[rack][selPat_[rack].load()][local];
            st.store(static_cast<uint16_t>(st.load() | 1));
        } else {
            DrumPattern& d = pat_[rack - 2][selPat_[rack].load()];
            std::atomic<uint16_t>& m = (voice >= D_COUNT) ? d.accent : d.steps[voice];
            m.store(static_cast<uint16_t>(m.load() | (1u << local)));
            if (voice < D_COUNT && !nextStep) { if (rack == 2) d808_.trigger(voice, 0.72f); else d909_.trigger(voice, 0.72f); }
        }
    }
    void triggerRack(int r, int local, int64_t onset, double len) {
        if (r < 2) {
            const int b = r;
            const uint16_t v = bassSteps_[b][playPat_[b].load()][local].load();
            const bool gate = v & 1, acc = v & 2, slide = v & 4;
            const int note = (v >> 8) & 0x7F;
            if (gate) {
                bass_[b].noteOn(note, acc, slidePending_[b]);
                gateOffAt_[b] = slide ? -1 : onset + static_cast<int64_t>(len * 0.5);
            } else {
                bass_[b].noteOff();
                gateOffAt_[b] = -1;
            }
            slidePending_[b] = gate && slide;
        } else {
            const int m = r - 2;
            const DrumPattern& dp = pat_[m][playPat_[r].load()];
            const bool accent = (dp.accent.load() >> local) & 1;
            for (int d = 0; d < D_COUNT; ++d)
                if ((dp.steps[d].load() >> local) & 1) {
                    if (m == 0) d808_.trigger(d, accent ? accentLevel_.load() : 0.72f);
                    else d909_.trigger(d, accent ? accentLevel_.load() : 0.72f);
                }
        }
    }

    void fireStep() {
        const int64_t t = tick_;
        const int s16 = static_cast<int>(t % 16);
        curStep_.store(s16);
        fx_.setStep(t);
        if (stepLog) stepLog->push_back(static_cast<int64_t>(nextAt_ + 0.5 + ((t % 2) ? shuffle_.load() * sr_ * 60.0 / (static_cast<double>(bpm_.load()) * 4.0) : 0.0)));
        const bool ended = (s16 == 0) ? onBar() : false;
        if (!ended) processGrid(bar_ * kGridPerBar + s16 * 2, s16 == 0 && discont_);

        int local[RACK_COUNT];
        for (int r = 0; r < RACK_COUNT; ++r) {
            local[r] = static_cast<int>(t % stepLen_[r].load());
            curRack_[r].store(local[r]);
            if (songMode_.load()) {
                if (s16 == 0) {
                    const int sp = song_[bar_][r].load();
                    playPat_[r].store(sp);
                    if (!punch_[r].load()) selPat_[r].store(static_cast<int>(sp));   // Anzeige folgt dem Song (ausser bei REC mit Hand am Pattern-Wahler)
                }
            }
            else if (local[r] == 0) playPat_[r].store(selPat_[r].load());
        }
        if (localLog) localLog->push_back({local[0], local[1], local[2], local[3]});

        const double base = sr_ * 60.0 / (static_cast<double>(bpm_.load()) * 4.0);
        const double sh = shuffle_.load();
        const bool odd = (t % 2) != 0;
        const int64_t start = static_cast<int64_t>(nextAt_ + 0.5);
        if (!ended) {
            // Der Takt laeuft gerade; Racks mit Shuffle an setzen ihre ungeraden Schritte um sh*base spaeter
            for (int rk = 0; rk < RACK_COUNT; ++rk) {
                const bool swing = sh > 0.0 && shufRack_[rk].load(std::memory_order_relaxed);
                const double ln = swing ? (odd ? base * (1.0 - sh) : base * (1.0 + sh)) : base;
                if (swing && odd) { pendAt_[rk] = start + static_cast<int64_t>(sh * base + 0.5); pendLocal_[rk] = local[rk]; pendLen_[rk] = ln; }
                else triggerRack(rk, local[rk], start, ln);
            }
        }
        const double len = base;
        halfAt_ = nextAt_ + len * 0.5;
        halfPending_ = !ended;
        nextAt_ += len;
        ++tick_;
    }

    // ---- Automation: Audio-Thread ----
    static constexpr unsigned kTouchQ = 256;
    struct Touch { int pad; uint32_t key; float val; };
    struct Act { uint32_t key; int lastGrid; int64_t lastPos; bool used; };

    bool keyActive(uint32_t key) const {
        for (const Act& a : act_) if (a.used && a.key == key && pos_ - a.lastPos < static_cast<int64_t>(sr_ * 0.3)) return true;
        return false;
    }
    void autoInsert(int pos, uint32_t key, float val) {   // autoMx_ gehalten
        if (static_cast<int>(auto_.size()) >= kMaxAuto) return;
        auto it = std::upper_bound(auto_.begin(), auto_.end(), pos, [](int p, const AutoEv& e) { return p < e.pos; });
        auto_.insert(it, AutoEv{pos, key, val});
    }
    void applyAuto(uint32_t key, float v) {
        autoRev_.fetch_add(1, std::memory_order_relaxed);
        const int kind = static_cast<int>(key >> 16), a = static_cast<int>((key >> 8) & 255), b = static_cast<int>(key & 255);
        switch (kind) {
            case AK_FX: fx_.set(b, v); break;
            case AK_BASS: bass_[a & 1].setParam(b, v); break;
            case AK_DRUM: setDrumParam(a & 1, b >> 4, b & 15, v); break;
            case AK_GAIN: setGain(a, v); break;
            case AK_PAN: setPan(a, v); break;
            case AK_DLYSEND: setDelaySend(a, v); break;
            case AK_MUTE: setMute(a, v > 0.5f); break;
            case AK_ALT: setDrumAlt(b, v > 0.5f); break;
            default: break;
        }
    }
    void processGrid(int g, bool chase) {
        // Reglerbewegungen aus der Warteschlange: Zeitstempel fuer 'Hand am Regler', bei REC ins Raster schreiben
        const bool rec = recAuto_.load(std::memory_order_relaxed) && songMode_.load(std::memory_order_relaxed);
        for (Act& a : act_) if (a.used && pos_ - a.lastPos > static_cast<int64_t>(sr_ * 0.6)) a.used = false;
        unsigned t = touchTail_.load(std::memory_order_relaxed);
        const unsigned h = touchHead_.load(std::memory_order_acquire);
        if (t != h) {
            std::unique_lock<std::mutex> lk(autoMx_, std::try_to_lock);
            if (lk.owns_lock() || !rec) {
                for (; t != h; ++t) {
                    const Touch tc = touchQ_[t % kTouchQ];
                    Act* slot = nullptr;
                    for (Act& a : act_) if (a.used && a.key == tc.key) { slot = &a; break; }
                    const bool fresh = slot && pos_ - slot->lastPos < static_cast<int64_t>(sr_ * 0.3);
                    if (!slot) for (Act& a : act_) if (!a.used) { slot = &a; break; }
                    if (!slot) slot = &act_[0];
                    const int from = (fresh && slot->lastGrid < g) ? slot->lastGrid + 1 : g;
                    if (rec && lk.owns_lock()) {
                        auto_.erase(std::remove_if(auto_.begin(), auto_.end(), [&](const AutoEv& e) { return e.key == tc.key && e.pos >= from && e.pos <= g; }), auto_.end());
                        autoInsert(g, tc.key, tc.val);
                    }
                    slot->key = tc.key; slot->lastGrid = g; slot->lastPos = pos_; slot->used = true;
                }
                touchTail_.store(t, std::memory_order_release);
            }
        }
        if (!songMode_.load(std::memory_order_relaxed)) return;
        std::unique_lock<std::mutex> lk(autoMx_, std::try_to_lock);
        if (!lk.owns_lock() || auto_.empty()) return;
        if (chase) {
            // nach Sprung/Start: zuletzt gueltigen Wert jedes Reglers vor dieser Position setzen
            for (const AutoEv& e : auto_) { if (e.pos >= g) break; if (!keyActive(e.key)) applyAuto(e.key, e.val); }
        }
        auto lo = std::lower_bound(auto_.begin(), auto_.end(), g, [](const AutoEv& e, int p) { return e.pos < p; });
        for (; lo != auto_.end() && lo->pos == g; ++lo) if (!keyActive(lo->key)) applyAuto(lo->key, lo->val);
    }

    // ---- Muster-Werkzeuge: Hilfen ----
    struct PatData { uint16_t v[16]; uint16_t acc; };
    struct Snap { bool valid = false; int rack = 0, pat = 0; PatData d; };
    static bool rackOk(int r) { return r >= 0 && r < RACK_COUNT; }
    static uint16_t rotMask(uint16_t m, int n, int dir) {
        const uint16_t mask = static_cast<uint16_t>(n >= 16 ? 0xFFFFu : ((1u << n) - 1u));
        const uint16_t lo = m & mask, hi = m & static_cast<uint16_t>(~mask);
        const uint16_t r = dir > 0 ? static_cast<uint16_t>(((lo << 1) | (lo >> (n - 1))) & mask) : static_cast<uint16_t>(((lo >> 1) | (lo << (n - 1))) & mask);
        return static_cast<uint16_t>(hi | r);
    }
    uint32_t rndNext() { rng_ ^= rng_ << 13; rng_ ^= rng_ >> 17; rng_ ^= rng_ << 5; return rng_; }
    float rnd01() { return (rndNext() >> 8) * (1.f / 16777216.f); }
    int rndInt(int n) { return static_cast<int>(rndNext() % static_cast<uint32_t>(std::max(1, n))); }
    static float drumProb(int v, int i) {
        const bool beat = i % 4 == 0, off = i % 4 == 2;
        switch (v) {
            case D_BD: return beat ? 0.85f : 0.12f;
            case D_SD: return (i == 4 || i == 12) ? 0.85f : 0.08f;
            case D_CH: return i % 2 == 0 ? 0.85f : 0.25f;
            case D_OH: return off ? 0.3f : 0.03f;
            case D_CP: return i == 12 ? 0.3f : 0.04f;
            case D_CY: return i == 0 ? 0.15f : 0.02f;
            default: return 0.06f;
        }
    }
    void readPattern(int rack, PatData& d) const { readPatternAt(rack, selPat_[rack].load(), d); }
    void readPatternAt(int rack, int pat, PatData& d) const {
        if (rack < 2) { for (int i = 0; i < kSteps; ++i) d.v[i] = bassSteps_[rack][pat][i].load(); d.acc = 0; }
        else { const DrumPattern& p = pat_[rack - 2][pat]; for (int i = 0; i < D_COUNT; ++i) d.v[i] = p.steps[i].load(); for (int i = D_COUNT; i < 16; ++i) d.v[i] = 0; d.acc = p.accent.load(); }
    }
    void writePattern(int rack, int pat, const PatData& d) {
        if (rack < 2) { for (int i = 0; i < kSteps; ++i) bassSteps_[rack][pat][i].store(d.v[i]); }
        else { DrumPattern& p = pat_[rack - 2][pat]; for (int i = 0; i < D_COUNT; ++i) p.steps[i].store(d.v[i]); p.accent.store(d.acc); }
    }
    void snapshot(int rack) { snap_.valid = true; snap_.rack = rack; snap_.pat = selPat_[rack].load(); readPatternAt(rack, snap_.pat, snap_.d); }

    /** Kleines Startmuster der Engine (wird vom Konstruktor und von den Host-Tests benutzt; die App laedt beim Start den Demo-Song). */
    void loadStartPattern() {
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

    /** Demo-Song "Acid Techno" (138 BPM, A-Moll, 32 Takte): Intro, Aufbau, Hauptteil, Breakdown mit Filterfahrt, zweiter Hauptteil, Outro.
     *  Bass A = Acid-Linie (Saege), Bass B = rollender Unterbass (Rechteck), Drum 1 (808) = Hats/Clap/Percussion, Drum 2 (909) = Kick, Open Hat, Fills.
     *  Song-Modus mit Automation (Cutoff, Resonanz, Delay-Send, Claves-Umschalter). */
    void loadDemo() {
        constexpr int E = 31;   // leeres Pattern (Pause im Song)
        auto bassPat = [&](int bass, int pat, const int (&n)[16]) {
            // n: 0 = Pause; sonst Note, +1000 = Accent, +2000 = Slide, +3000 = beides
            for (int s = 0; s < kSteps; ++s) {
                const int v = n[s];
                const int note = v % 1000;
                const bool acc = (v / 1000) & 1, sl = (v / 1000) & 2;
                setPatBass(bass, pat, s, packStep(v != 0, acc, sl, v ? note : 36));
            }
        };
        // Bass A: Acid-Linien (A1 = 33, C2 = 36, D2 = 38, E2 = 40, G2 = 43, A2 = 45, C3 = 48, D3 = 50, E3 = 52)
        bassPat(0, 0, {1033, 33, 45, 0, 1033, 2036, 33, 0, 1040, 40, 2043, 33, 1033, 2045, 43, 2040});
        bassPat(0, 1, {1033, 33, 33, 36, 1033, 2045, 43, 33, 1033, 40, 2040, 1043, 33, 33, 3048, 2045});
        bassPat(0, 2, {1033, 0, 0, 33, 0, 0, 33, 0, 0, 0, 2036, 0, 1040, 0, 0, 0});
        bassPat(0, 3, {1045, 45, 2048, 0, 1050, 2048, 45, 0, 1052, 52, 2050, 48, 1045, 2043, 45, 0});
        // Bass B: rollender Unterbass auf den Zwischenschlaegen und eine hoehere Stimme
        bassPat(1, 0, {0, 0, 33, 0, 0, 0, 33, 0, 0, 0, 33, 0, 0, 0, 1033, 33});
        bassPat(1, 1, {0, 0, 1057, 0, 0, 57, 55, 0, 0, 0, 1060, 0, 0, 57, 55, 0});
        // Drum 1 (808): Hats, Clap, Rim, Cowbell, Toms
        auto dr = [&](int m, int pat, int voice, int mask) { setPatDrum(m, pat, voice, mask); };
        dr(0, 0, D_CH, 0x4444);                                              // Intro: Hat auf den Zwischenschlaegen
        dr(0, 1, D_CH, 0xAAAA); dr(0, 1, D_CP, 0x1010); dr(0, 1, D_RS, 0x8080); dr(0, 1, D_CB, 0x0800); dr(0, 1, D_COUNT, 0x4444);   // Hauptteil
        dr(0, 2, D_CP, 0x1000); dr(0, 2, D_RS, 0x4040); dr(0, 2, D_CH, 0x0404);                                                       // Breakdown
        dr(0, 3, D_CH, 0xAAAA); dr(0, 3, D_LT, 0x0300); dr(0, 3, D_MT, 0x0C00); dr(0, 3, D_HT, 0x3000); dr(0, 3, D_CP, 0xC000);       // Fill
        // Drum 2 (909): Kick, Open Hat, Snare-Wirbel
        dr(1, 0, D_BD, 0x1111);                                              // Intro: nur Kick
        dr(1, 1, D_BD, 0x1111); dr(1, 1, D_OH, 0x4444); dr(1, 1, D_COUNT, 0x0101);                                                  // Hauptteil
        dr(1, 2, D_OH, 0x0404); dr(1, 2, D_CY, 0x0001);                      // Breakdown ohne Kick
        dr(1, 3, D_BD, 0x5111); dr(1, 3, D_SD, 0xF000); dr(1, 3, D_OH, 0x0444); dr(1, 3, D_COUNT, 0x8001);                          // Fill

        // Klang: Bass A scharf mit viel Resonanz, Bass B dumpf und kurz
        const float a303[P303_COUNT] = {0.30f, 0.65f, 0.75f, 0.35f, 0.8f, 0.f, 0.5f, 0.8f};
        const float b303[P303_COUNT] = {0.30f, 0.45f, 0.40f, 0.20f, 0.5f, 1.f, 0.5f, 0.6f};
        for (int i = 0; i < P303_COUNT; ++i) { bass_[0].setParam(i, a303[i]); bass_[1].setParam(i, b303[i]); }
        // Drums: Level, Tune, Decay
        d909_.setParam(D_BD, DP_LEVEL, 0.95f); d909_.setParam(D_BD, DP_TUNE, 0.42f); d909_.setParam(D_BD, DP_DECAY, 0.55f); d909_.setParam(D_BD, DP_ATT, 0.65f);
        d909_.setParam(D_OH, DP_LEVEL, 0.6f); d909_.setParam(D_OH, DP_DECAY, 0.35f);
        d909_.setParam(D_SD, DP_LEVEL, 0.65f); d909_.setParam(D_CY, DP_LEVEL, 0.55f);
        d808_.setParam(D_CH, DP_LEVEL, 0.5f); d808_.setParam(D_CP, DP_LEVEL, 0.75f); d808_.setParam(D_RS, DP_LEVEL, 0.55f);
        d808_.setParam(D_CB, DP_LEVEL, 0.4f); d808_.setParam(D_LT, DP_LEVEL, 0.65f); d808_.setParam(D_MT, DP_LEVEL, 0.65f); d808_.setParam(D_HT, DP_LEVEL, 0.65f);
        gain_[0].store(0.72f); gain_[1].store(0.65f); gain_[2].store(0.75f); gain_[3].store(0.76f);
        distSend_[0].store(true); pcfSend_[0].store(false);
        fx_.set(FX_DIST_ON, 1.f); fx_.set(FX_DIST_DRIVE, 0.45f); fx_.set(FX_DIST_SHAPE, 0.3f); fx_.set(FX_DIST_MIX, 0.4f);
        fx_.set(FX_DLY_ON, 1.f); fx_.set(FX_DLY_TIME, 5.f / 31.f); fx_.set(FX_DLY_FB, 0.4f); fx_.set(FX_DLY_MIX, 0.35f);
        delaySend_[0].store(0.12f);

        // Song: Takt -> Pattern je Rack (Bass A, Bass B, Drum 1, Drum 2)
        auto rows = [&](int from, int to, int a, int b, int d1, int d2) {
            for (int bar = from; bar <= to; ++bar) { setSongPattern(bar, 0, a); setSongPattern(bar, 1, b); setSongPattern(bar, 2, d1); setSongPattern(bar, 3, d2); }
        };
        rows(0, 1, E, E, 0, 0);       // Intro: Kick und Hat
        rows(2, 3, 2, E, 0, 0);       // Acid kommt sparsam dazu
        rows(4, 7, 0, E, 1, 1);       // Hauptteil 1: volle Drums und Acid-Linie
        rows(8, 11, 0, 0, 1, 1);      // Unterbass setzt ein
        rows(12, 13, 1, 0, 1, 1);     // Variation
        rows(14, 14, 1, 1, 1, 1);
        rows(15, 15, 1, 1, 3, 3);     // Fill
        rows(16, 19, 2, E, 2, 2);     // Breakdown ohne Kick
        rows(20, 21, 0, E, 0, 0);     // Aufbau
        rows(22, 22, 0, 0, 0, 1);
        rows(23, 23, 0, 0, 3, 3);     // Fill
        rows(24, 26, 3, 1, 1, 1);     // Hauptteil 2: Acid eine Oktave hoeher
        rows(27, 27, 3, 1, 3, 3);     // Fill
        rows(28, 29, 1, 0, 1, 1);
        rows(30, 31, 2, E, 0, 0);     // Outro
        songLen_.store(32);
        songMode_.store(true);
        selPat_[0].store(0); selPat_[1].store(0); selPat_[2].store(1); selPat_[3].store(1);
        playPat_[0].store(0); playPat_[1].store(0); playPat_[2].store(1); playPat_[3].store(1);
        bpm_.store(138.f);

        // Automation (Position = Takt * 32 + Raster): Anfangswerte, weiche Filterfahrten (alle 8 Raster = Viertel-Takt), Delay, Umschalter
        auto ev = [&](int bar, int sub, uint32_t key, float v) { autoInsert(bar * kGridPerBar + sub, key, v); };
        auto ramp = [&](int bar0, int bar1, float v0, float v1, uint32_t key) {   // linear von Takt bar0 bis Takt bar1 (Anfang)
            const int n = (bar1 - bar0) * 4;
            for (int i = 0; i <= n; ++i) ev(bar0 + i / 4, (i % 4) * 8, key, v0 + (v1 - v0) * i / float(n));
        };
        const uint32_t kCut = autoKey(AK_BASS, 0, P303_CUTOFF), kRes = autoKey(AK_BASS, 0, P303_RESO);
        const uint32_t kDlyA = autoKey(AK_DLYSEND, 0, 0), kDly808 = autoKey(AK_DLYSEND, 2, 0), kAlt = autoKey(AK_ALT, 0, D_RS);
        ev(0, 0, kRes, 0.65f); ev(0, 0, kDlyA, 0.12f); ev(0, 0, kDly808, 0.f); ev(0, 0, kAlt, 0.f);
        ramp(0, 4, 0.30f, 0.40f, kCut);            // Intro: Cutoff oeffnet leicht
        ramp(4, 12, 0.35f, 0.62f, kCut);           // Aufbau Hauptteil 1
        ramp(12, 16, 0.48f, 0.82f, kCut);          // Variation steigert sich bis zum Fill
        ev(15, 0, kDly808, 0.45f); ev(16, 0, kDly808, 0.f);   // Fill mit Echo
        ev(16, 0, kDlyA, 0.5f);                    // Breakdown: viel Echo
        ramp(16, 20, 0.20f, 0.42f, kCut);          // Breakdown: dunkel, oeffnet langsam
        ev(20, 0, kDlyA, 0.25f);
        ramp(20, 24, 0.40f, 0.95f, kCut);          // Aufbau: Filterfahrt nach oben
        ramp(20, 24, 0.65f, 0.88f, kRes);          // und Resonanz zieht an
        ev(23, 0, kDly808, 0.45f); ev(24, 0, kDly808, 0.f);
        ev(24, 0, kCut, 0.62f); ev(24, 0, kRes, 0.65f); ev(24, 0, kDlyA, 0.12f); ev(24, 0, kAlt, 1.f);   // Hauptteil 2: Claves statt Rim
        ramp(24, 28, 0.62f, 0.85f, kCut);
        ramp(28, 30, 0.85f, 0.55f, kCut);
        ramp(30, 32, 0.40f, 0.20f, kCut); ev(30, 0, kDlyA, 0.45f); ev(30, 0, kAlt, 0.f);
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
    std::atomic<bool> shufRack_[RACK_COUNT] = {true, true, true, true};
    int64_t pendAt_[RACK_COUNT] = {-1, -1, -1, -1};
    int pendLocal_[RACK_COUNT] = {};
    double pendLen_[RACK_COUNT] = {};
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
    // Automation
    std::mutex autoMx_;
    std::vector<AutoEv> auto_;
    Touch touchQ_[kTouchQ] = {};
    std::atomic<unsigned> touchHead_{0}, touchTail_{0};
    std::atomic<bool> recAuto_{false};
    std::atomic<int> tapReq_{-1};
    std::vector<std::pair<uint32_t, float>> touched_;   // nur UI-Thread
    std::atomic<bool> punch_[RACK_COUNT] = {};
    std::atomic<uint32_t> autoRev_{0};
    Act act_[8] = {};
    double halfAt_ = 0.0;
    bool halfPending_ = false, discont_ = false;
    // Muster-Werkzeuge
    Snap snap_;
    PatData clip_ = {};
    bool clipValid_ = false, clipBass_ = true;
    uint32_t rng_ = 2463534242u;
};

}  // namespace rh
