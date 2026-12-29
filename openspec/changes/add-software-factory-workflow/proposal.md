# Change: Software-Factory-Arbeitsweise für j-lawyer.org (Pilot)

## Why

[Topping Out](https://github.com/kaithoughtarchitect/toppingout) beschreibt eine „Software Factory“: KI-Agenten arbeiten Aufträge einzeln ab, fremde Prüfer lesen Plan und Änderung, und ohne Nachweis wird nichts gemergt. Die Prüfung ergab: **Das Prinzip passt zu j-lawyer.org, das Paket selbst nicht.** Planung und Freigabe deckt OpenSpec bereits ab. Es fehlen eine unabhängige Prüfung von Plan und Änderung, ein einheitlicher Nachweis und vor allem ein belastbares Testsignal: Die CI baut derzeit mit `-Dmaven.test.skip=true` und führt nur die Tests von `j-lawyer-io` aus.

## What Changes

- **Testfundament (Voraussetzung):** Abgeschaltete Tests wieder einschalten, extrem langsame Tests beschleunigen, nicht ausgeführte Tests als „skipped“ ausweisen und die Tests in der CI ausführen. Rote Tests blockieren dann PRs und auf `master` auch die Veröffentlichung der Docker-Images.
- **Auftragsablauf `/factory:job`:** Ein Auftrag (OpenSpec-Change oder Issue) läuft in einem eigenen Worktree durch Bestandsaufnahme, Planprüfung, Umsetzung, Änderungsprüfung, Nachweis und PR.
- **Zwei Prüfer mit frischem Kontext:** einer für den Plan, einer für die Änderung. Beide prüfen auch die Risiken dieses Projekts: REST- und EJB-Kompatibilität, Flyway-Migrationen, `.java`/`.form`-Paare, Berechtigungen.
- **Nachweistabelle im PR:** jede Anforderung mit Beleg oder ausdrücklich als offen.
- **Freigaben bleiben beim Maintainer:** Push, PR und Merge brauchen jeweils ein eigenes Wort. Lokal committen darf der Agent selbst, aber nur im Branch des Auftrags.
- **Betrieb auf dem vorhandenen Orca-Server:** Aufträge laufen in Orca-Worktrees auf dem dauerhaft laufenden Server; Durchsicht, Freigabe und Abnahme erfolgen am Desktop. Einrichtung, Rechte und täglicher Ablauf stehen in [orca-setup.md](orca-setup.md).
- **Start per Label:** Setzt der Maintainer an einem Issue das Label `factory`, legt ein Skript auf dem Server den Workspace an und startet den Auftrag. Das Issue erscheint außerdem im GitHub-Projekt der laufenden Version und durchläuft dort `Queued`, `In Progress` und `Testing`. Das Label gibt nur den Start frei. Der Start von Hand bleibt möglich.
- **Mehrere Aufträge mit Obergrenze:** zwei einstellbare Grenzen, eine für arbeitende und eine für insgesamt offene Aufträge. Startwerte sind 1 und 3; Builds laufen immer nacheinander.
- **Aufträge über mehrere Repositories:** ein Workspace mit je einem Worktree pro beteiligtem Repository und je einem PR.
- **Pilot mit drei Aufträgen,** danach Entscheidung: ausbauen, beibehalten oder verwerfen.
- **Geänderte Projektregel:** „Never invoke a build after a code change“ (`openspec/project.md`) erhält eine Ausnahme für Tests und Modul-Builds im Worktree eines Auftrags. Deployments bleiben manuell.

Nicht enthalten: automatisches Mergen, Nachtschicht und „Superintendent“, Installation des Topping-Out-Pakets, zusätzliche kostenpflichtige Dienste. Begründung in [design.md](design.md).

## Impact

- **Affected specs:** `agentic-job-workflow` (neu), `orca-job-environment` (neu), `build-system` (neue Anforderungen)
- **Affected code:** `.github/workflows/pullrequests.yml`, `.github/workflows/main.yml`, `.github/pull_request_template.md` (neu), `.claude/commands/factory/job.md` (neu), `.claude/agents/` (neu), `orca.yaml` und `.worktreeinclude` (neu), `scripts/factory-start.sh` und `scripts/factory-project-status.sh` (neu), `scripts/seed-maven-repo.sh`, `scripts/lib-gav-map.txt`, `openspec/project.md`, Tests in `j-lawyer-server-ejb`, `j-lawyer-server-common`, `j-lawyer-server-war`, `j-lawyer-fax`, `j-lawyer-backupmgr`
- **Not affected:** Produktcode, Datenbank, REST-API, Auslieferung an Kanzleien
- **Auswirkung auf alle Mitwirkenden:** Nur das CI-Gate. PRs mit roten Tests schlagen fehl, und die CI-Laufzeit steigt. Der Auftragsablauf selbst ist freiwillig.
- **Außerhalb des Repositorys:** Einstellungen und Startskript-Timer auf dem Orca-Server, Claude-Code-Rechte dort, drei GitHub-Labels. Der Server arbeitet weiter mit dem GitHub-Login des Maintainers.
- **Rollback:** Timer auf dem Server abschalten; Kommando, Startskript, Agenten, PR-Vorlage, `orca.yaml` und `.worktreeinclude` löschen; das CI-Gate ist davon unabhängig und kann bleiben.
