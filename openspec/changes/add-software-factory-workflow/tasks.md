## 1. Testfundament (Voraussetzung, eigener PR)
- [x] 1.1 Alle Tests auf unverändertem `master` ausführen; Laufzeit und Fehlschläge festhalten (0 Fehlschläge; 8:45 min, davon 8:08 min `j-lawyer-server-ejb`)
- [x] 1.2 `LibreOfficeODFTest` und `MicrosoftOfficeDocxTest`: Testdaten waren bereits umgestellt (`bb261efed`); 14 ohne Begründung abgeschaltete Tests wieder eingeschaltet, veraltetes Zahlenformat in den `WENNGROESSER`-Tests berichtigt
- [x] 1.3 Laufzeit: Assertions von XmlBeans in Surefire abschalten (Gesamtlauf danach 1:29 min); verbliebene `@Ignore` begründen
- [x] 1.4 Umgebungsabhängige Tests (SMB, FTP, SFTP, Sipgate, Backup, Sync) auf `Assume` umstellen; ohne ausdrückliche Konfiguration sprechen sie kein externes Ziel an
- [x] 1.5 `pullrequests.yml`: Tests ausführen; Tests gegen externe Server nicht als Gate; Testberichte bei Fehlschlag als Artefakt ablegen
- [x] 1.6 Gegenprobe: Ein Test-PR mit absichtlich rotem Test muss fehlschlagen; danach ohne Merge schließen
- [ ] 1.7 Nach zwei Wochen stabilem PR-Gate (entschieden am 29.12.2026): Tests in `main.yml` vor den Schritt „Docker Images“ setzen

## 2. Orca-Umgebung (Details in `doc/software-factory-orca.md`)
- [x] 2.1 Server prüfen: JDK 17 mit JavaFX, Maven, Git, Python, OpenSpec, freier Plattenplatz, Berechtigungsmodus der Agenten, Rechte des `gh`-Logins; Lücken schließen
- [x] 2.2 `scripts/seed-maven-repo.sh` auf relative Pfade umstellen und `lib-gav-map.txt` neu erzeugen; ein zweiter Lauf in einem anderen Ordner darf keinen Diff ergeben
- [x] 2.3 `orca.yaml` und `.worktreeinclude` anlegen und nach `master` bringen
- [x] 2.4 Maintainer: laufende Arbeit aus dem Hauptordner des Servers in einen eigenen Worktree überführen, Hauptordner auf `master` stellen, `maven-repo/` einmal befüllen
- [ ] 2.5 Maintainer: Orca-Einstellungen für Server und Projekt setzen (Berechtigungen „Auto“, Basis `origin/master`, Setup automatisch, Bereinigung für das Projekt aus) und Speichergrenzen in der systemd-Unit eintragen
- [ ] 2.6 Multi-Repo-Projekt in Orca einrichten: beteiligte Repositories als Mitglieder von `j-lawyer-org`, je Mitglied Remote und Basis-Branch (`master` oder `main`); mit einem Wegwerf-Workspace aus zwei Repositories prüfen, dass Setup, Ordnerlage und Löschen wie beschrieben funktionieren
- [x] 2.7 Claude-Code-Rechte auf dem Server eintragen; mit einem Wegwerf-Repository prüfen, dass verbotene Befehle abgelehnt, Push, PR und Merge nachgefragt werden und ein lokaler Commit ohne Nachfrage läuft
- [ ] 2.8 Desktop: `orca-ide` registrieren, Standardhost und Benachrichtigungen setzen
- [x] 2.9 Probe mit einem Wegwerf-Worktree: Setup läuft vor dem Agenten, `git status` ist leer, `mvn -pl <modul> -am verify` läuft für ein Server- und das Client-Modul, `~/.m2` enthält danach keine neuen j-lawyer-Artefakte; Spitzenverbrauch an RAM notieren
- [ ] 2.10 Probe Trennung: Desktop während eines laufenden Schritts trennen und wieder verbinden; der Agent hat weitergearbeitet
- [x] 2.11 `orca-setup.md` mit den Ergebnissen berichtigen und nach `doc/software-factory-orca.md` übernehmen

