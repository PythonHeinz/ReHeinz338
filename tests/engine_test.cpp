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

    // 17) Song-Automation (REC), Pattern-Aufnahme im Song, Muster-Werkzeuge
    {
        const int sr = 48000;
        // ein Takt bei 120 bpm = 2 s = 96000 Samples
        auto run = [&](rh::Engine& q, int frames) { std::vector<float> b(size_t(frames) * 2); q.render(b.data(), frames); };
        const uint32_t kCut = rh::autoKey(rh::AK_BASS, 0, rh::P303_CUTOFF);
        {
            rh::Engine q{float(sr)};
            q.setBpm(120.f); q.setSongMode(true); q.setSongLen(4); q.setBar(0);
            q.setRecAuto(true);
            CHECK(q.recAuto(), "REC: im Song-Modus scharf");
            q.touch(kCut, 0.9f);
            CHECK(q.autoCount() == 0, "Touch ohne laufenden Takt wird nicht aufgenommen");
            q.setPlaying(true);
            run(q, sr / 10);                       // 100 ms: erster Schritt gefeuert
            q.bass(0).setParam(rh::P303_CUTOFF, 0.3f);
            q.touch(kCut, 0.31f);
            run(q, sr / 5);
            q.touch(kCut, 0.62f);
            run(q, sr / 10);
            CHECK(q.autoCount() >= 2, "REC: Reglerbewegungen werden aufgenommen");
            int p0 = 0; uint32_t k0 = 0; float v0 = 0; q.autoAt(0, p0, k0, v0);
            CHECK(k0 == kCut && p0 >= 0 && p0 < rh::kGridPerBar, "REC: Ereignis im ersten Takt, Schluessel passt");
            // sortiert
            bool sorted = true; int last = -1;
            for (int i = 0; i < q.autoCount(); ++i) { int p = 0; uint32_t k = 0; float v = 0; q.autoAt(i, p, k, v); sorted = sorted && p >= last; last = p; }
            CHECK(sorted, "REC: Ereignisse nach Position sortiert");
            q.setPlaying(false); run(q, 2000);
            CHECK(!q.recAuto(), "Stopp nimmt REC zurueck");
            // Wiedergabe: Regler auf 0 setzen, ab Takt 1 abspielen -> Automation setzt ihn wieder
            q.bass(0).setParam(rh::P303_CUTOFF, 0.05f);
            q.setBar(0); q.setPlaying(true);
            run(q, sr * 2 / 3);
            const float c = q.bass(0).param(rh::P303_CUTOFF);
            std::printf("   Cutoff nach Wiedergabe: %.3f\n", c);
            CHECK(c > 0.25f, "Wiedergabe: Automation setzt den Regler im Song-Modus");
            // Sprung nach hinten: Chase setzt den zuletzt gueltigen Wert, auch wenn das Ereignis vor der Position liegt
            q.setPlaying(false); run(q, 2000);
            q.bass(0).setParam(rh::P303_CUTOFF, 0.05f);
            q.setBar(1); q.setPlaying(true); run(q, 4000);
            CHECK(q.bass(0).param(rh::P303_CUTOFF) > 0.5f, "Sprung/Start in spaeteren Takt: letzter Wert wird nachgefuehrt");
            // Pattern-Modus: keine Automation
            q.setPlaying(false); run(q, 2000);
            q.setSongMode(false);
            q.bass(0).setParam(rh::P303_CUTOFF, 0.05f);
            q.setBar(0); q.setPlaying(true); run(q, sr);
            CHECK(std::fabs(q.bass(0).param(rh::P303_CUTOFF) - 0.05f) < 1e-4f, "Pattern-Modus: Automation wird nicht abgespielt");
            q.setPlaying(false); run(q, 2000);
            q.autoClear();
            CHECK(q.autoCount() == 0, "autoClear leert die Automation");
        }
        {   // Einstanzen: bestehende Ereignisse im beruehrten Bereich werden ersetzt, ausserhalb bleiben sie
            rh::Engine q{float(sr)};
            q.setBpm(120.f); q.setSongMode(true); q.setSongLen(4);
            for (int g = 0; g < 64; g += 4) q.autoAdd(g, kCut, 0.2f);
            const int before = q.autoCount();
            q.setRecAuto(true); q.setPlaying(true);
            run(q, sr / 20);
            for (int i = 0; i < 6; ++i) { q.touch(kCut, 0.8f); run(q, sr / 12); }
            int in = 0, old = 0;
            for (int i = 0; i < q.autoCount(); ++i) { int p = 0; uint32_t k = 0; float v = 0; q.autoAt(i, p, k, v); if (v > 0.7f) ++in; else if (p >= 40) ++old; }
            CHECK(in >= 3, "Einstanzen: neue Werte aufgenommen");
            CHECK(old >= 5 && q.autoCount() <= before + in, "Einstanzen: alte Ereignisse ausserhalb bleiben, im beruehrten Bereich ersetzt");
        }
        {   // Pattern-Wechsel werden im Song aufgenommen
            rh::Engine q{float(sr)};
            q.setBpm(120.f); q.setSongMode(true); q.setSongLen(4);
            q.setRecAuto(true); q.setPlaying(true);
            run(q, sr / 2);                        // mitten in Takt 1
            q.selectPattern(2, 5);                 // Rack 808 -> Pattern 6 ab naechstem Taktanfang
            run(q, sr * 4);                        // bis 4,5 s = mitten in Takt 3
            q.setPlaying(false); run(q, 2000);
            CHECK(q.songPattern(0, 2) == 0 && q.songPattern(1, 2) == 5 && q.songPattern(2, 2) == 5, "REC im Song: Pattern-Wechsel ab dem naechsten Taktanfang, danach gehalten");
            CHECK(q.songPattern(1, 0) == 0 && q.songPattern(1, 1) == 0, "REC im Song: andere Racks bleiben unberuehrt");
        }
        {   // REC nur im Song-Modus
            rh::Engine q{float(sr)};
            q.setRecAuto(true);
            CHECK(!q.recAuto(), "REC im Pattern-Modus nicht scharf");
        }
        {   // Muster-Werkzeuge
            rh::Engine q{float(sr)};
            q.setEditSeed(12345);
            q.clearPattern(0);
            q.setBassStep(0, 0, rh::packStep(true, true, false, 40));
            q.setBassStep(0, 3, rh::packStep(true, false, true, 43));
            q.selectPattern(0, 0);
            CHECK(q.editShift(0, +1) && (q.bassStep(0, 1) & 1) && ((q.bassStep(0, 1) >> 8) == 40) && (q.bassStep(0, 4) & 1), "SHIFT >: Schritte rutschen um einen nach hinten");
            CHECK(!(q.bassStep(0, 0) & 1), "SHIFT >: Schritt 1 danach leer");
            q.editShift(0, -1);
            CHECK((q.bassStep(0, 0) & 1) && (q.bassStep(0, 3) & 1), "SHIFT <: zurueck");
            q.setBassStep(0, 15, rh::packStep(true, false, false, 50));
            q.editShift(0, +1);
            CHECK((q.bassStep(0, 0) & 1) && ((q.bassStep(0, 0) >> 8) == 50), "SHIFT >: letzter Schritt rotiert nach vorn (Ring)");
            CHECK(q.editCanUndo() && q.editUndo() && (q.bassStep(0, 0) & 1) && ((q.bassStep(0, 0) >> 8) == 40) && (q.bassStep(0, 15) & 1) && ((q.bassStep(0, 15) >> 8) == 50), "UNDO stellt das Muster vor dem letzten Werkzeug wieder her");
            q.editTranspose(0, 12);
            CHECK(((q.bassStep(0, 0) >> 8) == 52) && ((q.bassStep(0, 3) >> 8) == 55) && (q.bassStep(0, 0) & 2), "TRANSPOSE +12: Noten hoch, Gate/Accent bleiben");
            for (int i = 0; i < 12; ++i) q.editTranspose(0, 12);
            CHECK(((q.bassStep(0, 0) >> 8) <= 96), "TRANSPOSE: bleibt im Notenbereich");
            CHECK(!q.editTranspose(2, 1), "TRANSPOSE: Drums nicht moeglich");
            // Drums: Shift rotiert Masken, Laenge beachtet
            q.clearPattern(2); q.selectPattern(2, 0);
            q.setDrumStep(0, rh::D_BD, 0, true); q.setDrumStep(0, rh::D_BD, 8, true);
            q.setStepLen(2, 8);
            q.editShift(2, -1);
            CHECK(q.drumStep(0, rh::D_BD, 7) && q.drumStep(0, rh::D_BD, 8) && !q.drumStep(0, rh::D_BD, 0), "SHIFT Drums: rotiert innerhalb der Pattern-Laenge, Rest unberuehrt");
            q.setStepLen(2, 16);
            // Random: aendert, Seed-bestimmt, Gate-Dichte plausibel
            q.selectPattern(1, 0); q.clearPattern(1);
            int gates = 0;
            for (int rep = 0; rep < 20; ++rep) { q.editRandom(1); for (int i = 0; i < 16; ++i) gates += q.bassStep(1, i) & 1; }
            std::printf("   RANDOM Gates im Mittel: %.1f von 16\n", gates / 20.0);
            CHECK(gates > 20 * 5 && gates < 20 * 14, "RANDOM Bass: Gate-Dichte plausibel");
            bool inRange = true;
            for (int i = 0; i < 16; ++i) { int n = q.bassStep(1, i) >> 8; inRange = inRange && n >= 12 && n <= 96; }
            CHECK(inRange, "RANDOM Bass: Noten im Bereich");
            q.selectPattern(3, 0); q.clearPattern(3);
            q.editRandom(3);
            int hits = 0; for (int v = 0; v < rh::D_COUNT; ++v) for (int i = 0; i < 16; ++i) hits += q.drumStep(1, v, i);
            CHECK(hits > 6, "RANDOM Drums: Muster erzeugt");
            // Alter: kleine Aenderung
            q.setBassStep(0, 5, 0); q.selectPattern(0, 0);
            uint16_t b0[16]; for (int i = 0; i < 16; ++i) b0[i] = q.bassStep(0, i);
            q.editAlter(0);
            int diff = 0; for (int i = 0; i < 16; ++i) diff += b0[i] != q.bassStep(0, i);
            CHECK(diff >= 1 && diff <= 5, "ALTER: veraendert einige wenige Schritte");
            // Copy / Paste / Cut
            q.selectPattern(0, 0); q.editCopy(0);
            q.selectPattern(0, 1); q.clearPattern(0);
            CHECK(q.editHasClip(0) && !q.editHasClip(2), "Zwischenablage: Bass-Muster nur fuer Bass");
            CHECK(q.editPaste(0) && (q.bassStep(0, 0) & 1) == (b0[0] & 1 ? (q.bassStep(0, 0) & 1) : 0) , "PASTE: fuegt ein");
            uint16_t a[16], c[16]; q.selectPattern(0, 0); for (int i = 0; i < 16; ++i) a[i] = q.bassStep(0, i);
            q.selectPattern(0, 1); for (int i = 0; i < 16; ++i) c[i] = q.bassStep(0, i);
            bool same = true; for (int i = 0; i < 16; ++i) same = same && a[i] == c[i];
            CHECK(same, "PASTE: Inhalt identisch mit Quelle");
            CHECK(!q.editPaste(2), "PASTE: Bass-Inhalt nicht in Drum-Rack");
            q.editCut(0);
            bool empty = true; for (int i = 0; i < 16; ++i) empty = empty && !(q.bassStep(0, i) & 1);
            CHECK(empty && q.editUndo() && (q.bassStep(0, 0) & 1) == (c[0] & 1), "CUT leert, UNDO bringt zurueck");
        }
    }

    // 18) Songlaenge 999, Shuffle je Rack
    {
        rh::Engine q{48000.f};
        q.setSongLen(999);
        q.setSongPattern(998, 2, 7);
        CHECK(q.songLen() == 999 && q.songPattern(998, 2) == 7 && rh::kSongBars == 999, "Song: bis 999 Takte");
        q.setSongLen(5000); q.setLoop(true, 5000, 5000);
        CHECK(q.songLen() == 999 && q.loopStart() == 998 && q.loopLen() == 999, "Song/Loop: Obergrenze 999");
        auto firstOnset = [](bool shuf) {
            rh::Engine e{48000.f};
            e.setBpm(120); e.setShuffle(1.f);
            e.setSolo(rh::CH_808, true);
            e.setShuffleRack(2, shuf);
            e.clearPattern(2); e.selectPattern(2, 0);
            e.setDrumStep(0, rh::D_BD, 1, true);
            e.fx().set(rh::FX_COMP_ON, 0);
            e.setPlaying(true);
            std::vector<float> b(2);
            for (int i = 0; i < 48000; ++i) { e.render(b.data(), 1); if (std::fabs(b[0]) > 0.01f) return i; }
            return -1;
        };
        const int on = firstOnset(true), off = firstOnset(false);
        std::printf("   Shuffle-Onset Schritt 2: an=%d aus=%d (erwartet Differenz 2040)\n", on, off);
        CHECK(on > 0 && off > 0 && std::abs((on - off) - 2040) <= 3, "Shuffle je Rack: aus = gerade, an = um 0,34 Schritt spaeter");
    }

    // 19) Song aus Pattern-Modus initialisieren, beruehrte Regler in Loop/Song kopieren
    {
        const uint32_t kCut = rh::autoKey(rh::AK_BASS, 0, rh::P303_CUTOFF);
        const uint32_t kRes = rh::autoKey(rh::AK_BASS, 0, rh::P303_RESO);
        rh::Engine q{48000.f};
        q.setSongMode(true); q.setSongLen(8);
        q.autoAdd(5, kCut, 0.1f);
        q.setSongPattern(3, 1, 9);
        q.selectPattern(1, 4); q.selectPattern(2, 6);
        q.bass(0).setParam(rh::P303_CUTOFF, 0.77f);
        q.songInitFromPattern();
        CHECK(q.songPattern(3, 1) == 4 && q.songPattern(0, 2) == 6 && q.songPattern(7, 2) == 6 && q.songPattern(500, 1) == 4, "INIT: alle Takte tragen die Pattern des Pattern-Modus");
        bool has = false, old = false;
        for (int i = 0; i < q.autoCount(); ++i) { int p = 0; uint32_t k = 0; float v = 0; q.autoAt(i, p, k, v); if (k == kCut && p == 0 && std::fabs(v - 0.77f) < 1e-5f) has = true; if (p == 5) old = true; }
        CHECK(has && !old, "INIT: alte Automation geloescht, Reglerstellung steht am Anfang");
        CHECK(q.autoCount() > 150, "INIT: alle Regler als Startzustand eingetragen");

        // COPY TOUCHED: ohne REC nichts
        CHECK(q.copyTouched() == -1, "COPY TOUCHED: nur bei aktivem REC");
        q.autoClear();
        q.autoAdd(0, kCut, 0.2f);        // vorher wirksam: 0,2
        q.setLoop(true, 2, 3);           // Takte 3-5 (Index 2..4)
        q.setRecAuto(true);
        q.touch(kCut, 0.9f);
        q.touch(kRes, 0.4f);
        q.selectPattern(2, 3);
        const int n = q.copyTouched();
        CHECK(n == 3, "COPY TOUCHED: zwei Regler und ein Pattern-Waehler gezaehlt");
        auto valAt = [&](uint32_t key, int pos) {
            float v = -1.f;
            for (int i = 0; i < q.autoCount(); ++i) { int p = 0; uint32_t k = 0; float x = 0; q.autoAt(i, p, k, x); if (k == key && p <= pos) v = x; }
            return v;
        };
        CHECK(std::fabs(valAt(kCut, 2 * 32) - 0.9f) < 1e-5f && std::fabs(valAt(kCut, 4 * 32 + 31) - 0.9f) < 1e-5f, "COPY TOUCHED: Wert gilt im ganzen Loop");
        CHECK(std::fabs(valAt(kCut, 5 * 32) - 0.2f) < 1e-5f && std::fabs(valAt(kCut, 1 * 32) - 0.2f) < 1e-5f, "COPY TOUCHED: vor und nach dem Loop gilt der alte Wert");
        CHECK(q.songPattern(2, 2) == 3 && q.songPattern(4, 2) == 3 && q.songPattern(1, 2) != 3, "COPY TOUCHED: Pattern im Loop gesetzt");
        // ohne Loop: ganzer Song
        q.setLoop(false, 0, 1);
        q.touch(kRes, 0.15f);
        q.copyTouched();
        CHECK(std::fabs(valAt(kRes, 0) - 0.15f) < 1e-5f && std::fabs(valAt(kRes, 7 * 32) - 0.15f) < 1e-5f, "COPY TOUCHED ohne Loop: ganzer Song");
    }

    // 20) INIT LOOP und Alternativschalter in der Automation
    {
        const uint32_t kCut = rh::autoKey(rh::AK_BASS, 0, rh::P303_CUTOFF);
        rh::Engine q{48000.f};
        q.setSongMode(true); q.setSongLen(8);
        q.autoAdd(0, kCut, 0.2f); q.autoAdd(3 * 32, kCut, 0.5f); q.autoAdd(4 * 32 + 8, kCut, 0.6f);
        q.selectPattern(1, 5);
        q.bass(0).setParam(rh::P303_CUTOFF, 0.9f);
        CHECK(q.loopInitFromPattern() == -1, "INIT LOOP: ohne Loop keine Aktion");
        q.setLoop(true, 2, 2);   // Takte Index 2..3
        CHECK(q.loopInitFromPattern() == 2, "INIT LOOP: zwei Takte");
        auto valAt = [&](int pos) { float v = -1.f; for (int i = 0; i < q.autoCount(); ++i) { int p = 0; uint32_t k = 0; float x = 0; q.autoAt(i, p, k, x); if (k == kCut && p <= pos) v = x; } return v; };
        CHECK(std::fabs(valAt(2 * 32) - 0.9f) < 1e-5f && std::fabs(valAt(3 * 32 + 31) - 0.9f) < 1e-5f, "INIT LOOP: Reglerstellung des Pattern-Modus im Loop");
        CHECK(std::fabs(valAt(4 * 32) - 0.5f) < 1e-5f && std::fabs(valAt(4 * 32 + 8) - 0.6f) < 1e-5f && std::fabs(valAt(0) - 0.2f) < 1e-5f, "INIT LOOP: ausserhalb bleibt alles wie vorher");
        CHECK(q.songPattern(2, 1) == 5 && q.songPattern(3, 1) == 5 && q.songPattern(4, 1) == 0 && q.songPattern(1, 1) == 0, "INIT LOOP: Pattern nur im Loop");
        // 808-Alternativschalter
        q.autoClear();
        q.autoAdd(0, rh::autoKey(rh::AK_ALT, 0, rh::D_LT), 1.f);
        q.setDrumAlt(rh::D_LT, false);
        q.setLoop(false, 0, 1); q.setBar(0); q.setPlaying(true);
        std::vector<float> b(4000); q.render(b.data(), 2000);
        CHECK(q.drumAlt(rh::D_LT), "Automation: Alternativschalter wird im Song gesetzt");
        q.setPlaying(false); q.render(b.data(), 2000);
        q.songInitFromPattern();
        q.setDrumAlt(rh::D_MT, true);
        q.songInitFromPattern();
        bool altIn = false;
        for (int i = 0; i < q.autoCount(); ++i) { int p = 0; uint32_t k = 0; float x = 0; q.autoAt(i, p, k, x); if (k == rh::autoKey(rh::AK_ALT, 0, rh::D_MT) && x > 0.5f) altIn = true; }
        CHECK(altIn, "INIT SONG: Alternativschalter als Startzustand");
    }

    // 21) TAP REC und Vintage-Decay
    {
        rh::Engine q{48000.f};
        q.setBpm(120);   // 6000 Samples je Schritt
        q.clearPattern(0); q.selectPattern(0, 0);
        q.clearPattern(2); q.selectPattern(2, 0);
        std::vector<float> b(2 * 512);
        q.tapRecord(0, 0);                               // steht still: wirkungslos
        q.render(b.data(), 512);
        bool none = true; for (int i = 0; i < 16; ++i) none = none && !(q.bassStep(0, i) & 1);
        CHECK(none, "TAP REC: im Stand keine Wirkung");
        q.setPlaying(true);
        q.render(b.data(), 512);                         // Schritt 0 gefeuert, wir sind bei ~Sample 500
        for (int n = 0; n < 8; ++n) q.render(b.data(), 512);   // ~4600: Schritt 0 laeuft noch, Schritt 1 in 1400 Samples
        q.tapRecord(0, 0);                               // naeher an Schritt 1 -> Schritt 1
        q.render(b.data(), 8);
        q.tapRecord(2, rh::D_SD);
        q.render(b.data(), 64);
        CHECK((q.bassStep(0, 1) & 1) && !(q.bassStep(0, 0) & 1), "TAP REC Bass: naechstgelegener Schritt wird Note");
        CHECK(q.drumStep(0, rh::D_SD, 1), "TAP REC Drums: Stimme am naechstgelegenen Schritt gesetzt");
        for (int n = 0; n < 4; ++n) q.render(b.data(), 512);   // Schritt 1 laeuft seit ~700 Samples
        q.tapRecord(2, rh::D_BD);
        q.render(b.data(), 64);
        CHECK(q.drumStep(0, rh::D_BD, 1), "TAP REC: kurz nach dem Schritt bleibt es beim gerade gespielten Schritt");
        q.tapRecord(2, rh::D_COUNT);
        q.render(b.data(), 64);
        CHECK(q.drumAccentStep(0, 1), "TAP REC: Accent-Spur");
        q.setPlaying(false); q.render(b.data(), 512);
        q.setSongMode(true); q.setPlaying(true); q.render(b.data(), 512);
        q.tapRecord(0, 0); q.render(b.data(), 64);
        int notes = 0; for (int i = 0; i < 16; ++i) notes += q.bassStep(0, i) & 1;
        CHECK(notes == 1, "TAP REC: im Song-Modus keine Wirkung");
        // Vintage: kuerzerer Decay -> weniger Energie im Ausklang
        auto tail = [](bool vin) {
            rh::Synth303 s; s.init(48000.f); s.setParam(rh::P303_DECAY, 0.6f); s.setParam(rh::P303_CUTOFF, 0.1f); s.setParam(rh::P303_ENVMOD, 1.f); s.setVintage(vin);
            s.noteOn(36, false, false);
            double e = 0; float prev = 0; for (int i = 0; i < 48000; ++i) { const float x = s.process(); if (i > 12000) e += double(x - prev) * (x - prev); prev = x; }
            return e;   // Helligkeit des Ausklangs
        };
        const double eOff = tail(false), eOn = tail(true);
        std::printf("   Vintage Ausklang: aus=%.3f an=%.3f\n", eOff, eOn);
        CHECK(eOn < eOff * 0.9, "VINTAGE: kuerzerer Decay");
        rh::Engine v{48000.f};
        v.setVintage(true);
        CHECK(v.vintage(), "VINTAGE: Schalter");
        v.resetProject();
        CHECK(!v.vintage(), "VINTAGE: Projekt-Reset schaltet aus");
    }

    {
        // 22) Demo-Song "Acid Techno": Song-Modus, 32 Takte, Automation, endlich, nicht uebersteuert, Breakdown leiser
        rh::Engine e(sr);
        e.loadDemoProject();
        CHECK(e.songMode() && e.songLen() == 32 && e.bpm() == 138.f && e.autoCount() > 30, "DEMO-SONG: Song-Modus, 32 Takte, 138 BPM, Automation");
        e.setPlaying(true);
        const int barS = int(4 * 60.0 / 138.0 * sr);
        std::vector<float> all(((size_t(barS) * 21 * 2) / 512 + 1) * 512);
        for (size_t i = 0; i < all.size(); i += 512) e.render(&all[i], 256);
        bool fin = true; float pk = 0;
        double rms[21] = {0};
        for (int b = 0; b < 21; ++b) {
            for (size_t i = size_t(b) * barS * 2; i < size_t(b + 1) * barS * 2; ++i) { fin = fin && std::isfinite(all[i]); pk = std::max(pk, std::fabs(all[i])); rms[b] += double(all[i]) * all[i]; }
            rms[b] = std::sqrt(rms[b] / (2.0 * barS));
        }
        std::printf("   Demo-Song peak=%.3f Takt 8=%.3f Breakdown (Takt 18)=%.3f\n", pk, rms[7], rms[17]);
        CHECK(fin && pk <= 1.0f, "DEMO-SONG: endlich und nicht uebersteuert");
        CHECK(rms[17] < rms[7] * 0.85, "DEMO-SONG: Breakdown ist leiser als der Hauptteil");
        bool follow = true;
        for (int r = 0; r < 4; ++r) follow = follow && e.selectedPattern(r) == e.playingPattern(r);
        CHECK(follow && e.autoRev() > 20, "DEMO-SONG: Anzeige folgt dem Song, Automationszaehler laeuft");
    }

    std::printf("%s (%d Fehler)\n", fails ? "FEHLER" : "ALLES OK", fails);
    return fails ? 1 : 0;
}
