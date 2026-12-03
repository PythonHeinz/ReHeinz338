// ReHeinz338 - Effekte
// Pro Kanal einschaltbar (Insert): PCF (musterkontrollierter Filter), Distortion, Kompressor.
// Delay als Send mit Rueckweg, Master-Kompressor und Master-Lautstaerke am Ende.
// Jeder Kanal hat eigenen Filter-/Kompressorzustand, die Einstellwerte sind gemeinsam.
#pragma once
#include <atomic>
#include <cstdint>
#include <cmath>
#include <string>
#include <vector>

#include "dsp.h"
#include "pcfpatterns.h"

namespace rh {

enum FxParam {
    FX_PCF_ON = 0, FX_PCF_FREQ, FX_PCF_RESO, FX_PCF_DEPTH, FX_PCF_DECAY,   // DECAY: Abklingzeit der Huellkurve (frueher MIX, jetzt wie im Original ohne Mischung)
    FX_DIST_ON, FX_DIST_DRIVE, FX_DIST_SHAPE, FX_DIST_MIX,
    FX_DLY_ON, FX_DLY_TIME, FX_DLY_FB, FX_DLY_MIX,
    FX_COMP_ON, FX_COMP_THR, FX_COMP_RATIO, FX_COMP_MAKEUP,
    FX_MASTER,
    FX_PCF_MODE,     // 0 = Tiefpass, 1 = Bandpass
    FX_PCF_PATTERN,  // 0..1 -> Index 0..53 (Nummer 0-45, 47-54 laut Handbuch)
    FX_DLY_MODE,     // 0 = Schritte, 1 = Triolen (2/3 der Zeit)
    FX_DLY_PAN,      // Lage des Echos (0.5 = Mitte)
    FX_COUNT
};

constexpr int kFxChannels = 5;  // 4 Kanaele + Master (Index 4)

class EffectsRack {
public:
    void init(float sampleRate) {
        sr_ = sampleRate;
        atk_ = std::exp(-1.f / (0.005f * sr_));
        rel_ = std::exp(-1.f / (0.12f * sr_));
        delayLen_ = static_cast<int>(sr_ * 8.0f);   // 32 Schritte bis herab zu etwa 60 bpm, darunter wird die Laenge begrenzt
        dl_.assign(delayLen_, 0.f);
        dr_.assign(delayLen_, 0.f);
        resetParams();
    }

    /** Alle Effekt-Parameter und PCF-Muster auf Werkseinstellung. */
    void resetParams() {
        const float def[FX_COUNT] = {
            0.f, 0.5f, 0.4f, 0.5f, 0.4f,      // PCF aus
            0.f, 0.55f, 0.3f, 0.7f,           // Distortion aus
            0.f, 0.15f, 0.35f, 0.5f,          // Delay aus (Zeit 4 Schritte)
            1.f, 0.55f, 0.35f, 0.3f,          // Master-Kompressor an, mild
            0.85f,
            0.f, 0.f, 0.f, 0.5f};
        for (int i = 0; i < FX_COUNT; ++i) p_[i].store(def[i]);
        pcfEnv_ = 0.f; pcfLast_ = -1; sinceStep_ = 0.f; stepIdx_ = 0;
    }

    void set(int id, float v) {
        if (id < 0 || id >= FX_COUNT) return;
        p_[id].store(std::min(1.f, std::max(0.f, v)), std::memory_order_relaxed);
    }
    float get(int id) const { return p_[id].load(std::memory_order_relaxed); }

    int pcfPattern() const { return std::min(kPcfPatterns - 1, static_cast<int>(get(FX_PCF_PATTERN) * (kPcfPatterns - 1) + 0.5f)); }
    void setPcfPattern(int i) { set(FX_PCF_PATTERN, std::min(kPcfPatterns - 1, std::max(0, i)) / float(kPcfPatterns - 1)); }
    /** Nummer des Musters laut Handbuch (0-45, 47-54). */
    int pcfNumber() const { return pcfPatterns()[pcfPattern()].number; }
    static constexpr int kDelayMaxSteps = 32;
    int delaySteps() const { return 1 + static_cast<int>(get(FX_DLY_TIME) * (kDelayMaxSteps - 1) + 0.5f); }

    // ---- Audio-Thread ----
    void setTempo(float bpm) { stepSamples_ = sr_ * 60.f / (bpm * 4.f); }
    /** Pro 16tel-Schritt des Sequencers aufgerufen; 'tick' zaehlt ab Start des Abspielens. */
    void setStep(int64_t tick) { stepIdx_ = tick; sinceStep_ = 0.f; }

