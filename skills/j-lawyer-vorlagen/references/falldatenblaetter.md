# Falldatenblätter (Formular-Plugins) und ihre Platzhalter

<!-- GENERIERT von skills/tools/generate_catalog.py aus j-lawyer-forms und skills/tools/falldatenblaetter.json - nicht von Hand bearbeiten -->

Falldatenblätter erfassen fallspezifische Daten in einer Akte. Jedes Feld ist in Vorlagen als
`{{<PRÄFIX>_<FELD>}}` verfügbar, **wenn die Akte das Falldatenblatt hat**. Der Präfix ist der
Standardpräfix unten, kann aber je Akte geändert werden (z.B. `VRKHR2` bei einem zweiten Unfall).
Ankreuzfelder liefern `ja` / `nein` (für `WENNGLEICH`, siehe skripte.md).

- Passende Falldatenblätter zu einem Beispiel: `jlvorlage.py formulare --dokument BEISPIEL.docx`
- Felder eines Falldatenblatts: `jlvorlage.py placeholders --formular VRKHR [--suche kennzeichen]`
- Prüfen: `jlvorlage.py validate VORLAGE --formulare VRKHR` (abweichender Präfix: `VRKHR2=VRKHR`)

| Präfix | Falldatenblatt | Rechtsgebiet | Felder | typische Dokumente |
|---|---|---|---|---|
| `ARBV` | Arbeitsrecht: Vertragsprüfung | Arbeitsrecht (Vertragsgestaltung / Vertragsprüfung) | 12 | Stellungnahme zum Arbeitsvertragsentwurf; Prüfbericht / Mandanteninformation Arbeitsvertrag; Begleitschreiben zur Vertragsprüfung |
| `BETR26` | Betreuung 2026 | Betreuungsrecht (Betreuervergütung) | 11 | Vergütungsantrag des Berufsbetreuers an das Betreuungsgericht; Festsetzungsantrag Betreuervergütung gegen die Staatskasse; Vergütungsabrechnung gegenüber vermögendem Betreuten |
| `ELTERNZ` | Arbeitsrecht: Elternzeit | Arbeitsrecht (Mutterschutz / Elternzeit) | 95 | Elternzeitverlangen / Anmeldung der Elternzeit beim Arbeitgeber (§ 16 BEEG); Mitteilung des voraussichtlichen Entbindungstermins / Mutterschutzfristen; Antrag auf Verlängerung oder vorzeitige Beendigung der Elternzeit |
| `ERB` | Erbrecht | Erbrecht | 165 | Erbscheinsantrag; Antrag auf Testamentsvollstreckerzeugnis; Annahme des Amtes als Testamentsvollstrecker |
| `FAMR` | Familienrecht | Familienrecht (Trennung / Scheidung) | 57 | Scheidungsantrag; Antrag auf Verfahrenskostenhilfe (VKH); Schreiben an die Gegenseite zur Trennung / Folgesachen |
| `FLUG` | Fluggastrechte | Reiserecht / Fluggastrechte | 52 | Anspruchsschreiben an die Fluggesellschaft auf Ausgleichszahlung nach Art. 7 VO 261/2004; Zahlungsaufforderung mit Fristsetzung inkl. Erstattung der Rechtsanwaltskosten; Schadensanzeige / Geltendmachung von Gepäckschäden nach Art. 17, 22, 31 MÜ |
| `GSR` | gew. Schutzrecht | Gewerblicher Rechtsschutz (Patent-, Marken-, Gebrauchsmuster-, Designrecht) | 41 | Anmeldung bzw. Begleitschreiben an DPMA, EPA, EUIPO oder WIPO; Prüfungsantrag und Erwiderung auf Prüfungsbescheide; Widerspruch/Einspruch bzw. Stellungnahme im Widerspruchsverfahren |
| `GWG` | GWG/PEP-Prüfung | Geldwäscheprävention / Berufsrecht (GwG-Compliance) | 86 | GwG-Aufzeichnungsbogen / Identifizierungsprotokoll; Dokumentation wirtschaftlich Berechtigter; PEP-Prüfvermerk mit Risikobewertung |
| `IF` | Inkasso: Forderung | Forderungsmanagement / Inkasso | 21 | Aufforderungsschreiben an den Schuldner; Deckungsanfrage an die Rechtsschutzversicherung des Gläubigers; Anforderung fehlender Unterlagen beim Mandanten |
| `INKASSO` | Inkasso | Forderungsmanagement / Inkasso | 18 | Anwaltliches Aufforderungsschreiben / Zahlungsaufforderung an den Schuldner; Mahnung mit Verzugszinsberechnung; Antrag auf Erlass eines Mahnbescheids |
| `KSCHUTZ` | Arbeitsrecht: Kündigungsschutz | Arbeitsrecht | 69 | Kündigungsschutzklage; Antrag auf nachträgliche Zulassung der Klage (§ 5 KSchG); Außergerichtliches Schreiben an den Arbeitgeber / Abfindungsangebot |
| `MIETE` | Mietrechtssachen | Mietrecht | 20 | Kündigung des Mietverhältnisses bzw. Zurückweisung einer Kündigung; Räumungsklage; Aufforderung zur Rückzahlung bzw. Abrechnung der Mietkaution |
| `NOTKV` | Notariat: Kaufvertrag | Notariat (Immobilienkaufvertrag) | 149 | Grundstückskaufvertrag (Entwurf / Urkunde); Veräußerungsanzeige an das Finanzamt (Grunderwerbsteuer); Antrag auf Negativzeugnis (Vorkaufsrecht der Gemeinde) |
| `NOTUVZ` | Notariat: UVZ | Notariat (Urkundenverzeichnis) | 170 | Urkundeneingang / Urkundsmantel mit UVZ-Nummer; Beglaubigungsvermerk (Unterschriftsbeglaubigung); Vermerk nach § 44a / § 44b BeurkG |
| `RPSY` | psych. Gutachten | Familienrecht (rechtspsychologische Sachverständigengutachten) | 224 | Eingangsbestätigung des Gutachtenauftrags an das Familiengericht; Benachrichtigung der Verfahrensbeteiligten / Verfahrensbeistand; Ladung von Kindesmutter / Kindesvater zum Untersuchungstermin |
| `SCHUFA` | SCHUFA-Auskunft | Datenschutzrecht / Bonitäts- und Auskunfteirecht (SCHUFA) | 168 | Antrag auf Löschung bzw. Berichtigung von Einträgen an die SCHUFA (Art. 16, 17 DS-GVO); Widerspruch gegen die Datenverarbeitung (Art. 21 DS-GVO); Aufforderung an den einmeldenden Gläubiger zum Widerruf der Meldung |
| `STRFRCHT` | Strafrecht | Strafrecht (Verteidigung / Nebenklage) | 144 | Verteidigungsanzeige mit Antrag auf Akteneinsicht; Antrag auf Beiordnung als Pflichtverteidiger; Haftbeschwerde / Antrag auf Haftprüfung |
| `TZEZ` | Arbeitsrecht: Teilzeit in Elternzeit | Arbeitsrecht (Teilzeit in Elternzeit) | 56 | Antrag auf Teilzeit während der Elternzeit (§ 15 Abs. 7 BEEG); Schreiben an Arbeitgeber wegen fehlender/verspäteter Ablehnung (Zustimmungsfiktion); Klage auf Zustimmung zur Verringerung der Arbeitszeit |
| `UK` | Untätigkeitsklage SGG | Sozialrecht (Sozialgerichtsverfahren) | 10 | Untätigkeitsklage zum Sozialgericht nach § 88 SGG; Antrag auf Bewilligung von Prozesskostenhilfe; Sachstandsanfrage / Erinnerung an die Behörde wegen ausstehendem Widerspruchsbescheid |
| `UKBEA` | UKlaG Beanstandung | Verbraucherschutz / Wettbewerbsrecht (Verbandsklage nach UKlaG/UWG) | 19 | Abmahnung mit Aufforderung zur Abgabe einer strafbewehrten Unterlassungserklärung; vorformulierte Unterlassungsverpflichtungserklärung (Unterlassungsanträge je Beanstandung); Antrag auf Erlass einer einstweiligen Verfügung |
| `UKDOK` | UKlaG Dokumente | Verbraucherschutz / Wettbewerbsrecht (Verbandsklage nach UKlaG/UWG) | 20 | mehrsprachige Veröffentlichung von Verfahrensdokumenten auf der Verbandswebsite; Anlagenverzeichnis mit Dateinamen der hinterlegten PDFs; Übersendung übersetzter Verfahrensdokumente (EU-Verfahren) |
| `UKSC` | UKlaG Scorecard | Verbraucherschutz / Wettbewerbsrecht (Verbandsklage nach UKlaG/UWG) | 192 | Abmahnung mit Kostenpauschale und Vertragsstrafeforderung; Annahme oder Zurückweisung einer Unterlassungserklärung; Vertragsstrafeforderung / Erhöhungsverlangen bei Folgeverstoß |
| `UNTH` | Unterhalt | Familienrecht (Unterhalt) | 76 | Unterhaltsberechnung / Mandanteninformation; Aufforderung zur Auskunft über Einkommen (§ 1605 BGB) und Unterhaltsforderung; Antrag auf Kindesunterhalt |
| `UWGV` | UWG-Verfahren | Wettbewerbsrecht (UWG) | 18 | Abmahnung mit Aufforderung zur Abgabe einer strafbewehrten Unterlassungserklärung; Antrag auf Erlass einer einstweiligen Verfügung; Unterlassungsklage nach § 8 UWG |
| `VOWI` | Verkehrsrecht Owi | Verkehrsrecht (Ordnungswidrigkeiten / Bußgeldverfahren) | 53 | Einspruch gegen den Bußgeldbescheid (§ 67 OWiG); Bestellungsanzeige und Akteneinsichtsgesuch an die Bußgeldstelle; Stellungnahme zum Anhörungsbogen |
| `VRKHR` | Verkehrsunfalldaten | Verkehrsrecht (Unfallregulierung, Sachschaden) | 227 | Anspruchsschreiben / Schadenbezifferung an den gegnerischen Kfz-Haftpflichtversicherer; Mahnung bzw. Nachforderung offener Differenzbeträge nach Teilregulierung; Abrechnungsschreiben an den Mandanten über die Regulierung |

## Arbeitsrecht: Vertragsprüfung – `ARBV` (arbeitsrecht04)

**Rechtsgebiet:** Arbeitsrecht (Vertragsgestaltung / Vertragsprüfung)

