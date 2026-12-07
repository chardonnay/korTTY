# Versionshinweise

Was hat sich in der aktuellen Version geändert? Die Version, für die diese Anleitung erstellt wurde, wird in der Fußzeile angezeigt.

## v2.26.2

### KI

- **KI-Agent Design** hat jetzt einen eigenen Reiter im **KI-Manager**.

### Verbindungen

- Schnellverbindung und Connection-Manager unterstützen Telnet-Profile für Netzwerkterminals und ältere Konsolenserver. Der Tab kennzeichnet Telnet als unverschlüsselt. Die Unternehmensrichtlinie kann Telnet sperren.
- Schnellverbindung zeigt jetzt nur dann die seriellen Port- und Leitungseinstellungen an, wenn Sie das serielle Protokoll auswählen.

### Sicherheit

- Guava wurde auf 33.7.2-jre aktualisiert. Der Monaco-Build verwendet jetzt DOMPurify 3.4.18 und esbuild 0.28.2.
- Die Offline-Anleitung zeigt Suchergebnisse und Statusmeldungen als Klartext an. Die Dokumentationswerkzeuge verarbeiten Bezeichner sicher, und die Sitzungsprozessanzeige verwendet einen festen Systempfad.

### Terminal

- Unter macOS bleibt die Bestätigung von **Alle Tabs schließen** an das Hauptfenster angehängt. Wiederholte Beendigungsanfragen teilen sich eine einzige Bestätigungssequenz.

- Der Menüeintrag **Auf Inaktivität überwachen** hat in allen unterstützten Sprachen eine neue Bezeichnung. Sie erscheint im Terminal-Tab-Menü, in der Befehlspalette und in den Benachrichtigungseinstellungen.
- Beim Export ausgewählter Logzeilen bleiben die Formatoptionen bis zur Bestätigung geöffnet. So können Sie ausgewählte JSON-Einträge in XML umwandeln, bevor Sie den Speicherort wählen.
- Der Dialog zum Exportieren von Logdateien öffnet sich so groß, dass alle Optionen sichtbar sind, sofern der Bildschirm genügend Platz bietet.
