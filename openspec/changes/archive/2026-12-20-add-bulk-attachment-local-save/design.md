## Context
Beide Views enthalten nahezu identischen Code (Schleife über `getSelectedValuesList()`, pro
Eintrag `JFileChooser.showSaveDialog`). Unterschiedlich ist nur, wie die Bytes eines Anhangs
beschafft werden (E-Mail: Server/EML/Outlook; beA: `ensureAttachmentContent`, ggf. Nachladen).

## Decisions
- **Gemeinsame Hilfsklasse** `AttachmentSaveHelper` mit
  `saveAttachments(Component parent, List<String> names, AttachmentContentProvider provider)`;
  `AttachmentContentProvider` ist ein funktionales Interface `byte[] load(int index) throws Exception`.
  Die Views liefern nur noch Namen und Provider.
- **Ein vs. mehrere**: bei `names.size()==1` bisheriger Dateidialog, sonst Verzeichnisdialog
  (`DIRECTORIES_ONLY`, Start-/Merkverzeichnis über `FileChooserUtils`, gleicher Schlüssel wie der
  Einzeldialog, damit beide Wege dasselbe Verzeichnis vorschlagen).
- **Konfliktdialog**: `JOptionPane` mit Optionen Überschreiben / Umbenennen / Überspringen /
  Abbrechen plus Checkbox "für alle weiteren übernehmen". Kein eigener Dialog mit `.form`.
- **Nachladen im Hintergrund**: Inhalte werden bereits heute synchron im EDT geladen. Für große
  Mengen wird das Speichern in einen `SwingWorker` mit `ProgressIndicator` verlegt;
  Konfliktrückfragen werden vorab (vor dem Laden) anhand der Namen geklärt, damit der Worker
  ohne UI-Interaktion durchläuft.

## Risks / Trade-offs
- Gleichnamige Anhänge innerhalb derselben Nachricht kommen vor (z. B. zweimal `Anlage.pdf`).
  Ohne Sonderbehandlung würde der zweite den ersten still überschreiben – daher zählen solche
  internen Duplikate ebenfalls als Konflikt.

- **Ordner öffnen**: Checkbox als Accessory des `JFileChooser` statt eines zusätzlichen
  Dialogs nach dem Speichern – kein Mehrklick im Normalfall, Einstellung wird in den
  `ClientSettings` gemerkt. Geöffnet wird über `DesktopUtils.openFileManager`, nur wenn
  mindestens ein Anhang gespeichert wurde.
- **Zusammenfassung** nur bei übersprungenen/fehlgeschlagenen Anhängen; der Erfolgsfall ist durch
  die Fortschrittsanzeige (und ggf. den geöffneten Ordner) ausreichend sichtbar.
- **Namensbereinigung**: eigene, minimale Bereinigung statt `FileUtils.sanitizeAttachmentName`,
  da letztere Umlaute ersetzt und für lokale Dateien unnötig umbenennen würde.
