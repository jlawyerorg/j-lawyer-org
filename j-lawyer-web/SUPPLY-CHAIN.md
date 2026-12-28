# j-lawyer-web — Supply-Chain-Härtung

Guardrails für die npm-Build-Kette des Web-UI-Moduls. Umsetzung von `design.md`
Decision 2c des Change `add-web-client`. **Diese Guardrails werden vor dem
Angular-Scaffolding etabliert** („Guardrails first").

## Bedrohungsmodell

Zwei Vektoren (siehe Decision 2c):

1. **Laufzeit (Browser)** — gelöst durch self-host + strikte CSP; **keinerlei
   Remote-Ressourcen**. Kein npm-Thema (nur Deployment-Config des WAR).
2. **Build-Zeit (npm)** — der eigentliche Supply-Chain-Vektor: bösartige/kompromittierte
   Pakete (transitiv), `pre`/`postinstall`-Skripte, Typosquatting. **Dieses Dokument
   adressiert Vektor 2.**

## Controls

### 1. Gepinnte, integritätsgeprüfte Abhängigkeiten
- `package-lock.json` **committen**; Installation ausschließlich via `npm ci`
  (nie `npm install` in CI/Release — `npm ci` schlägt bei Lockfile-Drift fehl).
- `save-exact=true` → exakte Versionen, keine `^`/`~`-Ranges.
- Lockfile enthält `integrity`-Hashes (SHA-512) je Paket → Manipulation wird erkannt.

### 2. Install-Skripte neutralisieren
- `ignore-scripts=true` in `.npmrc` → `pre`/`postinstall` von Abhängigkeiten werden
  **nicht** ausgeführt (Haupt-Angriffsfläche für „install-time"-Schadcode).
- **Gotcha**: Einzelne legitime Pakete des Angular-Toolchains (v. a. `esbuild`) nutzten
  historisch `postinstall`, um ein Plattform-Binary zu holen. Moderne Versionen liefern
  Plattform-Binaries über `optionalDependencies` (kein `postinstall` nötig) — im
  Scaffold-Spike (Task 1.2a) verifizieren. Falls doch ein Skript nötig ist: **vetted
  Allowlist** statt globalem Freischalten, z. B. via `@lavamoat/allow-scripts`
  (`allow-scripts run`) — nur explizit geprüfte Pakete dürfen Skripte ausführen.

### 3. Kontrollierte Registry (Analog zu `maven-repo/`)
Das Projekt spiegelt Maven-Artefakte bereits in-project (`maven-repo/`, git-ignoriert,
aus committeten `lib/`-Jars via `scripts/seed-maven-repo.sh` geseedet). npm-Analog:

- **Option A — vendored Offline-Cache (empfohlen, faithful zum Maven-Muster):**
  Die geprüften Paket-Tarballs werden committet (`vendor-npm/*.tgz`, Rolle wie `lib/`);
  `scripts/seed-npm-cache.sh` befüllt daraus den npm-Cache; anschließend löst
  `npm ci --offline --ignore-scripts` **vollständig offline** aus dem Cache auf. Der
  generierte Cache/`node_modules` ist git-ignoriert (Rolle wie `maven-repo/`).
- **Option B — Proxy-Registry (Verdaccio/Nexus):** interne Registry cached Upstream;
  `.npmrc` zeigt per `registry=` darauf. Betrieb eines Dienstes nötig — weniger faithful
  zum bestehenden file-basierten Muster, aber komfortabler bei vielen Updates.

**Zwei-Phasen-Workflow** (unvermeidbar — der erste Bezug muss irgendwo herkommen):
1. **Einmaliges, kontrolliertes Seeding** auf einer vertrauenswürdigen Maschine:
   `npm ci --ignore-scripts` gegen die öffentliche Registry, Lockfile + Integrity
   erzeugen, Tarballs nach `vendor-npm/` vendoren (`npm pack` je Abhängigkeit bzw.
   Cache-Export). Ergebnis wird geprüft und committet.
2. **Reproduzierbare Installs** danach: offline aus `vendor-npm/`/Cache, ohne Netz.
   Updates durchlaufen erneut Phase 1 (bewusst, review-pflichtig).

### 4. Scanning & Monitoring
- `npm audit --audit-level=high` als **CI-Gate** (nicht bei jedem lokalen Install →
  `audit=false` in `.npmrc`, dediziert in CI).
- **Dependabot** (bereits aktiv) für npm aktivieren.
- Reproduzierbare Builds ausschließlich in CI/auf der Build-Maschine, nicht auf
  Entwickler-Maschinen (Node-Toolchain nur zur Build-Zeit — kein Node in Produktion).

### 5. Kleinerer Abhängigkeitsbaum
Angular als kuratierter First-Party-Monorepo (Router/Forms/HTTP/CLI/Material aus einer
Hand) minimiert Dritt-transitive Pakete — kleinere Angriffsfläche als ein
handzusammengestellter Stack (siehe Decision 2b).

### 6. `overrides` für transitive Advisories
Sicherheitsfixes in **transitiven** Paketen (die also nicht in `dependencies`/
`devDependencies` stehen) kommen normalerweise erst mit einem Upgrade des direkten
Vorfahren. Wenn dieser Vorfahre ein Major-Sprung wäre, der die restliche Toolchain
mitreißt, ist stattdessen ein `overrides`-Eintrag in `frontend/package.json` das
Mittel der Wahl: er pinnt das transitive Paket punktuell, ohne den Vorfahren anzufassen.

Zulässig nur, wenn die erzwungene Version **semver-kompatibel** zur ursprünglich
aufgelösten ist (Patch/Minor innerhalb derselben Major). Andernfalls: echtes Upgrade
planen, nicht überschreiben.

Aktuell gesetzt: **keine.**

Mit dem Upgrade auf **Angular 21** (Issue #3547) sind die drei zuvor nötigen Overrides
entfallen — die 21er-Toolchain bringt die betroffenen Pakete ohnehin aktuell mit:
- `postcss` — jetzt 8.5.23 aus der 21er-Toolchain (die 19er-Version hätte GHSA-6g55-p6wh-862q
  / -r28c-9q8g-f849 / -fxqj-rqcc-2cmp getragen). Override weg.
- `webpack-dev-server` / `http-proxy-middleware` — **komplett aus dem Baum verschwunden.**
  Der devDependency wurde von `@angular-devkit/build-angular` auf das schlanke
  **`@angular/build`** umgestellt (esbuild/vite-Builder `@angular/build:application` +
  `:dev-server`); damit fällt die gesamte Legacy-Webpack-Kette weg — inklusive
  `webpack-dev-server`, `@angular-devkit/build-webpack`, `sockjs` und der zuvor offenen
  `sockjs -> uuid`-Lücke (GHSA-w5hq-g745-h8pq). Beide Overrides weg.
- `less -> image-size` (GHSA, DoS-Endlosschleifen in ICNS/JXL/HEIF-Parsern) tauchte nach
  dem Wechsel kurz auf und wurde **ohne** Override geschlossen: ein reiner transitiver
  Bump auf `less@4.9.0` (nutzt `probe-image-size` statt des verwundbaren `image-size`),
  fixiert übers Lockfile. `less` ist ein optionaler CSS-Präprozessor von `@angular/build`
  und wird von uns nicht genutzt (nur reine CSS-Dateien).

Ergebnis nach dem Upgrade: `npm audit` meldet **0 Vulnerabilities**.

Mit dem Upgrade auf **Angular 22** (tasks.md Abschnitt 10; Angular 22.3.4, `@angular/build`/
`@angular/cli` 22.3.2, TypeScript 6.0.3, Node 24.24.0) sind die bis dahin offenen Advisories
der 21er-Build-Toolchain geschlossen worden — wieder **ohne** Override:
- `tar`, `minimatch`, `glob` — **aus dem Baum verschwunden** (die 22er-CLI zieht `pacote`
  nicht mehr). Vorher 18 `tar`-Advisories, deren Fix (`tar@8`) für die 21er-Toolchain ein
  Major-Sprung gewesen wäre und daher nach der Regel oben nicht per Override zulässig war.
- `domutils` 3.2.2 → 4.1.2 und `css-what` 7.0.0 → 8.1.0 über `beasties` aus `@angular/build` 22.
- `semver` 6.3.1 → 6.3.2 (transitiv über `@babel/core`, GHSA-rfgr-cjwv-66j6) per reinem
  Lockfile-Bump (`npm audit fix`).

Ergebnis nach dem Upgrade: `npm audit` meldet **0 Vulnerabilities**.

Sollte künftig wieder ein Override nötig werden, wird er hier dokumentiert — inklusive der
Bedingung, unter der er wieder verschwindet. Ein undokumentierter Override ist ein
Audit-Blocker.


## Dateien in diesem Modul
Das npm/Angular-Projekt liegt unter `frontend/`; die Maven-WAR-Assembly im Modul-Root
(`pom.xml`, `src/main/webapp/`). npm läuft ausschließlich in `frontend/`.
- `frontend/.npmrc` — erzwingt `ignore-scripts`, `save-exact`, `package-lock`,
  `engine-strict`, `fund=false`, `audit=false` (Audit dediziert in CI).
- `frontend/.gitignore` — `node_modules/`, `dist/`, `.angular/` und der generierte
  npm-Cache sind nicht committet (Rolle wie `maven-repo/`); `package-lock.json`
  **wird** committet.
- `frontend/scripts/seed-npm-cache.sh` — befüllt den npm-Cache aus
  `frontend/vendor-npm/*.tgz` (Skelett; wird nach dem ersten Lockfile/Seeding in
  Phase 1 scharf geschaltet).

## Status
Guardrail-Konfiguration und -Policy sind **vor** dem Scaffolding etabliert. Das
tatsächliche Seeding (`vendor-npm/`, Cache) sowie das CI-Audit-Gate werden mit dem
Angular-Scaffold (Task 2.2/2.2a) und der CI-Anbindung scharf geschaltet.