Prüfung eines (künftigen) Arbeitsvertrags im Auftrag des Arbeitnehmers vor Vertragsschluss, mit Ausrichtung auf die Gesundheitsbranche (Krankenhaus, Praxis, Klinik). Erfasst werden potenzieller Arbeitgeber, Bereich, Vertragsart (Vollzeit/Teilzeit, befristet), Gehalt, Tarifzugehörigkeit, ein Prüfkommentar sowie Bearbeitungsdaten (geprüft am, Stellungnahme versandt, Wiedervorlage).

**Felder:** Ein bestehender Konflikt (Kündigung, Teilzeit) gehört nicht hierher; das Form deckt nur die Prüfung vor bzw. bei Vertragsschluss ab. Die Felder PRFG* sind Bearbeitungsdaten der Kanzlei.

**Typische Dokumente:** Stellungnahme zum Arbeitsvertragsentwurf; Prüfbericht / Mandanteninformation Arbeitsvertrag; Begleitschreiben zur Vertragsprüfung; Erinnerung / Nachfrage beim Mandanten; Vorschläge zur Nachverhandlung des Arbeitsvertrags

**Erkennungsmerkmale im Beispieldokument:** Arbeitsvertragsentwurf, Vertragsprüfung, Prüfung des Arbeitsvertrags, Stellungnahme zum Vertrag, potentieller Arbeitgeber, künftiger Arbeitgeber, Vertragsangebot, Chefarztvertrag, Oberarztvertrag, TV-Ärzte/VKA, TV-Ärzte/TdL, AVR Caritas, Vollzeit oder Teilzeit, Nachverhandlung

**Feldgruppen (12 Felder):** ohne Gruppe (12)

Beispiele: `{{ARBV_ARBEITGEBER}}` ((potentieller) Arbeitgeber), `{{ARBV_ARBEITGEBERDETAIL}}` ((potentieller) Arbeitgeber (Details)), `{{ARBV_BEREICH}}` (Bereich), `{{ARBV_VERTRAGSART}}` (Vertragsart)

## Betreuung 2026 – `BETR26` (betreuung02)

**Rechtsgebiet:** Betreuungsrecht (Betreuervergütung)

Falldatenblatt für Berufsbetreuer zur Abrechnung der pauschalen Betreuervergütung nach VBVG für Abrechnungszeiträume ab 2026. Erfasst werden Erstbeschluss, Datum der eigenen Bestellung, Vergütungsstufe (mit/ohne Hochschulabschluss), Wohnform (stationär/andere), Vermögensstatus und der Abrechnungszeitraum; daraus wird die Vergütung quartalsweise berechnet.

**Felder:** ZULETZTBERECHNET_AM/_QRT werden beim Berechnen gesetzt; die Vergütungstabelle selbst ist kein Einzelplatzhalter.

**Typische Dokumente:** Vergütungsantrag des Berufsbetreuers an das Betreuungsgericht; Festsetzungsantrag Betreuervergütung gegen die Staatskasse; Vergütungsabrechnung gegenüber vermögendem Betreuten; Quartalsabrechnung Betreuervergütung; Anschreiben an das Amtsgericht – Betreuungsgericht

**Erkennungsmerkmale im Beispieldokument:** Betreuervergütung, Vergütungsantrag, VBVG, § 8 VBVG, Fallpauschale, Vergütungsstufe, Hochschulabschluss, Berufsbetreuer, Betreuungsgericht, Betreuter, Erstbeschluss, Bestellung zum Betreuer, stationäre Einrichtung, mittellos, vermögend, Staatskasse, Abrechnungszeitraum, Quartal

**Feldgruppen (11 Felder):** ohne Gruppe (2), Betreuervergütung (9)

Beispiele: `{{BETR26_ZULETZTBERECHNET_AM}}` (Zuletzt berechnet am), `{{BETR26_ZULETZTBERECHNET_QRT}}` (Zuletzt berechnet für Zeitraum), `{{BETR26_BESCHLUSS}}` (Erstbeschluss vom), `{{BETR26_BESTELLUNG}}` (Datum eigene Bestellung)

## Arbeitsrecht: Elternzeit – `ELTERNZ` (arbeitsrecht03)

**Rechtsgebiet:** Arbeitsrecht (Mutterschutz / Elternzeit)

Erfassung und zeitliche Darstellung von Mutterschutz- und Elternzeiten für bis zu vier Kinder, mit Schwerpunkt auf Beschäftigten der Gesundheitsbranche (z.B. Ärzt*innen in Weiterbildung). Je Kind werden Vorname, errechnetes und tatsächliches Geburtsdatum, Mutterschutzzeiträume (inkl. Verlängerung auf 12 Wochen) sowie bis zu drei Elternzeitzeiträume mit Unterbrechungen erfasst; Mutterschutzbeginn und -ende werden berechnet. Daneben Beschäftigung und Krankenversicherung von Elternteil und Kindern.

**Felder:** Platzhalter sind je Kind nummeriert (K1..K4); Elternzeitzeiträume als K<n>ZR<1..3>VON/BIS/UNTERBR/UNTERBRDATUM/UNTERBRGRUND. K<n>MUSCHBEGINN/-ENDE werden berechnet. Abgrenzung zu arbeitsrecht05: hier geht es um die Zeiträume selbst, nicht um Teilzeitarbeit während der Elternzeit.

**Typische Dokumente:** Elternzeitverlangen / Anmeldung der Elternzeit beim Arbeitgeber (§ 16 BEEG); Mitteilung des voraussichtlichen Entbindungstermins / Mutterschutzfristen; Antrag auf Verlängerung oder vorzeitige Beendigung der Elternzeit; Übertragung von Elternzeit auf einen späteren Zeitraum; Mandanteninformation Übersicht Mutterschutz- und Elternzeiten; Berechnung der Verlängerung der Weiterbildungszeit

**Erkennungsmerkmale im Beispieldokument:** Elternzeit, § 16 BEEG, BEEG, Elternzeitverlangen, Mutterschutzfrist, § 3 MuSchG, Mutterschutzgesetz, errechneter Entbindungstermin, voraussichtlicher Geburtstermin, Verlängerung auf 12 Wochen, Frühgeburt, Mehrlingsgeburt, Unterbrechung der Elternzeit, Zeitraum der Elternzeit, Ärztin in Weiterbildung, Weiterbildungszeit

**Feldgruppen (95 Felder):** Beschäftigung (1), Krankenversicherung (2), Kind 1 (8), Zeitraum 1 (20), Zeitraum 2 (20), Zeitraum 3 (20), Kind 2 (8), Kind 3 (8), Kind 4 (8)

Beispiele: `{{ELTERNZ_BESCHAEFTIGUNG}}` (beschäftigt als), `{{ELTERNZ_KV}}` (Krankenversicherung), `{{ELTERNZ_KVKIND}}` (Krankenversicherung Kinder), `{{ELTERNZ_K1NAME}}` (Kind 1 Vorname)

## Erbrecht – `ERB` (erbrecht01)

**Rechtsgebiet:** Erbrecht

Erfassung der Beteiligten eines Erbfalls und der letztwilligen Verfügung. Gespeichert werden Personendaten des Erblassers (inkl. Sterbedatum, Sterbeort, Staatsangehörigkeit), des Ehepartners mit Güterstand, Art und Errichtungsdatum der Verfügung (Einzeltestament, gemeinschaftliches Testament, Erbvertrag) sowie Haupt- und Ersatztestamentsvollstrecker. Keine Berechnungen.

**Felder:** Präfixe der Beteiligten: BETEL_ Erblasser, BETEHEP_ Ehepartner, BETHTV_ Haupt-, BETETV_ Ersatztestamentsvollstrecker; Adressen sind in STRASSE/PLZ/ORT aufgeteilt. Erben selbst werden nicht im Formular, sondern als Aktenbeteiligte geführt.

**Typische Dokumente:** Erbscheinsantrag; Antrag auf Testamentsvollstreckerzeugnis; Annahme des Amtes als Testamentsvollstrecker; Schreiben an das Nachlassgericht; Entwurf Testament / Erbvertrag; Schreiben an Erben / Pflichtteilsberechtigte

**Erkennungsmerkmale im Beispieldokument:** Erblasser, Nachlass, Nachlassgericht, Erbschein, Testamentsvollstrecker, Ersatztestamentsvollstrecker, Testamentsvollstreckerzeugnis, letztwillige Verfügung, gemeinschaftliches Testament, Berliner Testament, Einzeltestament, Erbvertrag, verstorben am, Sterbeort, Güterstand, Zugewinngemeinschaft, § 2197 BGB, Pflichtteil

**Feldgruppen (165 Felder):** Erblasser (9), Ehepartner (7), Kind 1 (7), Kind 2 (7), Kind 3 (7), Art der letztwilligen Verfügung (2), Erbe 1 (6), Erbe 2 (6), Erbe 3 (6), Ersatzerbe 1 (6), Ersatzerbe 2 (6), Ersatzerbe 3 (6), Vermächtnisnehmer 1 (6), Vermächtnisnehmer 2 (6), Vermächtnisnehmer 3 (6), Ersatzvermächtnisnehmer 1 (6), Ersatzvermächtnisnehmer 2 (6), Ersatzvermächtnisnehmer 3 (6), Haupttestamentsvollstrecker (6), Ersatztestamentsvollstrecker (6), Vorerbe 1 (6), Vorerbe 2 (6), Nacherbe 1 (6), Nacherbe 2 (6), Pflichtteilberechtigter 1 (6)…

Beispiele: `{{ERB_BETEL_VORNAME}}` (Beteiligte: Erblasser, Vorname), `{{ERB_BETEL_NAME}}` (Beteiligte: Erblasser, Zuname), `{{ERB_BETEL_GEBDATUM}}` (Beteiligte: Erblasser, Geburtsdatum), `{{ERB_BETEL_STRASSE}}` (Beteiligte: Erblasser, Strasse/Hausnummer)

## Familienrecht – `FAMR` (famr01)

**Rechtsgebiet:** Familienrecht (Trennung / Scheidung)

Stammdatenblatt für Trennungs- und Scheidungsmandate. Erfasst werden Personendaten von Mandant und Gegner (Geburtsdatum, Staatsangehörigkeit, Einkommen, Beruf, Arbeitgeber, Sozialversicherungsnummer), Ehedaten (Eheschließung, Standesamt, Eheregisternummer, Güterstand, internationales Recht), der Stand der Folgesachen (Versorgungsausgleich, Hausrat, Zugewinn, Unterhalt, Sorge- und Umgangsrecht), Trennungs- und Scheidungsdaten sowie bis zu vier Kinder. Keine Berechnungen.

