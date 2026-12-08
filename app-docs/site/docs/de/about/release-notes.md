# Versionshinweise

Was hat sich in der aktuellen Version geändert? Die Version, für die diese Anleitung erstellt wurde, steht in der Fußzeile.

## v2.27.0

### Terminal und Dashboard

- Registrierte Clients melden die jüngste Nutzung von KI-Modellen für die aggregierte Übersicht in der Serverkonsole.
- Registrierte Java-Clients zeigen die Frist für ein Pflichtupdate an und können die freigegebene Downloadseite öffnen. Nach Fristablauf ist die freigegebene Version zum Weiterarbeiten erforderlich.
- Der Enterprise-Tab zeigt zentral zugewiesene Verbindungen, Wartungshinweise und den Aktivierungsstatus signierter Regelprofile. Verwaltete Profile können den Zugriff auf Ziel- und Sprungserver einschränken.
- Registrierte Geräte melden ihre korTTY- und Betriebssystemversion für die Mitgliederansicht auf dem Server. Der Datenschutz-Schalter steuert den Zugriff.

- Eine beschriftete Klammer fasst benachbarte Sitzungen derselben Gruppe zusammen. Der aktive Tab ist unterstrichen, und senkrechte Linien trennen die Tabs. **Tabs in der Tab-Leiste gruppieren** lässt sich im Menü der Tab-Leiste oder in den Fenstereinstellungen umschalten.
- Im Dashboard verbinden Baumlinien die Sitzungen mit ihrer Gruppe. Die aktive Sitzung ist hervorgehoben und hat eine Schließen-Schaltfläche.
- Zeigen Sie auf einen Terminal-Tab, um die Verbindung, den Erstellungszeitpunkt sowie den Status von Inkognitomodus, Sandbox und Prozessisolation zu sehen.
- Bei entsperrtem Tresor sichert korTTY regelmäßig die Ausgabe aller Terminalbereiche für die Wiederherstellung nach einem Absturz. Das gilt auch für geteilte Tabs. Ob die Ausgabe nach dem regulären Beenden erhalten bleibt, lässt sich einstellen.
- Unter macOS bleibt der Bestätigungsdialog für **Alle Tabs schließen** am Hauptfenster. Bei wiederholten Beendigungsanfragen erscheint die Bestätigung nur einmal.
- Wenn der Bildschirm genügend Platz bietet, zeigt der Exportdialog alle Optionen direkt beim Öffnen.

### Verbindungen

- Die Schnellverbindung zeigt die seriellen Port- und Leitungseinstellungen nur an, wenn Sie **Seriell** auswählen.

### KI

- **KI-Agent Design** hat jetzt einen eigenen Tab im **KI-Manager**.

### Abhängigkeiten

- Monaco verwendet jetzt DOMPurify 3.5.1.
- Mermaid wurde auf 12.4.1 aktualisiert, CommonMark samt Erweiterung für durchgestrichenen Text auf 0.33.0, zstd-jni auf 1.6.0-1, der Gradle-Wrapper auf 9.9.3 und die Node.js-Buildlaufzeit auf 24.23.0.

!!! info "Frühere Versionen"
    Frühere Versionen finden Sie auf der [GitHub-Releaseseite](https://github.com/chardonnay/korTTY/releases).