    float meterL() const { return meterL_.load(std::memory_order_relaxed); }
    float meterR() const { return meterR_.load(std::memory_order_relaxed); }
    // Pegelabsenkung aller aktiven Kompressoren in dB (positiv), Spitzenwert mit Abfall
    float gainReduction() const { return gr_.load(std::memory_order_relaxed); }

    // einmal pro Sample: PCF-Hüllkurve und Koeffizienten
    void tick() {
        if (get(FX_PCF_ON) <= 0.5f) { sinceStep_ += 1.f; return; }
        // Position im Muster in Sechzehnteln, Schritt = 32tel, 16tel oder 8tel je Muster
        const PcfPat& pt = pcfPatterns()[pcfPattern()];
        const int len = static_cast<int>(std::char_traits<char>::length(pt.v));
        const float frac = std::min(0.999f, sinceStep_ / std::max(1.f, stepSamples_));
        const float unit = pt.res == 0 ? 0.5f : (pt.res == 2 ? 2.f : 1.f);
        const int idx = static_cast<int>((static_cast<float>(stepIdx_) + frac) / unit) % len;
        const int key = pcfPattern() * 64 + idx;
        if (key != pcfLast_) {
            pcfLast_ = key;
            const int d = pt.v[idx] - '0';
            if (d > 0) pcfEnv_ = d / 9.f;   // Neustart der Huellkurve mit der Anschlagstaerke
        }
        sinceStep_ += 1.f;
        const float dec = 0.03f * std::exp2(get(FX_PCF_DECAY) * 7.f);   // 30 ms ... 3,8 s
        pcfEnv_ *= std::exp(-1.f / (sr_ * dec));
        const float target = 90.f * std::exp2(get(FX_PCF_FREQ) * 6.f + pcfEnv_ * get(FX_PCF_DEPTH) * 6.5f);
        fc_ += (target - fc_) * 0.004f;
        const float fcl = std::min(std::max(fc_, 40.f), sr_ * 0.4f);
        const float g = std::tan(kPi * fcl / sr_);
        const float k = 2.f - 1.9f * get(FX_PCF_RESO);
        a1_ = 1.f / (1.f + g * (g + k));
        a2_ = g * a1_;
        a3_ = g * a2_;
        pcfK_ = k;
    }

    void pcf(int ch, float& l, float& r) {
        if (get(FX_PCF_ON) <= 0.5f) return;
        const bool bp = get(FX_PCF_MODE) > 0.5f;
        l = svf(l, ch, 0, bp);
        r = svf(r, ch, 1, bp);
    }

    void dist(int ch, float& l, float& r) {
        if (get(FX_DIST_ON) <= 0.5f) return;
        const float dv = get(FX_DIST_DRIVE);
        const float drive = 1.f + dv * dv * 45.f;
        const float sh = get(FX_DIST_SHAPE);
        const float norm = 1.f / std::sqrt(drive * 0.12f + 1.f);
        const float mix = get(FX_DIST_MIX);
        const float wl = shape(l * drive, sh) * norm, wr = shape(r * drive, sh) * norm;
        toneL_[ch] += 0.45f * (wl - toneL_[ch]);
        toneR_[ch] += 0.45f * (wr - toneR_[ch]);
        l = l + (toneL_[ch] - l) * mix;
        r = r + (toneR_[ch] - r) * mix;
    }

    // Kompressor eines Kanals (ch 0..3) oder des Masters (ch 4); FX_COMP_ON ist der Bypass der ganzen Einheit.
    // Welcher Kanal ihn nutzt, entscheidet die Engine (nur einer zur Zeit, oder der Master).
    void comp(int ch, float& l, float& r) {
        if (get(FX_COMP_ON) <= 0.5f) return;
        const float thrDb = -36.f + get(FX_COMP_THR) * 36.f;
        const float ratio = 1.f + get(FX_COMP_RATIO) * 9.f;
        const float peak = std::max(std::fabs(l), std::fabs(r));
        float& env = env_[ch];
        env = peak + (env - peak) * (peak > env ? atk_ : rel_);
        const float db = 20.f * std::log10(std::max(env, 1e-5f));
        float gr = 0.f;
        if (db > thrDb) gr = (thrDb - db) * (1.f - 1.f / ratio);
        const float makeup = get(FX_COMP_MAKEUP) * 12.f * (1.f - 1.f / ratio);
        const float gain = std::pow(10.f, (gr + makeup) / 20.f);
        l *= gain;
        r *= gain;
        grPeak_ = std::max(grPeak_, -gr);
    }

