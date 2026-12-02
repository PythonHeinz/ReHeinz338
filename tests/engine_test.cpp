// Host-Test der Engine (ohne Android): g++ -std=c++20 -O2 -I engine tests/engine_test.cpp
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <vector>

#include "engine.h"

static int fails = 0;
#define CHECK(c, msg)                                   \
    do {                                                \
        if (!(c)) { std::printf("FAIL: %s\n", msg); ++fails; } \
        else std::printf("ok:   %s\n", msg);            \
    } while (0)

static void stats(const std::vector<float>& b, float& peak, double& rms, bool& finite) {
    peak = 0; rms = 0; finite = true;
    for (float v : b) {
        if (!std::isfinite(v)) { finite = false; continue; }
        peak = std::max(peak, std::fabs(v));
        rms += double(v) * v;
    }
    rms = std::sqrt(rms / std::max<size_t>(1, b.size()));
}

static void writeWav(const char* path, const std::vector<float>& b, int sr) {
    FILE* f = std::fopen(path, "wb");
    if (!f) return;
    const uint32_t n = uint32_t(b.size()) * 2, rate = sr, br = sr * 4;
    const uint16_t ch = 2, bits = 16, ba = 4, fmt = 1;
    uint32_t sz = 36 + n, fs = 16;
    std::fwrite("RIFF", 1, 4, f); std::fwrite(&sz, 4, 1, f); std::fwrite("WAVEfmt ", 1, 8, f);
    std::fwrite(&fs, 4, 1, f); std::fwrite(&fmt, 2, 1, f); std::fwrite(&ch, 2, 1, f);
    std::fwrite(&rate, 4, 1, f); std::fwrite(&br, 4, 1, f); std::fwrite(&ba, 2, 1, f); std::fwrite(&bits, 2, 1, f);
    std::fwrite("data", 1, 4, f); std::fwrite(&n, 4, 1, f);
    for (float v : b) { int16_t s = int16_t(std::max(-1.f, std::min(1.f, v)) * 32767); std::fwrite(&s, 2, 1, f); }
    std::fclose(f);
}

