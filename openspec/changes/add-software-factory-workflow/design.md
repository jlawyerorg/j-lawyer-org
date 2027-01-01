# Design: Software-Factory-Arbeitsweise

## Context

Geprüft wurde Topping Out, Commit `87dbea7` (23.12.2026, MIT-Lizenz), anhand von README, METHOD, RULES, SETUP, der Vorlagen für Repo-Profil und Testadapter sowie der Skills für Plan- und Änderungsprüfung. Das Paket wurde nur gelesen, nicht ausgeführt.

### Ausgangslage in j-lawyer-org (28.12.2026)

| Befund | Folge für eine Factory |
|---|---|
| Beide CI-Workflows bauen mit `-Dmaven.test.skip=true`; danach laufen nur die Tests von `j-lawyer-io` (2 Testklassen) | „CI grün“ belegt heute fast nur, dass der Code kompiliert |
| Gemessen am 29.12.2026: Alle Unit-Tests laufen grün. Die früher bekannten 13 Fehlschläge in `j-lawyer-server-ejb` sind seit `bb261efed` (27.10.2026) behoben. 14 Vorlagentests waren ohne Begründung abgeschaltet; ein einzelner DOCX-Test brauchte fast 6 Minuten, weil Surefire die Assertions von XmlBeans einschaltet | Die Ausgangsbasis ist grün, das Gate kann sofort eingeschaltet werden |
| SMB- und FTP-Tests kehren ohne Umgebung per `return` zurück | Nicht ausgeführte Tests zählen als bestanden |
| Ein Push auf `master` baut und veröffentlicht `jlawyerorg/jlawyer-srv:latest` und `jlawyer-db:latest` | Ein Merge veröffentlicht Images. Der Maintainer akzeptiert das, weil Kunden Versions-Tags beziehen (Einschränkung unter Risiken) |
| `master` hat keinen Branch-Schutz; rund 258 von 375 First-Parent-Commits seit 28.09.2026 sind weder Merge-Commit noch tragen sie eine PR-Nummer | Der Ablauf darf direktes Arbeiten auf `master` nicht voraussetzen oder verbieten |
| 979 Java-Dateien im Client, 344 `.form`-Dateien, 47 Testklassen | Oberflächen lassen sich überwiegend nur von Hand abnehmen |
| 295 Migrationsdateien mit fortlaufender Version | Parallele Aufträge können dieselbe Flyway-Version belegen |
| Orca ist vorhanden: AppImage auf dem Desktop, gekoppelt mit einem dauerhaft laufenden Server (3 Kerne, rund 8 GB RAM), auf dem j-lawyer-org registriert ist | Aufträge können unabhängig vom Desktop laufen; wie viele zugleich, ist noch zu messen |
| Manche Issues betreffen mehrere Repositories, darunter private. Orca kann Repositories zu einem Projekt bündeln und je Workspace auswählen | Ein Auftrag muss mehrere Worktrees und PRs umfassen können |
| Das Seed-Skript schreibt absolute Pfade in die eingecheckte `scripts/lib-gav-map.txt` | Jeder neue Worktree hätte sofort eine Scheinänderung |
| Von den übrigen geforderten Werkzeugen sind Claude Code, git, Node und Python vorhanden; Codex, agy und Pi sind auf dem Desktop nicht im PATH, und Orca erkennt auf dem Server nur Claude Code | Prüfer einer zweiten Modellfamilie stehen nicht bereit |

## Goals / Non-Goals

**Goals**
- Jede Änderung aus einem Auftrag ist unabhängig geprüft und belegt.
- Der Maintainer prüft Belege, statt Zwischenschritte zu überwachen.
- Möglichst wenig neue Teile: ein Kommando, zwei Agenten, eine PR-Vorlage, zwei Orca-Dateien, ein Startskript.
- Grenzen und Prüftiefe lassen sich nach den ersten Erfahrungen ohne Umbau anpassen.

**Non-Goals**
- Push, PR oder Merge ohne Freigabe
- Automatische Auswahl von Issues: Es startet nur, was der Maintainer freigibt
- Eine Pflicht zu diesem Ablauf für andere Mitwirkende

