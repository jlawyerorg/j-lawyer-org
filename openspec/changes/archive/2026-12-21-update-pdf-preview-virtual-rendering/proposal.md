# Change: PDF-Vorschau für sehr große Dokumente – virtuelle Seitenliste und Rendern nach Sichtbarkeit

## Why

Seitensprung und Zoom in der PDF-Vorschau des installierten Clients dauern bei großen Dokumenten lange. Anwender arbeiten häufig mit PDFs von mehr als 1000 Seiten (Akten, Beiakten, beA-Eingänge). Die heutige Vorschau (`PdfImageScrollingPanel`) legt alle Seiten als echte Komponenten untereinander, rendert für einen Sprung auf Seite N alle Seiten 1..N, speichert jedes Seitenbild als PNG in einer Temp-Datei und baut bei jeder Zoomänderung sämtliche bisher gerenderten Seiten neu auf. Laufzeit und Speicherbedarf wachsen dadurch mit Seitenzahl und Position; alle Seiten im Speicher zu halten ist bei dieser Dokumentgröße ausgeschlossen.

## What Changes

- Die Vorschau kennt nach dem Öffnen sofort Seitenzahl und Seitenformate (ohne Rendering) und legt eine **virtuelle Seitenliste** an: Scrollhöhe und Seitenpositionen werden berechnet, Swing-Komponenten existieren nur für den sichtbaren Bereich zuzüglich weniger Nachbarseiten.
- Gerendert werden nur sichtbare bzw. unmittelbar benachbarte Seiten, **direkt in der benötigten Anzeigegröße** (statt fester DPI mit nachträglichem Herunterskalieren). Noch nicht gerenderte Seiten erscheinen als Platzhalter in korrekter Größe.
- Seitenbilder liegen in einem **größenbegrenzten Speicher-Cache** (Byte-Budget, LRU). Temporäre Bilddateien entfallen. Das PDF wird pro Anzeige nur einmal geparst.
- **Seitensprung** (Eingabefeld, Buttons, Pfeiltasten) positioniert sofort, unabhängig davon, ob Seiten dazwischen je gerendert wurden.
- **Zoom** positioniert sofort auf derselben Seite und Stelle; nur sichtbare Seiten werden neu gerendert, bis dahin dient das vorherige Bild als gestreckte Vorschau. Der Zoom-Regler wird entprellt und während des Renderns nicht mehr gesperrt.
- **Drehen und Löschen** von Seiten erhalten die Position; nur Betroffenes wird neu gerendert.
- Ressourcen (geöffnetes PDF, Render-Thread, Cache) werden beim Schließen der Vorschau bzw. beim Dokumentwechsel freigegeben.
- Bedienung und öffentliche Schnittstelle der Vorschau (Konstruktor, `showContent`, Seitenfeld, Buttons, Text- und E-Rechnungs-Tabs) bleiben unverändert.

## Impact

- **Affected specs:** neue Capability `pdf-preview`.
- **Affected code:** `j-lawyer-client`, Package `com.jdimension.jlawyer.client.editors.documents.viewer`: `PdfImageScrollingPanel` (+ `.form`), `PdfPageImage` (+ `.form`), neue Klassen für Seitenlayout, Render-Dienst, Bild-Cache und HiDPI-Icon; neue Unit-Tests.
- **Not affected:** Server, REST, Datenbank, gespeicherte Dokumente, `PdfPageReorderDialog`, die übrigen Vorschau-Typen. Aufrufer (`DocumentViewerFactory`, `EdaPanel`, `TimesheetReportDialog`, `BeaSignaturesVerificationDialog`) benötigen keine Anpassung.
- **Rollback:** Client-Änderung zurücknehmen; keine Datenmigration.
