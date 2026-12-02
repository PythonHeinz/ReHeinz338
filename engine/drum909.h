// ReHeinz338 - Drum-Synthese im Stil eines 909-Drumcomputers (eigene Implementierung, keine Samples)
// Gleiche Schnittstelle wie Drum808. Der Cowbell-Platz (D_CB) ist hier das Ride-Becken (RC).
#pragma once
#include <atomic>

#include "drum808.h"
#include "dsp.h"

namespace rh {

class Drum909 {
public:
    void init(float sampleRate) {
        sr_ = sampleRate;
        for (int v = 0; v < D_COUNT; ++v) {
            setParam(v, DP_LEVEL, 0.8f);
            setParam(v, DP_TUNE, 0.5f);
            setParam(v, DP_DECAY, 0.5f);
            setParam(v, DP_SNAPPY, 0.5f);
            setParam(v, DP_ATT, 0.5f);
            setParam(v, DP_TONE, 0.5f);
            pendAt_[v] = 0;
        }
        hpRc_.highpass(sr_, 6000.f, 0.7f);
        hpSd_.highpass(sr_, 2200.f, 0.7f);
        hpCy_.highpass(sr_, 6000.f, 0.7f);
        hpOh_.highpass(sr_, 7500.f, 0.7f);
        hpCh_.highpass(sr_, 8500.f, 0.7f);
        bpCp_.bandpass(sr_, 1200.f, 1.0f);
        bpRs_.bandpass(sr_, 1700.f, 1.5f);
    }

    void setParam(int voice, int id, float v) {
        if (voice < 0 || voice >= D_COUNT || id < 0 || id >= DP_COUNT) return;
        params_[voice][id].store(std::min(1.f, std::max(0.f, v)), std::memory_order_relaxed);
    }
    float param(int voice, int id) const { return params_[voice][id].load(std::memory_order_relaxed); }

    /** Flam 0..1: Vorschlag (leise) und Hauptschlag nach 8..48 ms. */
    void setFlam(float v) { flam_.store(std::min(1.f, std::max(0.f, v))); }
    float flam() const { return flam_.load(); }

    void trigger(int voice, float vel) {
        if (voice < 0 || voice >= D_COUNT) return;
        const float fl = flam_.load();
        if (fl > 0.02f) {
            triggerNow(voice, vel * 0.55f);
            pendVel_[voice] = vel;
            pendAt_[voice] = static_cast<int>(sr_ * (0.008f + fl * 0.04f));
        } else {
            pendAt_[voice] = 0;
            triggerNow(voice, vel);
        }
    }

    void triggerNow(int voice, float vel) {
        vel_[voice] = vel;
        env_[voice] = 1.f;
        env2_[voice] = 1.f;
        env3_[voice] = 1.f;
        ph_[voice] = ph2_[voice] = 0.f;
        age_[voice] = 0;
        if (voice == D_CH) env_[D_OH] = 0.f;
        if (voice == D_CY) hpCy_.highpass(sr_, 4000.f + param(D_CY, DP_TUNE) * 4000.f, 0.7f);
        if (voice == D_CB) hpRc_.highpass(sr_, 4500.f + param(D_CB, DP_TUNE) * 3500.f, 0.7f);
    }