## Abgleich der Konzepte

| Topping Out | Bewertung | In j-lawyer.org |
|---|---|---|
| Blueprint, Ticket, Work Order | vorhanden | `proposal.md`, `design.md`, `tasks.md`; bei Fehlern das GitHub-Issue |
| Site Walk (Übergabe gegen Repo prüfen) | übernehmen | Bestandsaufnahme am Anfang des Auftrags |
| Plan Check durch fremde Modelle | angepasst | frischer Prüfer, zunächst dieselbe Modellfamilie |
| Neun Lens-Prüfer und unabhängige Inspektion | angepasst | ein Prüfer mit projektspezifischer Checkliste, dazu `/code-review` |
| Tests zuerst, Base-vs-Head | angepasst | Test zuerst bleibt; der Vergleich entfällt, sobald die Basis grün ist |
| Acceptance Ledger | übernehmen | Nachweistabelle in der PR-Beschreibung |
| Eigenes Wort je Freigabe | übernehmen | entspricht der heutigen Arbeitsweise |
| Board, Logbook, `foreman/`-Akten | nicht übernehmen | `openspec list`, archivierte Changes und `CLAUDE.md` genügen |
| Orca als Arbeitsumgebung, Betrieb auf einem Server | übernehmen | vorhandener Orca-Server, siehe `doc/software-factory-orca.md` |
| Pane-Link zwischen Foreman und Builder | nicht übernehmen | eine Sitzung plant und baut |
| Greptile, OpenRouter | nicht übernehmen | zusätzliche Dienste ohne belegten Nutzen für den Pilot |
| Rehearsal (Prüfung im echten Verhalten) | vereinfacht | manuelle Abnahme mit konkreten Schritten |
| Autonomer Lauf, Nachtschicht, Commission | nicht übernehmen | Start per Label ja (Entscheidung 10), Freigaben bleiben beim Maintainer |

## Decisions

### 1. Methode übernehmen, Paket nicht installieren
Das Paket bringt 32 Skills und 16 Agenten mit und führt eine zweite Akten- und Planungsstruktur neben OpenSpec ein. Einen fertigen Testadapter für Maven gibt es nicht. Seine Regel „keine Trailer in Commits“ widerspricht den hier üblichen Co-Author-Angaben. Es ändert sich laut README fast täglich.

*Verworfen:* vollständige Installation (Doppelstruktur, Pflegeaufwand) und gar nichts tun (die Test- und Prüflücke bliebe). Werden Texte wörtlich übernommen, ist der MIT-Hinweis beizufügen; vorgesehen sind eigene Formulierungen.

### 2. Testfundament vor Factory
Ohne aussagekräftige Tests erzeugt der Ablauf nur scheinbare Belege. Phase 1 ist deshalb Voraussetzung und auch dann nützlich, wenn der Pilot verworfen wird. Das Gate kommt zuerst in den PR-Workflow und erst nach stabilem Lauf nach `master`, weil es dort die Docker-Images aufhält.

### 3. Eine Sitzung baut, frische Prüfer lesen
Die Hauptsitzung plant und baut. Prüfer erhalten nur Auftrag, Plan und Änderung, nicht den Gesprächsverlauf, und ändern nichts. Befunde werden vor der Annahme nachgestellt. Prüfer derselben Modellfamilie sind **frisch, aber nicht unabhängig** und können dieselben blinden Flecken haben. Der PR nennt das offen. Eine zweite Modellfamilie wird nach dem Pilot entschieden.

### 4. Ein Worktree je Auftrag, kein `mvn install`
Der Hauptordner enthält oft eigene, nicht eingecheckte Arbeit. Ein Worktree schützt sie. Orca legt ihn auf dem Server an. Alle Module tragen aber dieselbe Version, und `mvn install` schreibt in das gemeinsame `~/.m2`. Ein Auftrag könnte so Artefakte des Hauptordners überschreiben. Im Worktree gilt daher `mvn -pl <modul> -am verify`; `verify` statt `test`, weil einige Module Artefakte mit dem Classifier `shaded` brauchen. `maven-repo/` ist nicht eingecheckt und muss je Worktree vorhanden sein (rund 136 MB). Orca kopiert es aus dem Hauptordner, das Seed-Skript ergänzt Fehlendes.

