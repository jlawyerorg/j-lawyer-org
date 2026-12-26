# EDA-Testdaten für das Mahngericht von Hand erzeugen

Das Gericht bietet an, Mahnbescheid-Anträge im EDA-Format zu prüfen und Kostennachricht und
Monierung zurückzuliefern. Diese Anleitung erzeugt einen Satz Dateien, der die Stellen trifft, an
denen unsere Umsetzung Entscheidungen trifft — nicht zehnmal denselben Normalfall.

## Vor dem ersten Antrag

**Kennziffer und EDA-Kürzel in der Benutzerverwaltung.** Ohne Prozessbevollmächtigten-Kennziffer
(PVKEZI) kein konventionelles EDA, auch im Test nicht. Beides gehört zur Person, nicht zur Akte:
Menü **Administration → Nutzer** → den einreichenden Anwalt wählen → Bereich
**Mahnverfahren**:
- **Kennziffer:** die vom Mahngericht erteilte Kennziffer,
- **EDA-Kürzel:** das dreistellige Buchstabenkürzel, das das Gericht zusammen mit der Kennziffer
  zuteilt (etwa `FSR`).

Die EDA-ID — der Name der Datei — wird beim Erzeugen vergeben: Kürzel plus dreistellige
fortlaufende Nummer (`FSR001`, `FSR002` …). Der Zähler läuft je Kürzel für die ganze Installation;
nach einem gescheiterten Export bleibt eine Lücke, das ist gewollt. Fehlt die Kennziffer oder das
Kürzel, meldet schon **Antrag prüfen** einen Fehler, und es entsteht keine Datei.

**Beim Gericht klären:** welches Mahngericht für den Test, ob eine Test-Kennziffer (und ein
Test-Kürzel) zu verwenden ist und auf welchem Weg eingereicht wird.

**Gerichte in den Stammdaten.** Prozess- und Mahngericht werden mit der PLZ des Zustellbezirks
(Hausanschrift) bezeichnet, nicht mit der Postfach- oder Großempfänger-PLZ. Ist bei einem Gericht
nur die Postanschrift-PLZ eingetragen, sperrt die Prüfung und nennt die richtige Zahl;
kommen mehrere Gerichte eines Ortes in Frage (z. B. Stuttgart), nennt sie die Auswahl.

**Nur erfundene Personen.** Ein Test bei Gericht ist kein Anlass, echte Schuldnerdaten in ein fremdes
System zu geben. Sprechende Namen helfen später beim Zuordnen der Rückläufe: *Albert Antrag*,
*Bertha Beklagt*, *Cäsar Consumer GmbH*.

**Eine Akte je Konstellation.** Das hält die Dateien auseinander und die Rückläufe zuordenbar.

---

## Der Weg durch die Oberfläche (einmal ausführlich)

**1. Forderungskonto anlegen.** Akte → Reiter **Finanzen** → **Forderungskonto** → neues Konto.
Name so vergeben, dass er die Konstellation nennt: `K1 Grundfall`.

**2. Reiter *Stammdaten*.** **Beteiligten hinzufügen** für Gläubiger und Schuldner. Der Kontakt
kommt aus den Beteiligten der Akte — wer dort fehlt, muss zuerst in die Akte. Je Beteiligtem:
- **Rolle** (Gläubiger / Schuldner) und die Reihenfolge, in der sie im Antrag stehen sollen,
- bei juristischen Personen den **Vertreter** mit seiner **Stellung/Funktion**; die Liste stammt aus
  dem Verzeichnis der Gerichte, und was dort steht, akzeptiert das Mahngericht.

Unten am Panel: **Tilgungsreihenfolge**, **Anzahl Gläubiger (Nr. 1008 VV RVG)** und das Häkchen
**Verbraucherdarlehen (§ 497 Abs. 3 BGB)**.

**3. Reiter *Positionen*.** Je Forderung eine Position. Der Dialog fragt:
- **Typ** — Hauptforderung, laufende monatliche Hauptforderung, Kosten, Zinsrückstand, und die
  vorgerichtlichen Positionen (Mahnkosten, Auskunftskosten, Inkassokosten, Auslagen,
  Bankrücklastkosten, vorgerichtliche Anwaltsvergütung Nr. 2300 VV RVG),
- **Betrag**,
- **Anspruchsart** — die Katalognummer des Mahnverfahrens (11 Kaufvertrag, 19 Miete Wohnraum,
  28 Schadenersatz aus Vertrag …). Einige verlangen eine **Zusatzangabe**, der Dialog sagt welche,
- **Anspruchsbegründung** (Rechnung, Mahnung, Vertrag, Kontoauszug …) und **Nummer/Beleg**
  (höchstens 35 Zeichen),
