# Versionshinweise

Was hat sich in der aktuellen Version geändert? Die Version, für die diese Anleitung erstellt wurde, steht in der Fußzeile.

## v2.28.1

### Terminal

- Lokale Windows-Shells lassen sich über die Icon-Leiste als Administrator und über die Schnellverbindung als Administrator oder unter einem anderen Windows-Konto direkt in einem korTTY-Tab starten.
- Die Terminaleingabe unter Windows sendet Strg+D und Strg+L als Steuerzeichen, sodass Git Bash das Dateiende (EOF) und das Löschen der Bildschirmanzeige verarbeiten kann.
- Inaktive Git-Bash-Tabs schließen sich unter Windows sofort. Bei laufenden Befehlen wird weiterhin nachgefragt.

- **Sitzungsprozesse…** befindet sich jetzt unter **Verbindungen** und lässt sich als Schaltfläche zur Icon-Leiste hinzufügen.
- Terminal-Tabs zeigen die Nummer des Verbindungsversuchs erst an, wenn der erste Versuch fehlschlägt.

### KI-Manager

- Die Größe des Wissensspeicher-Dialogs lässt sich ändern. Beim Öffnen von **Erweitert** vergrößert sich das Fenster. Auf kleineren Bildschirmen können Sie im Formular scrollen. **Speichern** und **Abbrechen** bleiben sichtbar.
- Der Reiter **Lokale Modelle** lässt sich scrollen, wenn das Fenster zu klein für alle Modell- und Download-Bedienelemente ist.

### Tastatur

- Unter **Globale Einstellungen → Tastatur** können Sie Tastenkürzel im Terminal-Kontextmenü und unter macOS auch in der Systemmenüleiste anzeigen.

### Fenstergröße und -position

- Der Snippet-Arbeitsbereich und die Aufgabenplanung speichern Fenstergröße und -position, sobald das Verschieben oder die Größenänderung abgeschlossen ist.

### Abhängigkeiten

- Die mitgelieferte Formatter-Laufzeit verwendet jetzt Node.js 24.24.0 und Mosh verwendet Protobuf 4.37.0. Auch zip4j, JAXB und der Gradle Wrapper wurden aktualisiert.

!!! info "Frühere Versionen"
    Frühere Versionen finden Sie auf der [GitHub-Releaseseite](https://github.com/chardonnay/korTTY/releases).