## 3. Auftragsablauf (nach 1.1–1.6; parallel zu 2 möglich)
- [x] 3.1 `openspec/project.md`: Ausnahme von der Build-Regel für Worktrees von Aufträgen ergänzen; Deployment bleibt manuell
- [x] 3.2 `.claude/agents/factory-plan-checker.md` anlegen: nur lesend (`tools: Read, Grep, Glob`), prüft Plan gegen Code und Specs
- [x] 3.3 `.claude/agents/factory-change-inspector.md` anlegen: nur lesend (`tools: Read, Grep, Glob`; den Diff erhält er als Datei), Checkliste für REST- und EJB-Kompatibilität, Flyway, `.java`/`.form`, Berechtigungen und fehlende Tests
- [x] 3.4 `.github/pull_request_template.md` mit Nachweistabelle anlegen; für PRs außerhalb des Ablaufs als optional kennzeichnen
- [x] 3.5 `.claude/commands/factory/job.md` anlegen: Ablauf, Haltepunkte, Risikoflächen, Statusmeldungen an Orca (entfallen außerhalb von Orca) und die Regeln, die bisher nur im lokalen Gedächtnis stehen (nur eigene Dateien stagen); Commits nur im Branch des Auftrags; dazu Build-Sperre, Migrationsregel, das Vorgehen bei mehreren Repositories und die Projektstatus `In Progress` und `Testing`
- [x] 3.6 `scripts/factory-project-status.sh` anlegen: Issue bei Bedarf in das konfigurierte GitHub-Projekt aufnehmen und Status setzen; ohne Konfiguration nichts tun, Fehler protokollieren statt abbrechen; mit nachgestellten `gh`-Antworten testen
- [x] 3.7 Prüfer-Probe: je ein absichtlich eingebauter Fehler (doppelte Flyway-Version, entferntes REST-Feld in v7, geänderte `.java` ohne `.form`) muss gemeldet werden
- [x] 3.8 `CLAUDE.md`: kurzer Verweis auf `/factory:job` außerhalb des von OpenSpec verwalteten Blocks

## 4. Start per Label (nach 3; scharf geschaltet erst nach 5.2)
- [x] 4.1 `scripts/factory-start.py` mit Probelauf (`--dry-run`) anlegen; Grenzen, Maintainer-Login, GitHub-Projekt und Zuordnung der Repositories aus einer Konfigurationsdatei auf dem Server lesen
- [x] 4.2 Automatische Tests mit nachgestellten Antworten von `gh` und Orca: fremdes Label, nach dem Label geänderter Text, Grenze erreicht, zwei Läufe gleichzeitig, unbekanntes Repository-Label, fehlgeschlagener Start, Issue noch nicht oder mit anderem Status im Projekt, Projekt nicht erreichbar
- [x] 4.3 Maintainer: Labels `factory`, `factory-aktiv` und `factory-fehler` sowie neutrale Labels für weitere Repositories anlegen (neutrale Labels für weitere Repositories folgen mit 2.6)
- [x] 4.4 Maintainer: Auftrag der bestehenden Issue-Triage so ergänzen, dass sie diese Labels nie setzt; mit einem Test-Issue prüfen, dessen Text dazu auffordert
- [x] 4.5 systemd-User-Timer auf dem Server einrichten, zunächst nur mit `--dry-run` (scharf geschaltet am 30.12.2026 nach Auftrag 2)