**Felder:** Felder mit PA_/TR_*_MDT betreffen den Mandanten, GEG_ und TR_*_GATTE den Ehegatten/Gegner; Kinder als K1_..K4_. Abgrenzung zu unterhalt01: famr01 enthält Stamm- und Ehedaten ohne Unterhaltsberechnung; für Unterhaltsbeträge, Düsseldorfer Tabelle oder Selbstbehalt unterhalt01 verwenden.

**Typische Dokumente:** Scheidungsantrag; Antrag auf Verfahrenskostenhilfe (VKH); Schreiben an die Gegenseite zur Trennung / Folgesachen; Antrag zum Sorge- oder Umgangsrecht; Fragebogen / Mandanteninformation Scheidung; Härtefallscheidungsantrag (§ 1565 Abs. 2 BGB)

**Erkennungsmerkmale im Beispieldokument:** Scheidungsantrag, Ehescheidung, Tag der Eheschließung, Eheregisternummer, Standesamt, Trennungsjahr, getrennt lebend seit, § 1565 BGB, § 1566 BGB, Versorgungsausgleich, Zugewinnausgleich, Hausratsteilung, elterliche Sorge, Umgangsrecht, Verfahrenskostenhilfe, Rechtskraft der Scheidung, letzte gemeinsame Wohnung

**Feldgruppen (57 Felder):** ohne Gruppe (57)

Beispiele: `{{FAMR_PA_GEBNAME}}` (Geburtsname), `{{FAMR_PA_GEBDAT}}` (Geburtsdatum Mandant / Mandantin), `{{FAMR_PA_STAANG}}` (jetzige Staatsangehörigkeit Mandant / Mandantin), `{{FAMR_PA_ADRESSE}}` (sichere Postadresse)

## Fluggastrechte – `FLUG` (fluggastrechte01)

**Rechtsgebiet:** Reiserecht / Fluggastrechte

Durchsetzung von Ansprüchen von Flugpassagieren gegen Luftfahrtunternehmen bei Verspätung, Annullierung, Nichtbeförderung oder Herabstufung. Erfasst werden Flugdaten (Airline, Flugnummer, Flughäfen, Buchungsreferenz, Passagiere), Störungsdetails mit geplanten/tatsächlichen Zeiten und von der Airline genannten Gründen, Ausgleichszahlung nach Art. 7 VO (EG) 261/2004, Gepäckschäden nach dem Montrealer Übereinkommen, Ticketerstattung, Gesamtforderung, Fristen und Verjährung. Das Formular berechnet die EU-261-Pauschale aus Distanz/Streckentyp und Passagierzahl sowie die außergerichtlichen RA-Gebühren (1,3 Geschäftsgebühr, Erhöhung Nr. 1008, Auslagen, USt.).

**Felder:** EU261_PAUSCHALE/EU261_GESAMT und alle RA_*-Felder sind Berechnungsergebnisse des Formulars; NOTIZEN ist ausdrücklich intern und soll nicht in Dokumenten erscheinen. Mehrere Passagiere werden über ANZAHL_PASSAGIERE und WEITERE_PASSAGIERE abgebildet.

**Typische Dokumente:** Anspruchsschreiben an die Fluggesellschaft auf Ausgleichszahlung nach Art. 7 VO 261/2004; Zahlungsaufforderung mit Fristsetzung inkl. Erstattung der Rechtsanwaltskosten; Schadensanzeige / Geltendmachung von Gepäckschäden nach Art. 17, 22, 31 MÜ; Antrag auf Ticketerstattung nach Art. 8 VO 261/2004; Klage gegen das Luftfahrtunternehmen auf Ausgleichszahlung; Schlichtungsantrag (söp / Schlichtungsstelle Luftverkehr)

**Erkennungsmerkmale im Beispieldokument:** Fluggastrechte, VO (EG) Nr. 261/2004, Ausgleichszahlung, Annullierung, Flugverspätung, Nichtbeförderung, Denied Boarding, außergewöhnliche Umstände, Art. 5 Abs. 3, Flugnummer, Buchungsnummer, PNR, Abflughafen, Zielflughafen, Montrealer Übereinkommen, Großkreisentfernung, Luftfahrtunternehmen

**Feldgruppen (52 Felder):** 1. Flugdaten (10), 2. Art der Störung (11), 3. EU-VO 261/2004 – Ausgleichszahlung (6), 4. Montrealer Übereinkommen – Gepäck (6), 5. Ticketerstattung (3), 6. Gesamtforderung & Fristen (5), 7. Belehrung & Voraussetzungen RA-Kosten (3), 8. Rechtsanwaltsgebühren (RVG) (8)

Beispiele: `{{FLUG_AIRLINE}}` (Name der Airline), `{{FLUG_FLUGNR}}` (Flugnummer (z.B. LH1234)), `{{FLUG_FLUGDATUM}}` (Flugdatum (TT.MM.JJJJ)), `{{FLUG_ABFLUGHAFEN}}` (Abflughafen (Name und IATA-Code, z.B. Frankfurt FRA))

## gew. Schutzrecht – `GSR` (gewschutzrecht01)

**Rechtsgebiet:** Gewerblicher Rechtsschutz (Patent-, Marken-, Gebrauchsmuster-, Designrecht)

Verwaltung einzelner gewerblicher Schutzrechte (Patent, Marke, Gebrauchsmuster, Design, ergänzendes Schutzzertifikat/SPC) in Anmelde- und Amtsverfahren. Erfasst werden Schutzrechtsart, Land (WIPO-Code), amtliches Aktenzeichen, Anmeldetag und -art (Erst-/Nachanmeldung, Abzweigung) mit Stammanmeldung, Titel, Anmelder, Priorität (Land, Aktenzeichen, Tag), Veröffentlichungs- und Erteilungsdaten, Schutzrechtsnummer, Klassen, art-spezifische Angaben (Anspruchszahl, Prüfungsantrag, benannte Länder, Markenart, IR-Basismarke, Anzahl Designs), Verfahrensart (Anmeldung, Einspruch/Widerspruch, Erinnerung, Beschwerde), maximale Schutzdauer und Aktenstatus.

**Felder:** Das amtliche Aktenzeichen (AMTLAZ) ist vom Kanzlei-Aktenzeichen zu unterscheiden; die GM_STAMMANM_*-Felder gelten nur für eine Gebrauchsmuster-Abzweigung, STAMMANM_* für Nachanmeldungen. TITELEN und KORRESPONDENZSPRACHE sind relevant für englischsprachige Schreiben; GRAFIKBASE64 enthält ein Bild (z.B. Markenabbildung) und ist kein Textplatzhalter.

**Typische Dokumente:** Anmeldung bzw. Begleitschreiben an DPMA, EPA, EUIPO oder WIPO; Prüfungsantrag und Erwiderung auf Prüfungsbescheide; Widerspruch/Einspruch bzw. Stellungnahme im Widerspruchsverfahren; Beschwerde oder Erinnerung gegen Amtsentscheidungen; Mandanteninformation über Erteilung/Eintragung, Fristen und Verlängerungsgebühren; Schreiben an ausländische Korrespondenzanwälte (ggf. englisch)

**Erkennungsmerkmale im Beispieldokument:** DPMA, EPA, EUIPO, WIPO, Patentanmeldung, Markenanmeldung, Gebrauchsmuster, eingetragenes Design, Prioritätstag, Anmeldetag, Veröffentlichungsnummer, Nizza-Klassen, Wortmarke, Wort-/Bildmarke, IR-Marke, Abzweigung, Prüfungsantrag, Widerspruchsverfahren

**Feldgruppen (41 Felder):** ohne Gruppe (41)

Beispiele: `{{GSR_SCHUTZRECHTSART}}` (Schutzrechtsart), `{{GSR_LAND}}` (Land (WIPO-Code)), `{{GSR_AMTLAZ}}` (Amtliches Aktenzeichen), `{{GSR_EXTLINK}}` (externer Link)

## GWG/PEP-Prüfung – `GWG` (gwgpep01)

**Rechtsgebiet:** Geldwäscheprävention / Berufsrecht (GwG-Compliance)

Dokumentation der Sorgfaltspflichten nach dem Geldwäschegesetz bei Begründung eines Mandats oder einer Transaktion. Erfasst werden die Identifizierung des Vertragspartners (natürliche Person mit Ausweisdaten oder juristische Person mit Registerdaten und Vertretungsorgan), die Abklärung des wirtschaftlich Berechtigten (Gesellschaften, Stiftungen), Zweck und Hintergrund der Geschäftsbeziehung, die PEP-Prüfung mit Risikobewertung und Vermögensherkunft sowie der Grund der Aufzeichnung.

**Felder:** Fast alle Felder sind Ja/Nein-Ankreuzfelder; Präfixe im Feldnamen trennen die Abschnitte: NP = natürliche Person, JP = juristische Person, WB = wirtschaftlich Berechtigter, GB = Geschäftsbeziehung, PEP = politisch exponierte Person, GRD = Grund der Aufzeichnung.

**Typische Dokumente:** GwG-Aufzeichnungsbogen / Identifizierungsprotokoll; Dokumentation wirtschaftlich Berechtigter; PEP-Prüfvermerk mit Risikobewertung; Anforderung von Ausweis- oder Registerunterlagen beim Mandanten; Selbstauskunft des Mandanten zum wirtschaftlich Berechtigten

**Erkennungsmerkmale im Beispieldokument:** Geldwäschegesetz, § 7 GwG, § 10 GwG, § 11 GwG, wirtschaftlich Berechtigter, politisch exponierte Person, Identifizierung, zuverlässiger Dritter, Ausweisnummer, ausstellende Behörde, Registerauszug, Transparenzregister, Terrorismusfinanzierung, Herkunft der Vermögenswerte, mehr als 25 %, Gelegenheitskunde, 15.000 Euro

