# pdf-preview Specification

## Purpose
Beschreibt die PDF-Vorschau des Desktop-Clients: Navigation (Seitensprung, Blättern), Zoom mit Beibehaltung der Leseposition, Rendern nur der sichtbaren Seiten und begrenzter Speicherbedarf, sodass auch PDFs mit mehreren tausend Seiten bedienbar bleiben.

## Requirements
### Requirement: Jump to a specific page
Der PDF-Viewer des installierten Clients MUST im Kopfbereich ein Eingabefeld mit der aktuellen Seitennummer und der Gesamtseitenzahl anzeigen. Bestätigt der Anwender eine Seitennummer mit Enter, MUST der Viewer diese Seite anzeigen, auch wenn sie und die Seiten davor noch nie gerendert wurden. Werte außerhalb des Bereichs MUST der Viewer auf die erste bzw. letzte Seite begrenzen; nicht numerische Eingaben MUST er verwerfen.

#### Scenario: Jump to a page that has never been displayed
- **WHEN** ein Anwender in einem PDF mit 3000 Seiten auf Seite 1 die Seitennummer `2500` eingibt und Enter drückt
- **THEN** zeigt der Viewer Seite 2500 an, ohne zuvor die Seiten 1 bis 2499 zu rendern

#### Scenario: Out-of-range input
- **WHEN** ein Anwender in einem PDF mit 25 Seiten `999` eingibt und Enter drückt
- **THEN** zeigt der Viewer Seite 25 an und das Feld zeigt `25`

#### Scenario: Non-numeric input
- **WHEN** ein Anwender `abc` eingibt und Enter drückt
- **THEN** bleibt die angezeigte Seite unverändert und das Feld zeigt wieder die aktuelle Seitennummer

### Requirement: Zoom keeps the reading position
Beim Ändern des Zoomfaktors MUST der Viewer dieselbe Seite und dieselbe relative Stelle innerhalb der Seite angezeigt lassen. Der Viewer MUST die neue Position unmittelbar setzen und darf nicht auf das Neu-Rendern aller Seiten warten.

#### Scenario: Zoom on a later page
- **WHEN** ein Anwender in einem PDF mit 1000 Seiten zur Mitte von Seite 800 gescrollt hat und den Zoom von 100 % auf 200 % ändert
- **THEN** zeigt der Viewer weiterhin die Mitte von Seite 800 in der neuen Größe an

#### Scenario: Dragging the zoom slider
- **WHEN** ein Anwender den Zoom-Regler zügig über mehrere Werte zieht
- **THEN** bleibt der Regler bedienbar und der Viewer rendert die sichtbaren Seiten für den zuletzt gewählten Wert

### Requirement: Render only what is visible
Der Viewer MUST Seitenzahl und Seitenformate unmittelbar nach dem Öffnen bereitstellen, ohne Seiten zu rendern. Er MUST nur sichtbare und unmittelbar benachbarte Seiten rendern und noch nicht gerenderte Seiten als Platzhalter in der korrekten Größe anzeigen, sodass Scrollleiste und Seitenpositionen von Anfang an dem gesamten Dokument entsprechen.

#### Scenario: Opening a large PDF
- **WHEN** ein Anwender ein PDF mit 3000 Seiten in der Vorschau öffnet
- **THEN** zeigt der Viewer sofort die Gesamtseitenzahl, die Scrollleiste entspricht dem ganzen Dokument und gerendert wird nur der sichtbare Bereich

#### Scenario: Fast scrolling
- **WHEN** ein Anwender schnell über Hunderte Seiten scrollt
- **THEN** erscheinen nicht gerenderte Seiten als Platzhalter in korrekter Größe und anschließend wird nur der Bereich gerendert, an dem der Anwender stehen bleibt

### Requirement: Bounded memory for page images
Der Viewer MUST gerenderte Seitenbilder in einem größenbegrenzten Speicher halten und weit entfernte Seiten bei Bedarf freigeben. Er MUST NOT Seitenbilder als temporäre Dateien ablegen. Der Speicherbedarf für Seitenbilder MUST unabhängig von der Seitenzahl des Dokuments begrenzt bleiben. Beim Schließen der Vorschau oder beim Wechsel des Dokuments MUST der Viewer das geöffnete Dokument, den Render-Thread und die Seitenbilder freigeben.

#### Scenario: Scrolling through a very large PDF
- **WHEN** ein Anwender ein PDF mit 3000 Seiten vollständig durchscrollt
- **THEN** überschreitet der Speicher für Seitenbilder das festgelegte Budget nicht und es entstehen keine temporären Bilddateien

#### Scenario: Closing the preview
- **WHEN** ein Anwender die Vorschau schließt oder ein anderes Dokument auswählt
- **THEN** sind das zuvor geöffnete Dokument, sein Render-Thread und seine Seitenbilder freigegeben

### Requirement: Page edits keep the position
Dreht oder löscht ein Anwender Seiten in der Vorschau eines bearbeitbaren Dokuments, MUST der Viewer die Änderung wie bisher speichern, die angezeigte Position beibehalten und nur die betroffenen Seiten neu rendern; beim Löschen MUST die Seitennummerierung danach dem geänderten Dokument entsprechen.

#### Scenario: Rotate a page in a large PDF
- **WHEN** ein Anwender in einem PDF mit 1000 Seiten Seite 640 nach rechts dreht
- **THEN** wird das Dokument gespeichert, der Viewer bleibt bei Seite 640 und rendert nur diese Seite neu

#### Scenario: Delete a page
- **WHEN** ein Anwender in einem PDF mit 1000 Seiten Seite 640 löscht
- **THEN** wird das Dokument gespeichert, die Gesamtseitenzahl ist 999 und der Viewer zeigt die bisherige Seite 641 als neue Seite 640 an