- **vom** — der Tag, aus dem der Anspruch entstanden ist (Datum der Rechnung, des Vertrages).
  **Pflicht:** fehlt es, sperrt die Prüfung und nennt die Position,
- **bis** — nur bei Forderungen über einen Zeitraum; Pflicht bei der laufenden monatlichen
  Hauptforderung und bei Katalognummern, die einen Zeitraum verlangen,
- **Zinsregeln**: *gültig ab* und das Zinsmodell — **fester Zinssatz** oder
  **Basiszinssatz + Aufschlag**.

**4. Reiter *Mahnverfahren*.** **Neue Mahnsache** → **Gericht ermitteln** (aus dem Wohnsitz des
Antragstellers bzw. der Zuordnungstabelle) → **Eigenes Zeichen** eintragen und unter **Kennziffer**
den einreichenden Anwalt wählen (die Liste zeigt die Benutzer, bei denen eine Kennziffer hinterlegt
ist) → **Mahnsache speichern**.

**5. Antrag erzeugen.** Knopf **Antrag erzeugen**. Der Dialog fragt nach:
- **Streitwert** (die Hauptforderung; Nebenforderungen bleiben nach § 43 GKG außer Betracht),
- **Anrechnung Nr. 2300/2302 VV RVG** und **Beauftragung**,
- ob **besonderer Umfang / besondere Schwierigkeit** versichert wird,
- je Anspruch in der Tabelle das Datum **vom** — vorbelegt aus der Position, eine Änderung gilt nur
  für diese Einreichung,
- **Gegenleistung** — zwei Häkchen: „hängt von einer Gegenleistung ab, diese ist aber bereits
  erbracht“ und „hängt nicht von einer Gegenleistung ab“. Ohne eine der beiden Erklärungen
  moniert das Gericht den Antrag (§ 688 Abs. 2 Nr. 2 ZPO); bei mehreren Ansprüchen dürfen beide gesetzt sein,
- ob im Falle eines Widerspruchs das **streitige Verfahren** beantragt wird,
- die **Vergütung des Prozessbevollmächtigten** — RVG in voller Höhe, vereinbarte Vergütung mit
  Betrag, oder vollständiger Verzicht.

Die **EDA-ID** wird nicht eingegeben: der Dialog zeigt das Muster (`FSR###`), die Nummer wird beim
Erzeugen vergeben.

Erst **Antrag prüfen** — der Bericht nennt jede Beanstandung, auch die nicht blockierenden. Dann
**EDA-Datei erzeugen**. Erzeugt wird nur, was die Prüfung besteht *und* die Strukturprüfung
durchläuft; die Datei liegt danach als Dokument in der Akte, und die Mahnsache steht auf
„Mahnbescheid beantragt".

**6. Gegenlesen, bevor die Datei das Haus verlässt.** Das Dokument in der Akte öffnen → Reiter
**Antragsdaten**. Dort steht der Antrag so, wie das Gericht ihn liest. Was dort falsch aussieht, ist
falsch — kein Test beweist, dass ein Feld bedeutet, was sein Name sagt.

---

## Die Konstellationen

Für jede gilt: **nur die genannte Abweichung** gegenüber K1, alles andere bleibt gleich. So sagt ein
Monierungsgrund etwas darüber aus, woran es lag.

### K1 — Grundfall
Natürliche Person gegen natürliche Person. Eine Hauptforderung, Katalog **11 Kaufvertrag**,
Anspruchsbegründung **Rechnung** mit Nummer, **vom** = Rechnungsdatum, Zinsen
**Basiszinssatz + 5** ab Rechnungsdatum, dazu **Mahnkosten** als Nebenforderung. Vergütung: RVG in
voller Höhe.
*Prüft:* den Normalfall — Parteien, Katalogfall, Anspruchsdatum, Zinsangabe, eine Nebenforderung,
Kennziffer, Gerichts-PLZ.

### K2 — Firma mit gesetzlichem Vertreter
Gläubiger ist eine **GmbH**, vertreten durch ihren Geschäftsführer (Stellung aus der Liste).
*Prüft:* ob die Firma als solche und ihr Vertreter getrennt und in den richtigen Sätzen stehen — der
häufigste Monierungsgrund überhaupt.

### K3 — Zwei Antragsgegner
Zwei Schuldner, gesamtschuldnerisch.
*Prüft:* die Wiederholung des Antragsgegner-Blocks und die Zählung im Kopfsatz.

### K4 — Zwei Antragsteller
Zwei Gläubiger, **Anzahl Gläubiger (Nr. 1008 VV RVG)** entsprechend gesetzt.
*Prüft:* mehrere Antragsteller und die Erhöhungsgebühr.