**Feldgruppen (86 Felder):** ohne Gruppe (4), Art des Vertragspartners (2), a) natürliche Person (3), Identifizierung (18), Vorlage eines gültigen amtlichen Ausweises (7), b) juristische Person oder Personengesellschaft (1), Vertretungsorgan ist selbst eine juristische Person (5), Der Vertragspartner ist eine natürliche Person (8), Wirtschaftlich Berechtigte bei Gesellschaften (5), Wirtschaftlich Berechtigte bei rechtsfähigen Stiftungen und vergleichbaren Rechtsformen (6), Feststellung durch einen nach § 7 GwG zuverlässigen Dritten (2), a) Allgemeine Informationen (1), b) Hintergrund der Geschäftsbeziehung (nicht erforderlich bei Gelegenheitskunden) (5), Ergebnis des angemessenen risikoorientierten Verfahrens (2), Angaben zur politisch exponierten Person (12), Grund der Aufzeichnung (5)

Beispiele: `{{GWG_STELLE}}` (Name und Anschrift der aufzeichnenden Stelle), `{{GWG_PRUEFUNGDURCHGEFUEHRT}}` (Prüfung durchgeführt), `{{GWG_BEARBEITER}}` (Bearbeiter/in), `{{GWG_ERFDATUM}}` (Datum der Aufzeichnung)

## Inkasso: Forderung – `IF` (inkasso03)

**Rechtsgebiet:** Forderungsmanagement / Inkasso

Erfassungsbogen (Mandantenfragebogen) für eine offene Forderung bei Mandatsannahme. Erfasst werden die Rolle des Mandanten (Unternehmer/Privatperson gegenüber Unternehmer/Privatperson, B2B/B2C), Forderungsbetrag und bisheriger Stand (selbst geltend gemacht, Mahnverfahren, Gerichtsverfahren), Fälligkeit, Mahnung, Teilzahlungen, Angaben zu Vertrag und Leistung (schriftlicher Vertrag, Nachweise, Vorkasse, gerügte Mängel) sowie Gläubigerdetails wie Rechtsschutzversicherung und fehlende Unterlagen. Keine Berechnungen.

**Felder:** Überwiegend Auswahlfelder (ja/nein, Status) für die Mandatsaufnahme; die RSV-Felder (G_RSV_*) betreffen die Rechtsschutzversicherung des Mandanten/Gläubigers, nicht des Schuldners.

**Typische Dokumente:** Aufforderungsschreiben an den Schuldner; Deckungsanfrage an die Rechtsschutzversicherung des Gläubigers; Anforderung fehlender Unterlagen beim Mandanten; Mahnbescheidsantrag bzw. Zahlungsklage; Ersteinschätzung der Erfolgsaussichten an den Mandanten

**Erkennungsmerkmale im Beispieldokument:** offene Forderung, Forderungsbetrag, Teilzahlung, Mängelrüge, Vorkasse, Leistung erbracht, Deckungsanfrage, Rechtsschutzversicherung, Schadensnummer, Mahnverfahren, Zahlungsaufforderung

**Feldgruppen (21 Felder):** Forderung (10), Vertrag / Leistung (6), Details zum / vom Gläubiger (5)

Beispiele: `{{IF_ROLLE}}` (Rolle des Mandanten), `{{IF_BETRAG}}` (Forderungsbetrag), `{{IF_STAND}}` (Stand der Forderung), `{{IF_ERLAEUTERUNG}}` (Erläuterung zum Stand der Forderung)

## Inkasso – `INKASSO` (inkasso02)

**Rechtsgebiet:** Forderungsmanagement / Inkasso

Außergerichtliche und gerichtliche Beitreibung einer Geldforderung des Mandanten (Gläubiger). Erfasst werden die Anspruchsgrundlage nach dem Katalog des gerichtlichen Mahnverfahrens (Vertragsart), Vertragsdatum, Rechnungsnummer, Fälligkeit und Rechnungsbetrag, Daten der vorgerichtlichen Mahnung, die RVG-Gebühr, Verzugszinsen nach § 288 BGB (5 bzw. 9 Prozentpunkte über Basiszins) mit Gesamtbetrag sowie die Fälligkeit des anwaltlichen Aufforderungsschreibens und geplante nächste Schritte (Mahnverfahren, Klage, Zwangsvollstreckung, Bonitätsauskunft).

**Felder:** Der Mandant ist Gläubiger. ZINSSATZ unterscheidet 5 % (Verbraucher) bzw. 9 % über Basiszins (Geschäftsverkehr, § 288 Abs. 2 BGB); VERZUGSZINSEN, GESAMTBETRAG und RVG_GEBUEHR sind berechnet. Überschneidung mit inkasso03 (IF) möglich: inkasso02 enthält Beträge/Zinsen/Mahndaten, inkasso03 eher den Erfassungsbogen zum Forderungsstand.

**Typische Dokumente:** Anwaltliches Aufforderungsschreiben / Zahlungsaufforderung an den Schuldner; Mahnung mit Verzugszinsberechnung; Antrag auf Erlass eines Mahnbescheids; Zahlungsklage (Erkenntnisverfahren); Zwangsvollstreckungsauftrag; Anfrage Bonitätsauskunft

**Erkennungsmerkmale im Beispieldokument:** Rechnungsnummer, Rechnungsbetrag, Zahlungsverzug, Verzugszinsen, § 288 BGB, § 286 BGB, Basiszinssatz, Mahnbescheid, Zahlungsfrist, Inkasso, Zwangsvollstreckung, Hauptforderung

**Feldgruppen (18 Felder):** Vertragsart (1), Basisdaten Vertrag (4), Basisdaten Mahnung (4), RVG-Berechnung (1), Verzugszinsen (3), Fälligkeit des anwaltlichen Aufforderungsschreibens (1), Einleiten von (4)

Beispiele: `{{INKASSO_VERTRAG}}` (Art des Vertrages), `{{INKASSO_VERTRAG_DATUM}}` (Vertragsschluss am), `{{INKASSO_VERTRAG_FAELLIG}}` (Fälligkeit), `{{INKASSO_VERTRAG_RN}}` (Rechnungsnummer)

## Arbeitsrecht: Kündigungsschutz – `KSCHUTZ` (arbeitsrecht02)

**Rechtsgebiet:** Arbeitsrecht

Mandate rund um eine Kündigung des Arbeitsverhältnisses, wahlweise auf Arbeitnehmer- oder Arbeitgeberseite. Erfasst werden Arbeitsvertrag (Beginn, Befristung, Probezeit, Kündigungsfrist, Tätigkeit, Bruttoeinkommen, Tarif- und Karenzklauseln), Sozialdaten und Sonderkündigungsschutz (Schwerbehinderung, Schwangerschaft, Elternzeit, Betriebsrat, Datenschutzbeauftragter), die Kündigung selbst (Datum, Zugang, Art, Grund, Beendigungsdatum, Klagefrist) sowie Angaben zur Fallbearbeitung. Aus Bruttoeinkommen und Betriebszugehörigkeit wird eine Regelabfindung mit Zu-/Abschlägen ermittelt, aus dem Zugang die Drei-Wochen-Frist für die Kündigungsschutzklage.

**Felder:** Felder beziehen sich auf den Mandanten; ob dieser Arbeitnehmer oder Arbeitgeber ist, steht in ANODERAG. Die DOK_*-Felder sind Textbausteine/Schalter für Schriftsätze, FRISTKGSCHKBIS und die Abfindungswerte werden im Formular berechnet.

**Typische Dokumente:** Kündigungsschutzklage; Antrag auf nachträgliche Zulassung der Klage (§ 5 KSchG); Außergerichtliches Schreiben an den Arbeitgeber / Abfindungsangebot; Entwurf eines Kündigungsschreibens (Arbeitgebermandat); Mandanteninformation zu Sperrfrist und Aufhebungsvertrag; Antrag auf Prozesskostenhilfe

**Erkennungsmerkmale im Beispieldokument:** Kündigungsschutzklage, § 4 KSchG, § 1 KSchG, Kündigungsschutzgesetz, Zugang der Kündigung, ordentliche Kündigung, außerordentliche Kündigung, fristlose Kündigung, hilfsweise ordentlich, Kündigungsfrist, Betriebszugehörigkeit, Abfindung, Sonderkündigungsschutz, Anhörung des Betriebsrats, § 102 BetrVG, Weiterbeschäftigungsanspruch, Sperrfrist, Aufhebungsvertrag, Wartezeit

**Feldgruppen (69 Felder):** Arbeitsvertrag / Arbeitsverhältnis (19), Besonderheiten (1), Weiteres zur Person (14), Kündigung (19), Einschätzung (1), Fallbearbeitung (15)

Beispiele: `{{KSCHUTZ_AVVORHANDEN}}` (Arbeitsvertrag vorhanden?), `{{KSCHUTZ_AVBEFRISTUNG}}` (Befristung), `{{KSCHUTZ_BEFRISTUNGAV}}` (Bis wann ist der Arbeitsvertrag befristet?), `{{KSCHUTZ_PROBEZEITAV}}` (Probezeit)

## Mietrechtssachen – `MIETE` (miete01)

**Rechtsgebiet:** Mietrecht

Mietrechtssachen auf Mieter- oder Vermieterseite. Erfasst werden das Mietobjekt (Anschrift, Stockwerk, Lage, Fläche, Zimmerzahl), Mietvertragsdaten (Vertragsdatum, Ende, Nettomiete, Nebenkosten, Gesamtmiete, Jahresmietwert, Kündigungsfrist), die Mietsicherheit (Kautionsart, Rechtsgrundlage, Betrag, Kautionskonto) sowie Datum und Grund einer Kündigung.

**Felder:** Das Formular sagt nicht, ob der Mandant Mieter oder Vermieter ist; Parteirollen kommen aus den Aktenbeteiligten. VJAHRMIETWERT dient typischerweise der Streitwertangabe (z.B. § 41 GKG).

**Typische Dokumente:** Kündigung des Mietverhältnisses bzw. Zurückweisung einer Kündigung; Räumungsklage; Aufforderung zur Rückzahlung bzw. Abrechnung der Mietkaution; Mieterhöhungsverlangen oder Widerspruch dagegen; Zahlungsaufforderung wegen Mietrückständen; Widerspruch gegen die Kündigung (§ 574 BGB)

**Erkennungsmerkmale im Beispieldokument:** Mietvertrag, Mietverhältnis, Mietobjekt, Nettokaltmiete, Nebenkosten, Betriebskosten, Mietkaution, Mietsicherheit, § 551 BGB, Kündigungsfrist, § 573 BGB, § 543 BGB, Eigenbedarf, Räumung, Wohnfläche, Jahresmietwert

**Feldgruppen (20 Felder):** Objekt (5), Mietvertrag (7), Kaution (6), Kündigung (2)

