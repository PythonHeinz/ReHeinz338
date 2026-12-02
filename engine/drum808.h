// ReHeinz338 - Drum-Synthese im Stil klassischer Analog-Drumcomputer (eigene Implementierung)
// Keine Samples: alle Klaenge werden berechnet.
#pragma once
#include <atomic>

#include "dsp.h"

namespace rh {

enum Drum808Voice { D_BD = 0, D_SD, D_LT, D_MT, D_HT, D_RS, D_CP, D_CB, D_CY, D_OH, D_CH, D_COUNT };
enum DrumParam { DP_LEVEL = 0, DP_TUNE, DP_DECAY, DP_SNAPPY, DP_ATT, DP_TONE, DP_COUNT };  // SNAPPY: Snare-Rauschen; ATT: Bassdrum-Klick, TONE: Snare-Koerper (909)

class Drum808 {
public:
    void init(float sampleRate) {
        sr_ = sampleRate;
        for (int v = 0; v < D_COUNT; ++v) {
            setParam(v, DP_LEVEL, 0.8f);
            setParam(v, DP_TUNE, 0.5f);
            setParam(v, DP_DECAY, 0.5f);
            setParam(v, DP_SNAPPY, 0.5f);
            alt_[v].store(false);
        }
        hpMa_.highpass(sr_, 5200.f, 0.7f);
        hpCy_.highpass(sr_, 7000.f, 0.7f);
        hpOh_.highpass(sr_, 7000.f, 0.7f);
        hpCh_.highpass(sr_, 8000.f, 0.7f);
        hpSd_.highpass(sr_, 1500.f, 0.7f);
        bpCp_.bandpass(sr_, 1100.f, 1.2f);
        bpCb_.bandpass(sr_, 700.f, 2.0f);
    }

    void setParam(int voice, int id, float v) {
        if (voice < 0 || voice >= D_COUNT || id < 0 || id >= DP_COUNT) return;
        params_[voice][id].store(std::min(1.f, std::max(0.f, v)), std::memory_order_relaxed);
    }
    float param(int voice, int id) const { return params_[voice][id].load(std::memory_order_relaxed); }

    /** Umschalter: LT/MT/HT -> Congas (LC/MC/HC), RS -> Claves (CL), CP -> Maracas (MA). Andere Stimmen ignorieren ihn. */
    static bool hasAlt(int voice) { return voice == D_LT || voice == D_MT || voice == D_HT || voice == D_RS || voice == D_CP; }
    void setAlt(int voice, bool on) { if (hasAlt(voice)) alt_[voice].store(on); }
    bool alt(int voice) const { return voice >= 0 && voice < D_COUNT && alt_[voice].load(); }

    // vel 0..1 (Accent erhoeht die Lautstaerke)
    void trigger(int voice, float vel) {
        if (voice < 0 || voice >= D_COUNT) return;
        vel_[voice] = vel;
        env_[voice] = 1.f;
        env2_[voice] = 1.f;
        ph_[voice] = 0.f;
        ph2_[voice] = 0.f;
        age_[voice] = 0;
        if (voice == D_CH) env_[D_OH] = 0.f;  // Closed Hat wuergt Open Hat ab
        if (voice == D_BD) { hpClick_ = 1.f; }
    }

