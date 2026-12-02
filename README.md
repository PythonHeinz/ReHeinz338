# ReHeinz338

Native Android-Groovebox (Google Pixel, arm64) mit zwei Bass-Synths im 303-Stil, Drums im 808-/909-Stil,
16-Schritt-Sequencer und Effekten. Eigenes Design, keine Samples, alles wird berechnet.
Schwesterprojekt zur Web-Version ReHeinz in [AIUIheinz](https://github.com/PythonHeinz/AIUIheinz).

## Installieren (Pixel)
APK laden: <https://github.com/PythonHeinz/ReHeinz338/releases/download/latest/ReHeinz338-arm64.apk>
Datei oeffnen, einmalig "Unbekannte Apps installieren" erlauben. Gebaut wird die APK von GitHub Actions bei jedem Push auf `main`.

## Aufbau
- `engine/` C++20-DSP (Header-only): `engine.h` Taktgeber+Mixer, `synth303.h`, `drum808.h`, `dsp.h`
- `app/src/main/cpp/` JNI + Oboe-Audioausgabe
- `app/src/main/java/` Kotlin/Compose-Oberflaeche
- `tests/engine_test.cpp` Host-Tests (Timing, Klang endlich/nicht stumm, Shuffle, Stopp, Projekt-Init/Demo)
- SET-Dialog: Projekte als JSON in Music/ReHeinz338/Songs (Ausweichordner Documents/ReHeinz338/Songs)

## Etappen
1. Projekt, Engine, 303 x2 + 808, Testoberflaeche (fertig)
2. 909-Drums, Effekte (PCF, Delay, Distortion, Compressor) (**Engine fertig**), komplette Hardware-Oberflaeche, Hochformat (offen)
3. WAV-Export in den Musikordner (fuer heinzPAD) (Aufnahme + Speichern eingebaut), Feinschliff

## Host-Tests
    g++ -std=c++20 -O2 -I engine tests/engine_test.cpp -o engine_test && ./engine_test [ausgabe.wav]

## Update-Knopf und Signierschluessel
Die App sucht per Knopf im Release `latest` nach einer neueren Build-Nummer (`build=N` in der Release-Beschreibung = `versionCode`),
laedt die APK und oeffnet den Android-Installer. Damit Android Updates annimmt, muss jeder Build mit demselben Schluessel signiert sein.
Der Schluessel liegt nicht im Repo, sondern als GitHub-Secrets `KEYSTORE_B64` (Base64 der .jks, Alias `reheinz`) und `KEYSTORE_PASSWORD`.
Ohne Secrets baut der Workflow mit einem Debug-Schluessel (installierbar, aber ohne Update ueber die App).
