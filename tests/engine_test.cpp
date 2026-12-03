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
            for (int c = 0; c < 4; ++c) { e.setDistSend(c, true); e.setCompSend(c, true); e.setDelaySend(c, 1.f); }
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
        fx.set(rh::FX_DLY_ON, 1); fx.set(rh::FX_DLY_MIX, 0.5f); fx.set(rh::FX_DLY_FB, 0.f);
        fx.set(rh::FX_DLY_TIME, 0.f);  // 1 Schritt
        fx.setTempo(120);
        int echoAt = -1;
        for (int i = 0; i < 20000; ++i) {
            float ol, orr;
            const float in = i == 0 ? 0.5f : 0.f;
            fx.delay(in, in, ol, orr);
            if (i > 100 && std::fabs(ol) > 0.05f && echoAt < 0) echoAt = i;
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
        const double pcfAll = rmsOf([](rh::Engine& e) { e.fx().set(rh::FX_PCF_ON, 1); e.fx().set(rh::FX_PCF_FREQ, 0.f); e.fx().set(rh::FX_PCF_DEPTH, 0.f); e.fx().set(rh::FX_PCF_DECAY, 0.4f); e.setPcfSend(3, true); });
        const double pcfNone = rmsOf([](rh::Engine& e) { e.fx().set(rh::FX_PCF_ON, 1); e.fx().set(rh::FX_PCF_FREQ, 0.f); e.fx().set(rh::FX_PCF_DEPTH, 0.f); e.fx().set(rh::FX_PCF_DECAY, 0.4f); for (int c = 0; c < 4; ++c) e.setPcfSend(c, false); });
        std::printf("   rms pcf alle=%.4f pcf keiner=%.4f ohne=%.4f\n", pcfAll, pcfNone, all);
        CHECK(pcfAll < all * 0.995 && std::fabs(pcfNone - all) < all * 0.01, "PCF-Send: nur das gewaehlte Rack wird gefiltert, ohne Send bleibt alles unberuehrt");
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
    {
        // 11) Kanalzug: Pan, Sends
        auto render = [&](auto setup, double& rmsL, double& rmsR) {
            rh::Engine e(sr);
            e.fx().set(rh::FX_COMP_ON, 0);
            setup(e);
            e.setPlaying(true);
            std::vector<float> b(size_t(sr) * 2 * 2);
            for (size_t i = 0; i < b.size(); i += 512) e.render(&b[i], 256);
            rmsL = rmsR = 0;
            for (size_t i = 0; i < b.size(); i += 2) { rmsL += double(b[i]) * b[i]; rmsR += double(b[i + 1]) * b[i + 1]; }
            rmsL = std::sqrt(rmsL / (b.size() / 2)); rmsR = std::sqrt(rmsR / (b.size() / 2));
        };
        double l0, r0, l1, r1, l2, r2;
        render([](rh::Engine& e) { e.setSolo(rh::CH_909, true); e.setPan(rh::CH_909, 0.f); }, l0, r0);
        render([](rh::Engine& e) { e.setSolo(rh::CH_909, true); e.setPan(rh::CH_909, 1.f); }, l1, r1);
        render([](rh::Engine& e) { e.setSolo(rh::CH_909, true); e.setPan(rh::CH_909, 0.5f); }, l2, r2);
        std::printf("   Pan links L=%.3f R=%.3f | rechts L=%.3f R=%.3f | Mitte L=%.3f R=%.3f\n", l0, r0, l1, r1, l2, r2);
        CHECK(l0 > 0.05 && r0 < 0.01 && r1 > 0.05 && l1 < 0.01 && std::fabs(l2 - r2) < 0.002, "Pan: links, rechts, Mitte");

        double bl, br, dl, dr, sl, sr2;
        render([](rh::Engine&) {}, bl, br);
        render([](rh::Engine& e) { e.fx().set(rh::FX_DIST_ON, 1); e.fx().set(rh::FX_DIST_DRIVE, 1.f); }, dl, dr);  // keine Dist-Sends
        render([](rh::Engine& e) { e.fx().set(rh::FX_DIST_ON, 1); e.fx().set(rh::FX_DIST_DRIVE, 1.f); for (int c = 0; c < 4; ++c) e.setDistSend(c, true); }, sl, sr2);
        CHECK(std::fabs(dl - bl) < 1e-9 && std::fabs(sl - bl) > 0.005, "Distortion wirkt nur auf Kanaele mit Dist-Send");
        render([](rh::Engine& e) { e.fx().set(rh::FX_DLY_ON, 1); }, dl, dr);  // Delay an, Sends 0
        render([](rh::Engine& e) { e.fx().set(rh::FX_DLY_ON, 1); e.fx().set(rh::FX_DLY_MIX, 1.f); for (int c = 0; c < 4; ++c) e.setDelaySend(c, 1.f); }, sl, sr2);
        CHECK(std::fabs(dl - bl) < 1e-9 && std::fabs(sl - bl) > 0.005, "Delay wirkt nur mit Delay-Send");
    }
    {
        // 12) Kompressor: Pegelabsenkung messbar, ohne Kompressor ca. 0
        rh::Engine e(sr);
        e.fx().set(rh::FX_COMP_ON, 1); e.fx().set(rh::FX_COMP_THR, 0.05f); e.fx().set(rh::FX_COMP_RATIO, 1.f);
        e.setPlaying(true);
        std::vector<float> b(512);
        for (int n = 0; n < sr * 2 / 256; ++n) e.render(b.data(), 256);
        const float gr = e.fx().gainReduction();
        std::printf("   Gain Reduction = %.2f dB\n", gr);
        CHECK(gr > 3.f && gr < 40.f, "Kompressor meldet Pegelabsenkung");
        e.fx().set(rh::FX_COMP_ON, 0);
        for (int n = 0; n < sr * 2 / 256; ++n) e.render(b.data(), 256);
        CHECK(e.fx().gainReduction() < 0.5f, "Ohne Kompressor keine Pegelabsenkung");
    }
    {
        // 13) Pattern-Laenge pro Rack (Polymetrik)
        rh::Engine e(sr);
        std::vector<std::array<int, 4>> log;
        e.localLog = &log;
        e.setStepLen(rh::RACK_808, 12);
        e.setStepLen(rh::RACK_BASS_B, 5);
        e.setPlaying(true);
        std::vector<float> b(512);
        for (int n = 0; n < sr * 8 / 256; ++n) e.render(b.data(), 256);
        bool ok = log.size() > 40;
        for (size_t t = 0; ok && t < 40; ++t) ok = log[t][0] == int(t % 16) && log[t][1] == int(t % 5) && log[t][2] == int(t % 12) && log[t][3] == int(t % 16);
        CHECK(ok, "Pattern-Laenge: Racks laufen mit eigener Schrittzahl");
    }
    {
        // 14) Song-Modus: Pattern je Takt, Loop, Ende
        for (int mode = 0; mode < 2; ++mode) {
            rh::Engine e(sr);
            e.setBpm(180);  // 1 Takt = 1,33 s
            e.setSongMode(true);
            e.setSongLen(3);
            e.setSongPattern(0, rh::RACK_909, 0);
            e.setSongPattern(1, rh::RACK_909, 3);
            e.setSongPattern(2, rh::RACK_909, 5);
            if (mode == 1) e.setLoop(true, 1, 2);
            e.setPlaying(true);
            std::vector<float> b(512);
            std::vector<int> bars;
            int lastBar = -1;
            for (int n = 0; n < sr * 12 / 256; ++n) {
                e.render(b.data(), 256);
                if (e.songBar() != lastBar && e.playing()) { lastBar = e.songBar(); bars.push_back(e.playingPattern(rh::RACK_909) * 100 + lastBar); }
            }
            if (mode == 0) {
                // 0 -> Pattern 0, 1 -> 3, 2 -> 5, dann Ende
                CHECK(bars.size() == 3 && bars[0] == 0 && bars[1] == 301 && bars[2] == 502 && !e.playing(), "Song: drei Takte mit je eigenem Pattern, dann Stopp");
            } else {
                bool ok = bars.size() >= 6 && bars[0] == 0 && bars[1] == 301 && bars[2] == 502 && bars[3] == 301 && bars[4] == 502 && e.playing();
                CHECK(ok, "Song mit Loop (Takt 2-3): wiederholt, laeuft weiter");
            }
        }
        // Takt-Sprung waehrend der Wiedergabe
        rh::Engine e(sr);
        e.setBpm(180);
        e.setSongMode(true);
        e.setSongLen(8);
        e.setPlaying(true);
        std::vector<float> b(512);
        for (int n = 0; n < 100; ++n) e.render(b.data(), 256);
        e.setBar(5);
        for (int n = 0; n < sr * 2 / 256; ++n) e.render(b.data(), 256);
        CHECK(e.songBar() == 5, "Takt-Sprung wirkt am naechsten Taktanfang");
    }
    {
        // Projekt: Init, Demo, Zugriff auf beliebige Patterns
        rh::Engine e(sr);
        e.selectPattern(rh::RACK_BASS_A, 9);
        e.setBassStep(0, 2, rh::packStep(true, true, false, 50));
        e.setSongPattern(3, 1, 7);
        e.setLoop(true, 1, 2);
        e.fx().set(rh::FX_DIST_ON, 1.f);
        e.setDistSend(2, true);
        CHECK(e.patBass(0, 9, 2) == rh::packStep(true, true, false, 50), "patBass liest beliebiges Pattern");
        e.setPatDrum(1, 20, rh::D_BD, 0x1111);
        e.setPatDrum(1, 20, rh::D_COUNT, 0x0001);
        CHECK(e.patDrum(1, 20, rh::D_BD) == 0x1111 && e.patDrum(1, 20, rh::D_COUNT) == 1, "patDrum Schritt- und Accentmaske");
        e.resetProject();
        bool empty = true;
        for (int p = 0; p < rh::kPatterns; ++p) {
            for (int s = 0; s < 16; ++s) if (e.patBass(0, p, s) != rh::packStep(false, false, false, 36) || e.patBass(1, p, s) != rh::packStep(false, false, false, 36)) empty = false;
            for (int m = 0; m < 2; ++m) for (int v = 0; v <= rh::D_COUNT; ++v) if (e.patDrum(m, p, v) != 0) empty = false;
        }
        CHECK(empty, "INIT: alle 32 Patterns leer");
        CHECK(e.songPattern(3, 1) == 0 && !e.loopOn() && e.selectedPattern(0) == 0 && !e.distSend(2) && e.fx().get(rh::FX_DIST_ON) == 0.f && e.songLen() == 4, "INIT: Song, Loop, Sends, FX zurueck");
        e.loadDemoProject();
        CHECK(e.drumStep(1, rh::D_BD, 0) && e.bassStep(0, 0) != rh::packStep(false, false, false, 36), "DEMO laden");
    }
    {
        // DRUM 1: Alternativ-Stimmen (Congas, Claves, Maracas) und Snappy
        for (int v : {rh::D_LT, rh::D_MT, rh::D_HT, rh::D_RS, rh::D_CP}) {
            float peaks[2] = {0, 0};
            for (int alt = 0; alt < 2; ++alt) {
                rh::Engine e(sr);
                e.resetProject();
                e.setDrumAlt(v, alt == 1);
                e.setDrumStep(0, v, 0, true);
                e.setPlaying(true);
                std::vector<float> b(512);
                bool finite = true;
                for (int n = 0; n < sr / 256; ++n) {
                    e.render(b.data(), 256);
                    for (float x : b) { if (!std::isfinite(x)) finite = false; peaks[alt] = std::max(peaks[alt], std::fabs(x)); }
                }
                CHECK(finite, "Alt-Stimme: Ausgabe endlich");
            }
            CHECK(peaks[0] > 0.01f && peaks[1] > 0.01f, "Alt-Stimme: nicht stumm");
        }
        rh::Engine e(sr);
        e.setDrumAlt(rh::D_BD, true);
        CHECK(!e.drumAlt(rh::D_BD), "Umschalter nur fuer LT/MT/HT/RS/CP");
        e.setDrumAlt(rh::D_CP, true);
        e.resetProject();
        CHECK(!e.drumAlt(rh::D_CP), "INIT setzt Umschalter zurueck");
    }
    {
        // DRUM 2: Ride (Platz D_CB), Flam, ATT/TONE
        for (int mode = 0; mode < 3; ++mode) {
            rh::Engine e(sr);
            e.resetProject();
            if (mode == 1) e.setFlam(0.8f);
            if (mode == 2) { e.setDrumParam(1, rh::D_SD, rh::DP_TONE, 1.f); e.setDrumParam(1, rh::D_SD, rh::DP_SNAPPY, 0.f); }
            const int v = mode == 2 ? rh::D_SD : (mode == 1 ? rh::D_BD : rh::D_CB);
            e.setDrumStep(1, v, 0, true);
            e.setPlaying(true);
            std::vector<float> b(512);
            float pk = 0; bool fin = true;
            for (int n = 0; n < sr / 256; ++n) { e.render(b.data(), 256); for (float x : b) { if (!std::isfinite(x)) fin = false; pk = std::max(pk, std::fabs(x)); } }
            CHECK(fin && pk > 0.01f, mode == 0 ? "909 Ride klingt" : (mode == 1 ? "909 Flam klingt endlich" : "909 TONE/SNAP klingt"));
        }
    }
    // 16) ReBirth-Regeln: PCF nur ein Rack, Kompressor nur ein Rack oder Master, Tempo 20-500, Delay bis 32 Schritte, 54 PCF-Muster
    {
        rh::Engine e(48000.f);
        e.setPcfSend(1, true); e.setPcfSend(3, true);
        int n = 0; for (int c = 0; c < 4; ++c) n += e.pcfSend(c) ? 1 : 0;
        CHECK(n == 1 && e.pcfSend(3) && !e.pcfSend(1), "PCF: Einschalten an einem Rack schaltet die anderen aus");
        e.setPcfSend(3, false);
        n = 0; for (int c = 0; c < 4; ++c) n += e.pcfSend(c) ? 1 : 0;
        CHECK(n == 0, "PCF: fuer alle Racks aus ist erlaubt");
        e.setCompSend(0, true); e.setCompSend(2, true);
        n = 0; for (int c = 0; c < 4; ++c) n += e.compSend(c) ? 1 : 0;
        CHECK(n == 1 && e.compSend(2) && !e.compMaster(), "Comp: ein Rack, der Master ist dann aus");
        e.setCompMaster(true);
        n = 0; for (int c = 0; c < 4; ++c) n += e.compSend(c) ? 1 : 0;
        CHECK(n == 0 && e.compMaster(), "Comp: Master nimmt dem Rack den Kompressor weg");
        e.setBpm(5); CHECK(e.bpm() == 20.f, "Tempo: Untergrenze 20");
        e.setBpm(900); CHECK(e.bpm() == 500.f, "Tempo: Obergrenze 500");
        e.fx().set(rh::FX_DLY_TIME, 1.f);
        CHECK(e.fx().delaySteps() == 32, "Delay: laengste Einstellung 32 Schritte");
        e.fx().set(rh::FX_DLY_TIME, 0.f);
        CHECK(e.fx().delaySteps() == 1, "Delay: kuerzeste Einstellung 1 Schritt");
        const rh::PcfPat* t = rh::pcfPatterns();
        CHECK(rh::kPcfPatterns == 54 && t[0].number == 0 && t[45].number == 45 && t[46].number == 47 && t[53].number == 54, "PCF: 54 Muster, Nummern 0-45 und 47-54");
        bool distinct = true, lens = true;
        for (int i = 0; i < rh::kPcfPatterns; ++i) {
            const int li = int(std::char_traits<char>::length(t[i].v));
            lens = lens && li >= 1 && li <= 32;
            for (int j = i + 1; j < rh::kPcfPatterns; ++j)
                if (t[i].res == t[j].res && std::string(t[i].v) == t[j].v) distinct = false;
        }
        CHECK(distinct && lens, "PCF: alle Muster verschieden, Laenge 1-32");
        CHECK(std::char_traits<char>::length(t[3].v) == 12 && std::char_traits<char>::length(t[40].v) == 28 && t[40].res == 0, "PCF: Nr. 3 hat 12 Schritte, Nr. 40 ist ein 28-Schritt-32tel-Muster (laut Handbuch)");
        // das gewaehlte Muster bestimmt wirklich den Klang: zwei verschiedene Muster -> verschiedene Ausgabe
        auto render = [](int pat) {
            rh::Engine q(48000.f);
            q.fx().set(rh::FX_PCF_ON, 1); q.fx().set(rh::FX_PCF_FREQ, 0.2f); q.fx().set(rh::FX_PCF_DEPTH, 1.f); q.fx().set(rh::FX_PCF_RESO, 0.7f);
            q.fx().setPcfPattern(pat);
            q.setPcfSend(0, true); q.setPlaying(true);
            std::vector<float> b(48000 * 2 * 2);
            q.render(b.data(), 48000 * 2);
            double s2 = 0; for (float v : b) s2 += double(v) * v;
            return s2;
        };
        const double r0 = render(0), r9 = render(9), r5 = render(5);
        std::printf("   PCF rms2: Muster0=%.2f Muster9=%.2f Muster5=%.2f\n", r0, r9, r5);
        CHECK(std::fabs(r0 - r9) > 1.0 && std::fabs(r0 - r5) > 1.0, "PCF: verschiedene Muster klingen verschieden");
    }

    std::printf("%s (%d Fehler)\n", fails ? "FEHLER" : "ALLES OK", fails);
    return fails ? 1 : 0;
}
