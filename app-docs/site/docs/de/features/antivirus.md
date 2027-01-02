---
title: Virenschutz
---

# Virenschutz

Wenn Sie eine Datei vom Server im Snippet-Editor öffnen, kann korTTY sie vor der Anzeige von einem lokalen Virenscanner prüfen lassen. Der Schutz gilt auch für Dateiübertragungen in beide Richtungen. Bei einem Fund blockiert korTTY die betroffene Datei immer.

![When korTTY checks files and how it handles each scanner result](../assets/diagrams/antivirus-flow.svg)

## Virenscanner einrichten

1. Wählen Sie beim Start oder unter **Konfiguration → Globale Einstellungen → Sicherheit** die Option **Virenschutz einrichten…**. Sie können auch in der Statusleiste auf den Scanstatus klicken.
2. Wählen Sie einen erkannten Scanner aus oder behalten Sie **Automatische Auswahl** bei. Klicken Sie auf **Scanner testen**. Anhand eines harmlosen Beispieltexts prüft korTTY, ob der Scanner ein Ergebnis liefert.
3. Klicken Sie nach erfolgreichem Test auf **Weiter**. Zunächst sind alle Aktionen ausgewählt. Deaktivieren Sie optionale Prüfungen, die Sie nicht benötigen. Legen Sie fest, wie korTTY mit unvollständigen Prüfungen umgehen soll, und klicken Sie auf **Speichern**.

Wählen Sie **Später erinnern**, damit die Abfrage beim nächsten Start erneut erscheint. Mit **Dauerhaft deaktivieren** blenden Sie die Abfrage aus, bis Sie den Virenschutz selbst einrichten. Wenn keine Richtlinie eine Prüfung vorschreibt, können Sie ohne Scanner weiterarbeiten. Um die Prüfung später auszuschalten, entfernen Sie das Häkchen bei **Virenschutz aktivieren** und speichern Sie die Änderung.

### Scanner auswählen

Bei der automatischen Auswahl verwendet korTTY den ersten installierten und zugelassenen Scanner in der folgenden Reihenfolge. Auch nach der Installation kann ein Produkt eine Lizenz, Zugriffsrechte, einen laufenden Dienst oder aktuelle Signaturen benötigen. Prüfen Sie das Testergebnis, bevor Sie sich auf den Scanner verlassen.

| Scanner | Plattformen | Schnittstelle |
| --- | --- | --- |
| Windows AMSI | Windows | Registrierter Anbieter für den Schutz vor Schadsoftware |
| ClamAV | Windows, Linux und macOS | `clamscan` |
| ESET Endpoint | Windows, Linux und macOS | `ecls` oder `odscan` |
| Sophos | Windows und Linux | Intercept X CLI oder `avscanner` |
| Avast Business | Windows, Linux und macOS | `ashCmd` oder `scan` |
| WithSecure Elements | nur Linux | `fsanalyze` |

### ClamAV installieren

Falls ClamAV fehlt und Ihre Organisation die Installation erlaubt, wählen Sie **ClamAV installieren…**. Bestätigen Sie die Anfrage und gegebenenfalls die Berechtigungsabfragen des Betriebssystems. Für die Installation verwendet korTTY unter Windows den Windows-Paket-Manager, unter macOS Homebrew und auf unterstützten Linux-Systemen die Paketverwaltung der Distribution. Aus einem Flatpak heraus kann korTTY ClamAV nicht auf dem Host installieren. Falls die Einrichtung fehlschlägt, bitten Sie Ihre Administration, einen für korTTY zugänglichen Scanner bereitzustellen.

Bei der ersten Installation benötigt korTTY eine Internetverbindung, um die Software und die Signaturdatenbanken herunterzuladen. Lassen Sie **ClamAV-Signaturen automatisch aktualisieren** aktiviert. Dann nutzt korTTY einen vorhandenen Aktualisierungsdienst oder startet FreshClam beim Programmstart und danach alle vier Stunden, solange korTTY läuft. Ist die ClamAV-Datenbank älter als sieben Tage, wertet korTTY die Prüfung als unvollständig. Andere Produkte verwalten ihre Aktualisierungen selbst.

## Was wird geprüft?

