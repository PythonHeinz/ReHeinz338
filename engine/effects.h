// ReHeinz338 - Effektkette: PCF (musterkontrollierter Filter) -> Distortion -> Stereo-Delay -> Kompressor -> Master
#pragma once
#include <atomic>
#include <vector>

#include "dsp.h"

namespace rh {

enum FxParam {
    FX_PCF_ON = 0, FX_PCF_FREQ, FX_PCF_RESO, FX_PCF_DEPTH, FX_PCF_MIX,
    FX_DIST_ON, FX_DIST_DRIVE, FX_DIST_TONE, FX_DIST_MIX,
    FX_DLY_ON, FX_DLY_TIME, FX_DLY_FB, FX_DLY_MIX,
    FX_COMP_ON, FX_COMP_THR, FX_COMP_RATIO, FX_COMP_MAKEUP,
    FX_MASTER, FX_COUNT
};

class EffectsRack {
public:
    void init(float sampleRate) {
        sr_ = sampleRate;
        atk_ = std::exp(-1.f / (0.005f * sr_));
        rel_ = std::exp(-1.f / (0.12f * sr_));
        delayLen_ = static_cast<int>(sr_ * 2.0f);
        dl_.assign(delayLen_, 0.f);
        dr_.assign(delayLen_, 0.f);
        const float def[FX_COUNT] = {
            0.f, 0.5f, 0.4f, 0.5f, 0.6f,      // PCF aus
            0.f, 0.55f, 0.7f, 0.7f,           // Distortion aus
            0.f, 0.5f, 0.35f, 0.25f,          // Delay aus
            1.f, 0.55f, 0.35f, 0.3f,          // Kompressor an, mild
            0.85f};
        for (int i = 0; i < FX_COUNT; ++i) p_[i].store(def[i]);
        for (int s = 0; s < 16; ++s) pcf_[s].store((s % 4 == 0) ? 0.9f : ((s % 2 == 0) ? 0.5f : 0.2f));
    }

    void set(int id, float v) {
        if (id < 0 || id >= FX_COUNT) return;
        p_[id].store(std::min(1.f, std::max(0.f, v)), std::memory_order_relaxed);
    }
    float get(int id) const { return p_[id].load(std::memory_order_relaxed); }
    void setPcfStep(int s, float v) {
        if (s >= 0 && s < 16) pcf_[s].store(std::min(1.f, std::max(0.f, v)));
    }
    float pcfStep(int s) const { return pcf_[s].load(); }

    // Audio-Thread: vor jedem Block bzw. bei jedem Schritt
    void setTempo(float bpm) { stepSamples_ = sr_ * 60.f / (bpm * 4.f); }
    void setStep(int s) { step_ = s; }

    float meterL() const { return meterL_.load(std::memory_order_relaxed); }
    float meterR() const { return meterR_.load(std::memory_order_relaxed); }

    // PCF: wird vom Engine nur mit den Kanaelen gespeist, deren PCF-Send an ist
    void pcf(float& l, float& r) {
        // ---- PCF: Tiefpass, Grenzfrequenz folgt dem Schrittmuster ----
        if (get(FX_PCF_ON) > 0.5f) {
            const float sv = pcf_[step_ & 15].load(std::memory_order_relaxed);
            const float target = 90.f * std::exp2(get(FX_PCF_FREQ) * 6.f + (sv - 0.5f) * get(FX_PCF_DEPTH) * 8.f);
            fc_ += (target - fc_) * 0.002f;
            const float fcl = std::min(std::max(fc_, 40.f), sr_ * 0.4f);
            const float g = std::tan(kPi * fcl / sr_);
            const float k = 2.f - 1.9f * get(FX_PCF_RESO);
            const float a1 = 1.f / (1.f + g * (g + k)), a2 = g * a1, a3 = g * a2;
            const float mix = get(FX_PCF_MIX);
            l = l + (svf(l, a1, a2, a3, ic1_[0], ic2_[0]) - l) * mix;
            r = r + (svf(r, a1, a2, a3, ic1_[1], ic2_[1]) - r) * mix;
        }
    }

