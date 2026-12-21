# Design: Virtuelle PDF-Vorschau

## Context

`PdfImageScrollingPanel` rendert Seiten sequenziell in Batches (5 bzw. 10 Seiten) in ein `BoxLayout`, hält jede Seite als PNG-Temp-Datei (`orgImage`) und erzeugt pro Seite eine `PdfPageImage`-Komponente. Ein Sprung auf Seite N rendert 1..N, ein Zoom dekodiert und skaliert alle bisher gerenderten Seiten neu. Ziel sind Bedienzeiten unabhängig von Seitenzahl/Position und ein begrenzter Speicherbedarf bei PDFs mit 1000+ Seiten.

## Goals / Non-Goals

- Goals: Öffnen, Springen, Zoomen in nahezu konstanter Zeit; Speicher ≈ PDF-Bytes + festes Bild-Budget; gleiche Bedienung und gleiche Darstellungsgröße wie bisher.
- Non-Goals: Text-/E-Rechnungs-Tabs, `PdfPageReorderDialog`, Thumbnail-Leiste, Suche im PDF, Änderung der Aufrufer-API. Das Dokument selbst (`byte[] content`) bleibt im Speicher, wie es von den Aufrufern geliefert wird.

## Decisions

### Seitenlayout-Modell (`PdfPageLayoutModel`)
- Beim Öffnen werden per `doc.getPages()`-Iterator (nicht `getPage(i)`, das ist je Aufruf linear) CropBox und `/Rotate` aller Seiten gelesen – kein Rendering, auch bei mehreren tausend Seiten im Millisekundenbereich.
- Anzeigegröße je Seite nach der bisherigen Formel: Höhe = `max(Panelhöhe − 55, 400) × Zoom`, Breite proportional; Querformat zusätzlich ÷ (297/210). Plus konstanter Rahmen-/Beschriftungs-Overhead einer `PdfPageImage`, einmalig gemessen.
- Präfixsummen `tops[]`; `topOf(page)` O(1), `pageAt(y)` per binärer Suche. Reine Logik ohne Swing → unit-testbar.

### Virtuelle Seitenliste
- `pnlPages` erhält ein eigenes Layout: bevorzugte Größe = `maxWidth × totalHeight`. Ein Listener am Viewport bestimmt den sichtbaren Bereich ± 2 Seiten; nur dafür existieren `PdfPageImage`-Komponenten (Pool, Wiederverwendung), positioniert per `setBounds`.
- Navigation = `setViewPosition(0, topOf(p))`; aktuelle Seite = `pageAt(viewY)`. Die bisherige Komponenten-Iteration, das Batch-Nachladen am Listenende und das Warten per Timer entfallen.

### Render-Dienst (`PdfRenderService`)
- Ein `PDDocument` pro Anzeige, einmal geladen mit `MemoryUsageSetting.setupMixed(...)`, und ein `PDFRenderer`. PDFBox ist pro Dokument nicht thread-safe → genau ein Daemon-Worker-Thread.
- Anfragen tragen Seite, physische Zielgröße und eine Generationsnummer. Neue Anfragen (sichtbare Seiten) haben Vorrang; Anfragen veralteter Generationen (nach Zoom, Größenänderung, Sprung weit weg) werden verworfen, ebenso Seiten, die den Sichtbereich wieder verlassen haben.
- Rendern direkt in Zielgröße: `renderImage(page, scale, ImageType.RGB)` mit `scale = physischeHöhe / Seitenhöhe in pt`; physisch = logisch × Display-Skalierung (`getDisplayScaleFactor()` bleibt). `calculateDpi` und das zweifache bikubische Skalieren entfallen.
- Ergebnisse per `SwingUtilities.invokeLater`.

### Bild-Cache (`PdfPageImageCache`)
- LRU (`LinkedHashMap`, access-order) mit Byte-Budget `min(192 MB, Runtime.maxMemory() / 4)`; Größe = Breite × Höhe × 4. Bei Überschreitung werden zuerst die am längsten nicht sichtbaren Seiten verdrängt.
- Einträge merken die Generation; veraltete Bilder dürfen bis zum Eintreffen des neuen Bildes gestreckt gezeichnet werden.

### HiDPI-Darstellung (`HiDpiPageIcon`)
- `Icon` mit logischer Größe, das das physisch gerenderte Bild bilinear auf die logische Größe zeichnet; Java2D bildet das auf HiDPI-Displays 1:1 auf Gerätepixel ab. Ohne Bild: Platzhalter (Hintergrund, „Seite n wird geladen…“).

### Zoom und Größenänderung
- Slider-Änderungen werden über einen Swing-Timer (~150 ms) entprellt. Danach: Position (Seite + relativer Versatz, horizontal relativ) merken → Modell neu berechnen → Generation erhöhen → `revalidate` → Position sofort setzen → sichtbare Seiten anfordern. Gleiches Vorgehen bei Änderung der Panelhöhe.

### Drehen / Löschen
- PDF-Änderung und `saveCallback` wie bisher. Danach `reload(content)` im Render-Dienst, Modell aktualisieren (Drehen: Maße betroffener Seiten; Löschen: neu aufbauen), betroffene bzw. alle Cache-Einträge verwerfen, Position halten.

### Lebenszyklus
- `removeNotify`, `dispose` und Dokumentwechsel (`showContent`) schließen Dokument und Worker und leeren den Cache; bei erneutem `addNotify` wird lazy wieder geöffnet. `removeNotify` ist maßgeblich, weil viele Aufrufer `dispose()` nicht aufrufen.

## Risks / Trade-offs

- Schnelles Scrollen zeigt kurz Platzhalter → bewusst; Rendern einer Seite in Anzeigegröße ist schnell, veraltete Anfragen werden verworfen.
- Seiten mit sehr aufwendigem Inhalt (große Scans) blockieren den einzigen Worker kurzzeitig → Generation/Verwerfen begrenzt den Stau; Parallelität würde mehrere Dokumentkopien erfordern und ist nicht vorgesehen.
- Null-/Custom-Layout von `pnlPages` muss im NetBeans-GUI-Builder darstellbar bleiben (Custom Creation Code).
- Höhen-Overhead von `PdfPageImage` hängt vom Look&Feel ab → zur Laufzeit messen, nicht fest kodieren.

## Migration Plan

Reine Client-Änderung, keine Daten- oder Konfigurationsmigration. Die Einstellung `pdf.zoomfactor` bleibt gültig.

## Open Questions

- Soll das Cache-Budget konfigurierbar sein (Client-Einstellung)? Vorschlag: zunächst fest, bei Bedarf später.