### K5 — Katalogfall mit Zusatzangabe
Katalog **19 Miete für Wohnraum** — verlangt **PLZ und Ort der Wohnung**. Alternativ **28
Schadenersatz aus Vertrag**, das die **Vertragsart** verlangt.
*Prüft:* die Zusatzangabe, die nur bei bestimmten Katalognummern existiert und im Vordruck an einer
eigenen Stelle steht.

### K6 — Laufende Forderung
Typ **laufende monatliche Hauptforderung** mit Zeitraum über **vom** und **bis**, z. B. Miete vom
01.03.2026 bis 31.08.2026.
*Prüft:* die Zeitraumangabe statt eines Einzelbetrags. Gegenprobe: **bis** leer lassen — die
Prüfung muss sperren.

### K7 — Verbraucherdarlehen mit hohem Zins
Reiter **Stammdaten**: Häkchen **Verbraucherdarlehen (§ 497 Abs. 3 BGB)**, daneben **Vertrag vom**
(z. B. 20.05.2024) und **anfänglicher effektiver Jahreszins** (z. B. 7,9 %). Position mit Katalog
**4 Darlehensrückzahlung**, Zinsmodell **Basiszinssatz + Aufschlag** mit einem Aufschlag **über**
fünf Punkten (z. B. 8).
*Prüft:* den Satz C27 (Verbraucherkredit-Angaben, § 690 Abs. 1 Nr. 3 ZPO) — im Reiter
**Antragsdaten** stehen beim Anspruch „Verbraucherdarlehen vom“ und „anfänglicher effektiver
Jahreszins“ — und den Verzugszins über der Grenze des § 497 Abs. 1 BGB. Hier ist eine Monierung die
interessantere Antwort als ein Durchlauf.
*Gegenproben vor dem Einreichen (nur „Antrag prüfen“):* Vertragsdatum oder Jahreszins leer lassen —
die Prüfung sperrt. Einen effektiven Jahreszins von mehr als Basiszinssatz bei Vertragsschluss + 12
Punkten eintragen (2024: über 15,62 %) — die Prüfung sperrt nach § 688 Abs. 2 Nr. 1 ZPO.