    void process(float& l, float& r) {
        // ---- Distortion ----
        if (get(FX_DIST_ON) > 0.5f) {
            const float dv = get(FX_DIST_DRIVE);
            const float drive = 1.f + dv * dv * 45.f;
            const float mix = get(FX_DIST_MIX);
            const float tone = 0.05f + get(FX_DIST_TONE) * 0.6f;
            const float dl = fastTanh(l * drive) / std::sqrt(drive * 0.12f + 1.f);
            const float dr = fastTanh(r * drive) / std::sqrt(drive * 0.12f + 1.f);
            toneL_ += tone * (dl - toneL_);
            toneR_ += tone * (dr - toneR_);
            l = l + (toneL_ - l) * mix;
            r = r + (toneR_ - r) * mix;
        }
        // ---- Stereo-Delay (Ping-Pong, tempo-synchron) ----
        if (get(FX_DLY_ON) > 0.5f) {
            static const float mult[6] = {0.75f, 1.f, 1.5f, 2.f, 3.f, 4.f};  // in 16tel-Schritten
            const int idx = std::min(5, static_cast<int>(get(FX_DLY_TIME) * 6.f));
            int len = static_cast<int>(stepSamples_ * mult[idx]);
            len = std::min(std::max(len, 64), delayLen_ - 1);
            const int rp = (wp_ - len + delayLen_) % delayLen_;
            const float yl = dl_[rp], yr = dr_[rp];
            const float fb = get(FX_DLY_FB) * 0.85f;
            fbL_ += 0.35f * (yr - fbL_);  // Rueckkopplung leicht abdunkeln
            fbR_ += 0.35f * (yl - fbR_);
            dl_[wp_] = l + fbL_ * fb;
            dr_[wp_] = r + fbR_ * fb;
            wp_ = (wp_ + 1) % delayLen_;
            const float mix = get(FX_DLY_MIX);
            l += yl * mix;
            r += yr * mix;
        }
        // ---- Kompressor ----
        if (get(FX_COMP_ON) > 0.5f) {
            const float thrDb = -36.f + get(FX_COMP_THR) * 36.f;
            const float ratio = 1.f + get(FX_COMP_RATIO) * 9.f;
            const float peak = std::max(std::fabs(l), std::fabs(r));
            const float coef = peak > env_ ? atk_ : rel_;
            env_ = peak + (env_ - peak) * coef;
            const float db = 20.f * std::log10(std::max(env_, 1e-5f));
            float gr = 0.f;
            if (db > thrDb) gr = (thrDb - db) * (1.f - 1.f / ratio);
            const float makeup = get(FX_COMP_MAKEUP) * 12.f * (1.f - 1.f / ratio) + 0.f;
            const float gain = std::pow(10.f, (gr + makeup) / 20.f);
            l *= gain;
            r *= gain;
        }
        // ---- Master + weiche Begrenzung ----
        const float m = get(FX_MASTER) * 1.15f;
        l = fastTanh(l * m);
        r = fastTanh(r * m);
        // Pegelanzeige (Spitze mit Abfall)
        const float al = std::fabs(l), ar = std::fabs(r);
        mL_ = std::max(al, mL_ * 0.9998f);
        mR_ = std::max(ar, mR_ * 0.9998f);
        if (++meterCnt_ >= 512) {
            meterCnt_ = 0;
            meterL_.store(mL_, std::memory_order_relaxed);
            meterR_.store(mR_, std::memory_order_relaxed);
        }
    }

private:
    static float svf(float in, float a1, float a2, float a3, float& ic1, float& ic2) {
        const float v3 = in - ic2;
        const float v1 = a1 * ic1 + a2 * v3;
        const float v2 = ic2 + a2 * ic1 + a3 * v3;
        ic1 = 2.f * v1 - ic1;
        ic2 = 2.f * v2 - ic2;
        return v2;
    }

    float sr_ = 48000.f;
    std::atomic<float> p_[FX_COUNT];
    std::atomic<float> pcf_[16];
    std::atomic<float> meterL_{0.f}, meterR_{0.f};
    float stepSamples_ = 6000.f;
    int step_ = 0;
    float fc_ = 1000.f, ic1_[2] = {0, 0}, ic2_[2] = {0, 0};
    float toneL_ = 0, toneR_ = 0;
    std::vector<float> dl_, dr_;
    int delayLen_ = 96000, wp_ = 0;
    float fbL_ = 0, fbR_ = 0;
    float env_ = 0.f;
    float atk_ = std::exp(-1.f / (0.005f * 48000.f)), rel_ = std::exp(-1.f / (0.12f * 48000.f));
    float mL_ = 0, mR_ = 0;
    int meterCnt_ = 0;
};

}  // namespace rh