int main(int argc, char** argv) {
    const int sr = 48000;
    {
        // 1) Audio: zwei Takte im Demo-Pattern, endlich, nicht stumm, nicht uebersteuert
        rh::Engine e(sr);
        e.setBpm(120);
        e.setPlaying(true);
        std::vector<float> buf(size_t(sr) * 4 * 2);  // 4 s = 2 Takte bei 120 BPM
        for (size_t i = 0; i < buf.size(); i += 2 * 256) e.render(&buf[i], int(std::min<size_t>(256, (buf.size() - i) / 2)));
        float peak; double rms; bool fin;
        stats(buf, peak, rms, fin);
        std::printf("   peak=%.3f rms=%.4f\n", peak, rms);
        CHECK(fin, "Ausgabe ist endlich (kein NaN/Inf)");
        CHECK(rms > 0.01, "Ausgabe ist nicht stumm");
        CHECK(peak <= 1.0f, "Spitze <= 1.0");
        if (argc > 1) writeWav(argv[1], buf, sr);
    }
    {
        // 2) Timing: Schritte exakt im Abstand von 60/BPM/4 Sekunden, unabhaengig von der Blockgroesse
        for (int block : {64, 256, 480, 1000}) {
            rh::Engine e(sr);
            std::vector<int64_t> log;
            e.stepLog = &log;
            e.setBpm(137);
            e.setPlaying(true);
            std::vector<float> buf(size_t(block) * 2);
            for (int n = 0; n < sr * 8 / block; ++n) e.render(buf.data(), block);
            const double ideal = sr * 60.0 / (137.0 * 4.0);
            double maxErr = 0;
            for (size_t i = 0; i < log.size(); ++i) maxErr = std::max(maxErr, std::fabs(double(log[i]) - ideal * i));
            char m[96];
            std::snprintf(m, sizeof m, "Schritt-Timing Block %d: %zu Schritte, max. Abweichung %.2f Samples", block, log.size(), maxErr);
            CHECK(log.size() > 30 && maxErr <= 1.0, m);
        }
    }
    {
        // 3) Shuffle: Paarlaenge bleibt gleich, ungerade Schritte kommen spaeter
        rh::Engine e(sr);
        std::vector<int64_t> log;
        e.stepLog = &log;
        e.setBpm(120);
        e.setShuffle(1.f);  // 0.34
        e.setPlaying(true);
        std::vector<float> buf(512);
        for (int n = 0; n < sr * 4 / 256; ++n) e.render(buf.data(), 256);
        const double base = sr * 60.0 / 480.0;  // 6000
        bool ok = log.size() > 10;
        for (size_t i = 2; ok && i + 2 < log.size(); i += 2) {
            ok = std::fabs(double(log[i + 2] - log[i]) - 2 * base) <= 1.0;                 // Paar = 2 Basisschritte
            ok = ok && std::fabs(double(log[i + 1] - log[i]) - base * 1.34) <= 1.5;        // gerader Schritt gedehnt
        }
        CHECK(ok, "Shuffle: Paarlaenge konstant, gerader Schritt gedehnt");
    }
    {
        // 4) Stopp: nach Stopp klingt der Bass/Drum-Ausklang ab, keine neuen Schritte
        rh::Engine e(sr);
        std::vector<int64_t> log;
        e.stepLog = &log;
        e.setPlaying(true);
        std::vector<float> buf(512);
        for (int n = 0; n < 200; ++n) e.render(buf.data(), 256);
        e.setPlaying(false);
        e.render(buf.data(), 256);
        const size_t n0 = log.size();
        for (int n = 0; n < 400; ++n) e.render(buf.data(), 256);
        CHECK(log.size() == n0 && !e.playing() && e.currentStep() == -1, "Stopp beendet den Takt");
    }
    {
        // 5) Bass: Cutoff veraendert den Klang (hoeher = mehr Energie), Slide bleibt endlich
        double rmsLow = 0, rmsHigh = 0;
        for (int pass = 0; pass < 2; ++pass) {
            rh::Synth303 s;
            s.init(sr);
            s.setParam(rh::P303_CUTOFF, pass ? 0.9f : 0.1f);
            s.setParam(rh::P303_ENVMOD, 0.f);
            s.setParam(rh::P303_RESO, 0.2f);
            s.noteOn(45, false, false);
            double acc = 0;
            bool fin = true;
            for (int i = 0; i < sr; ++i) {
                if (i == 20000) s.noteOn(52, true, true);
                float v = s.process();
                if (!std::isfinite(v)) fin = false;
                acc += double(v) * v;
            }
            CHECK(fin, pass ? "303 endlich (Cutoff hoch)" : "303 endlich (Cutoff tief)");
            (pass ? rmsHigh : rmsLow) = std::sqrt(acc / sr);
        }
        std::printf("   rms tief=%.4f hoch=%.4f\n", rmsLow, rmsHigh);
        CHECK(rmsHigh > rmsLow * 1.2, "303: hoeherer Cutoff = mehr Energie");
    }
    {
        // 6) Jede Drum-Stimme: klingt, endlich, klingt aus
        for (int k = 0; k < 2; ++k)
        for (int v = 0; v < rh::D_COUNT; ++v) {
            if (k == 1 && v == rh::D_CB) continue;  // 909-Kit ohne Cowbell
            rh::Drum808 d8; rh::Drum909 d9;
            struct W { rh::Drum808& a; rh::Drum909& b; int k; void init(int s){ if(k)b.init(s); else a.init(s);} void trigger(int v,float x){ if(k)b.trigger(v,x); else a.trigger(v,x);} float process(){ return k? b.process(): a.process(); } } d{d8,d9,k};
            d.init(sr);
            d.trigger(v, 1.f);
            double early = 0, late = 0;
            bool fin = true;
            for (int i = 0; i < sr * 3; ++i) {
                float x = d.process();
                if (!std::isfinite(x)) fin = false;
                if (i < sr / 4) early += double(x) * x;
                if (i > sr * 2) late += double(x) * x;
            }
            char m[80];
            std::snprintf(m, sizeof m, "Drum %d (Kit %d): klingt, endlich, klingt aus", v, k);
            CHECK(fin && early > 1e-4 && late < early * 0.01, m);
        }
    }
    {
        // 7) Effekte: jeder einzeln aktiv - endlich, begrenzt; Delay erzeugt Echo nach der eingestellten Zeit
        for (int fxOn : {rh::FX_PCF_ON, rh::FX_DIST_ON, rh::FX_DLY_ON, rh::FX_COMP_ON}) {
            rh::Engine e(sr);
            e.fx().set(rh::FX_PCF_ON, 0); e.fx().set(rh::FX_DIST_ON, 0); e.fx().set(rh::FX_DLY_ON, 0); e.fx().set(rh::FX_COMP_ON, 0);
            e.fx().set(fxOn, 1);
            e.fx().set(rh::FX_DIST_DRIVE, 1.f); e.fx().set(rh::FX_PCF_RESO, 1.f); e.fx().set(rh::FX_DLY_FB, 1.f);
            e.setPlaying(true);
            std::vector<float> buf(size_t(sr) * 6 * 2);
            for (size_t i = 0; i < buf.size(); i += 512) e.render(&buf[i], int(std::min<size_t>(256, (buf.size() - i) / 2)));
            float peak; double rms; bool fin;
            stats(buf, peak, rms, fin);
            char m[80];
            std::snprintf(m, sizeof m, "Effekt %d extrem eingestellt: endlich, Spitze %.2f <= 1, nicht stumm", fxOn, peak);
            CHECK(fin && peak <= 1.0f && rms > 0.01, m);
        }
        rh::EffectsRack fx;
        fx.init(sr);
        fx.set(rh::FX_COMP_ON, 0);
        fx.set(rh::FX_DLY_ON, 1); fx.set(rh::FX_DLY_MIX, 1.f); fx.set(rh::FX_DLY_FB, 0.f);
        fx.set(rh::FX_DLY_TIME, 0.2f);  // Index 1 = 1 Schritt
        fx.set(rh::FX_MASTER, 0.5f);
        fx.setTempo(120);
        int echoAt = -1;
        for (int i = 0; i < 20000; ++i) {
            float l = i == 0 ? 0.5f : 0.f, r = l;
            fx.process(l, r);
            if (i > 100 && std::fabs(l) > 0.05f && echoAt < 0) echoAt = i;
        }
        std::printf("   Echo bei Sample %d (erwartet 6000)\n", echoAt);
        CHECK(echoAt >= 5990 && echoAt <= 6010, "Delay: Echo nach einem Schritt (tempo-synchron)");
    }
    {
        // 8) Pattern: Wechsel wirkt erst am Taktanfang; Bearbeiten betrifft nur das gewaehlte Pattern
        rh::Engine e(sr);
        e.setPlaying(true);
        std::vector<float> buf(512);
        for (int n = 0; n < 3; ++n) e.render(buf.data(), 256);  // wenige Samples: Schritt 0 aktiv
        e.selectPattern(rh::RACK_909, 5);
        CHECK(e.selectedPattern(rh::RACK_909) == 5 && e.playingPattern(rh::RACK_909) == 0, "Pattern-Wahl wartet auf den Taktanfang");
        e.setDrumStep(1, rh::D_BD, 3, true);  // geht in Pattern 5
        e.selectPattern(rh::RACK_909, 0);
        CHECK(!e.drumStep(1, rh::D_BD, 3), "Bearbeitung von Pattern 5 aendert Pattern 0 nicht");
        e.selectPattern(rh::RACK_909, 5);
        for (int n = 0; n < sr * 3 / 256; ++n) e.render(buf.data(), 256);  // ueber den Taktanfang hinaus
        CHECK(e.playingPattern(rh::RACK_909) == 5, "Pattern wechselt nach dem Taktende");
        e.copyPattern(rh::RACK_909, 9);
        e.selectPattern(rh::RACK_909, 9);
        CHECK(e.drumStep(1, rh::D_BD, 3), "Pattern kopieren");
        e.clearPattern(rh::RACK_909);
        CHECK(!e.drumStep(1, rh::D_BD, 3), "Pattern loeschen");
    }
    {
        // 9) Mute / Solo / PCF-Send
        auto rmsOf = [&](auto setup) {
            rh::Engine e(sr);
            e.fx().set(rh::FX_COMP_ON, 0);
            setup(e);
            e.setPlaying(true);
            std::vector<float> b(size_t(sr) * 2 * 2);
            for (size_t i = 0; i < b.size(); i += 512) e.render(&b[i], 256);
            float p; double r; bool f; stats(b, p, r, f);
            return r;
        };
        const double all = rmsOf([](rh::Engine&) {});
        const double muted = rmsOf([](rh::Engine& e) { for (int c = 0; c < 4; ++c) e.setMute(c, true); });
        const double solo = rmsOf([](rh::Engine& e) { e.setSolo(rh::CH_909, true); });
        std::printf("   rms alle=%.4f stumm=%.4f solo909=%.4f\n", all, muted, solo);
        CHECK(muted < 1e-6, "Alle Kanaele stumm = Stille");
        CHECK(solo > 1e-4 && solo < all, "Solo: nur ein Kanal hoerbar");
        const double pcfAll = rmsOf([](rh::Engine& e) { e.fx().set(rh::FX_PCF_ON, 1); e.fx().set(rh::FX_PCF_FREQ, 0.f); e.fx().set(rh::FX_PCF_MIX, 1.f); });
        const double pcfNone = rmsOf([](rh::Engine& e) { e.fx().set(rh::FX_PCF_ON, 1); e.fx().set(rh::FX_PCF_FREQ, 0.f); e.fx().set(rh::FX_PCF_MIX, 1.f); for (int c = 0; c < 4; ++c) e.setPcfSend(c, false); });
        std::printf("   rms pcf alle=%.4f pcf keiner=%.4f ohne=%.4f\n", pcfAll, pcfNone, all);
        CHECK(pcfAll < all * 0.9 && std::fabs(pcfNone - all) < all * 0.01, "PCF-Send: ohne Send bleibt der Kanal unberuehrt");
    }
    {
        // 10) Aufnahme: genau N Takte ab Taktanfang, Laenge = N * 16 Schritte, Inhalt nicht stumm
        for (int bars : {1, 2}) {
            rh::Engine e(sr);
            e.setBpm(133);
            e.setShuffle(0.5f);
            CHECK(e.startRecord(bars), "Aufnahme startet");
            std::vector<float> buf(512);
            for (int n = 0; n < sr * 12 / 256 && e.recState() != 3; ++n) e.render(buf.data(), 256);
            const double ideal = sr * 60.0 / (133.0 * 4.0) * 16.0 * bars;
            const int fr = e.recFrames();
            char m[96];
            std::snprintf(m, sizeof m, "Aufnahme %d Takt(e): %d Frames (ideal %.1f)", bars, fr, ideal);
            CHECK(e.recState() == 3 && std::fabs(fr - ideal) <= 2.0, m);
            std::vector<float> rec(e.recData(), e.recData() + size_t(fr) * 2);
            float p; double r; bool f; stats(rec, p, r, f);
            CHECK(f && r > 0.01, "Aufnahme: endlich und nicht stumm");
        }
    }
    std::printf("%s (%d Fehler)\n", fails ? "FEHLER" : "ALLES OK", fails);
    return fails ? 1 : 0;
}