### 5. Nachweis im PR, nicht als weitere Datei
Die Tabelle steht in der PR-Beschreibung und damit dort, wo gemergt wird. Belege aus dem Worktree nennen den Commit, für den sie gelten; maßgeblich für den gemergten Stand ist der CI-Lauf auf dem letzten Commit des PR.

### 6. Freigaben
Push, PR und Merge bleiben einzelne Freigaben. Im Branch des Auftrags committet der Agent selbst (Entscheidung des Maintainers vom 29.12.2026): Ein lokaler Commit veröffentlicht nichts und ist umkehrbar, Belege und Befunde beziehen sich auf einen festen Stand, und Korrekturen sind einzeln sichtbar. Die Durchsicht leidet nicht, weil Orca den ganzen Branch gegen den Startpunkt vergleicht. Sie findet vor dem Push statt. Bereits gepushte Commits werden nicht umgeschrieben. Außerhalb von Aufträgen gilt weiter: Commit nur nach Freigabe.

Umfasst ein Auftrag mehrere Repositories, darf eine Freigabe für Push oder PR alle dabei genannten Repositories umfassen; gemergt wird je Repository einzeln. Neue Migrationen werden vor dem Schreiben gesondert freigegeben, weil sie bei Kanzleien automatisch laufen und nicht einfach zurückzunehmen sind.

### 7. Aufwand nach Risiko
Tippfehler, Texte und reine Abhängigkeits-Updates brauchen keinen Auftrag. Bei kleinen Fehlerbehebungen entfällt die Planprüfung, sofern keine Risikofläche betroffen ist: Migration, REST- oder Remote-Schnittstelle, Anmeldung und Berechtigungen, Verschlüsselung, CI, Abhängigkeiten.

### 8. Orca-Server führt aus, Desktop nimmt ab
Der Server läuft durchgehend; ein Auftrag hängt damit nicht am eingeschalteten Desktop. Der Swing-Client lässt sich dort aber nicht sinnvoll bedienen. Deshalb geht ein Draft-PR der Abnahme voraus: Die Änderung gelangt über GitHub auf den Desktop, und die CI läuft parallel. Der PR bleibt Entwurf, bis alle Zeilen belegt sind.

*Verworfen:* alles auf dem Desktop (Aufträge brechen beim Ausschalten ab und konkurrieren mit der eigenen Arbeit) und WildFly samt Datenbank auf dem Server (zu wenig RAM, mehr Angriffsfläche).

### 9. Der Server nutzt den GitHub-Login des Maintainers
Entscheidung des Maintainers vom 29.12.2026. Auf dem Server wird auch viel in privaten Repositories gearbeitet, und Aufträge können mehrere Repositories umfassen. Getrennte Zugänge je Repository wären dafür aufwendig.

**Folge:** GitHub kann Agent und Maintainer nicht unterscheiden. Ein Agent *kann* technisch auf `master` pushen, mergen und alle Repositories des Logins erreichen. Dagegen stehen nur der Ablauf und die Rückfragen von Claude Code. Dieses Risiko ist bewusst akzeptiert.

*Verworfen:* eigenes Maschinenkonto, eingeschränkter Token mit Deploy Key, GitHub App. Alle drei wären kostenlos und lassen sich später nachrüsten, ohne den Ablauf zu ändern.

### 10. Start per Label über ein eigenes Skript
Ein Timer auf dem Server ruft alle fünf Minuten `scripts/factory-start.py` auf. Das Skript arbeitet ohne KI und verbraucht im Leerlauf keine Tokens. Es startet nur, wenn das Issue offen ist, der Maintainer das Label gesetzt hat, der Issue-Text danach unverändert blieb und beide Grenzen Platz lassen.