Beispiele: `{{MIETE_OBJANSCHRIFT}}` (Anschrift), `{{MIETE_OBJSTOCKWERK}}` (Stockwerk), `{{MIETE_OBJLAGE}}` (Lage), `{{MIETE_OBJFLAECHE}}` (Fläche (qm))

## Notariat: Kaufvertrag – `NOTKV` (notariat01)

**Rechtsgebiet:** Notariat (Immobilienkaufvertrag)

Vorbereitung und Abwicklung notarieller Grundstücks- und Immobilienkaufverträge. Erfasst werden UVZ-Nummer, Kaufpreis, bis zu drei Verkäufer und drei Käufer mit Merkmalen wie Ehepartner, persönlich bekannt, Vertretung, Verbraucher und steuerliche Identifikationsnummer, außerdem Grundbuchdaten (Amtsgericht, Blatt, Gemarkung, bis zu fünf Flur/Flurstück-Einträge mit Größe), mitverkauftes Mobiliar, Grundschuld und Maklerklausel. Hinzu kommen der Entwurfs- und Beurkundungsstatus sowie der Vollzug: Veräußerungsanzeige, Negativzeugnis, Löschungsbewilligung, Auflassungsvormerkung, Auflassung, Unbedenklichkeitsbescheinigung und Kaufpreiszahlung. Für die Vollzugsschreiben kann das Form konfigurierte Vorlagen erzeugen.

**Felder:** Die Beteiligten sind fest nummeriert: V1–V3 = Verkäufer, K1–K3 = Käufer (z.B. NOTKV_V1_IDNR). Der Grundbesitz steht in GBFLUR…GBFLUR5 bzw. GBFLURSTCK…GBFLURSTCK5, das erste Flurstück hat keine Ziffer im Namen; die DATUM_*_GESENDET-Felder dokumentieren den Versand der Vollzugsschreiben.

**Typische Dokumente:** Grundstückskaufvertrag (Entwurf / Urkunde); Veräußerungsanzeige an das Finanzamt (Grunderwerbsteuer); Antrag auf Negativzeugnis (Vorkaufsrecht der Gemeinde); Antrag auf Eintragung der Auflassungsvormerkung beim Grundbuchamt; Anforderung / Vorlage der Löschungsbewilligung; Antrag auf Eigentumsumschreibung (Auflassung)

**Erkennungsmerkmale im Beispieldokument:** Grundbuch von, Gemarkung, Flurstück, Auflassungsvormerkung, Auflassung, Veräußerungsanzeige, Negativzeugnis, Vorkaufsrecht, Löschungsbewilligung, Unbedenklichkeitsbescheinigung, Grunderwerbsteuer, Maklerklausel, UVZ-Nr., Beurkundung

**Feldgruppen (149 Felder):** ohne Gruppe (82), Grundbuch Abteilung 2 (22), Grundbuch Abteilung 3 (33), Abwicklung (12)

Beispiele: `{{NOTKV_UVZNR}}` (UVZ-Nummer), `{{NOTKV_KAUFPREIS}}` (Kaufpreis), `{{NOTKV_SCHENKUNG}}` (Schenkung ja/nein), `{{NOTKV_V1_EHEPARTNER}}` (Verkäufer 1 Ehepartner ja/nein)

## Notariat: UVZ – `NOTUVZ` (notariat02)

**Rechtsgebiet:** Notariat (Urkundenverzeichnis)

Erfassung eines Amtsgeschäfts für das elektronische Urkundenverzeichnis (UVZ) des Notars, unabhängig vom Urkundstyp. Erfasst werden UVZ-Nummer mit Kennzeichen, Operationstyp, Datum und Ort des Amtsgeschäfts, Urkundsperson und Vertreter sowie Geschäftsgegenstand aus dem amtlichen Katalog und Urkundenart. Hinzu kommen Merkmale wie verwahrter Erbvertrag, Videokommunikation und Vollzugsentwurf, bis zu zehn Beteiligte (natürliche Person oder Organisation, Rolle) und die Typen von Haupt- und Begleitdokumenten. Die Daten lassen sich als ZIP-Datei für den Import ins Urkundenverzeichnis exportieren.

**Felder:** Anders als notariat01 (nur Immobilienkaufverträge) deckt notariat02 alle Urkundsgeschäfte ab und enthält keine Kaufvertragsdaten wie Kaufpreis oder Grundbuch. Die Beteiligtenfelder gibt es je Beteiligtem 1–10 (z.B. NOTUVZ_BET1_NP_NAME, _NP_VORNAME, _NP_GEBDATUM, _O_NAME, _ROLLE).

**Typische Dokumente:** Urkundeneingang / Urkundsmantel mit UVZ-Nummer; Beglaubigungsvermerk (Unterschriftsbeglaubigung); Vermerk nach § 44a / § 44b BeurkG; Anschreiben zur Übersendung beglaubigter Abschriften; Kostenrechnung des Notars mit UVZ-Nummer

**Erkennungsmerkmale im Beispieldokument:** Urkundenverzeichnis, UVZ-Nr., Urkundsperson, Amtsgeschäft, Beglaubigung, Unterschriftsbeglaubigung, Urschrift, beglaubigte Abschrift, elektronische Fassung, § 44a BeurkG, BeurkG, Videokommunikation, Vollzugsentwurf, Verfügung von Todes wegen, Vorsorgevollmacht, Erbscheinsantrag, Registeranmeldung, Notarvertreter

**Feldgruppen (170 Felder):** UVZ-Nummer (2), Aktion im Urkundenverzeichnis (8), Geschäftsgegenstand (7), Beteiligte(r) 1 (15), Beteiligte(r) 2 (15), Beteiligte(r) 3 (15), Beteiligte(r) 4 (15), Beteiligte(r) 5 (15), Beteiligte(r) 6 (15), Beteiligte(r) 7 (15), Beteiligte(r) 8 (15), Beteiligte(r) 9 (15), Beteiligte(r) 10 (15), ohne Gruppe (1), Dokumente (2)

Beispiele: `{{NOTUVZ_UVZNR}}` (UVZ-Nummer), `{{NOTUVZ_UVZKZ}}` (Kennzeichen), `{{NOTUVZ_OPTYP}}` (Operationstyp), `{{NOTUVZ_DTGESCHAEFT}}` (Datum des Amtsgeschäfts)

## psych. Gutachten – `RPSY` (rechtspsy01)

**Rechtsgebiet:** Familienrecht (rechtspsychologische Sachverständigengutachten)

Bearbeitungs- und Workflow-Bogen eines Sachverständigenbüros für familiengerichtliche psychologische Gutachten, nicht für Anwaltskanzleien. Erfasst werden Frist und Fristverlängerungen, Auftraggeber, Vorgaben zum Gutachten (Anzahl Ausfertigungen, digital/gedruckt, Wiedergabe von Akteninhalt und Beweisbeschluss) und eine Checkliste der Arbeitsschritte mit Status, Datum und Anmerkung (Auftragseingang, Beweisbeschluss, Aktenanalyse, Ladungen von Kindesmutter und Kindesvater, Testauswertungen, Befund, Rechnung, Versand). Hinzu kommen Fragestellung (Erziehungsfähigkeit, Umgang, elterliche Sorge, Adoption, Rückführung), Antragsteller (KM, KV, JA, AG), Kommunikationslogbuch, Schweigepflichtentbindungen und ein Untersuchungsplan mit psychologischen Testverfahren für bis zu fünf Kinder und beide Elternteile.

**Felder:** Die Arbeitsschritte sind nummeriert und haben je ein Feld für Status, Datum und Anmerkung (z.B. RPSY_090DATUM = Termine/Ladungen Kindesmutter, RPSY_091DATUM = Kindesvater). Der Untersuchungsplan nutzt UPK1–UPK5 für Kind 1–5 sowie UPMUTTER/UPVATER mit den Kürzeln der Testverfahren (EBF-KJ, CBCL, EBI usw.).

**Typische Dokumente:** Eingangsbestätigung des Gutachtenauftrags an das Familiengericht; Benachrichtigung der Verfahrensbeteiligten / Verfahrensbeistand; Ladung von Kindesmutter / Kindesvater zum Untersuchungstermin; Befundanforderung / Schweigepflichtentbindung; Antrag auf Fristverlängerung beim Gericht; Rechnung nach JVEG / Begleitschreiben zum Gutachten

**Erkennungsmerkmale im Beispieldokument:** Sachverständigengutachten, familienpsychologisches Gutachten, Beweisbeschluss, Erziehungsfähigkeit, elterliche Sorge, Kindeswohl, Kindesmutter, Kindesvater, Verfahrensbeistand, Jugendamt, Anknüpfungstatsachen, Untersuchungstermin, Exploration, Schweigepflichtentbindung, JVEG, lösungsorientiert, CBCL

**Feldgruppen (224 Felder):** ohne Gruppe (224)

Beispiele: `{{RPSY_FRIST}}` (Frist), `{{RPSY_FRISTVERLAENGERUNGEN}}` (Fristverlängerungen), `{{RPSY_KEINEAKTENDARST}}` (KEINE Darstellung des Akteninhaltes im Gutachten), `{{RPSY_KEINBEWEISBESCH}}` (KEINE Wiedergabe des Beweisbeschlusses im Gutachten)

## SCHUFA-Auskunft – `SCHUFA` (schufa01)

**Rechtsgebiet:** Datenschutzrecht / Bonitäts- und Auskunfteirecht (SCHUFA)

Erfassung und Auswertung einer SCHUFA-Datenkopie nach Art. 15 DS-GVO, typischerweise zur Prüfung und Bereinigung unzutreffender oder veralteter Negativeinträge. Erfasst werden Auskunftsdaten (Datum, Referenz- und Datensatznummer), gespeicherte Personendaten und Adressen, eine Übersicht (Anzahl Verträge, offene Zahlungsstörungen und deren Summe), tabellarisch Verträge/Konten, Zahlungsstörungen (Gläubiger, Einmelder, Betrag, tituliert/erledigt), Anfragen und übermittelte Scores, Einträge im Schuldnerverzeichnis und Insolvenz sowie eine Bewertung der unzutreffenden Einträge.

**Felder:** Verträge, Zahlungsstörungen, Anfragen und Scores sind nummerierte Tabellenzeilen (z.B. SCHUFA_VTR1_PARTNER, SCHUFA_ZST1_GLAEUBIGER/_BETRAG/_ERLEDIGT, SCHUFA_ANF1_ANFRAGENDER, SCHUFA_SCORE1_WERT); die UEB_*-Übersichtswerte werden aus den Tabellen berechnet. Die Personendaten sind die bei der SCHUFA gespeicherten Daten des Mandanten, nicht die Kontaktdaten aus der Akte.

