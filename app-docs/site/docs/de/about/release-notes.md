# Versionshinweise

Was hat sich in der aktuellen Version geändert? Die Version, für die diese Anleitung erstellt wurde, steht in der Fußzeile.

## v2.28.2

### Terminal

- Lokale Windows-Shells lassen sich über die Icon-Leiste als Administrator und über die Schnellverbindung als Administrator oder unter einem anderen Windows-Konto direkt in einem korTTY-Tab starten.
- Die Terminaleingabe unter Windows sendet Strg+D und Strg+L als Steuerzeichen, sodass Git Bash das Dateiende (EOF) und das Löschen der Bildschirmanzeige verarbeiten kann.
- Inaktive Git-Bash-Tabs schließen sich unter Windows sofort. Bei laufenden Befehlen wird weiterhin nachgefragt.
- Das Terminal-only Fullscreen umhüllt nun das korTTY-Fenster mit reinem Schwarz.
- Der **Befehlszeilen-Interpreter** und **Git Bash** melden jetzt ihr aktuelles Windows-Verzeichnis, sodass ausgewählte lokale Dateien nach dem Wechsel des Verzeichnisses im **Snippet-Editor** geöffnet werden können.
- Parallel laufende SSH-Terminals verwenden weniger Windows-Netzwerk-Handles und weniger Speicher, mit virtuellen Threads für die Sitzungsüberwachung und Terminalsteuerungen, die bei Bedarf erstellt werden.

### Mosh

- Mosh-Sitzungen werden beim Beenden der Remote-Shell (zum Beispiel mit `exit` oder Strg+D) sauber geschlossen. Die letzte Terminalausgabe wird vollständig übertragen.

### Bewirtschaftung von SSH und Arbeitsumgebung

- Sie können OpenSSH-Host-Aliase, einschließlich Konfigurationen und Multi-Hop-Proxy-Jump-Einstellungen importieren.
- Authentifizieren Sie bis zu acht Bastionen mit separaten Passwörtern, Schlüsselpassphrasen oder SSH-Agenten und leiten Terminal-, SFTP- und Terminkonfigurationen über den vollen Kettenschluss.
- Authentifizieren Sie mit OpenSSH-Agenten und Pageant. Speichern Sie den Vault-Passwort im Betriebssystem-Kreditausweis, wenn der automatische Schlossvorgang aktiviert ist.
- Überprüfen Sie SSH-Verbindungen, überwachen Sie grundlegende Linux-Metriken und betreiben Sie dedizierte SSH-Tunnelverbindungen.
- Öffnen Sie eine gesamte Zone der Connection-Manager-Karte in separaten Tabs oder in einem Tab mit horizontalen, vertikalen oder rasterförmigen geteilten Bereichen.
- Behoben wurde ein Windows-spezifischer asynchroner Socket-Shutdown-Fehler beim Schließen von SSH-Sitzungen, einschließlich mehrerer geteilter Terminals.
- Machen Sie mehrere Tags aus und führen Sie Befehl oder Snippet-Aufgaben sowie Swarm-Scripts mit Canarys, Gesundheitsprüfungen und rollenden Batchs aus.
- Behalten Sie getrennte SSH-Panels, öffnen Sie gesparte Projekt-Eingabemengen im Lesebereich und wählen Sie den Anfänger-Toolbar.

### Abhängigkeiten

- Mosh4J wurde auf 2.0.5 und die zugehörige Protobuf-Laufzeit auf 4.37.1 aktualisiert.
- Mermaid wurde auf 13.0.0 aktualisiert und die Registrierung im integrierten Diagramm-Renderer korrigiert.
- Aktualisiert wurden Apache MINA SSHD auf 2.21.0, Logback auf 1.6.10, XZ auf 1.13, zstd-jni auf 1.6.0-2 und die festgelegte llama.cpp-Quellversion auf b13566.

!!! info "Frühere Versionen"
    Frühere Versionen finden Sie auf der [GitHub-Releaseseite](https://github.com/chardonnay/korTTY/releases).