    float process() {
        float sum = 0.f;
        const float noise = rng_.next();
        // Metallische Quelle (sechs Rechtecke) fuer Becken und Hats
        metalPhase();
        const float metal = metalOut_;

        for (int v = 0; v < D_COUNT; ++v) {
            if (env_[v] < 1e-4f && env2_[v] < 1e-4f) continue;
            const float lvl = param(v, DP_LEVEL) * vel_[v];
            const float tune = param(v, DP_TUNE);
            const float dec = param(v, DP_DECAY);
            float s = 0.f;
            if (alt_[v].load(std::memory_order_relaxed)) {
                if (v == D_LT || v == D_MT || v == D_HT) {
                    // Conga: gedaempfter Sinus mit kurzem Pitch-Drop
                    const float baseHz = v == D_LT ? 165.f : (v == D_MT ? 250.f : 370.f);
                    const float f = baseHz * (0.8f + tune * 0.4f) * (1.f + 0.22f * env2_[v]);
                    env2_[v] *= decayCoef(sr_, 0.02f);
                    ph_[v] += f / sr_;
                    if (ph_[v] >= 1.f) ph_[v] -= 1.f;
                    env_[v] *= decayCoef(sr_, 0.1f + dec * 0.2f);
                    s = std::sin(2.f * kPi * ph_[v]) * env_[v];
                } else if (v == D_RS) {
                    // Claves: kurzer hoher Sinus-Ping
                    ph_[v] += 2500.f * (0.8f + tune * 0.4f) / sr_;
                    if (ph_[v] >= 1.f) ph_[v] -= 1.f;
                    env_[v] *= decayCoef(sr_, 0.012f + dec * 0.01f);
                    s = std::sin(2.f * kPi * ph_[v]) * env_[v];
                } else {
                    // Maracas: hochpass-gefiltertes Rauschen, knackiger Anstieg
                    ++age_[v];
                    const float attack = std::min(1.f, age_[v] / (0.003f * sr_));
                    env_[v] *= decayCoef(sr_, 0.03f + dec * 0.04f);
                    s = hpMa_.process(noise) * env_[v] * attack * 1.4f;
                }
                sum += s * lvl;
                continue;
            }
            switch (v) {
                case D_BD: {
                    // Sub-Sinus mit schnellem Pitch-Abfall, laengerer Ausklang, kaum Rauschen
                    const float base = 40.f + tune * 30.f;
                    const float f = base + 95.f * env2_[v] * env2_[v];
                    env2_[v] *= decayCoef(sr_, 0.03f);
                    ph_[v] += f / sr_;
                    if (ph_[v] >= 1.f) ph_[v] -= 1.f;
                    env_[v] *= decayCoef(sr_, 0.22f + dec * 0.9f);
                    s = std::sin(2.f * kPi * ph_[v]) * env_[v];
                    s += noise * 0.03f * env2_[v];
                    s = fastTanh(s * 1.25f) * 1.3f;
                    break;
                }
                case D_SD: {
                    // Zwei Toene (Koerper) plus gefiltertes Rauschen (Snappy)
                    const float f = 165.f + tune * 60.f;
                    ph_[v] += f / sr_;
                    ph2_[v] += f * 1.8f / sr_;
                    if (ph_[v] >= 1.f) ph_[v] -= 1.f;
                    if (ph2_[v] >= 1.f) ph2_[v] -= 1.f;
                    env_[v] *= decayCoef(sr_, 0.06f + dec * 0.1f);
                    env2_[v] *= decayCoef(sr_, 0.1f + dec * 0.22f);  // Snappy
                    const float body = (std::sin(2.f * kPi * ph_[v]) + 0.5f * std::sin(2.f * kPi * ph2_[v])) * env_[v];
                    s = body * 0.8f + hpSd_.process(noise) * env2_[v] * (0.4f + 1.6f * param(v, DP_SNAPPY));
                    break;
                }
                case D_LT:
                case D_MT:
                case D_HT: {
                    const float baseHz = v == D_LT ? 90.f : (v == D_MT ? 140.f : 210.f);
                    const float f = baseHz * (0.8f + tune * 0.5f) * (1.f + 0.6f * env2_[v]);
                    env2_[v] *= decayCoef(sr_, 0.04f);
                    ph_[v] += f / sr_;
                    if (ph_[v] >= 1.f) ph_[v] -= 1.f;
                    env_[v] *= decayCoef(sr_, 0.1f + dec * 0.5f);
                    s = std::sin(2.f * kPi * ph_[v]) * env_[v];
                    break;
                }
                case D_RS: {
                    ph_[v] += 455.f / sr_;
                    ph2_[v] += 1667.f / sr_;
                    if (ph_[v] >= 1.f) ph_[v] -= 1.f;
                    if (ph2_[v] >= 1.f) ph2_[v] -= 1.f;
                    env_[v] *= decayCoef(sr_, 0.008f + dec * 0.01f);
                    s = (std::sin(2.f * kPi * ph_[v]) + std::sin(2.f * kPi * ph2_[v])) * 0.5f * env_[v];
                    break;
                }
                case D_CP: {
                    // drei kurze Impulse, danach Ausklang
                    ++age_[v];
                    const float ms = age_[v] * 1000.f / sr_;
                    float burst = 0.f;
                    if (ms < 9.f || (ms >= 10.f && ms < 19.f) || (ms >= 20.f && ms < 29.f)) burst = 1.f;
                    env2_[v] *= decayCoef(sr_, 0.006f);
                    if (ms >= 30.f) { burst = 0.f; }
                    env_[v] *= decayCoef(sr_, 0.08f + dec * 0.15f);
                    const float tail = ms >= 30.f ? env_[v] * 0.8f : 0.f;
                    s = bpCp_.process(noise) * (burst * 0.9f + tail) * 2.0f;
                    break;
                }
                case D_CB: {
                    ph_[v] += 540.f * (0.9f + tune * 0.2f) / sr_;
                    ph2_[v] += 800.f * (0.9f + tune * 0.2f) / sr_;
                    if (ph_[v] >= 1.f) ph_[v] -= 1.f;
                    if (ph2_[v] >= 1.f) ph2_[v] -= 1.f;
                    env_[v] *= decayCoef(sr_, 0.05f + dec * 0.25f);
                    const float sq = (ph_[v] < 0.5f ? 1.f : -1.f) + (ph2_[v] < 0.5f ? 1.f : -1.f);
                    s = bpCb_.process(sq) * env_[v] * 1.6f;
                    break;
                }
                case D_CY:
                    env_[v] *= decayCoef(sr_, 0.25f + dec * 0.9f);
                    s = hpCy_.process(metal) * env_[v] * 0.8f;
                    break;
                case D_OH:
                    env_[v] *= decayCoef(sr_, 0.1f + dec * 0.4f);
                    s = hpOh_.process(metal) * env_[v] * 0.8f;
                    break;
                case D_CH:
                    env_[v] *= decayCoef(sr_, 0.015f + dec * 0.04f);
                    s = hpCh_.process(metal) * env_[v] * 0.8f;
                    break;
            }
            sum += s * lvl;
        }
        return sum * 0.7f;
    }

private:
    void metalPhase() {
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
    float env_[D_COUNT] = {}, env2_[D_COUNT] = {}, ph_[D_COUNT] = {}, ph2_[D_COUNT] = {}, vel_[D_COUNT] = {};
    int age_[D_COUNT] = {};
    float mph_[6] = {}, metalOut_ = 0.f, hpClick_ = 0.f;
    Biquad hpCy_, hpOh_, hpCh_, hpSd_, hpMa_, bpCp_, bpCb_;
    std::atomic<bool> alt_[D_COUNT];
    Rng rng_;
};

}  // namespace rh
