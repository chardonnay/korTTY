# Versionshinweise

Was hat sich in der aktuellen Version geändert? Die Version, für die diese Anleitung erstellt wurde, steht in der Fußzeile.

## v2.29.0

### Videoverwaltung

- Sehen Sie sich eine Aufnahme neben der Liste an und ziehen Sie den Regler auf der Zeitleiste vor oder zurück.

### Globale Einstellungen und Symbolleiste

- Alle 21 Seiten nutzen dieselben gruppierten Eingabefelder, ob Sie sie über die Übersicht, die Live-Vorschau, den Themenbaum, die Suche oder die Symbolleiste öffnen. Prüfen Sie Terminalfarben und Schriften in der Vorschau, markieren Sie Favoriten und vergleichen Sie Änderungen. Suchen Sie nach einzelnen Optionen, lösen Sie Konflikte und richten Sie automatische Sicherungen mit dem Assistenten ein.
- Ziehen Sie den rechten Rand einer Symbolgruppe, um die Breite zu ändern. Ein Doppelklick stellt die automatische Breite wieder her.

### KI-Manager

- Prüfen Sie Token-Budgets, weisen Sie Rollen zu, vergleichen Sie Profile und testen Sie Verbindungen im selben Fenster. Der Anfrageweg zeigt das Ziel vorab. Suchen Sie nach Modell oder Profil und bearbeiten Sie Zeitlimits direkt in der Suche.

- Verwalten Sie lokale Modelle als Kacheln oder Liste, vergleichen Sie Konfigurationen, beobachten Sie die Speicherauslastung und reihen Sie Downloads in die Warteschlange ein.

### Snippet-Manager

- Wechseln Sie in jedem Tab zwischen Editor, Analyse, Vergleich, Senden und Ablauf. Die kompakte Bibliothek gruppiert Favoriten und Ordner. Die sortierbare Tabelle bleibt verfügbar. Blenden Sie die Eigenschaften aus, um mehr Platz für den Code zu schaffen.

### JobScheduler

- Sie können Jobs nach Namen suchen, die nächsten Läufe prüfen, Startzeiten im Wochenkalender verschieben und Abhängigkeiten direkt im Editor einsehen.

### Terminal

- Das Terminal-only Fullscreen umhüllt nun das korTTY-Fenster mit reinem Schwarz.
- Der **Befehlszeilen-Interpreter** und **Git Bash** melden jetzt ihr aktuelles Windows-Verzeichnis, sodass ausgewählte lokale Dateien nach dem Wechsel des Verzeichnisses im **Snippet-Editor** geöffnet werden können.
- Parallel laufende SSH-Terminals verwenden weniger Windows-Netzwerk-Handles und weniger Speicher, mit virtuellen Threads für die Sitzungsüberwachung und Terminalsteuerungen, die bei Bedarf erstellt werden.
- Hinzugefügt wurde die Shell-Integration für interaktive PowerShell mit PSReadLine, einschließlich Befehlsbegrenzung, Ausgabestatus und Berichterstattung über Arbeitsverzeichnis.

### Bewirtschaftung von SSH und Arbeitsumgebung

- Sie können OpenSSH-Host-Aliase, einschließlich Konfigurationen und Multi-Hop-Proxy-Jump-Einstellungen importieren.
- Authentifizieren Sie bis zu acht Bastionen mit separaten Passwörtern, Schlüsselpassphrasen oder SSH-Agenten und leiten Terminal-, SFTP- und Terminkonfigurationen über den vollen Kettenschluss.
- Authentifizieren Sie mit OpenSSH-Agenten und Pageant. Speichern Sie den Vault-Passwort im Betriebssystem-Kreditausweis, wenn der automatische Schlossvorgang aktiviert ist.
- Überprüfen Sie SSH-Verbindungen, überwachen Sie grundlegende Linux-Metriken und betreiben Sie dedizierte SSH-Tunnelverbindungen.
- Öffnen Sie eine gesamte Zone der Connection-Manager-Karte in separaten Tabs oder in einem Tab mit horizontalen, vertikalen oder rasterförmigen geteilten Bereichen.
- Behoben wurde ein Windows-spezifischer asynchroner Socket-Shutdown-Fehler beim Schließen von SSH-Sitzungen, einschließlich mehrerer geteilter Terminals.
- Filtern und auswählen Sie SSH-Verbindungen mithilfe von Boolean-Tagschreibexpressionen. Führen Sie geplante Befehle, Snippets und Swarm-Skripte in rollierenden Gruppen mit Kanäranalyse und Gesundheitsprüfungen durch.
- Behalten Sie getrennte SSH-Panels, öffnen Sie gesparte Projekt-Eingabemengen im Lesebereich und wählen Sie den Anfänger-Toolbar.

!!! info "Frühere Versionen"
    Frühere Versionen finden Sie auf der [GitHub-Releaseseite](https://github.com/chardonnay/korTTY/releases).