| Aktion | Zeitpunkt der Prüfung |
| --- | --- |
| Im Editor öffnen, Dateivorschau, Dateien vergleichen | Vor der Anzeige der ausgewählten Daten, auch wenn korTTY beim Wiederherstellen einer Sitzung Dateien vom Server erneut öffnet |
| Downloads, Auf den Desktop ziehen | Nach dem vollständigen Empfang der Datei und vor der Übergabe an den Zielort oder eine andere Anwendung |
| Uploads, Änderungen zurückschreiben | Vor dem Senden der Datei oder dem Speichern der Änderungen auf dem Server |
| Geplante Uploads, Geplante Downloads | Für jede Datei einzeln, auch bei der SFTP-Synchronisierung in beiden Richtungen |

Dieselben Regeln gelten für die Datei-Seitenleiste im Terminal, per Drag-and-drop abgelegte Dateien, in ein Terminalverzeichnis kopierte Snippets und SFTP-Kopiervorgänge über korTTY. Treffen mehrere Regeln zu, hat eine Pflichtprüfung Vorrang. Befehle, die Sie direkt in der Shell eingeben, sind von diesen Prüfungen ausgenommen.

korTTY prüft Daten vorzugsweise im Arbeitsspeicher. Wenn ein Scanner einen Dateipfad oder eine Übertragung eine unveränderliche Kopie benötigt, kann korTTY die Daten vorübergehend in einem geschützten Verzeichnis ablegen. Nach der Prüfung entfernt korTTY die temporären Kopien und sucht beim Start nach zurückgebliebenen Ordnern. Informieren Sie sich vor dem Öffnen vertraulicher Daten über die Regeln Ihres Scanners für Quarantäne, Cloud-Analyse und Protokollierung.

## Prüfergebnis verstehen

- **Kein Fund** bedeutet, dass korTTY die Aktion fortsetzt. Das ist keine Garantie dafür, dass Sie die Datei gefahrlos ausführen können.
- **Bedrohung blockiert** bedeutet, dass korTTY die betroffene Datei sperrt. Bei einem blockierten Download bleibt die vorhandene Zieldatei unverändert. Standardmäßig setzt korTTY die Übertragung der übrigen Dateien fort. Wählen Sie **Bei Fund den gesamten Auftrag abbrechen**, um die Übertragung zu stoppen.
- **Unvollständig** bedeutet, dass der Scanner kein vollständiges Ergebnis liefern konnte. Prüfen Sie die Verfügbarkeit des Scanners, die Zugriffsrechte, den Stand der Signaturen und die Dateigröße. Der AMSI-Adapter akzeptiert beispielsweise bis zu 64 MiB pro Datei, der ClamAV-Adapter bis zu 512 MiB.

Für unvollständige Prüfungen ist **Aktion blockieren** voreingestellt. Mit **Vor dem Fortfahren nachfragen** fragt korTTY für den aktuellen Vorgang einmal nach. **Mit Warnung fortfahren** erlaubt den Vorgang auch ohne vollständige Prüfung. Keine dieser Optionen kann eine erkannte Bedrohung freigeben oder eine Pflichtprüfung umgehen. In der Übertragungsübersicht sehen Sie, welche Dateien blockiert oder nicht vollständig geprüft wurden.

!!! note "Hintergrundaufträge"
    Der [JobScheduler](jobscheduler.md) vermerkt blockierte Aktionen im Journal. Wenn bei einem Auftrag oder beim Ziehen auf den Desktop eine Rückfrage nötig wäre, blockiert korTTY den Vorgang. Ein externes rsync stellt dem Scanner keine einzelnen Dateien zur Verfügung. Bei einer vorgeschriebenen Prüfung startet der Auftrag daher gar nicht erst.

## Zentral verwaltete Computer

Eine [Unternehmensrichtlinie](../reference/enterprise-policy.md) kann Prüfungen für einzelne Aktionen vorschreiben, die Scannerauswahl einschränken, Installation und Aktualisierungen steuern und den Umgang mit Fehlern und Funden bei einer Übertragung festlegen. Gesperrte Optionen tragen den Hinweis **Verwaltet von Ihrer Organisation**. Wenden Sie sich an Ihre Administration, wenn der vorgeschriebene Scanner nicht verfügbar ist. Bestehende Einschränkungen für die Übertragung oder Bearbeitung gelten auch nach einer erfolgreichen Prüfung.