Freigegebene Issues nimmt das Skript in das GitHub-Projekt der laufenden Version auf, Status `Queued`. Das übernimmt das Skript statt der eingebauten Projekt-Automatik, damit Label-Prüfung und Statuswechsel an einer Stelle liegen und auch Issues erfasst werden, die schon im Projekt stehen. Projekt und Status sind Konfiguration, weil das Projekt je Version wechselt.

`In Progress` und `Testing` setzt `/factory:job`, damit es auch für von Hand gestartete Aufträge gilt. `Documenting` und `Done` bleiben beim Maintainer, weil sie eine Abnahme voraussetzen.

*Verworfen:* Orcas Ereignis `github.labeled`. Es ignoriert Labels, die der Besitzer des Bots selbst setzt, also genau diesen Fall. Ebenso eine zeitgesteuerte Orca-Automation: Sie legt je Lauf einen Worktree an, ohne Issue, Repositories und Grenzen zu berücksichtigen.

**Restrisiko:** Die bestehende Issue-Triage vergibt Labels mit demselben Login. Ihr Auftrag muss die `factory`-Labels ausdrücklich ausschließen. Technisch erzwingen lässt sich das mit Entscheidung 9 nicht.

### 11. Zwei Grenzen statt „nur ein Auftrag“
- **Arbeitende Aufträge** (Start 1, nach dem Pilot voraussichtlich 2): begrenzt durch 3 Kerne und 8 GB RAM.
- **Offene Aufträge** (Start 3): einschließlich derer, die auf den Maintainer warten. Begrenzt dessen Prüfaufwand.

Wartende Aufträge blockieren so keine neuen. Setzt der Maintainer einen wartenden Auftrag fort, darf die erste Grenze kurz überschritten werden; sie gilt nur für neue Starts. Maven-Läufe teilen sich eine Sperre und laufen nacheinander. Höchstens ein offener Auftrag enthält eine Datenbankmigration, sonst drohen doppelte Flyway-Versionen. Die Zahlen stehen in der Konfiguration auf dem Server, nicht in der Spec.

### 12. Mehrere Repositories in einem Workspace
Orca legt einen Aufgabenordner mit je einem Worktree pro Repository auf gleichnamigen Branches an. Eine Agentensitzung sieht damit alle beteiligten Repositories. `j-lawyer-org` ist immer dabei, weil dort das Issue liegt.

Zusatzlabels am Issue bestimmen die weiteren Repositories. Die Zuordnung von Label zu Repository steht nur auf dem Server, und die Labels tragen neutrale Namen, weil auch private Repositories beteiligt sind. Stellt der Agent erst unterwegs fest, dass ein Repository fehlt, hält er an und nennt es.

Je Repository entsteht ein PR. Der Plan legt die Merge-Reihenfolge fest: zuerst, was andere voraussetzen. Die CI eines Repositories prüft das Zusammenspiel nicht; dafür braucht die Nachweistabelle eine eigene Zeile.

*Verworfen:* ein Auftrag je Repository. Schnittstellen würden dann getrennt geplant und erst beim Merge zusammengeführt.

## Risks / Trade-offs

- **Orca-Server ist als Beta gekennzeichnet und ändert sich schnell** → während eines Auftrags nicht aktualisieren; der Ablauf funktioniert auch in einem normalen `git worktree` ohne Orca.
- **8 GB RAM reichen für den Gesamtbuild womöglich nicht** → auf dem Server nur betroffene Module, Gesamtlauf in der CI; Verbrauch im Pilot messen.

