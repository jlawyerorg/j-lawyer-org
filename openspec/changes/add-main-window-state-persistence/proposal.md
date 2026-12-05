# Änderung: Maximierungszustand des Desktop-Hauptfensters wiederherstellen

## Ausgangslage
Der Desktopclient speichert Fensterposition und -größe. Ein maximiert
geschlossenes Hauptfenster kann beim Neustart dennoch im Fenstermodus erscheinen.
Das wurde unter Windows mit einem Monitor reproduziert. Die Tickets #2257 und
#1480 beschreiben das Verhalten und das Risiko beim Wechsel der Bildschirme.

## Vorgeschlagene Änderungen
- Beim bestätigten Beenden den Maximierungszustand in den lokalen
  Client-Einstellungen speichern. Position und Größe werden nur im Zustand NORMAL erfasst.
- Beim Start nach den Startabfragen den gespeicherten Zustand wiederherstellen.
  Für ein maximiertes Fenster den zuletzt sichtbar genutzten Bildschirm merken.
  Im Fenstermodus und bei älteren Profilen den Zielbildschirm anhand der
  normalen Fenstermaße ermitteln. Fehlt ein geeigneter Zielbildschirm,
  maximiert auf dem Hauptbildschirm starten.
- Bestehende Profile mit gespeicherten Fenstermaßen weiterhin unterstützen.

## Geltungsbereich und Auswirkungen
- Geltungsbereich: gemeinsamer Java-Swing-Desktopclient für Windows, Linux und
  macOS. Die Änderung soll auf allen drei Systemen greifen.
- Die Funktion wurde unter Windows, SteamOS (Wayland und X11) sowie macOS
  mit physischen Monitoren geprüft. Unter macOS ist der Zoomzustand gemeint.
  Der Vollbildmodus liegt außerhalb des Vorschlags.
- Betroffen sind der Startablauf, das Hauptfenster und lokale Client-Einstellungen.
  Bei nativem Beenden unter macOS schreibt der bestehende Shutdown-Hook
  die zuletzt im Hauptfenster erfassten Werte. macOS steuert Beenden,
  Abmelden und Herunterfahren weiterhin selbst.
  Server, Nebenfenster und Trennbalken liegen außerhalb des Vorschlags.

## KI-Unterstützung
Ich habe das Verhalten fachlich beschrieben und die Anwenderprüfungen auf den
Testgeräten durchgeführt. Bei Quellcode, automatisierten Tests und Formulierung
dieses Vorschlags habe ich KI-Unterstützung genutzt. Der Maven-Clientbuild
mit Java 17 und die 18 automatisierten Fenstergeometrietests sind erfolgreich.