**Typische Dokumente:** Antrag auf Löschung bzw. Berichtigung von Einträgen an die SCHUFA (Art. 16, 17 DS-GVO); Widerspruch gegen die Datenverarbeitung (Art. 21 DS-GVO); Aufforderung an den einmeldenden Gläubiger zum Widerruf der Meldung; Klage auf Löschung und Schadensersatz (Art. 82 DS-GVO); Beschwerde bei der Datenschutzaufsichtsbehörde; Mandanteninformation zur Auswertung der SCHUFA-Auskunft

**Erkennungsmerkmale im Beispieldokument:** SCHUFA, Datenkopie, Art. 15 DS-GVO, Negativeintrag, Zahlungsstörung, Basisscore, Scorewert, Einmelder, Abwicklungskonto, Schuldnerverzeichnis, Restschuldbefreiung, Art. 17 DS-GVO, Art. 6 Abs. 1 lit. f DS-GVO, Speicherfrist, Auskunftei, FraudPreCheck, Wirtschaftsauskunftei

**Feldgruppen (168 Felder):** Datenkopie nach Art. 15 DS-GVO (3), Gespeicherte Personendaten (12), Übersicht (6), Vertrag / Konto (41), Zahlungsstörung / Abwicklungskonto (26), Schuldnerverzeichnis (4), Insolvenz (33), Übermittelter Score (37), Score zur eigenen Information (2), FraudPreCheck / Adressdaten (2), Bewertung (2)

Beispiele: `{{SCHUFA_REFNR}}` (Referenznummer der Auskunft), `{{SCHUFA_DATENSATZNR}}` (SCHUFA-Datensatznummer), `{{SCHUFA_NACHNAME}}` (Nachname), `{{SCHUFA_VORNAME}}` (Vorname)

## Strafrecht – `STRFRCHT` (strafrecht01)

**Rechtsgebiet:** Strafrecht (Verteidigung / Nebenklage)

Umfassende Erfassung eines Strafverfahrens aus Sicht der Verteidigung oder eines geschädigten Mandanten, vom Ermittlungsverfahren bis zur Vollstreckung. Erfasst werden Verfahrensstatus, ermittelnde Behörde, ursprüngliche und verbundene Aktenzeichen, Pflichtverteidigung, Akteneinsicht und Tatvorwurf (Tatdatum, -ort, -zeit, Paragraphen, Beweismittel). Weitere Datengruppen sind Besonderheiten (Jugendlicher, Ausländer mit Aufenthaltsstatus, Bewährung, Vorladung, Aussagebereitschaft, BZR), vorläufige Festnahme, ED-Maßnahmen, Durchsuchung, DNA, Untersuchungshaft mit Haftbefehl und Haftgrund sowie sichergestellte Gegenstände mit Wertsumme. Hinzu kommen Verletzungen und Schäden des Mandanten als Opfer, Anklage/Strafbefehl, Hauptverhandlungstermine, Urteil, Strafmaß (Tagessätze, Freiheitsstrafe, Bewährung, Fahrerlaubnisentziehung, Einziehung) und Rechtsmittel.

**Felder:** Ja/Nein-Fragen sind teils als getrennte Feldpaare angelegt (z.B. STRFRCHT_AUSSJA/AUSSNEIN für die Aussagebereitschaft). Ob der Mandant Beschuldigter oder Geschädigter ist, steht in BESCHMANDNT bzw. GESCHMANDNT; SUMMEGGST ist ein berechnetes Summenfeld.

**Typische Dokumente:** Verteidigungsanzeige mit Antrag auf Akteneinsicht; Antrag auf Beiordnung als Pflichtverteidiger; Haftbeschwerde / Antrag auf Haftprüfung; Einspruch gegen Strafbefehl; Berufungs- oder Revisionseinlegung und -begründung; Beschwerde gegen Durchsuchungsbeschluss / ED-Behandlung

**Erkennungsmerkmale im Beispieldokument:** Ermittlungsverfahren, Beschuldigter, Staatsanwaltschaft, Tatvorwurf, Akteneinsicht, Pflichtverteidiger, Strafbefehl, Anklageschrift, Hauptverhandlung, Haftbefehl, Untersuchungshaft, Fluchtgefahr, § 81b StPO, Durchsuchungsbeschluss, Tagessätze, Bewährung, Entziehung der Fahrerlaubnis

**Feldgruppen (144 Felder):** Status (37), Besonderheiten (12), Vorl. Festnahme (4), Maßnahmen (21), U-Haft (8), Gegenstände (40), Urteil (7), Strafmaß (15)

Beispiele: `{{STRFRCHT_ERMITTVERF}}` (Ermittlungsverfahren), `{{STRFRCHT_STRAFVERF}}` (Strafverfahren), `{{STRFRCHT_STRAFVOLLZ}}` (Strafvollzug), `{{STRFRCHT_SONST}}` (Sonstiges)

## Arbeitsrecht: Teilzeit in Elternzeit – `TZEZ` (arbeitsrecht05)

**Rechtsgebiet:** Arbeitsrecht (Teilzeit in Elternzeit)

Mandate zur Durchsetzung eines Anspruchs auf Teilzeitarbeit während der Elternzeit, typischerweise nach Ablehnung durch den Arbeitgeber. Erfasst werden umfangreiche Arbeitsvertragsdaten (Befristung inkl. WissZeitVG/ÄArbVtrG, Wochenstunden, Ausschlussfristen, Tarifvertrag, Vergütungsbestandteile, Dienstwagen, Betriebsgröße > 15 Beschäftigte), persönliche Daten, Mutterschutz/Beschäftigungsverbot, der Elternzeitantrag sowie Antrag, Verteilung und Ablehnung der Teilzeit (Datum, Form, Zugang).

**Felder:** Abgrenzung zu arbeitsrecht03: Kern ist hier der Teilzeitantrag und dessen Ablehnung (ET*-Felder), nicht die Berechnung der Elternzeiträume. Elternzeitfelder (EZ*) beziehen sich teils auf Kind 1 (Mutterschutz) und Kind 2 (Elternzeit).

**Typische Dokumente:** Antrag auf Teilzeit während der Elternzeit (§ 15 Abs. 7 BEEG); Schreiben an Arbeitgeber wegen fehlender/verspäteter Ablehnung (Zustimmungsfiktion); Klage auf Zustimmung zur Verringerung der Arbeitszeit; Antrag auf einstweilige Verfügung auf Teilzeitbeschäftigung; Geltendmachung zur Wahrung der Ausschlussfrist

**Erkennungsmerkmale im Beispieldokument:** Teilzeit in Elternzeit, Teilzeit während der Elternzeit, § 15 Abs. 7 BEEG, § 15 Abs. 5 BEEG, Verringerung der Arbeitszeit, Elternteilzeit, Ablehnung des Teilzeitantrags, dringende betriebliche Gründe, Zustimmungsfiktion, Verteilung der Arbeitszeit, Wochenstunden, mehr als 15 Arbeitnehmer, Beschäftigungsverbot, Ausschlussfrist, WissZeitVG, Zugang des Antrags

**Feldgruppen (56 Felder):** ohne Gruppe (56)

Beispiele: `{{TZEZ_AVUNTERSCHRIFT}}` (Datum Unterschrift Arbeitsvertrag), `{{TZEZ_AVBEGINN}}` (Datum Beginn Arbeitsverhältnis), `{{TZEZ_AVBEFRISTUNG}}` (Arbeitsvertrag befristet oder unbefristet), `{{TZEZ_AVBEFRISTETBIS}}` (Wenn befristet bis wann)

## Untätigkeitsklage SGG – `UK` (sgguk)

**Rechtsgebiet:** Sozialrecht (Sozialgerichtsverfahren)

Generator für eine Untätigkeitsklage nach § 88 SGG, wenn die Behörde über einen Widerspruch nicht in angemessener Frist entschieden hat. Erfasst werden Titel und Datum des angefochtenen Bescheids, Datum, Übersendungsweg und Sendenachweis des Widerspruchs, ob und wann der Eingang bestätigt wurde, sowie ob Prozesskostenhilfe beantragt wird. Daraus erzeugt das Form einen Musterschriftsatz mit Klageantrag, Begründung und gegebenenfalls PKH-Antrag.

**Felder:** Der erzeugte Musterschriftsatz wird nur in der Oberfläche angezeigt und ist kein Platzhalter. Ja/Nein-Optionen sind als Paare angelegt (UK_BESTAETIGUNG-JA/-NEIN, UK_PKH-JA/-NEIN); die Feldnamen enthalten Bindestriche (z.B. UK_WS-DATUM).

**Typische Dokumente:** Untätigkeitsklage zum Sozialgericht nach § 88 SGG; Antrag auf Bewilligung von Prozesskostenhilfe; Sachstandsanfrage / Erinnerung an die Behörde wegen ausstehendem Widerspruchsbescheid; Begleitschreiben an den Mandanten zur erhobenen Untätigkeitsklage

**Erkennungsmerkmale im Beispieldokument:** Untätigkeitsklage, § 88 SGG, Sozialgericht, Widerspruchsbescheid, über den Widerspruch, nicht entschieden, angemessene Frist, Widerspruch vom, Bescheid vom, Eingangsbestätigung, Prozesskostenhilfe, Beklagte zu verpflichten, Jobcenter, Sendebericht

**Feldgruppen (10 Felder):** ohne Gruppe (10)

Beispiele: `{{UK_BESCHEID-TITEL}}` (Titel des Bescheids), `{{UK_BESCHEID-DATUM}}` (Datum des Bescheids), `{{UK_WS-DATUM}}` (Datum des Widerspruchs), `{{UK_SENDE-DATUM}}` (Datum des Sendenachweises)

## UKlaG Beanstandung – `UKBEA` (qewvuklag01)

**Rechtsgebiet:** Verbraucherschutz / Wettbewerbsrecht (Verbandsklage nach UKlaG/UWG)

