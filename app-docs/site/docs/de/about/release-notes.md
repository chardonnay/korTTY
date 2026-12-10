# Versionshinweise

Was hat sich in der aktuellen Version geändert? Die Version, für die diese Anleitung erstellt wurde, steht in der Fußzeile.

## v2.28.0

### Terminal

- Terminal-Tabs zeigen die Nummer des Verbindungsversuchs erst an, wenn der erste Versuch fehlschlägt.
- **In allen Terminals suchen…** durchsucht den aktuellen Bildschirminhalt und den vorhandenen Scrollback in offenen Fenstern, Tabs und geteilten Terminalbereichen. Drücken Sie ++ctrl+shift+comma++ (++cmd+shift+comma++ unter macOS) und wählen Sie einen Treffer aus, um dorthin zu springen.
- Beim Sprung zu einer Shell-Eingabeaufforderung aktualisiert korTTY zuerst die Bildlaufleiste. So erreichen Sie die richtige Eingabeaufforderung auch dann, wenn die Anzeige noch aktualisiert wird.
- Unter macOS verwendet korTTY einen alternativen Aktualisierungstimer, um die Reaktionsfähigkeit der Fenster aufrechtzuerhalten, wenn der native Anzeigetimer stehen bleibt.

### Mosh

- In isolierten Mosh-Sitzungen gehen keine Tastatureingaben mehr verloren.

### Abhängigkeiten

- SithTermFX wurde auf 1.2.9, mosh4j auf 2.0.4 und Bouncy Castle auf 1.87 aktualisiert.

!!! info "Frühere Versionen"
    Frühere Versionen finden Sie auf der [GitHub-Releaseseite](https://github.com/chardonnay/korTTY/releases).
