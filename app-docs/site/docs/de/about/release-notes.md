# Versionshinweise

Was hat sich in der aktuellen Version geändert? Die Version, für die diese Anleitung erstellt wurde, steht in der Fußzeile.

## v2.28.0

### Terminal

- **Sitzungsprozesse…** befindet sich jetzt unter **Verbindungen** und lässt sich als Schaltfläche zur Icon-Leiste hinzufügen.
- Terminal-Tabs zeigen die Nummer des Verbindungsversuchs erst an, wenn der erste Versuch fehlschlägt.
- **In allen Terminals suchen…** durchsucht den aktuellen Bildschirminhalt und den vorhandenen Scrollback in offenen Fenstern, Tabs und geteilten Terminalbereichen. Drücken Sie ++ctrl+shift+comma++ (++cmd+shift+comma++ unter macOS) und wählen Sie einen Treffer aus, um dorthin zu springen.
- Beim Sprung zu einer Shell-Eingabeaufforderung aktualisiert korTTY zuerst die Bildlaufleiste. So erreichen Sie die richtige Eingabeaufforderung auch dann, wenn die Anzeige noch aktualisiert wird.
- Unter macOS verwendet korTTY einen alternativen Aktualisierungstimer, um die Reaktionsfähigkeit der Fenster aufrechtzuerhalten, wenn der native Anzeigetimer stehen bleibt.

### Mosh

- In isolierten Mosh-Sitzungen gehen keine Tastatureingaben mehr verloren.

### KI-Manager

- Die Größe des Wissensspeicher-Dialogs lässt sich ändern. Beim Öffnen von **Erweitert** vergrößert sich das Fenster. Auf kleineren Bildschirmen können Sie im Formular scrollen. **Speichern** und **Abbrechen** bleiben sichtbar.
- Der Reiter **Lokale Modelle** lässt sich scrollen, wenn das Fenster zu klein für alle Modell- und Download-Bedienelemente ist.

### Tastatur

- Unter **Globale Einstellungen → Tastatur** können Sie Tastenkürzel im Terminal-Kontextmenü und unter macOS auch in der Systemmenüleiste anzeigen.

### Abhängigkeiten

- SithTermFX wurde auf 1.2.9, mosh4j auf 2.0.4 und Bouncy Castle auf 1.87 aktualisiert.

!!! info "Frühere Versionen"
    Frühere Versionen finden Sie auf der [GitHub-Releaseseite](https://github.com/chardonnay/korTTY/releases).
