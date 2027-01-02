---
title: Sicherheit
---

# Sicherheit

Auf dieser Registerkarte werden die Optionen für die Sicherheit des Passwort-Tresors und die SSH-Schlüsselauthentifizierung verwaltet. Öffnen über **Konfiguration → Globale Einstellungen → Sicherheit**; in `~/.kortty/global-settings.xml` gespeichert.

![Security settings tab](../../assets/screenshots/settings/security.png)

| Einstellung | Typ | Werte | Standard | Gespeichert als |
| --- | --- | --- | --- | --- |
| Master-Passwort ändern | Schaltfläche | — | — | — |
| Master-Passwort beim Programmstart anfordern | Schalter | — | Ein | `requireMasterPasswordOnStartup` |
| Master-Passwort-Aufforderung beim Programmstart deaktivieren (automatischer Login) | Schalter | — | Aus | `skipMasterPasswordPrompt` |
| Siehe Betriebssystem-Schlüsselspeicher | Schalten | — | Für neue Auto-Login-Einstellungen | `nativeAutoUnlock` |
| Temporäre SSH-Schlüsseloption aktivieren | umschalten | – | Aus | `temporarySshKeyEnabled` |
| Virenschutz | Schaltfläche | Virenschutz einrichten… | Aus bis zur Einrichtung oder bis eine Richtlinie den Schutz vorschreibt | `antivirus` |
| Standard-Isolation | dropdown | Keine, Eigener Prozess, Eigener Prozess + Sandbox | Keine | `connectionIsolationDefault` |


Die vier Abschnitte verweisen auf die jeweiligen Anleitungen für das Master-Passwort, temporäre SSH-Schlüssel, die Sitzungsisolation und den [Virenschutz](../../features/antivirus.md).

## Master-Passwort { #master-password }

Das Tresor, das Ihre Passwörter, SSH-Schlüssel-Passphrasen und API-Schlüssel schützt, ist mit dem Master-Passwort gesperrt. Die drei Optionen und der **Master-Passwort ändern**-Button steuern, wann korTTY danach fragt.

!!! warning "Master-Passwort beim Start"
    Wenn "Master-Passwort beim Programmstart anfordern" deaktiviert ist, startet korTTY mit dem Tresor gesperrt: verschlüsselte Passwörter und SSH-Schlüssel können nicht entschlüsselt werden, bis Sie ihn mit **Konfiguration → Sicherheit → Tresor entsperren…** oder dem **Tresor entsperren…**-Button einer beliebigen "Tresor gesperrt"-Nachricht entsperren. Dies ist ein Sicherheitsrisiko und sollte nur deaktiviert werden, wenn Sie die Konsequenzen verstehen.

Beim Aktivieren der automatischen Anmeldung müssen Sie **Betriebssystem-Schlüsselspeicher verwenden** ausgewählt halten, um den Meisterpasswort in Windows Credential Manager, macOS Keychain oder dem Linux Secret Service (`secret-tool` muss installiert und eine Dienststelle läuft) zu speichern. Das Profil-`master.autounlock`-Datei enthält nur einen Marker. Ein neues Profil erfordert immer noch ein Initialmeisterpasswort. Wenn der Speicher nicht verfügbar ist oder das gespeicherte Kreditwort abgelehnt wird, fragt korTTY nach dem Meisterpasswort. Die Deaktivierung der automatischen Anmeldung entfernt das gespeicherte Kreditwort. Auch die Organisationspolitik bestimmt diese Wahl.

!!! danger "Die Erbeziehung von Auto-Login-Speichern speichert Ihr Meister-Passwort auf dem Festplattensieht "
    Mit der Einstellung "Master-Passwort beim Programmstart anfordern" deaktivieren und die Speicherung von korTTY mit dem Betriebssystem-Kreditor nicht ausgewählt, wird korTTY Ihr Master-Passwort — im `~/.kortty/master.autounlock` gespeichert, mit AES-256-GCM verschlüsselt, aber mit einem in korTTY integrierten Schlüssel, was es eher verschleiert als geheim macht, mit Besitzrechten für den Eigentümer nur — und automatisch die Tresorkiste bei jedem Start öffnen, ohne Dialog. Im Gegensatz dazu bleibt verschlüsselter Daten (KI-Profilien, SSH-Passwörter, Kredenzen) nutzbar, weil die Tresorkiste tatsächlich entschlüsselt ist. Der Handelsvorteil: Jemand, der den Ordner `~/.kortty` liest oder einen Backup kann, kann dann alle gespeicherten Passwörter, SSH-Schlüssel und API-Schlüssel **alle** entschlüsseln — die Dateipräzedenz sind die einzige verbleibende Schutzmaßnahme. Bei einem neuen Profil stellt korTTY automatisch einen Standard-Passwort ab, sodass der App kein Input erforderlich ist. KorTTY fragt Sie zuerst nach Zustimmung, bevor es aktiviert wird, und es ist nur für Entwurfs- oder Testumgebungen wie eine VM gedacht. Während das Auto-Login aktiviert ist, wird **Master-Passwort beim Programmstart anfordern** ausgeschaltet und grau gestrichen — die beiden Optionen sind gegensätzlich. Eine Unternehmenspolitik, die ein Master-Passwort erfordert, überdeckt diese Option.

