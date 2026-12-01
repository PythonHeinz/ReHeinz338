// ReHeinz338 - gemeinsame DSP-Bausteine (nur Standardbibliothek, laeuft auf Host und Android)
#pragma once
#include <algorithm>
#include <cmath>
#include <cstdint>

namespace rh {

constexpr float kPi = 3.14159265358979f;

// Schnelle tanh-Naeherung, begrenzt auf [-1, 1]
inline float fastTanh(float x) {
    if (x > 3.f) return 1.f;
    if (x < -3.f) return -1.f;
    const float x2 = x * x;
    return x * (27.f + x2) / (27.f + 9.f * x2);
}

// PolyBLEP-Korrektur fuer Kanten bandbegrenzter Oszillatoren
inline float polyBlep(float t, float dt) {
    if (t < dt) {
        t /= dt;
        return t + t - t * t - 1.f;
    }
    if (t > 1.f - dt) {
        t = (t - 1.f) / dt;
        return t * t + t + t + 1.f;
    }
    return 0.f;
}

// Deterministisches Rauschen (LCG), -1..1
struct Rng {
    uint32_t s = 22222u;
    float next() {
        s = s * 1664525u + 1013904223u;
        return static_cast<float>(s >> 8) * (1.0f / 8388608.0f) - 1.0f;
    }
};

// Biquad (RBJ), Hochpass / Bandpass
struct Biquad {
    float b0 = 1, b1 = 0, b2 = 0, a1 = 0, a2 = 0;
    float z1 = 0, z2 = 0;
    void highpass(float sr, float f, float q = 0.707f) {
        const float w = 2.f * kPi * std::min(f, sr * 0.45f) / sr;
        const float c = std::cos(w), al = std::sin(w) / (2.f * q);
        const float a0 = 1.f + al;
        b0 = (1.f + c) * 0.5f / a0;
        b1 = -(1.f + c) / a0;
        b2 = b0;
        a1 = -2.f * c / a0;
        a2 = (1.f - al) / a0;
    }
    void bandpass(float sr, float f, float q) {
        const float w = 2.f * kPi * std::min(f, sr * 0.45f) / sr;
        const float c = std::cos(w), al = std::sin(w) / (2.f * q);
        const float a0 = 1.f + al;
        b0 = al / a0;
        b1 = 0.f;
        b2 = -al / a0;
        a1 = -2.f * c / a0;
        a2 = (1.f - al) / a0;
    }
    float process(float x) {
        const float y = b0 * x + z1;
        z1 = b1 * x - a1 * y + z2;
        z2 = b2 * x - a2 * y;
        return y;
    }
    void reset() { z1 = z2 = 0.f; }
};

// Ein-Pol-Koeffizient fuer exponentiellen Abfall in 'sek' Sekunden auf ca. 1/e
inline float decayCoef(float sr, float sek) {
    return std::exp(-1.f / (std::max(sek, 0.0005f) * sr));
}

}  // namespace rh
