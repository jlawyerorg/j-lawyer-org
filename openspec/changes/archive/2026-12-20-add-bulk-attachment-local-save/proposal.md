# Change: Mehrere Anhänge in einem Schritt als lokale Datei speichern

## Why
Markiert man in der E-Mail- oder beA-Ansicht mehrere Anhänge und wählt "Speichern > als lokale
Datei...", öffnet sich für jeden Anhang einzeln ein Speichern-Dialog. Bei vielen Anhängen ist das
mühsam (GitHub issue #3857).

## What Changes
- Ist genau **ein** Anhang markiert, bleibt alles wie bisher (Datei-Speichern-Dialog mit
  vorbelegtem Dateinamen).
- Sind **mehrere** Anhänge markiert, erscheint nur noch **ein** Verzeichnis-Auswahldialog.
  Alle markierten Anhänge werden unter ihrem Originalnamen in dieses Verzeichnis gespeichert.
- Namenskonflikte (Datei existiert im Zielverzeichnis bereits, oder zwei Anhänge gleichen
  Namens) werden per Rückfrage gelöst: "Überschreiben", "Umbenennen" (automatischer Suffix
  ` (1)`, ` (2)`, ...), "Überspringen", jeweils mit Option "für alle weiteren Konflikte
  übernehmen". Abbrechen bricht den restlichen Vorgang ab.
- Im Dateisystem unzulässige Zeichen (`\ / : * ? " < > |`, Steuerzeichen, abschließende
  Punkte/Leerzeichen) werden durch `_` ersetzt; Umlaute und Leerzeichen bleiben erhalten.
- Laden und Schreiben laufen im Hintergrund mit Fortschrittsanzeige (abbrechbar).
- Fehler bei einzelnen Anhängen brechen den Vorgang nicht ab. Wurde etwas übersprungen oder ist
  etwas fehlgeschlagen, erscheint am Ende eine Zusammenfassung; im Normalfall keine weitere
  Meldung. Das Verzeichnis wird über `FileChooserUtils` gemerkt.
- Neue Option "Ordner nach dem Speichern öffnen" als Checkbox im Speichern- bzw.
  Verzeichnisdialog (Einzel- und Mehrfachspeichern). Die Einstellung wird gemerkt
  (`client.attachments.openfolderaftersave`, Standard: aus). Gilt nur für das lokale Speichern,
  nicht für das Speichern in eine Akte.
- Gilt für E-Mail (`MailContentUI`, inkl. serverbasierte Postfächer und Outlook-.msg) und beA
  (`BeaMessageContentUI`, fachliche und technische Anhänge).
- Die bisher in beiden Klassen duplizierte Speicherlogik wandert in eine gemeinsame
  Hilfsklasse.

Bewusst **nicht** umgesetzt: ein "Alle speichern"-Button im Einzeldialog (wie im Issue
skizziert) – der Verzeichnisdialog erreicht dasselbe mit einem Klick weniger und folgt dem
bereits etablierten Muster von `SaveDocumentsLocallyDialog` für Aktendokumente.

## Impact
- Affected specs: neue Capability `attachment-local-save`
- Affected code (nur Client, keine Server-/Schemaänderung):
  - neu: `com.jdimension.jlawyer.client.utils.AttachmentSaveHelper` (+ Test)
  - `ClientSettings.CONF_ATTACHMENTS_OPENFOLDERAFTERSAVE`
  - `mail/MailContentUI.mnuSaveAsFileActionPerformed`
  - `bea/BeaMessageContentUI.mnuSaveAsFileActionPerformed`
  - keine `.form`-Änderung nötig (Menüeintrag bleibt)
