## 1. Umsetzung
- [x] 1.1 Letzte normale Fensterposition und -größe getrennt vom Maximierungszustand halten.
- [x] 1.2 Zustand beim bestätigten Beenden über die vorhandenen Beenden-Wege unmittelbar vor dem Speichern der Einstellungen erfassen.
- [x] 1.3 Nach den Startabfragen zuerst die normalen Maße auf dem Zielbildschirm setzen, dann den Zustand anwenden. Prüfen, ob der frühe Wiederherstellungsaufruf erforderlich bleibt.
- [x] 1.4 Neue Java-Dateien einschließlich Tests mit dem vollständigen AGPLv3-Vorspann des Projekts versehen.
- [x] 1.5 Beim Verschieben eines maximierten Fensters den zuletzt sichtbaren Zielbildschirm getrennt von den normalen Maßen erfassen und bis zum bestätigten Beenden auch bei Minimierung behalten.

## 2. Prüfung
- [x] 2.1 Desktopclient mit dem Maven-Setup des Projekts und JDK 17 bauen.
- [x] 2.2 Unter Windows mit isoliertem Profil normal und maximiert beenden, jeweils über X und Datei → Beenden. Danach erneut starten.
- [x] 2.3 Bestehendes Profil, minimiertes Beenden und abgebrochenes Beenden prüfen.
- [x] 2.4 Unter Windows die Wiederherstellung auf einem zweiten Bildschirm und den Rückfall nach dessen Entfernen prüfen. Virtuellen und physischen Monitoraufbau im Testbericht getrennt ausweisen.
- [x] 2.5 Unter Linux einschließlich SteamOS, Windows und macOS mit zwei physischen Monitoren prüfen. Auf jeder Plattform den Wechsel von zwei Monitoren auf einen zwischen Beenden und Neustart testen.
- [x] 2.6 Die Geometrieprüfung ohne Oberfläche automatisiert testen: anderer und fehlender Zielbildschirm, zu große Maße, unzureichend sichtbare Titelleiste und Rückfall.
- [x] 2.7 Mit der überarbeiteten Monitorzuordnung unter Windows ein bereits maximiertes Fenster per Tastatur auf einen anderen Bildschirm verschieben. Direkt und nach Minimieren beenden, neu starten und danach die Maximierung aufheben. Den Rückfall bei entferntem Zielbildschirm erneut prüfen.
- [x] 2.8 Natives Beenden mit ⌘Q auf macOS im normalen und gezoomten Zustand prüfen. Den Ablauf beim Abmelden separat prüfen.

## 3. Prüfergebnisse

- Windows 11: Einmonitorbetrieb und physischer Zweimonitorbetrieb mit
  unterschiedlicher Skalierung. Fenster im normalen und maximierten Zustand
  verschoben und beendet, Minimierung, abgebrochenes Beenden, Rückfall bei
  abgezogenem Monitor und teilweise außerhalb der Arbeitsfläche liegendes
  Fenster geprüft. Die Mehrmonitorprüfungen fanden mit der überarbeiteten
  Monitorzuordnung vor der abschließenden macOS-Änderung statt. Ein
  virtueller Zweitbildschirm (spacedesk) war als Testoption vorgesehen.
- SteamOS: Physischer Zweimonitorbetrieb unter Wayland und X11, einschließlich
  Monitorwechsel, Schließen nach Minimierung und Entfernen des Zielmonitors.
  Mit dem abschließenden Stand wurde unter Wayland und X11 erneut die
  Wiederherstellung der normalen Maße nach Maximierung geprüft, unter X11
  zusätzlich ein halb außerhalb liegendes Fenster.
- macOS: Mac mini M1, zwei physische Monitore, auch in vertikaler Anordnung.
  Zoom, Fenstermaße nach Aufheben des Zooms, Beenden über das Menüsymbol
  nach Minimieren und Rückfall bei abgezogenem Monitor geprüft. Nach der
  abschließenden Änderung des Beenden-Pfads zusätzlich Beenden mit Cmd+Q
  in beiden Fensterzuständen, Abmeldung von macOS und minimiertes Beenden
  über das Menüsymbol im Einmonitorbetrieb geprüft.
- Abschließender Stand: Maven-Clientbuild mit Java 17 und 18 automatisierte
  Geometrietests erfolgreich. Anschließend gezielte Windows-Praxistests mit
  dem gebauten Client, einschließlich abgebrochenem Beenden mit offenem
  Fenster. Die übrigen automatisierten Projekttests waren beim lokalen
  Maven-Lauf durch den Testfilter ausgenommen.