Erfassung einer einzelnen Beanstandung, d.h. eines konkreten Wettbewerbs- oder Verbraucherrechtsverstoßes eines Unternehmens, durch einen klagebefugten Verband. Erfasst werden Kurzbenennung, Datum und Umstände, der beanstandete Text bzw. ein Bild (z.B. Screenshot einer Werbeaussage), Thema, verletztes Gesetz und Norm (Katalog u.a. HWG, HCVO, LMIV, PAngV, UWG, DSGVO, BiozidV), die Fehlertypologie sowie Unterlassungs-Obersatz und -Nachsatz zur Formulierung des Unterlassungsantrags. Hinzu kommen Beweis, Kontext/Subsumtion und der Bearbeitungsstatus (offen, ausgeräumt, aufgegeben). Pro Akte sind meist mehrere Instanzen dieses Forms angelegt, eine je Beanstandung.

**Felder:** Abgrenzung: UKBEA beschreibt eine einzelne beanstandete Aussage samt Unterlassungsformulierung (UOBERSATZ/UNACHSATZ); Verfahrensdaten (UVE, Vertragsstrafe, Gerichte) stehen in UKSC (qewvuklag02), Dokumentanhänge in UKDOK (qewvuklag03). BILDBASE64 enthält Binärdaten und ist für Textplatzhalter ungeeignet.

**Typische Dokumente:** Abmahnung mit Aufforderung zur Abgabe einer strafbewehrten Unterlassungserklärung; vorformulierte Unterlassungsverpflichtungserklärung (Unterlassungsanträge je Beanstandung); Antrag auf Erlass einer einstweiligen Verfügung; Unterlassungsklage nach UKlaG / UWG; Konsultationsschreiben an das Unternehmen

**Erkennungsmerkmale im Beispieldokument:** Beanstandung, es zu unterlassen, im geschäftlichen Verkehr, Unterlassungserklärung, Health-Claims-Verordnung, HCVO, Heilmittelwerbegesetz, HWG, LMIV, PAngV, Irreführung, § 5 UWG, § 3a UWG, Marktverhaltensregel, Werbeaussage, Screenshot, wie geschehen in

**Feldgruppen (19 Felder):** Beanstandung (16), Status (2), Bilddaten (1)

Beispiele: `{{UKBEA_BENENNG}}` (Kurzbenennung), `{{UKBEA_DATUM}}` (Datum), `{{UKBEA_UMST}}` (Umstände), `{{UKBEA_TYP}}` (Typ (Text, Bild, Text/Bild))

## UKlaG Dokumente – `UKDOK` (qewvuklag03)

**Rechtsgebiet:** Verbraucherschutz / Wettbewerbsrecht (Verbandsklage nach UKlaG/UWG)

Reiner Dokumentcontainer zu einem UKlaG-Verfahren: Bis zu fünf PDF-Dokumente lassen sich jeweils in vier Sprachfassungen (deutsch, englisch, französisch, polnisch) hochladen, anzeigen und speichern, etwa für die mehrsprachige Veröffentlichung. Fachliche Sachverhaltsdaten werden hier nicht erfasst, nur Dateiname und Base64-Inhalt je Dokument und Sprache.

**Felder:** Für Textvorlagen kommen praktisch nur die *_PDF_DATEI-Felder (Dateinamen) in Frage, z.B. UKDOK_DOK1DE_PDF_DATEI; *_PDF_BASE64 enthält Binärdaten. Inhaltlich passende Schriftsätze gehören meist zu UKBEA bzw. UKSC, nicht zu UKDOK.

**Typische Dokumente:** mehrsprachige Veröffentlichung von Verfahrensdokumenten auf der Verbandswebsite; Anlagenverzeichnis mit Dateinamen der hinterlegten PDFs; Übersendung übersetzter Verfahrensdokumente (EU-Verfahren)

**Erkennungsmerkmale im Beispieldokument:** Sprachfassung, deutsche Fassung, englische Fassung, französische Fassung, polnische Fassung, PDF-Anlage, Anlagenverzeichnis, UKlaG-Verfahren

**Feldgruppen (20 Felder):** DE / deutsch) (5), EN / englisch) (5), FR / französisch) (5), PL / polnisch) (5)

Beispiele: `{{UKDOK_DOK1DE_PDF_DATEI}}` (Dokument 1 DE (PDF, Dateiname)), `{{UKDOK_DOK1EN_PDF_DATEI}}` (Dokument 1 EN (PDF, Dateiname)), `{{UKDOK_DOK1FR_PDF_DATEI}}` (Dokument 1 FR (PDF, Dateiname)), `{{UKDOK_DOK1PL_PDF_DATEI}}` (Dokument 1 PL (PDF, Dateiname))

## UKlaG Scorecard – `UKSC` (qewvuklag02)

**Rechtsgebiet:** Verbraucherschutz / Wettbewerbsrecht (Verbandsklage nach UKlaG/UWG)

Verfahrensübergreifende Scorecard eines Verbands-Abmahnverfahrens gegen ein Unternehmen, von der Kenntnis des Verstoßes bis zum Abschluss, für Statistik, Reporting und Veröffentlichung auf der Verbandswebsite. Erfasst werden Verfahrensgrundlage, Erst- oder Folgeverstoß, Rechtsschutzinteresse, Unternehmensgröße, Schutzgüter, Themen und Verstoßnormen sowie Vorverstöße mit früherer Unterlassungserklärung (UVE) und Zwangsvollstreckung. Weitere Datengruppen sind geforderte und erhaltene UVE, Vertragsstrafe (VS), Kostenpauschale mit USt-Berechnung, die Reaktion des Gegners mit Fristverlängerung und Einlassung, das Ergebnis des vorgerichtlichen Verfahrens, gerichtliche Verfahren (einstweilige Verfügung, Hauptsache, isolierte Kostenklage) in mehreren Instanzen mit Aktenzeichen, Daten und Kostenquoten sowie Metadaten und mehrsprachige Fallzusammenfassungen (de/en/fr/pl, Übersetzung per DeepL).

**Felder:** Die Feldnamen beginnen mit der Nummer des Reiters (z.B. UKSC_6KOSTPAUSCHGESAMT, UKSC_9EVGER1AZ); bei Gerichtsfeldern steht EV für einstweilige Verfügung, HS für Hauptsache und KOST für isolierte Kostenklage, die Ziffer 1–3 für die Instanz. „nhB“ bedeutet Vertragsstrafe nach neuem Hamburger Brauch; *_BASE64-Felder enthalten PDF- bzw. Bilddaten.

**Typische Dokumente:** Abmahnung mit Kostenpauschale und Vertragsstrafeforderung; Annahme oder Zurückweisung einer Unterlassungserklärung; Vertragsstrafeforderung / Erhöhungsverlangen bei Folgeverstoß; Antrag auf Erlass einer einstweiligen Verfügung / Aufforderung zur Abschlusserklärung; Kostenklage wegen Abmahnpauschale; Fallzusammenfassung zur Veröffentlichung

**Erkennungsmerkmale im Beispieldokument:** UKlaG, Unterlassungsklagengesetz, strafbewehrte Unterlassungserklärung, Unterlassungsverpflichtungserklärung, Vertragsstrafe, neuer Hamburger Brauch, Kostenpauschale, Wiederholungsgefahr, Erstbegehungsgefahr, Folgeverstoß, Erhöhungsverlangen, Abschlusserklärung, einstweilige Verfügung, Hauptsacheklage, Ordnungsgeld, Fristverlängerung, Einlassung, Bundesamt für Justiz

**Feldgruppen (192 Felder):** ohne Gruppe (9), Veröffentlichungen (43), VS (1), Zwangsvollstreckung (6), Vorverstoß (27), erhaltene UVE (11), erhaltene VS (2), Ende des vorgerichtlichen Verfahrens (10), Einstweilige Verfügung (6), EV Gericht I Entscheid (PDF, anonymisieren!) (6), EV Gericht II Entscheid (PDF, anonymisieren!) (11), Hauptsache (6), HS Gericht I Entscheid (PDF, anonymisieren!) (6), HS Gericht II Entscheid (PDF, anonymisieren!) (6), HS Gericht III Entscheid (PDF, anonymisieren!) (5), Isolierte Kostenklage (6), Kosten Gericht I Entscheid (PDF, anonymisieren!) (6), Kosten Gericht II Entscheid (PDF, anonymisieren!) (15), Feature-Bild (10)

Beispiele: `{{UKSC_1VERFGRDL}}` (Verfahrensgrundlage), `{{UKSC_1ERST_FOLGE}}` (Erst- oder Folgeverstoß), `{{UKSC_1RSINT}}` (Rechtsschutzinteresse), `{{UKSC_1EUVERF}}` (EU-Verfahren?)

## Unterhalt – `UNTH` (unterhalt01)

**Rechtsgebiet:** Familienrecht (Unterhalt)

Berechnung von Kindesunterhalt nach der Düsseldorfer Tabelle und von Ehegattenunterhalt (Trennungs- und nachehelicher Unterhalt) zu einem Stichtag. Erfasst werden Einkünfte und Abzüge des Unterhaltspflichtigen und des Ehegatten (Nettoerwerbseinkommen, Gewinn, Wohnwertvorteil, berufsbedingte Aufwendungen, Schulden, Versicherungen) sowie bis zu vier Kinder mit Alter und Status. Das Formular ermittelt bereinigtes Einkommen, Einkommensgruppe mit Herauf-/Herabstufung, Bedarf und Zahlbetrag je Kind nach Kindergeldanrechnung, Selbstbehalte, Mangelfallhinweise und den Ehegattenbedarf (Erwerbstätigenbonus, Vorwegabzug Kindesunterhalt).

**Felder:** Fast alle Ergebnisfelder (PFLBEREINIGT, PFLEINKGRUPPE, KINDGRUPPE, EHEGUBEDARF, Summen, Hinweise) werden berechnet und nicht manuell gepflegt. Kinder: KIND1..KIND4 + NAME/ALTER/STATUS/PRAEGEND/BEDARF/KINDERGELD/ZAHL (z.B. UNTH_KIND1ZAHL).

**Typische Dokumente:** Unterhaltsberechnung / Mandanteninformation; Aufforderung zur Auskunft über Einkommen (§ 1605 BGB) und Unterhaltsforderung; Antrag auf Kindesunterhalt; Antrag auf Trennungsunterhalt / nachehelichen Unterhalt; Abänderungsantrag Unterhalt; Stellungnahme zur Leistungsfähigkeit / Mangelfall

