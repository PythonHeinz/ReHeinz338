// ReHeinz338 - Bass-Synth im Stil eines TB-303 (eigene Implementierung)
// Saege/Rechteck (PolyBLEP) -> 4-Pol-Leiterfilter mit Rueckkopplung -> VCA
// Accent, Slide (Glide ohne neue Huellkurve), Filterhuellkurve.
#pragma once
#include <atomic>

#include "dsp.h"

namespace rh {

enum Param303 { P303_CUTOFF = 0, P303_RESO, P303_ENVMOD, P303_DECAY, P303_ACCENT, P303_WAVE, P303_TUNE, P303_VOLUME, P303_COUNT };

class Synth303 {
public:
    void init(float sampleRate) {
        sr_ = sampleRate;
        slideCoef_ = decayCoef(sr_, 0.06f);
        ampAtk_ = 1.f - decayCoef(sr_, 0.003f);
        ampRel_ = decayCoef(sr_, 0.012f);
        setParam(P303_CUTOFF, 0.35f);
        setParam(P303_RESO, 0.6f);
        setParam(P303_ENVMOD, 0.6f);
        setParam(P303_DECAY, 0.4f);
        setParam(P303_ACCENT, 0.7f);
        setParam(P303_WAVE, 0.f);
        setParam(P303_TUNE, 0.5f);
        setParam(P303_VOLUME, 0.8f);
    }

    // Alle Parameter 0..1 (UI-Skala). Wird vom UI-Thread gesetzt, vom Audio-Thread gelesen.
    void setParam(int id, float v) {
        if (id < 0 || id >= P303_COUNT) return;
        params_[id].store(std::min(1.f, std::max(0.f, v)), std::memory_order_relaxed);
    }
    float param(int id) const { return params_[id].load(std::memory_order_relaxed); }
    /** 'Vintage ReBirth Synth Sound': kuerzerer Huellkurven-Decay wie ReBirth 1.5 und frueher (aus = 2.0, etwas laenger). */
    void setVintage(bool on) { vintage_.store(on, std::memory_order_relaxed); }
    bool vintage() const { return vintage_.load(std::memory_order_relaxed); }

    // note = MIDI-Note, accent, slide = Legato (keine neue Huellkurve, Glide)
    void noteOn(int note, bool accent, bool slide) {
        targetFreq_ = 440.f * std::pow(2.f, (note - 69 + (param(P303_TUNE) - 0.5f) * 24.f) / 12.f);
        if (!(slide && gate_)) {
            freq_ = targetFreq_;
            filtEnv_ = 1.f;
            // Accent-Sweep: Filterhuellkurve staerker, Verstaerkung hoeher
        }
        accent_ = accent;
        gate_ = true;
    }
    void noteOff() { gate_ = false; }
    bool gate() const { return gate_; }

    float process() {
        const float cutoff01 = param(P303_CUTOFF);
        const float reso = param(P303_RESO);
        const float envMod = param(P303_ENVMOD);
        const float decaySek = (0.15f + param(P303_DECAY) * param(P303_DECAY) * 1.9f) * (vintage_.load(std::memory_order_relaxed) ? 0.75f : 1.f);
        const float accAmt = param(P303_ACCENT);
        const bool square = param(P303_WAVE) > 0.5f;
        const float vol = param(P303_VOLUME);

        // Glide
        freq_ = targetFreq_ + (freq_ - targetFreq_) * slideCoef_;

        // Oszillator
        const float dt = std::min(freq_ / sr_, 0.45f);
        float osc;
        if (!square) {
            osc = 2.f * phase_ - 1.f;
            osc -= polyBlep(phase_, dt);
        } else {
            osc = phase_ < 0.5f ? 1.f : -1.f;
            osc += polyBlep(phase_, dt);
            float p2 = phase_ + 0.5f;
            if (p2 >= 1.f) p2 -= 1.f;
            osc -= polyBlep(p2, dt);
        }
        phase_ += dt;
        if (phase_ >= 1.f) phase_ -= 1.f;

        // Filterhuellkurve
        const float envDecay = accent_ ? decayCoef(sr_, 0.2f) : decayCoef(sr_, decaySek);
        filtEnv_ *= envDecay;
        const float depth = envMod * (1.f + (accent_ ? accAmt * 0.8f : 0.f));
        const float baseHz = 80.f * std::pow(2.f, cutoff01 * 5.0f);  // ca. 80 Hz .. 2.5 kHz
        float fc = baseHz * std::exp2(depth * filtEnv_ * 3.5f);
        fc = std::min(fc, sr_ * 0.30f);

        // Leiterfilter (4 Pole) mit Rueckkopplung
        const float g = std::min(0.92f, 1.f - std::exp(-2.f * kPi * fc / sr_));
        const float k = reso * 4.0f * (1.f - 0.15f * accAmt * (accent_ ? 1.f : 0.f));
        float x = osc * 1.1f - k * y4_;
        x = fastTanh(x);
        y1_ += g * (x - y1_);
        y2_ += g * (y1_ - y2_);
        y3_ += g * (y2_ - y3_);
        y4_ += g * (y3_ - y4_);

        // VCA
        const float target = gate_ ? 1.f : 0.f;
        if (target > ampEnv_)
            ampEnv_ += (target - ampEnv_) * ampAtk_;
        else
            ampEnv_ *= ampRel_;
        if (ampEnv_ < 1e-5f) ampEnv_ = 0.f;
        const float accGain = accent_ ? (1.f + accAmt * 0.6f) : 1.f;
        return fastTanh(y4_ * 2.2f) * ampEnv_ * accGain * vol * 0.55f;
    }

private:
    float sr_ = 48000.f;
    std::atomic<bool> vintage_{false};
    std::atomic<float> params_[P303_COUNT];
    float phase_ = 0.f, freq_ = 110.f, targetFreq_ = 110.f;
    float filtEnv_ = 0.f, ampEnv_ = 0.f;
    float y1_ = 0, y2_ = 0, y3_ = 0, y4_ = 0;
    float slideCoef_ = 0.998f, ampAtk_ = 0.1f, ampRel_ = 0.99f;
    bool gate_ = false, accent_ = false;
};

}  // namespace rh
