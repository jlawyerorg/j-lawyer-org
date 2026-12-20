# attachment-local-save Specification

## Purpose
Lokales Speichern von E-Mail- und beA-Anhängen im Desktop-Client: einzeln per Speichern-Dialog oder mehrere in einem Schritt in ein Verzeichnis, mit Konfliktauflösung und optionalem Öffnen des Zielordners.
## Requirements
### Requirement: Save Single Attachment Locally
Ist in der E-Mail- oder beA-Ansicht genau ein Anhang markiert, SHALL "als lokale Datei..." einen
Datei-Speichern-Dialog mit dem Anhangsnamen als Vorschlag öffnen.

#### Scenario: Ein Anhang markiert
- **WHEN** der Nutzer genau einen Anhang markiert und "als lokale Datei..." wählt
- **THEN** öffnet sich ein Speichern-Dialog mit vorbelegtem Dateinamen
- **AND** nach Bestätigung wird der Anhang unter dem gewählten Pfad gespeichert

### Requirement: Save Multiple Attachments To Directory
Sind mehrere Anhänge markiert, SHALL das System genau einen Verzeichnis-Auswahldialog anzeigen
und alle markierten Anhänge unter ihrem (bereinigten) Originalnamen in das gewählte Verzeichnis
speichern. Dies gilt für E-Mail-Anhänge sowie fachliche und technische beA-Anhänge.

#### Scenario: Mehrere Anhänge ohne Konflikt
- **WHEN** der Nutzer fünf Anhänge markiert, "als lokale Datei..." wählt und ein leeres Verzeichnis auswählt
- **THEN** werden alle fünf Anhänge ohne weitere Rückfrage in diesem Verzeichnis gespeichert
- **AND** während des Speicherns wird ein Fortschritt angezeigt

#### Scenario: Verzeichnisdialog abgebrochen
- **WHEN** der Nutzer den Verzeichnisdialog abbricht
- **THEN** wird kein Anhang gespeichert

#### Scenario: Unzulässige Zeichen im Namen
- **WHEN** ein Anhangsname Zeichen enthält, die im Dateisystem unzulässig sind
- **THEN** werden nur diese Zeichen ersetzt (Umlaute bleiben erhalten) und der Anhang wird gespeichert

### Requirement: Resolve Name Conflicts On Bulk Save
Existiert eine Zieldatei bereits oder tragen mehrere markierte Anhänge denselben Namen, SHALL das
System nachfragen und die Optionen Überschreiben, Umbenennen, Überspringen und Abbrechen
anbieten, wobei die Entscheidung für alle weiteren Konflikte übernommen werden kann.

#### Scenario: Umbenennen
- **WHEN** `Anlage.pdf` im Zielverzeichnis existiert und der Nutzer "Umbenennen" wählt
- **THEN** wird der Anhang als `Anlage (1).pdf` gespeichert (bzw. nächste freie Nummer)

#### Scenario: Entscheidung für alle übernehmen
- **WHEN** der Nutzer bei einem Konflikt "Überspringen" mit "für alle weiteren übernehmen" wählt
- **THEN** werden alle weiteren Konflikte ohne Rückfrage übersprungen

#### Scenario: Doppelte Namen innerhalb der Nachricht
- **WHEN** zwei markierte Anhänge denselben Namen tragen
- **THEN** wird der zweite nicht still überschrieben, sondern wie ein Konflikt behandelt

### Requirement: Partial Failure Reporting
Schlägt das Laden oder Schreiben einzelner Anhänge fehl, SHALL das System die übrigen Anhänge
weiter speichern und am Ende gespeicherte, übersprungene und fehlgeschlagene Anhänge melden.

#### Scenario: Ein Anhang nicht ladbar
- **WHEN** einer von drei Anhängen nicht vom Server geladen werden kann
- **THEN** werden die beiden anderen gespeichert
- **AND** die Zusammenfassung nennt den fehlgeschlagenen Anhang

### Requirement: Open Folder After Local Save
Der Speichern- bzw. Verzeichnisdialog für das lokale Speichern von Anhängen SHALL eine Option
"Ordner nach dem Speichern öffnen" anbieten, deren Zustand gemerkt wird. Ist sie aktiv, SHALL das
Zielverzeichnis nach dem Speichern im Dateimanager des Betriebssystems geöffnet werden. Beim
Speichern in eine Akte SHALL kein Ordner geöffnet werden.

#### Scenario: Option aktiv
- **WHEN** der Nutzer die Option aktiviert und Anhänge lokal speichert
- **THEN** öffnet sich nach dem Speichern das Zielverzeichnis im Dateimanager
- **AND** beim nächsten Speichern ist die Option wieder vorausgewählt

#### Scenario: Nichts gespeichert
- **WHEN** alle Anhänge übersprungen wurden oder fehlgeschlagen sind
- **THEN** wird kein Ordner geöffnet