!!! tip "Unbeaufsichtigter erster Start (Automatisierungs-/Test-VMs)"
    Um korTTY ohne Dialog aufzurufen – selbst bei einem brandneuen Profil, das noch nie freigeschaltet wurde – erstellen Sie `~/.kortty/global-settings.xml` vor dem ersten Start mit bereits aktivierter Option:

    ```xml
    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
    <globalSettings>
        <skipMasterPasswordPrompt>true</skipMasterPasswordPrompt>
    </globalSettings>
    ```

    Bei dem ersten Start legt korTTY das Standard-Master-Passwort `kortty-auto` automatisch fest und entsperrt den Tresor, sodass skriptbasierte oder CI-Abläufe keine Interaktion erfordern. Wenn Sie später den automatischen Login auf einem solchen Profil deaktivieren, ist `kortty-auto` das Passwort, das eingegeben werden muss — ändern Sie es sofort über **Master-Passwort ändern**, falls das Profil langfristig verwendet werden soll. Dies ist ausschließlich für kurzlebige oder Testumgebungen vorgesehen — siehe die Sicherheitswarnung oben.

!!! note "Schaltfläche „Master-Passwort ändern“"
    Öffnet einen Dialog, der nach dem **Aktuellen Passwort**, dem **Neuen Passwort (mindestens 6 Zeichen)** und einer Wiederholung des **Neuen Passworts bestätigen** fragt; **Ändern** wendet es an. korTTY lehnt ein falsches aktuelles Passwort, ein neues Passwort unter sechs Zeichen und eine Diskrepanz zwischen den beiden neuen Eingaben ab, jeweils mit einer eigenen Meldung. Bei Erfolg meldet es, wie viele Geheimnisse neu verschlüsselt wurden: jedes mit Master-Passwort geschützte Geheimnis wird mit dem alten Passwort entschlüsselt und mit dem neuen verschlüsselt — Verbindungs-Passwörter und Schlüsselpassphrasen, Jump-Server-Passwörter, SSH-Schlüsselpassphrasen, gespeicherte Anmeldedaten, KI-Profil API-Schlüssel, KI-Skill-Provider-Geheimnisse und die anderen KI/Übersetzungsschlüssel sowie RAG- und Job Scheduler-Geheimnisse — sodass nichts nach der Änderung unlesbar wird.

    Die neue Passwort-Einstellung wird erst einmal nach der Migration aller Speicher übernommen, sodass ein Fehler während des Prozesses die alte Passwort-Einstellung stattdessen vorbehalten bleibt und Sie nicht aus der Hälfte Ihrer Daten ausgeschlossen werden. Wenn ein einzelnes geheimes Passwort nicht migriert werden kann (z.B. eines, das mit einem anderen Passwort verschlüsselt wurde), überlässt korTTY dieses Wert ohne Veränderung, meldet die Anzahl der betroffenen Elemente an und notiert sie in der Log-Datei – diese geheimen Passwörter behalten die alte Passwort-Einstellung und müssen manuell eingegeben werden. Mit aktiviertem Auto-Login wird das erinnernde Passwort im gewählten Kreditorenspeicher auf das neue Master-Passwort aktualisiert, sodass automatisches Entschlüsseln nach dem Ändern weiterhin funktioniert.

## Temporäre SSH-Schlüssel { #temporary-ssh-keys }

Ein temporärer SSH-Schlüssel ist ein privater Schlüssel, den Sie für eine Sitzung einfügen, anstatt eine Schlüsseldatei auszuwählen. **Temporären SSH-Schlüssel aktivieren** zeigt oder verbirgt diese Option überall; sie ist unabhängig von den oben genannten Master-Passwort-Optionen.

!!! note "Temporäre SSH-Schlüssel und der Temp-Ordner"
    Mit dieser Option aktiviert, bietet der Connection-Manager und die Schnellverbindung einen temporären SSH-Schlüssel: einen privaten Schlüssel, den Sie für die Sitzung einfügen statt einer Schlüsseldatei. Für Terminal-Tabs, Aufteilungen und SFTP liest korTTY einen temporären Schlüssel im Speicher und schreibt ihn niemals in eine Schlüsseldatei; eine gespeicherte Verbindung behält den Schlüssel nur verschlüsselt mit Ihrem Master-Passwort in `connections.xml`. Geplante Aufgaben authentifizieren sich ebenfalls im Speicher, mit einer Ausnahme: weil ein Rsync-Job den Schlüssel an das externe `ssh` übergibt, schreibt der JobScheduler den temporären Schlüssel eines Rsync-Jobs in eine nur für den Besitzer lesbare Datei im Systemtemp-Ordner und löscht ihn, wenn die Verbindung des Jobs geschlossen oder fehlschlägt. Schlüsseldateien, die frühere Versionen im Temp-Ordner zurückgelassen haben (`kortty_temp_key_*.key`, `kortty_scheduler_key_*.key`), werden beim nächsten Start gelöscht, sofern sie Ihnen gehören und älter als fünf Minuten sind.

## Sitzungs-Isolation { #session-isolation }

!!! note "Standard-Isolation"
    **Standard-Isolation:** im Abschnitt **Sitzungs-Isolation** ist die Isolation jeder Verbindung, die selbst keine festlegt und deren Ordner keine festlegen; eine Verbindung und ein Ordner können im Connection-Manager eine eigene wählen, die Ordnerstufen werden als `connectionGroupIsolation` gespeichert. Der Abschnitt zeigt, ob dieser Computer eine funktionierende Sandbox hat oder warum nicht, und welche Verbindungsarten in dieser Version isoliert werden können. Mit einem Minimum der Organisation werden die Stufen darunter nicht angeboten, und der Abschnitt nennt das Minimum. Siehe [Sitzungs-Isolation](../../features/session-isolation.md).