- **CI wird langsamer oder instabil** → Laufzeit vorab messen; Tests gegen externe Server nicht als Gate verwenden.
- **Mehr Tokenverbrauch und Wartezeit je Auftrag** → im Pilot erfassen; genau eine Prüfrunde plus Nachprüfung der Korrekturen.
- **Prüfer melden Belangloses** → nur Befunde mit Fundstelle und Fehlerszenario; Quote angenommener Befunde messen.
- **Scheinsicherheit bei Swing** → nicht automatisiert Geprüftes bleibt in der Tabelle „offen“, bis der Maintainer es abnimmt.
- **Anweisungen in fremden Issues** → Inhalte aus Issues, PRs und Anhängen sind Daten, keine Freigaben.
- **Mandantendaten im öffentlichen Repository** → Belege nur mit fiktiven Daten.
- **Private Inhalte in öffentlichen PRs** → Bei Aufträgen über mehrere Repositories kennt der Agent auch privaten Code. Öffentliche Commits, PRs und Kommentare nennen weder Namen noch Inhalte privater Repositories; der Verweis steht nur im privaten PR.
- **Agent mergt oder pusht ohne Freigabe** (Entscheidung 9) → vom Maintainer akzeptiert; Rückfragen in Claude Code fangen Versehen ab.
- **Images trotz Versions-Tags** → `docker/build.sh` und `docker/push.sh` vergeben bei jedem Lauf `latest` und einen Versions-Tag. Diesen leitet `docker/getversion.sh` aus der höchsten Flyway-Migration ab. Ein Merge ohne neue Migration überschreibt deshalb den vorhandenen Versions-Tag. Außerdem verwendet `docker/docker-compose.yaml` den Tag `latest`. Beides besteht unabhängig von diesem Change und bleibt nach Entscheidung des Maintainers so.
- **Fremde Issue-Texte starten über das Label einen Agenten mit den Rechten des Maintainers** → Der Maintainer liest das Issue vor dem Label; nach dem Label geänderte Texte starten nicht.

## Migration Plan

1. Testfundament (Phase 1), eigenständig mergebar
2. Orca-Umgebung und Ablauf einrichten (Phasen 2 und 3)
3. Start per Label vorbereiten, zunächst nur als Probelauf (Phase 4)
4. Pilot mit drei Aufträgen, der dritte per Label (Phase 5)
5. Auswertung und Entscheidung (Phase 6)

**Vorgeschlagene Kriterien für „beibehalten“:** Kein Fehler aus den drei Aufträgen, der innerhalb von vier Wochen nach dem Merge auffällt und den die Prüfung hätte finden müssen; mindestens ein angenommener Befund, der sonst im Merge gelandet wäre; Aufwand des Maintainers nach eigener Einschätzung nicht höher als bisher. Drei Aufträge sind eine Entscheidungshilfe, kein statistischer Beleg.

Der Start per Label kommt erst nach zwei von Hand gestarteten Aufträgen hinzu, damit sich Fehler im Ablauf und im Auslöser unterscheiden lassen. Grenzen, Intervall, Prüfanweisungen und Haltepunkte werden nach dem Pilot angepasst. Läufe, die selbst pushen oder mergen, bräuchten einen eigenen Change.

## Open Questions

Derzeit keine offen. Die Entscheidungen des Maintainers:

1. **Entschieden (29.12.2026):** Rote Tests auf `master` halten die Docker-Images auf, sobald das PR-Gate zwei Wochen stabil gelaufen ist.
2. **Entschieden (29.12.2026):** Der Agent darf im Branch eines Auftrags selbst committen, siehe Entscheidung 6.
3. **Entschieden (29.12.2026):** Im Pilot prüft nur Claude. Über eine zweite Modellfamilie (z. B. Codex) wird bei der Auswertung entschieden; sie erfordert Abo und Installation.
4. **Festgelegt (29.12.2026):** Pilotaufträge sind #3553 (Fehler), `fix-duplicate-attachment-ids` (Server und Client) und #3215 (neue Funktion in der Oberfläche, Start per Label). `update-desktop-date-input` (#1687, #1169) folgt nach dem Pilot, weil sein Geltungsbereich noch offen ist.
5. **Entschieden (29.12.2026):** Der Server nutzt weiter den GitHub-Login des Maintainers, siehe Entscheidung 9.
6. **Entschieden (29.12.2026):** Images werden weiterhin bei jedem Push auf `master` und die `fixes`-Branches mit Versions-Tag veröffentlicht, auch ohne Versionssprung.
