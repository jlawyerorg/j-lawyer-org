## 1. Implementierung
- [x] 1.1 `AttachmentSaveHelper` + `AttachmentContentProvider` im Client anlegen (Einzel-/Mehrfachpfad, Konfliktauflösung, Namensbereinigung, Zusammenfassung)
- [x] 1.5 Option "Ordner nach dem Speichern öffnen" (Checkbox im Dialog, gemerkt in `ClientSettings`)
- [x] 1.2 `MailContentUI.mnuSaveAsFileActionPerformed` auf Helper umstellen (Server, EML, Outlook)
- [x] 1.3 `BeaMessageContentUI.mnuSaveAsFileActionPerformed` auf Helper umstellen (fachliche + technische Anhänge)
- [x] 1.4 Laden/Schreiben im `SwingWorker` mit Fortschrittsanzeige
## 2. Tests
- [x] 2.1 Unit-Test für Konfliktnamen (`Anlage.pdf` → `Anlage (1).pdf`, ohne Endung, interne Duplikate)
- [ ] 2.2 Manuell: E-Mail (IMAP, Graph/serverbasiert, .msg) und beA mit 1 / mehreren Anhängen, mit vorhandenen Dateien
