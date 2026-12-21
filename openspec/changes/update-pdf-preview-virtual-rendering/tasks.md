## 1. Grundlagen

- [x] 1.1 `PdfPageLayoutModel`: Seitenmaße (CropBox, `/Rotate`) per Seiten-Iterator lesen, Anzeigegrößen nach bisheriger Formel inkl. Querformat-Faktor, Präfixsummen, `topOf`, `pageAt`, Gesamtmaße.
- [x] 1.2 `PdfPageImageCache`: LRU mit Byte-Budget und Generationsnummer.
- [x] 1.3 `PdfRenderService`: einmal geladenes `PDDocument` (`MemoryUsageSetting.setupMixed`), ein Worker-Thread, priorisierte Anfragen, Verwerfen veralteter Generationen, Rendern in Zielgröße, `reload`, `close`.
- [x] 1.4 `PdfPageIcon`: logische Größe, bilineares Zeichnen des physischen Bildes, Platzhalter und gestreckte Vorschau.

## 2. Umbau der Vorschau

- [x] 2.1 `pnlPages` auf virtuelle Seitenliste umstellen (eigenes Layout, Komponenten-Pool für Sichtbereich ± 2), `.form` konsistent halten (Custom Creation Code), Statuslabel `lblContent` erhalten.
- [x] 2.2 `PdfPageImage` (+ `.form`): Platzhalter/Größe ohne Bild, Übernahme des neuen Icons; Drehen/Löschen-Buttons unverändert.
- [x] 2.3 Navigation (Seitenfeld, Buttons, Pfeiltasten, Scroll-Listener) auf `topOf`/`pageAt` umstellen; Timer-Warten und Komponenten-Iteration entfernen.
- [x] 2.4 Zoom entprellen, Position sofort halten, nur sichtbare Seiten neu anfordern; Slider nicht mehr sperren. Neuberechnung bei Panel-Größenänderung.
- [x] 2.5 Drehen/Löschen an Render-Dienst, Modell und Cache anbinden, Position halten.
- [x] 2.6 Lebenszyklus: Freigabe in `removeNotify`/`dispose`/`showContent`, lazy Wiederöffnen in `addNotify`.
- [x] 2.7 Entfernen: `orgImage`, Temp-PNG-Methoden, `renderedPages`, Batch-Nachladen, `getMaxRenderPages`, `calculateDpi`, `createHiDpiAwareImage`, `jumpTimer`, Zoom-Neuaufbau-Thread (sofern nicht mehr referenziert).

## 3. Tests und Prüfung

- [x] 3.1 Unit-Tests `PdfPageLayoutModelTest` (Präfixsummen, Grenzen von `pageAt`/`topOf`, Querformat, Zoom, 5000 Seiten) und `PdfPageImageCacheTest` (Budget, Verdrängung, Schutz der sichtbaren Seiten).
- [ ] 3.2 Manuell mit fiktiven PDFs (~50, 1000, 3000 Seiten, gemischt Hoch/Quer/gedreht): Öffnen, Sprung zu Seite 2500, Zoom 100→250→50 auf Seite 1800, schnelles Scrollen, Drehen/Löschen, HiDPI-Schärfe.
- [ ] 3.3 Speicher (VisualVM/JConsole): Heap nach Scrollen durch 3000 Seiten ≈ PDF-Größe + Cache-Budget; keine Temp-Bilddateien; kein Worker-Thread nach Schließen.
- [ ] 3.4 Aufrufer prüfen (Dokumentvorschau, EDA, Zeiterfassungsbericht, beA-Prüfprotokoll); Formulare im NetBeans-GUI-Builder öffnen; `git diff --check`.