    float process() {
        float sum = 0.f;
        const float noise = rng_.next();
        for (int v = 0; v < D_COUNT; ++v) {
            if (pendAt_[v] > 0 && --pendAt_[v] == 0) triggerNow(v, pendVel_[v]);
            if (env_[v] < 1e-4f && env2_[v] < 1e-4f) continue;
            const float lvl = param(v, DP_LEVEL) * vel_[v];
            const float tune = param(v, DP_TUNE);
            const float dec = param(v, DP_DECAY);
            float s = 0.f;
            switch (v) {
                case D_BD: {
                    const float base = 44.f + tune * 26.f;
                    const float f = base + 150.f * env2_[v] * env2_[v];
                    env2_[v] *= decayCoef(sr_, 0.022f);
                    env3_[v] *= decayCoef(sr_, 0.003f);  // Klick
                    ph_[v] += f / sr_;
                    if (ph_[v] >= 1.f) ph_[v] -= 1.f;
                    env_[v] *= decayCoef(sr_, 0.10f + dec * 0.45f);
                    s = std::sin(2.f * kPi * ph_[v]) * env_[v] + noise * (0.05f + 0.5f * param(v, DP_ATT)) * env3_[v];
                    s = fastTanh(s * 2.4f);
                    break;
                }
                case D_SD: {
                    const float f = 175.f + tune * 40.f;
                    ph_[v] += f / sr_;
                    ph2_[v] += f * 1.9f / sr_;
                    if (ph_[v] >= 1.f) ph_[v] -= 1.f;
                    if (ph2_[v] >= 1.f) ph2_[v] -= 1.f;
                    env_[v] *= decayCoef(sr_, 0.05f + dec * 0.08f);
                    env2_[v] *= decayCoef(sr_, 0.10f + dec * 0.22f);
                    const float tone = (std::sin(2.f * kPi * ph_[v]) + 0.7f * std::sin(2.f * kPi * ph2_[v])) * env_[v];
                    s = tone * (0.2f + 0.8f * param(v, DP_TONE)) + hpSd_.process(noise) * env2_[v] * (0.3f + 1.6f * param(v, DP_SNAPPY)) * 0.69f;
                    s = fastTanh(s * 1.3f);
                    break;
                }
                case D_LT:
                case D_MT:
                case D_HT: {
                    const float baseHz = v == D_LT ? 105.f : (v == D_MT ? 160.f : 240.f);
                    const float f = baseHz * (0.8f + tune * 0.5f) * (1.f + 0.9f * env2_[v]);
                    env2_[v] *= decayCoef(sr_, 0.03f);
                    ph_[v] += f / sr_;
                    if (ph_[v] >= 1.f) ph_[v] -= 1.f;
                    env_[v] *= decayCoef(sr_, 0.08f + dec * 0.3f);
                    s = std::sin(2.f * kPi * ph_[v]) * env_[v] + noise * 0.05f * env2_[v];
                    break;
                }
                case D_RS: {
                    env_[v] *= decayCoef(sr_, 0.006f + dec * 0.012f);
                    s = bpRs_.process(noise) * env_[v] * 2.2f;
                    break;
                }
                case D_CP: {
                    ++age_[v];
                    const float ms = age_[v] * 1000.f / sr_;
                    float burst = 0.f;
                    if (ms < 7.f || (ms >= 9.f && ms < 16.f) || (ms >= 18.f && ms < 25.f) || (ms >= 27.f && ms < 34.f)) burst = 1.f;
                    env_[v] *= decayCoef(sr_, 0.07f + dec * 0.18f);
                    const float tail = ms >= 34.f ? env_[v] : 0.f;
                    s = bpCp_.process(noise) * (burst * 0.8f + tail) * 2.0f;
                    break;
                }
                case D_CY:
                    env_[v] *= decayCoef(sr_, 0.2f + dec * 0.7f);
                    s = hpCy_.process(noise * 0.7f + metal()) * env_[v] * 0.7f;
                    break;
                case D_CB: {
                    // Ride: lange metallische Huellkurve plus helles Anschlagsglockenspiel
                    env_[v] *= decayCoef(sr_, 0.45f + dec * 1.2f);
                    env2_[v] *= decayCoef(sr_, 0.12f);
                    ph_[v] += 3200.f * (0.85f + tune * 0.3f) / sr_;
                    if (ph_[v] >= 1.f) ph_[v] -= 1.f;
                    s = hpRc_.process(noise * 0.15f + metal() * 0.8f) * env_[v] * 0.6f + std::sin(2.f * kPi * ph_[v]) * env2_[v] * 0.12f;
                    break;
                }
                case D_OH:
                    env_[v] *= decayCoef(sr_, 0.08f + dec * 0.35f);
                    s = hpOh_.process(noise * 0.6f + metal()) * env_[v] * 0.7f;
                    break;
                case D_CH:
                    env_[v] *= decayCoef(sr_, 0.012f + dec * 0.03f);
                    s = hpCh_.process(noise * 0.6f + metal()) * env_[v] * 0.7f;
                    break;
                default:
                    break;
            }
            sum += s * lvl;
        }
        stepMetal();
        return sum * 0.7f;
    }

private:
    float metal() const { return metalOut_; }
    void stepMetal() {
        static const float fr[6] = {205.3f, 304.4f, 369.6f, 522.7f, 540.0f, 800.0f};
        float m = 0.f;
        for (int i = 0; i < 6; ++i) {
            mph_[i] += fr[i] * 2.6f / sr_;
            if (mph_[i] >= 1.f) mph_[i] -= 1.f;
            m += mph_[i] < 0.5f ? 1.f : -1.f;
        }
        metalOut_ = m * (1.f / 6.f);
    }

    float sr_ = 48000.f;
    std::atomic<float> params_[D_COUNT][DP_COUNT];
    float env_[D_COUNT] = {}, env2_[D_COUNT] = {}, env3_[D_COUNT] = {}, ph_[D_COUNT] = {}, ph2_[D_COUNT] = {}, vel_[D_COUNT] = {};
    int age_[D_COUNT] = {};
    int pendAt_[D_COUNT] = {};
    float pendVel_[D_COUNT] = {};
    std::atomic<float> flam_{0.f};
    float mph_[6] = {}, metalOut_ = 0.f;
    Biquad hpSd_, hpCy_, hpOh_, hpCh_, hpRc_, bpCp_, bpRs_;
    Rng rng_;
};

}  // namespace rh