**Erkennungsmerkmale im Beispieldokument:** Düsseldorfer Tabelle, Kindesunterhalt, Trennungsunterhalt, nachehelicher Unterhalt, Ehegattenunterhalt, Unterhaltspflichtiger, Unterhaltsberechtigter, bereinigtes Nettoeinkommen, Einkommensgruppe, Herabstufung, Selbstbehalt, Mangelfall, Erwerbstätigenbonus, Wohnwertvorteil, berufsbedingte Aufwendungen, Zahlbetrag, hälftiges Kindergeld, Bedarfskontrollbetrag, Halbteilungsgrundsatz, § 1361 BGB

**Feldgruppen (76 Felder):** Beteiligte (4), Einkünfte Unterhaltspflichtige/r (monatlich) (5), Berufsbedingte Aufwendungen (4), Berücksichtigungsfähige Ausgaben (monatlich) (4), Einkünfte / Ausgaben Ehegatte (monatlich) (8), Einstufung (5), Kinder (Alter < 18 = minderjährig, hälftiges Kindergeld; sonst volles Kindergeld) (30), Optionen (2), Bedarf des Ehegatten (Trennungs-/nachehelicher Unterhalt) (8), Bereinigtes Gesamteinkommen (6)

Beispiele: `{{UNTH_NAMEPFL}}` (Name Unterhaltspflichtige/r), `{{UNTH_NAMEEHEG}}` (Name Ehegatte), `{{UNTH_STICHTAG}}` (Stichtag der Berechnung), `{{UNTH_ANZBERECHT}}` (Anzahl unterhaltsberechtigter Personen)

## UWG-Verfahren – `UWGV` (uwg01)

**Rechtsgebiet:** Wettbewerbsrecht (UWG)

Verwaltungsorientierte Erfassung von Verfahren wegen unlauteren Wettbewerbs, offenbar zugeschnitten auf die Verfahrensführung für einen Wettbewerbs-/Verbraucherverband. Erfasst werden Branche des Verletzers, Verfahrensart (z.B. Abmahnung, Vertragsstrafe, Hauptklage, Ordnungsmittelantrag, Verfahren gegen VSW bzw. gegen Mitglied), Name, interne Zeichen, Daten für Einleitung, einstweilige Verfügung, Klage und Weglegung, bis zu vier Aktenzeichen, Abschlussart sowie laufende Nummer und Hefter. Inhaltliche Angaben zum Wettbewerbsverstoß selbst gibt es nur im Kommentarfeld.

**Felder:** Die Abkürzungen der Verfahrensart sind nicht im Code erläutert (Deutung ungeprüft: Abm. = Abmahnung, VS = Vertragsstrafe, HK = Hauptklage, OA = Ordnungsmittelantrag, VSW = Verband Sozialer Wettbewerb); EV/KLAGE/EINLEITUNG/WEGLEGUNG sind Datumsfelder. Die Felder eignen sich eher für Aktenzeichen/Daten im Briefkopf als für die inhaltliche Begründung.

**Typische Dokumente:** Abmahnung mit Aufforderung zur Abgabe einer strafbewehrten Unterlassungserklärung; Antrag auf Erlass einer einstweiligen Verfügung; Unterlassungsklage nach § 8 UWG; Vertragsstrafenforderung; Ordnungsmittelantrag (§ 890 ZPO)

**Erkennungsmerkmale im Beispieldokument:** UWG, unlauterer Wettbewerb, Abmahnung, Unterlassungserklärung, strafbewehrt, Vertragsstrafe, einstweilige Verfügung, Unterlassungsanspruch, § 8 UWG, § 3a UWG, § 5 UWG, irreführende Werbung, Wettbewerbsverband, Ordnungsmittel, Verband Sozialer Wettbewerb

**Feldgruppen (18 Felder):** ohne Gruppe (18)

Beispiele: `{{UWGV_BRANCHE}}` (Branche), `{{UWGV_VERFAHRENSART}}` (Verfahrensart), `{{UWGV_NAME}}` (Name), `{{UWGV_KOMMENTAR}}` (Kommentar)

## Verkehrsrecht Owi – `VOWI` (verkehr02)

**Rechtsgebiet:** Verkehrsrecht (Ordnungswidrigkeiten / Bußgeldverfahren)

Verteidigung in Verkehrsordnungswidrigkeiten und Bußgeldverfahren. Erfasst werden Verfahrensstatus (Anhörung als Zeuge/Betroffener, Bußgeldbescheid), Bescheiddaten (Datum, Aktenzeichen, Zustellung, Fristende), Tatort/-zeit und Fahrzeug, der konkrete Tatvorwurf (Geschwindigkeits-, Abstands-, Rotlicht-, Lenkzeitverstoß, Trunkenheits- oder Drogenfahrt mit Mess- bzw. BAK-Werten), Beweismittel (Messgerät, Zeugen), angedrohte Rechtsfolgen (Geldbuße, Punkte, Fahrverbot, MPU) sowie bis zu fünf Eintragungen im Fahreignungsregister mit Löschfristen.

**Felder:** Der Mandant ist hier Betroffener (bzw. Zeuge); VOWI_ZEICHEN ist das Aktenzeichen der Bußgeldbehörde, VOWI_FRISTENDE das Ende der Einspruchsfrist. Für Verstoßarten gibt es jeweils ein Ankreuzfeld plus Wert-/Beschreibungsfelder (z.B. GESCHW + GESCHWZUL/GESCHWGEM/GESCHWDIFF).

**Typische Dokumente:** Einspruch gegen den Bußgeldbescheid (§ 67 OWiG); Bestellungsanzeige und Akteneinsichtsgesuch an die Bußgeldstelle; Stellungnahme zum Anhörungsbogen; Antrag auf Absehen vom Fahrverbot gegen Erhöhung der Geldbuße; Anfrage zum Fahreignungsregister (Punkteauskunft beim KBA); Mandanteninformation über Tatvorwurf und drohende Rechtsfolgen

**Erkennungsmerkmale im Beispieldokument:** Bußgeldbescheid, Bußgeldstelle, Anhörungsbogen, Betroffener, Ordnungswidrigkeit, OWiG, Geschwindigkeitsüberschreitung, Toleranzabzug, Rotlichtverstoß, Abstandsverstoß, Messgerät, Fahrverbot, Fahreignungsregister, Blutalkoholkonzentration, § 24a StVG, BKatV, MPU

**Feldgruppen (53 Felder):** Verfahrensstatus (1), Bescheid (4), Tathergang (4), Tatvorwurf (17), Beweismittel (4), Buße / Maßnahme (8), Eintragungen im Fahreignungsregister (15)

Beispiele: `{{VOWI_VERFSTATUS}}` (Verfahrensstatus), `{{VOWI_VOM}}` (Bescheid vom), `{{VOWI_ZEICHEN}}` (Aktenzeichen des Bescheids), `{{VOWI_ZUSTELLUNG}}` (Zustellungsdatum)

## Verkehrsunfalldaten – `VRKHR` (verkehr01)

**Rechtsgebiet:** Verkehrsrecht (Unfallregulierung, Sachschaden)

Regulierung von Verkehrsunfällen mit Schwerpunkt Sachschaden auf Seiten des geschädigten Mandanten. Erfasst werden Unfalldaten (Datum, Ort, Hergang, Polizei-Aktenzeichen), Zeugen, Fahrzeugdaten von Mandant und Unfallgegner (Kennzeichen, Versicherungs- und Schadennummer des Gegners), Kaskoversicherung, Gutachten- und Reparaturdaten sowie sämtliche Schadenpositionen (Reparaturkosten, Wertminderung, Wiederbeschaffungswert/Restwert bei Totalschaden, Nutzungsausfall, Mietwagen, Gutachter-, Abschlepp-, Standgeldkosten, Unfallpauschale). Das Formular berechnet USt., Brutto-Beträge, Nutzungsausfall nach Tagessatz/Gruppe, Haltefrist, Schadensumme sowie die Anwaltskosten (VV 2300/7002 RVG) und gleicht geforderte mit regulierten Beträgen ab.

**Felder:** Je Schadenposition gibt es Feldgruppen: Basisfeld = geforderter Nettobetrag, _MWST = zzgl. Umsatzsteuer (19 %, nur wenn Mandant nicht vorsteuerabzugsberechtigt), _BRUTTO = Summe, _REG = vom Versicherer regulierter Betrag, _DIFF = noch offene Differenz (Forderung − reguliert), _DIFF_AN = Ankreuzfeld, ob die Differenz in die Gesamtdifferenz einfließt, _RGNR = Rechnungsnummer; SCHADENSUMME*, ANW_*, KOSTENTOTAL, DIFFTOTAL sind Berechnungsfelder. Felder ohne Präfix betreffen den Mandanten, G_-Felder den Unfallgegner (G_VERSNR/G_SCHADNR = Versicherungs-/Schadennummer beim gegnerischen Versicherer).

**Typische Dokumente:** Anspruchsschreiben / Schadenbezifferung an den gegnerischen Kfz-Haftpflichtversicherer; Mahnung bzw. Nachforderung offener Differenzbeträge nach Teilregulierung; Abrechnungsschreiben an den Mandanten über die Regulierung; Akteneinsichtsgesuch an Polizei/Staatsanwaltschaft; Klage auf Schadenersatz aus Verkehrsunfall (§§ 7, 17, 18 StVG, § 115 VVG); Schreiben an Leasinggeber/finanzierende Bank bzw. Kaskoversicherer

**Erkennungsmerkmale im Beispieldokument:** Verkehrsunfall, Unfallgegner, Haftpflichtversicherung, Schadennummer, amtliches Kennzeichen, Reparaturkosten, Sachverständigengutachten, merkantile Wertminderung, Wiederbeschaffungswert, Restwert, Wiederbeschaffungsaufwand, Nutzungsausfall, Mietwagenkosten, Unfallpauschale, Totalschaden, Neu für alt, Abschleppkosten, Standgeld, § 115 VVG, § 7 StVG

**Feldgruppen (227 Felder):** Link zu externem System (1), Unfalldaten (10), Zeugen (15), Fahrzeugdaten Mandant (25), Fahrzeugdaten Unfallgegner (12), Kaskoversicherung (4), Weitere Nutzung (4), Schadeninformationen (43), Weitere Kosten (90), Schadensummen (3), Anwaltskosten (6), Total (14)

Beispiele: `{{VRKHR_EXTLINK}}` (externer Link), `{{VRKHR_UNFALLNAME}}` (Unfall (Bezeichnung)), `{{VRKHR_UNFALLDATUM}}` (Unfalldatum), `{{VRKHR_UNFALLZEIT}}` (Unfallzeit)
