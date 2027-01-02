# Versionshinweise

Was hat sich in der aktuellen Version geändert? Die Version, für die diese Anleitung erstellt wurde, steht in der Fußzeile.

## v2.31.0

- korTTY behält die verschlüsselte Terminalausgabe jetzt standardmäßig auch nach regulärem Beenden. Bestehende Einstellungen bleiben unverändert. Damit bei einem Absturz weniger Ausgabe verloren geht, beginnt die erste Sicherung früher. Siehe [Ausgabe wiederherstellen](../features/projects.md#die-ausgabe-wiederherstellen).

### Virenschutz

- Ein lokaler Virenscanner kann Dateien vor dem Öffnen oder Übertragen mit korTTY prüfen. Das gilt auch für geplante SFTP-Aufträge. Administratoren können Prüfungen vorschreiben und die Auswahl der Scanner einschränken. Siehe [Virenschutz](../features/antivirus.md).

### LM Studio

- Wenn Code-Verbesserungen angewendet werden, trennt korTTY die Antwort nun von der Begründung, auch wenn die LM Studio CLI das öffnende Tag weglässt.

### Interaktive Anleitungen

- Die integrierte Anleitung zeigt interaktive Dialoge und Schrittbeschreibungen auf Deutsch, wenn korTTY auf Deutsch eingestellt ist. Bei allen anderen Sprachen erscheinen sie auf Englisch.

### Windows-Terminals

- korTTY erkennt jetzt auch über Skripte gestartete Programmieragenten und verfolgt sie weiter, wenn Git Bash die Zuordnung zum übergeordneten Prozess verliert.

### KI-Einrichtung und MiniMax

- Der Einrichtungsassistent zeigt die Logos der Anbieter und bietet mehr Platz für mehrzeilige Beschreibungen.
- MiniMax M4 und M3.1 Flash nutzen adaptives Denken. Flash unterstützt die Denkstufe Max und verwendet für die Analyse und Verbesserung von Snippets sowie für Diagramme eine niedrigere Stufe.

### Mosh

- korTTY verwendet Mosh4J 2.0.6 sowohl für die mitgelieferte als auch für die dynamisch geladene Bibliothek.