### K8 — Ohne laufende Zinsen, dafür Zinsrückstand
Zwei Positionen: die Hauptforderung wie in K1, aber **ohne Zinsregel**, und eine zweite vom Typ
**Zinsrückstand** mit dem ausgerechneten Betrag (z. B. 123,45 €), **vom**/**bis** des
Zinszeitraums (z. B. 01.01.2026 bis 30.06.2026) und dem **Zinssatz**, aus dem er errechnet ist
(z. B. 9,12 %; das Feld erscheint nur bei diesem Typ).
*Prüft:* den Satz C19 „ausgerechnete Zinsen“ — er steht vor dem Anspruch, im Reiter
**Antragsdaten** als eigener Abschnitt „Ausgerechnete Zinsen“ unter dem Anspruch. Der Zinsrückstand
darf **nicht** als zweiter Anspruch erscheinen und zählt nicht zum vorbelegten Streitwert.
*Gegenproben vor dem Einreichen (nur „Antrag prüfen“):* Zinssatz oder „bis“ leer lassen — die
Prüfung sperrt. Zwei Zinsrückstand-Positionen — die Prüfung sperrt (je Antrag nur ein Satz C19).

### K9 — Breite Nebenforderungen
**Auslagen des Gläubigers**, **Auskunftskosten**, **Bankrücklastkosten**, **Inkassokosten** und
**vorgerichtliche Anwaltsvergütung (Nr. 2300 VV RVG)** mit gesetzter **Anrechnung**.
Dazu **zwei Mahnkosten-Positionen** (z. B. 2,50 € und 5,00 €).
*Prüft:* die Zuordnung jeder Nebenforderungsart zu ihrem Feld, die Anrechnung und das
Zusammenfassen: Positionen derselben Art stehen als **ein** Satz mit der Summe in der Datei
(Reiter **Antragsdaten**: Mahnkosten 7,50 €). Gegenprobe: tragen die beiden Mahnkosten-Positionen
verschiedene Zinsen, bricht die Erzeugung mit einer Meldung ab.

### K10 — Vergütungsvarianten
Zwei Akten als Kopie von **K1**; K1 selbst ist die Vergleichsdatei für die gesetzliche Vergütung.
Im Antragsdialog unter „In den Mahnbescheid aufzunehmende Vergütung …“ wählen:

| Akte | Auswahl | Betrag | erwartet unter **Antragsdaten** → Prozessbevollmächtigter | Feld `IKUBET` (Satz `01ASPVA00`) |
|---|---|---|---|---|
| K1 | gesetzliche Vergütung nach dem RVG in voller Höhe | — | Vergütung: gesetzliche Vergütung nach dem RVG | leer |
| K10a | mit der Partei vereinbarte Vergütung, insgesamt (einschl. Auslagen und ggf. USt.) | **280,00** | Vergütung: vereinbarte Vergütung 280,00 EUR … | `0028000` |
| K10b | keine Vergütung – vollständiger Verzicht | — | Vergütung: Verzicht auf die Vergütung | `0000000` |

Sonst nichts ändern — keine Anrechnung Nr. 2300, kein „besonders umfangreich“ —, damit nur dieses
eine Feld von K1 abweicht.
*Prüft:* das eine Feld, das drei Erklärungen trägt. **Leer und 0,00 sind nicht dasselbe:** leer ist
die volle gesetzliche Vergütung, eine Null der Verzicht.
*Gegenprobe:* in K10a den Betrag leer lassen — „Antrag prüfen“ sperrt, weil das Gericht einen
fehlenden Betrag als Verzicht läse.
*Offen:* Dass vereinbarte Vergütung und Verzicht in `IKUBET` gehören, stützt sich auf die
Erfassungsanleitung der Referenzdateien (A.7); eine Datei des Portals für diese beiden Fälle liegt
nicht vor (geplant waren `10b-vereinbarte-verguetung.eda` und `10c-verzicht.eda`). Die Rückmeldung
des Gerichts zu K10a/K10b klärt das.

### K11 — Gegenleistung
Einmal nur **hängt von einer Gegenleistung ab, diese ist aber bereits erbracht**, einmal nur
**hängt nicht von einer Gegenleistung ab**.
*Prüft:* eine Pflichtangabe, deren falsche Belegung erst bei Gericht auffällt.

---

## Was die Oberfläche nicht kann

**Sammeldateien.** Erzeugt wird eine Datei je Mahnsache. Eine Datei mit mehreren Anträgen — die den
Zähler im Nachlaufsatz prüfen würde — entsteht über die Oberfläche nicht.

**Antrag ohne Kennziffer.** Ohne Kennziffer schreibt der Erzeuger die Anschrift des
Bevollmächtigten aus, statt sie durch die Kennziffer zu ersetzen. Über die Oberfläche ist dieser
Zweig nicht erreichbar — „Antrag prüfen“ sperrt ohne Kennziffer —, er ist nur durch Unit-Tests
abgedeckt.

**Vollstreckungsbescheid.** Den Antrag gibt es inzwischen (Reiter **Mahnverfahren** → **VB
beantragen**, ebenfalls als EDA-Datei), das Gericht testet aber nur Mahnbescheid-Anträge; der
VB-Antrag bleibt hier außen vor.

---

## Einreichen und auswerten

Zu jeder Datei eine Zeile mitschicken — das ersetzt Rückfragen:

| Datei | Konstellation | Besonderheit |
|---|---|---|
| `FSR001` | K1 | Grundfall, Kaufvertrag, Zinsen über Basiszins |
| `FSR002` | K2 | Gläubiger GmbH mit Geschäftsführer |
| … | | |

**Die Rückläufe sind die zweite Hälfte des Tests.** Bitten Sie um Kostennachricht und Monierung im
EDA-Format zu **jeder** eingereichten Datei — auch zu den beanstandungsfreien. Diese Dateien in der
Akte ablegen und über **Gerichtsnachricht einlesen** verarbeiten: unser Lesepfad ist bisher nur
gegen die Beispieldateien von online-mahnantrag.de geprüft, also gegen unsere eigene Quelle. Echte
Gerichtsnachrichten sind der erste unabhängige Beleg, dass er stimmt.

Was dabei auffällt, gehört in `openspec/changes/add-dunning-and-enforcement/tasks.md` unter 0.5 —
mit der Konstellation, nicht nur mit dem Fehlertext.

**Stand der ersten Runde (Oktober 2026).** Eine erste Testdatei (`MB6718`) hat das Gericht geprüft
und drei Punkte zurückgemeldet; alle drei sind behoben:
1. die EDA-ID muss aus dem zugeteilten Kürzel und einer fortlaufenden Nummer bestehen
   (`4c7847fc5`),
2. im Anspruchssatz C20 fehlte das Anspruchs-Vom-Datum (`7bf10d791`),
3. das Prozessgericht war mit der Postanschrift-PLZ statt der Zustellbezirks-PLZ benannt
   (`38be864ed`).

Die nächste Runde sollte deshalb K1 vollständig wiederholen, bevor die übrigen Konstellationen
folgen.