    // Delay: Eingang = Summe der Sends, Rueckgabe = Echo (mit Pegel und Lage)
    void delay(float inL, float inR, float& outL, float& outR) {
        outL = outR = 0.f;
        if (get(FX_DLY_ON) <= 0.5f) {
            dl_[wp_] = 0.f;
            dr_[wp_] = 0.f;
            wp_ = (wp_ + 1) % delayLen_;
            return;
        }
        float len = stepSamples_ * static_cast<float>(delaySteps());
        if (get(FX_DLY_MODE) > 0.5f) len *= 2.f / 3.f;
        const int n = std::min(std::max(static_cast<int>(len), 64), delayLen_ - 1);
        const int rp = (wp_ - n + delayLen_) % delayLen_;
        const float yl = dl_[rp], yr = dr_[rp];
        const float fb = get(FX_DLY_FB) * 0.85f;
        fbL_ += 0.35f * (yr - fbL_);  // Ping-Pong, Rueckkopplung leicht abdunkeln
        fbR_ += 0.35f * (yl - fbR_);
        dl_[wp_] = inL + fbL_ * fb;
        dr_[wp_] = inR + fbR_ * fb;
        wp_ = (wp_ + 1) % delayLen_;
        const float mix = get(FX_DLY_MIX) * 2.f;  // 0.5 = Einheit
        const float pan = get(FX_DLY_PAN);
        outL = yl * mix * std::min(1.f, 2.f * (1.f - pan));
        outR = yr * mix * std::min(1.f, 2.f * pan);
    }

    // Master: Kompressor, Lautstaerke, weiche Begrenzung, Pegelanzeige
    void master(float& l, float& r, bool compOn) {
        if (compOn) comp(4, l, r);
        const float m = get(FX_MASTER) * 1.15f;
        l = fastTanh(l * m);
        r = fastTanh(r * m);
        mL_ = std::max(std::fabs(l), mL_ * 0.9998f);
        mR_ = std::max(std::fabs(r), mR_ * 0.9998f);
        if (++meterCnt_ >= 512) {
            meterCnt_ = 0;
            meterL_.store(mL_, std::memory_order_relaxed);
            meterR_.store(mR_, std::memory_order_relaxed);
            gr_.store(grPeak_, std::memory_order_relaxed);
            grPeak_ *= 0.6f;
        }
    }

private:
    static float shape(float y, float sh) {
        const float soft = fastTanh(y);
        const float hard = std::min(1.f, std::max(-1.f, y));
        if (sh < 0.5f) {
            const float t = sh * 2.f;
            return soft + (hard - soft) * t;
        }
        const float t = (sh - 0.5f) * 2.f;
        const float fold = std::sin(std::min(std::max(y, -6.f), 6.f) * 1.1f);
        return hard + (fold - hard) * t;
    }
    // TPT-Zustandsfilter: Tiefpass (v2) oder Bandpass (v1)
    float svf(float in, int ch, int side, bool bp) {
        float& ic1 = ic1_[ch][side];
        float& ic2 = ic2_[ch][side];
        const float v3 = in - ic2;
        const float v1 = a1_ * ic1 + a2_ * v3;
        const float v2 = ic2 + a2_ * ic1 + a3_ * v3;
        ic1 = 2.f * v1 - ic1;
        ic2 = 2.f * v2 - ic2;
        return bp ? v1 * pcfK_ : v2;
    }

    float sr_ = 48000.f;
    std::atomic<float> p_[FX_COUNT];
    float pcfEnv_ = 0.f;
    int pcfLast_ = -1;
    float sinceStep_ = 0.f;
    int64_t stepIdx_ = 0;
    std::atomic<float> meterL_{0.f}, meterR_{0.f}, gr_{0.f};
    float stepSamples_ = 6000.f;
    int step_ = 0;
    float fc_ = 1000.f, a1_ = 0, a2_ = 0, a3_ = 0, pcfK_ = 1.f;
    float ic1_[kFxChannels][2] = {}, ic2_[kFxChannels][2] = {};
    float toneL_[kFxChannels] = {}, toneR_[kFxChannels] = {};
    float env_[kFxChannels] = {};
    std::vector<float> dl_, dr_;
    int delayLen_ = 384000, wp_ = 0;
    float fbL_ = 0, fbR_ = 0;
    float atk_ = 0.99f, rel_ = 0.999f;
    float mL_ = 0, mR_ = 0, grPeak_ = 0;
    int meterCnt_ = 0;
};

}  // namespace rh