## 5. Pilot (nacheinander, nach 2 und 3)
- [x] 5.1 Auftrag 1, Start von Hand: #3553 (Handakte exportieren scheitert an unzulässigen Zeichen in Dateinamen); Ursache zuerst nachstellen, Abnahme unter Windows
- [x] 5.2 Auftrag 2, Start von Hand: OpenSpec-Change `fix-duplicate-attachment-ids` (kein Issue vorhanden); Dateipfade im Vorschlag an das Maven-Layout anpassen
- [x] 5.3 Auftrag 3, Start per Label: #3215 (Etikett über Desktop direkt entfernen können); der Agent schreibt zuerst einen Vorschlag und wartet auf Freigabe, Abnahme am Desktop über den Draft-PR. Der Maintainer ergänzt vorher den leeren Issue-Text
- [x] 5.4 Je Auftrag im PR festhalten: Befunde (angenommen/abgelehnt), Korrekturrunden, Dauer, Tokenverbrauch und Spitzenverbrauch an RAM, soweit ablesbar
  - #3553 (PR #3906, 30.12.2026): rund 35 Minuten vom Start bis zum Draft-PR, 15:52 Minuten reine Modellzeit, 1:31 Stunden Sitzungsdauer einschließlich Wartezeit; 114.500 Ausgabe-Token, rechnerisch 10,55 $ nach Listenpreis; RAM nicht gemessen; Merge vor Abschluss der CI auf dem letzten Commit (nachträglich grün), Regel in `/factory:job` ergänzt; Abnahme unter Windows am 30.12.2026 erfolgreich (siehe PR)
  - `fix-duplicate-attachment-ids` (PR #3910, 30.12.2026): rund 1:29 Stunden vom Start bis zum PR einschließlich manueller Abnahme, 2:00 Stunden bis zum Merge, 22:21 Minuten reine Modellzeit; 165.600 Ausgabe-Token, rechnerisch 20,75 $ nach Listenpreis; RAM nicht gemessen; 24 Dateien; kein Befund abgelehnt; die Prüfer übersahen einen Fehler dieser Änderung (Anhänge über 8 KB aus EML-Dateien abgeschnitten), gefunden in der manuellen Abnahme und mit einem Test abgesichert; Merge nach grüner CI
  - #3215 (PR #3916, 30./31.12.2026, Start per Label): 7:55 Stunden vom Start bis zum PR einschließlich Wartezeit auf die Freigabe des Vorschlags und manueller Abnahme, 8:09 Stunden bis zum Merge, 17:04 Minuten reine Modellzeit; 126.500 Ausgabe-Token, rechnerisch 15,61 $ nach Listenpreis; RAM nicht gemessen; 29 Dateien; 11 Befunde angenommen, keiner abgelehnt; zwei Nachprüfungen; nach der Prüfung noch ein Icon korrigiert; Merge nach grüner CI
- [ ] 5.5 Beim ersten passenden Issue einen Auftrag über zwei Repositories durchführen; er gehört nicht zu den drei Pilotaufträgen und hält die Auswertung nicht auf

## 6. Auswertung (vier Wochen nach dem letzten Merge)
- [ ] 6.1 Ergebnisse gegen die Kriterien aus `design.md` stellen, einschließlich nachträglich gefundener Fehler
  - Stand 31.12.2026: nützliche Befunde erfüllt (allein 11 angenommene in #3215); Aufwand laut Maintainer geringer als bisher; übersehene Fehler erst ab 28.01.2027 zu beurteilen, vier Wochen nach dem letzten Merge
- [ ] 6.2 Entscheidung des Maintainers festhalten: ausbauen, beibehalten oder verwerfen; dabei Grenzen, Haltepunkte und Prüftiefe anpassen und über Prüfer einer zweiten Modellfamilie entscheiden
  - Entschieden am 31.12.2026: vorerst beibehalten, mit denselben Haltepunkten; Grenzen danach auf 2 arbeitende Agenten und 6 offene Workspaces angehoben; endgültige Entscheidung Ende Januar 2027
- [ ] 6.3 Beim Verwerfen Timer, Startskript, Labels, Kommando, Agenten, PR-Vorlage und Orca-Dateien entfernen und `agentic-job-workflow` sowie `orca-job-environment` vor dem Archivieren aus dem Change nehmen
