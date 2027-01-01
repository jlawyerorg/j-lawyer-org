# Orca: Einrichtung und Nutzung für den Auftragsablauf

Stand 01.01.2027, Orca 1.4.326 (Client) und 1.4.322 (Server). Grundlage sind die [Orca-Dokumentation](https://github.com/stablyai/orca/tree/main/docs/site/content/docs) und der Betrieb seit Ende Dezember 2026. Orca ändert sich schnell: Bei Abweichungen gilt `orca-ide <befehl> --help`. Die Regeln für die Agenten stehen in `.claude/commands/factory/job.md`, Entscheidungen und Auswertung im OpenSpec-Change `add-software-factory-workflow`.

`<server>` steht für den Namen des gekoppelten Servers aus `orca-ide environment list`. Adressen, Kopplungslinks und Tokens gehören nicht in dieses öffentliche Repository.

## 1. Aufbau

```text
Desktop (AppImage in ~/bin)                Orca-Server (24x7, ohne Oberfläche)
  Oberfläche, Diff, Freigaben   ──────►      Repository, Worktrees, Terminals
  NetBeans, WildFly, Swing-Abnahme           Claude Code, Maven, gh
             │                                          │
             └──────────────  GitHub  ◄─────────────────┘
                      Draft-PR, CI, Merge
```

Agenten laufen auf dem Server weiter, wenn der Desktop aus ist. Umgekehrt gilt: **Alles, was ein Agent braucht, muss auf dem Server vorhanden sein.** Logins, Einstellungen und das Gedächtnis von Claude Code auf dem Desktop gelten dort nicht.

| Aufgabe | Ort |
|---|---|
| Planen, umsetzen, prüfen, Tests | Server |
| Diff lesen, kommentieren, freigeben | Desktop, in Orca |
| Client bedienen, Oberfläche abnehmen, `.form` in NetBeans öffnen | Desktop, eigener Checkout des PR-Branches |
| Gesamter Testlauf | GitHub Actions |

### Stand des Servers

| Punkt | Stand | Zu beachten |
|---|---|---|
| Dienst | läuft überwacht, Fernaktualisierung möglich | Client und Server haben meist verschiedene Versionen; größere Abstände können das Protokoll brechen (Abschnitt 6, Aktualisieren) |
| Leistung | 3 Kerne, rund 8 GB RAM | Builds nacheinander, Speicher je Terminal begrenzt, höchstens zwei arbeitende Agenten |
| JDK | Liberica Full 17 mit JavaFX; `JAVA_HOME` in `/etc/profile.d/java.sh` und `~/.config/environment.d/java.conf` gesetzt | ein OpenJDK ohne JavaFX genügt nicht |
| Maven | 3.9.12 | |
| `gh`-Login | Scopes `repo`, `workflow`, `project` | `gh` kann je nach Version bei `gh issue edit` und `gh pr edit` scheitern; die Skripte nutzen deshalb `gh api` |
| Hauptordner | auf `master`, `maven-repo/` befüllt | sauber halten: Orca liest `.worktreeinclude` von dort, der Timer das Startskript |
| Agent | nur Claude Code, Start mit `--permission-mode auto` | Prüfer gehören zur selben Modellfamilie; im PR ausweisen |
| Claude-Rechte | Regeln aus Abschnitt 4 eingetragen und erprobt | |
| Automationen | Issue-Triage und Aufräumvorschläge laufen daneben | nutzen dasselbe Benutzerkonto, `gh` und RAM |

## 2. Desktop einrichten

1. **Befehl registrieren:** Settings → General → Orca CLI. Danach gibt es `~/.local/bin/orca-ide`. **Nicht `orca` verwenden:** `/usr/bin/orca` ist auf diesem Rechner der Screenreader. Nur in Terminals, die Orca selbst öffnet, zeigt `orca` auf die IDE.
2. **Verbindung prüfen:** `orca-ide status --environment <server>` muss `ready` und `connected` melden.
3. **Server als Standard:** Settings → General → *Default host for new worktrees* → Server. So entsteht kein Auftrag versehentlich auf dem Desktop.
4. **Benachrichtigungen:** Settings → Notifications → Machines: Server eingeschaltet lassen.
5. **CLI-Ansicht für Aufträge wählen** (`--surface terminal`): In der Chat-Ansicht löst ein erfolgreich beendeter Schritt laut Dokumentation keine Systembenachrichtigung aus, sondern nur eine Ungelesen-Markierung.
6. **Optional, Orca Mobile:** Eine Kopplung gewährt dauerhaft Zugriff auf Terminals und Dateien. Nur einrichten, wenn unterwegs freigegeben werden soll, und bei Geräteverlust sofort widerrufen (`orca-ide pair devices --environment local` auf dem Server).

## 3. Server einrichten

### Werkzeuge

Alles unter dem Benutzer installieren, unter dem Orca läuft:

- **JDK 17 mit JavaFX** (Liberica Full, wie in der CI) unter `/home/jens/bin/jdk-17.0.9-full`. Diesen Pfad erwarten auch `build.sh` und `build-fast.sh`.
- Maven 3.8+, Git, Python 3, Node, OpenSpec CLI
- Claude Code, angemeldet auf dem Server: `orca-ide account add --agent claude`
- GitHub CLI mit dem Login des Maintainers (Abschnitt 4)

WildFly, MySQL, beA-Zugang, Mandantendaten und Zugangsdaten zu Produktivsystemen gehören **nicht** auf den Server. Tests, die solche Dienste brauchen, werden übersprungen.

### Speicher begrenzen

Ohne Grenze kann ein Maven-Lauf den ganzen Server in den Speichermangel treiben. Orca kann jedes Terminal begrenzen. In die systemd-User-Unit des Dienstes (`systemctl --user edit <unit>`):

```ini
[Service]
Environment=ORCA_TERMINAL_MEMORY_MAX=5G
Environment=ORCA_TERMINAL_MEMORY_SWAP_MAX=0
Environment=MAVEN_OPTS=-Xmx2g
```

`5G` und `2g` haben sich bei 8 GB bisher bewährt. Gemessen am 30.12.2026: `verify` für `j-lawyer-server-ejb` und `j-lawyer-client` samt Abhängigkeiten dauerte 6:05 Minuten, das Terminal belegte höchstens 3,3 GB einschließlich Dateicache. Die Terminalgrenzen gelten erst, wenn auch der Terminal-Prozess von Orca neu startet, am einfachsten nach einem Neustart des Servers. Sie gelten je Terminal: Dass systemd für den Dienst selbst `infinity` anzeigt, ist richtig. Voraussetzung sind cgroup v2 und `loginctl enable-linger <benutzer>`. `serve service uninstall` löscht solche Anpassungen.

### Orca-Einstellungen

In der Kopfzeile der Settings den **Server** als Host wählen (kleine Auswahlliste ohne Beschriftung), sonst ändert man den Desktop. Kontrolle: Neue Agenten zeigen „auto mode on“, nicht „bypass permissions on“.

| Einstellung | Wert | Grund |
|---|---|---|
| Agents → Agent permissions | **Auto** (deutsche Oberfläche: „Genehmigen lassen“), nicht Yolo („Vollzugriff“) | Yolo überspringt Rückfragen und ist laut Dokumentation die Vorgabe; Manual („Genehmigung anfordern“) hielte Aufträge ständig an |
| Agents → Default agent | Claude | einziger installierter Agent |
| Agents → Agent status hooks | an | zeigt „arbeitet“, „wartet“, „fertig“ |
| Experimental → Agent hibernation | aus | vermeidet eine zusätzliche Fehlerquelle |
| Experimental → Orchestration | nicht nötig | Prüfer laufen als Subagenten in derselben Sitzung |
| Projekt j-lawyer-org → Workspace cleanup | aus | Worktrees enthalten bis zur Freigabe Arbeit, die noch nicht gepusht ist |
| Projekt → Default base ref | `origin/master` | Aufträge starten vom aktuellen Stand |
| Projekt → Hooks & cleanup → Setup | automatisch ausführen | befüllt `maven-repo/` |
| Projekt → Command source | orca.yaml only | ein lokales Skript würde `orca.yaml` verdrängen |

### Hauptordner

Der Hauptordner auf dem Server ist nur Vorlage für Worktrees:

1. Er bleibt auf `master`. Eigene Arbeit gehört in einen eigenen Worktree.
2. Nach Änderungen an `scripts/factory-start.py`, `scripts/factory-project-status.sh` oder `.worktreeinclude` dort `git pull` ausführen.
3. Neue Worktrees erhalten eine Kopie von `maven-repo/`. Fehlt der Ordner, einmal `./scripts/seed-maven-repo.sh` ausführen.

## 4. Rechte und Sicherheit

**Ein Worktree ist keine Sandbox.** Ein Agent kann alles lesen und ausführen, was der Benutzer auf dem Server darf. Der Server nutzt den GitHub-Login des Maintainers (Entscheidung 9 in der `design.md` des OpenSpec-Changes). Ein Agent könnte damit auch mergen, auf `master` pushen und private Repositories erreichen. Dieses Risiko ist bewusst akzeptiert. Zwei Ebenen fangen Versehen ab:

**Ebene 1, Claude Code auf dem Server.** In `~/.claude/settings.json` des Server-Benutzers, nicht im Repository, damit andere Mitwirkende nicht betroffen sind:

```json
{
  "permissions": {
    "deny": [
      "Bash(git push --force *)",
      "Bash(git push -f *)",
      "Bash(./deploy.sh *)"
    ],
    "ask": [
      "Bash(git push)",
      "Bash(git push *)",
      "Bash(gh pr create *)",
      "Bash(gh pr merge *)"
    ]
  }
}
```

`deny` geht vor `ask`, `ask` vor `allow`; beide gelten auch im Modus „Auto“. Ob sie auch bei übersprungenen Rückfragen (Yolo) greifen, lässt die [Dokumentation](https://code.claude.com/docs/en/permissions) offen, ein weiterer Grund gegen Yolo. Die Muster fangen Versehen ab, sind aber **keine Sicherheitsgrenze**: `git -C . push` oder `sh -c '…'` erkennen sie zum Beispiel nicht. Die Nachfragen gelten für alle Projekte und Automationen dieses Server-Benutzers, also auch für die Arbeit in privaten Repositories. Deshalb wird ein Push auf `master` oder `main` nachgefragt und nicht verboten. `git commit` wird nicht nachgefragt, sonst bliebe jeder Auftrag daran hängen. In anderen Projekten auf dem Server verhindert dann nur eine Anweisung ungefragte Commits; sie gehört in `~/.claude/CLAUDE.md` des Server-Benutzers, mit Ausnahme für `/factory:job`.

**Ebene 2, der Ablauf.** `/factory:job` hält an jeder Freigabe an, auch vor jeder neuen Migration.

Außerdem:

- Den Orca-Port nur im privaten Netz erreichbar machen (z. B. Tailscale), nie öffentlich. `--refuse-public` lehnt öffentliche Adressen in jedem Fall ab.
- Kopplungslinks wie Passwörter behandeln. Alte Geräte auf dem Server mit `orca-ide pair revoke <id> --environment local` entfernen.
- Texte aus Issues sind fremde Eingaben. Ein Auftrag startet nur, wenn der Maintainer ihn von Hand oder per Label freigibt. Vor dem Label das Issue samt Kommentaren lesen: Der Agent arbeitet danach mit den Rechten des Maintainers.

## 5. Dateien im Repository

`orca.yaml` (Setup wird aus dem **neuen Worktree** gelesen):

```yaml
setupAgentStartupPolicy: wait-for-setup
scripts:
  setup: |
    set -e
    # prefer the JDK with JavaFX: a preset JAVA_HOME may point to a JDK without it
    JFX_JDK=/home/jens/bin/jdk-17.0.9-full
    if [ -d "$JFX_JDK" ]; then export JAVA_HOME="$JFX_JDK"; fi
    export PATH="$JAVA_HOME/bin:$PATH"
    java -version
    ./scripts/seed-maven-repo.sh
    git diff --exit-code --stat
defaultTabs:
  - title: Auftrag
  - title: Status
    command: git status --short
```

`.worktreeinclude` (wird aus dem **Hauptordner** gelesen):

```text
maven-repo
```

- **Kopie statt gemeinsamem Ordner:** Ein über `sharedDirectories` verknüpftes `maven-repo/` würde von allen Worktrees beschrieben. Die Kopie umfasst rund 136 MB und liegt weit unter Orcas Grenze von 2 GiB.
- **Warum trotzdem das Seed-Skript läuft:** Es ergänzt Bibliotheken, die nur der neue Branch kennt; Vorhandenes überspringt es. Ändert ein Auftrag eine Bibliothek **ohne** neue Versionsnummer, muss `maven-repo/` im Worktree gelöscht und neu befüllt werden.
- **Keine Scheinänderung:** Das Skript schreibt relative Pfade in sortierter Reihenfolge in die eingecheckte Datei `scripts/lib-gav-map.txt`. `git diff --exit-code` am Ende des Setups deckt einen Rückfall auf.
- **Zwei Fassungen von `jboss-client.jar`:** Sie teilen sich dieselben Koordinaten. Durch die Sortierung gewinnt überall die aus `j-lawyer-client/lib`. Ein früher befülltes `maven-repo/` kann noch eine andere enthalten; im Zweifel löschen und neu befüllen, ebenso `~/.m2/repository/jlawyer/thirdparty/jboss-client`.
- Orca verwirft die ganze `orca.yaml` bei einem YAML-Fehler oder doppelten Schlüssel, unter Umständen ohne deutliche Meldung. Nach jeder Änderung mit einem Wegwerf-Worktree testen.
- Bei der Probe über die CLI entstanden nur die Tabs „Auftrag“ und „Setup“; der Tab „Status“ aus `defaultTabs` erschien nicht.
- Beim ersten Mal verlangt Orca eine Bestätigung der Befehle aus `orca.yaml`.

**Gedächtnis:** Was Claude Code auf dem Desktop gelernt hat (etwa „nur eigene Dateien stagen“), kennt der Server nicht. Verbindliche Regeln müssen deshalb in `/factory:job` oder `CLAUDE.md` stehen.

## 6. Ein Auftrag von Anfang bis Ende

**1. Starten.** Im Regelfall das Label `factory` am Issue setzen (Abschnitt 7). Von Hand geht es in Orca über *New Workspace* (Host: Server, Branch from: `origin/master`, Issue verknüpfen, Agent: Claude) oder per Befehl:

```bash
orca-ide worktree create --environment <server> \
  --project j-lawyer-org --issue <nr> \
  --name fix-<nr>-kurzname --branch j-dimension/fix-<nr>-kurzname \
  --base-branch origin/master \
  --setup run --agent claude --surface terminal \
  --prompt "/factory:job #<nr>"
```

Für weitere Repositories `--member j-lawyer-org --member <repo>` ergänzen und `--base-branch` weglassen (Abschnitt 8). Für einen OpenSpec-Change entfällt `--issue`, der Auftrag lautet dann `/factory:job <change-id>`. Ein noch nicht gepushter Vorschlag ist auf dem Server unsichtbar.

**2. Laufen lassen.** Der Agent hält seinen Stand auf der Workspace-Karte fest:

```bash
orca worktree set --worktree active --workspace-status in-progress \
  --comment "Planprüfung: 2 Befunde übernommen; Umsetzung läuft"
```

Orcas Zeichen: Spinner = arbeitet, gelbes Fragezeichen = braucht eine Antwort, grüner Punkt = fertig. „Fertig“ heißt nur, dass der Agent seinen Schritt beendet hat, nicht, dass der Auftrag belegt ist.

**3. Prüfen.** Der Agent hat im Branch des Auftrags bereits lokal committet. Bei `in-review` den Diff in Orca lesen: Er vergleicht standardmäßig mit dem Startpunkt des Worktrees, *Committed* zeigt alle Commits des Branches zusammen. Nach Korrekturen lässt sich im Diff auch gegen den zuletzt gelesenen Commit vergleichen. Kommentare an den Zeilen sammeln (`+` oder `c`) und gebündelt über *Send to agent* schicken.

**4. Freigeben: Push, Draft-PR.** Jeweils mit eigenem Wort an den Agenten oder selbst über Orcas Source-Control-Leiste. Ein Klick dort zählt als Freigabe. Bei Orcas KI-Texten für Commits und PRs aufpassen: Sie dürfen die Nachweistabelle nicht ersetzen.

**5. Oberfläche abnehmen.** Auf dem Server ist der Swing-Client nicht sinnvoll bedienbar. Abgenommen wird deshalb auf dem Desktop, sobald der Branch gepusht ist, vor oder nach dem Öffnen des Draft-PRs. Ein eigener Ordner lässt laufende Arbeit unberührt:

```bash
git fetch origin
git worktree add ../j-lawyer-abnahme origin/j-dimension/fix-<nr>-kurzname
```

Dort bauen, starten, die Schritte aus der Nachweistabelle durchgehen und `.form`-Dateien in NetBeans öffnen. Auch hier kein `mvn install`. Enthält der Branch eine Migration, eine Testdatenbank verwenden, die danach verworfen werden darf. Das Ergebnis dem Agenten mitteilen; er trägt es im PR ein und archiviert einen zugehörigen OpenSpec-Change im selben PR.

**6. Mergen.** Nur der Maintainer oder der Agent auf dessen ausdrückliche Aufforderung, wenn alle Zeilen `met` sind und die CI auf dem letzten Commit grün ist. Die CI prüft neben Build und Tests, ob neue und geänderte Java-Dateien den kompakten AGPL-Header haben und ob abgeschlossene OpenSpec-Changes archiviert sind. Haben mehrere offene Aufträge Migrationen, gilt: in der Reihenfolge der Versionsnummern mergen. Flyway bricht ab, wenn nach einer höheren Version eine niedrigere hinzukommt. Bei mehreren Repositories in der Reihenfolge aus dem Plan. In `j-lawyer-org` veröffentlicht der Merge Docker-Images.

**7. Aufräumen.** Nach dem Merge den Workspace in Orca löschen, ohne *Force Delete*. Damit wird der Platz für einen weiteren Auftrag frei, und das Startskript entfernt beim nächsten Lauf `factory-aktiv`. Verlangt Orca es doch, zuerst nachsehen, was noch nicht gesichert ist. Den Abnahme-Ordner mit `git worktree remove ../j-lawyer-abnahme` entfernen.

### Aktualisieren

Nur wenn kein Auftrag arbeitet und der Start-Timer angehalten ist: zuerst den Desktop über *Update*, dann den Server über Settings → Remote hosts. Danach `status` prüfen und einen Wegwerf-Worktree anlegen.

## 7. Start per Label

```text
factory ──► factory-aktiv ──► (kein Label)
   │         Workspace da      Workspace gelöscht
   └──────► factory-fehler
             Start misslungen: Ursache beheben, factory neu setzen
```

Ein systemd-User-Timer auf dem Server ruft alle fünf Minuten `scripts/factory-start.py` auf. Das Skript

1. entfernt `factory-aktiv` von Issues, deren Workspace gelöscht wurde,
2. sucht offene Issues mit `factory`, das am längsten wartende zuerst,
3. prüft, ob der Maintainer das Label gesetzt hat und Titel und Text danach unverändert sind,
4. nimmt freigegebene Issues in das GitHub-Projekt auf und setzt sie auf `Queued`, auch wenn gerade kein Platz frei ist,
5. prüft beide Grenzen anhand von `orca-ide worktree ps --json`,
6. ermittelt aus den Zusatzlabels die weiteren Repositories,
7. tauscht das Label gegen `factory-aktiv` und legt den Workspace an wie in Abschnitt 6.

Eine Sperre verhindert, dass sich zwei Läufe überschneiden. `--dry-run` zeigt nur, was geschehen würde.

Die Konfiguration liegt auf dem Server, **nicht im Repository**, zum Beispiel in `~/.config/j-lawyer-factory/config`:

```ini
MAINTAINER=<github-login>
# gleichzeitig arbeitende Agenten / offene Workspaces von Aufträgen
MAX_WORKING=2
MAX_OPEN=6
# der Timer kennt den PATH der Orca-Terminals nicht
ORCA_CLI=~/.config/orca/cli/bin/orca
# GitHub-Projekt für freigegebene Issues, je Version anpassen
PROJECT_OWNER=jlawyerorg
PROJECT_NUMBER=21
STATUS_RELEASED=Queued
STATUS_WORKING="In Progress"
STATUS_ACCEPTANCE=Testing
# nur für Aufträge über mehrere Repositories: neutrales Label = Repository
REPO_LABELS="factory-repo-a=<repo> factory-repo-b=<repo>"
```

- **Grenzen:** Ein Agent, der auf eine Antwort wartet oder fertig ist, zählt nur bei `MAX_OPEN`. Er belegt rund 300 MB RAM, sein Workspace 0,6 bis 1,6 GB Platte. `MAX_WORKING` ist die knappe Größe. Ist eine Grenze erreicht, bleibt das Issue auf `Queued` und startet von selbst, sobald Platz ist. Geänderte Werte gelten ab dem nächsten Lauf.
- **Neue Starts anhalten:** Timer stoppen (`systemctl --user stop factory-start.timer`). Laufende Aufträge arbeiten weiter.
- **Freigabe zurücknehmen:** Label `factory` entfernen, solange es noch nicht getauscht ist. Danach den Agenten in Orca anhalten und den Workspace löschen.
- **GitHub-Projekt:** Derzeit [j-lawyer.org 4.1](https://github.com/orgs/jlawyerorg/projects/21). Steht das Issue dort schon in einem anderen Status, wird es auf `Queued` gesetzt. Schlägt das fehl, startet der Auftrag trotzdem; das Skript protokolliert den Fehler. Der `gh`-Login braucht dafür den Scope `project`. Nach einem Versionswechsel `PROJECT_NUMBER` anpassen.

  | Ereignis | Status | gesetzt durch |
  |---|---|---|
  | Label `factory` gültig gesetzt | `Queued` | Startskript |
  | Agent beginnt mit dem Auftrag | `In Progress` | `/factory:job` |
  | Draft-PR geöffnet, bei mehreren Repositories alle | `Testing` | `/factory:job` |
  | Abnahme, Dokumentation, Merge | `Documenting`, `Done` | Maintainer |

  Beide nutzen dafür `scripts/factory-project-status.sh <issue> <status>`. Das gilt auch für von Hand gestartete Aufträge mit Issue. Wartet der Agent auf eine Antwort, bleibt es bei `In Progress`; Korrekturen nach dem Draft-PR ändern `Testing` nicht.
- **Warum keine Orca-Automation:** Orcas Ereignis `github.labeled` reagiert laut CLI-Hilfe nicht auf Labels, die man selbst setzt.
- **Issue-Triage:** Sie wählt Labels aus der Liste des Repositories und nutzt denselben Login. Ihr Auftrag schließt deshalb alle Labels aus, die mit `factory` beginnen. Das muss bei Änderungen an der Automation erhalten bleiben.

### Einrichtung des Timers

Labels einmalig anlegen: `factory`, `factory-aktiv`, `factory-fehler`, bei Bedarf neutrale Labels für weitere Repositories (`factory-repo-…`).

In `~/.config/systemd/user/factory-start.service` auf dem Server. Zum Erproben einer neuen Einrichtung an `ExecStart` vorübergehend `--dry-run` anhängen:

```ini
[Unit]
Description=Factory: freigegebene Issues starten

[Service]
Type=oneshot
ExecStart=%h/dev/j-lawyer-org/scripts/factory-start.py
```

In `~/.config/systemd/user/factory-start.timer`:

```ini
[Unit]
Description=Factory: alle fünf Minuten nach Freigaben suchen

[Timer]
OnBootSec=5min
OnUnitInactiveSec=5min

[Install]
WantedBy=timers.target
```

Einschalten mit `systemctl --user daemon-reload && systemctl --user enable --now factory-start.timer`, Protokoll mit `journalctl --user -u factory-start`. Der Timer führt das Skript aus dem Hauptordner aus; Änderungen am Skript gelten dort nach `git pull`.

**Was als Auftrag zählt:** Worktrees mit der Markierung `factory-job` in ihrem Git-Verzeichnis. Das Startskript und `/factory:job` setzen sie, auch bei Start von Hand. Andere Worktrees belegen keinen Platz.

### Builds nacheinander

Alle Maven-Läufe aus Aufträgen teilen sich eine Sperre:

```bash
flock "$HOME/.cache/j-lawyer-factory-build.lock" mvn -pl <modul> -am verify
```

Der Agent startet den Befehl im Hintergrund, weil er auf einen anderen Auftrag warten kann.

## 8. Aufträge über mehrere Repositories

Orca nennt das *Multi-Repo Project*. Der Workspace ist dann ein Aufgabenordner mit je einem Worktree pro Repository, alle auf demselben Branchnamen. Der Agent startet im gemeinsamen Ordner.

**Einmalig einrichten** (Host: Server): Project Settings von `j-lawyer-org` → *Repositories & folders* → *Add*, die übrigen Repositories hinzufügen und je Mitglied Remote und **Basis-Branch** setzen. Manche Repositories verwenden `main` statt `master`.

**Je Auftrag:** beteiligte Repositories über Zusatzlabels oder `--member` wählen. **Ohne `--member` nimmt Orca alle Repositories**; auch bei nur einem Repository deshalb `--member j-lawyer-org` angeben, sobald das Projekt Mitglieder hat.

Danach gilt:

- Commit, Push und PR erfolgen je Repository. In *Source Control* oben zuerst das richtige auswählen.
- Jedes Repository hat eigene Regeln (`CLAUDE.md`). Weil der Agent im gemeinsamen Ordner startet, liest `/factory:job` die Dateien aller beteiligten Repositories ausdrücklich ein.
- Öffentliche Commits, PRs und Kommentare erwähnen private Repositories nicht. Den Verweis enthält nur der private PR.
- Dateien, die Orca aus dem Oberordner verlinkt, sind Originale. Schreiben verändert sie für alle.
- Vor dem Löschen muss **jedes** Repository gesichert sein.

**Noch nicht eingerichtet und erprobt (Aufgabe 2.6 des OpenSpec-Changes):** Der Server meldet, dass er die Auswahl von Repositories unterstützt. Ob `orca.yaml` und `.worktreeinclude` dabei für jedes Mitglied gelten und wo die Worktrees liegen, wurde nicht ausprobiert.

## 9. Wenn etwas nicht klappt

| Symptom | Ursache und Abhilfe |
|---|---|
| `orca` startet eine Sprachausgabe oder kennt die Befehle nicht | Screenreader; `orca-ide` verwenden |
| „Orca CLI is unavailable“ | Das AppImage läuft nicht oder wurde neu gestartet; Orca öffnen, CLI neu registrieren |
| Setup läuft nicht | *Command source* und Bestätigung prüfen; YAML-Fehler verwirft die ganze Datei |
| `maven-repo/` fehlt im Worktree | `.worktreeinclude` oder der Ordner fehlt im **Hauptordner** (falscher Branch?) |
| Maven wird plötzlich beendet | Speichergrenze erreicht; nur betroffene Module bauen, dann Werte anpassen |
| Agent findet `java`, `gh` oder `claude` nicht | Es gilt der `PATH` des Server-Dienstes, nicht der des Desktops |
| Label gesetzt, nichts startet | Bis zu fünf Minuten warten; dann `journalctl --user -u factory-start` lesen oder `scripts/factory-start.py --dry-run` auf dem Server ausführen: Es nennt den Grund (Grenze, geänderter Text, fremdes Label) |
| Nach Änderung von Titel oder Text startet das Issue nicht | Die Freigabe gilt nur für den gelesenen Text; Label `factory` entfernen und neu setzen |
| Issue trägt `factory-fehler` | Start misslungen; Ursache im Protokoll, danach `factory` neu setzen |
| Verbindung getrennt | Agenten laufen weiter; Netz und Server prüfen, dann neu verbinden |
| Agent wartet ohne Meldung | Chat-Ansicht oder stummgeschalteter Workspace; Statuszeichen in der Seitenleiste ansehen |

## 10. Bewusst nicht genutzt

- **Orchestration** (experimentell): Sie lohnt sich, wenn später eine zweite Modellfamilie prüft. Deren Prüfer kann dann als eigener Worker laufen.
- **Pane-Link von Topping Out** (`orca-pi-connect`): verbindet Planer und günstigeren Builder. Hier plant und baut dieselbe Sitzung.
- **Orca-Automationen und Bots für Aufträge:** Das Startskript genügt (Abschnitt 7).
- **Eigenes GitHub-Konto oder eingeschränkte Tokens für den Server:** möglich und kostenlos, vom Maintainer vorerst nicht gewünscht.
