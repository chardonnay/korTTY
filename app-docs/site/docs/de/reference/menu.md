# Menüreferenz

Jeder Eintrag in der Menüleiste von korTTY, mit seiner Tastenkombination (wenn definiert) und dessen Funktion. Die Menüleiste innerhalb des Fensters wird in jedem neuen Fenster standardmäßig angezeigt. Klicken Sie mit der rechten Maustaste auf eine der Zeilen der Symbolleiste und wählen Sie **Menüleiste ein/ausblenden**, um sie zu aktivieren oder zu deaktivieren, oder drücken Sie ++ctrl+shift+l++ (++cmd+shift+l++ auf macOS). Sie können die Menüleiste auch durch Klicken mit der rechten Maustaste auf das Terminal oder die Statusleiste wiederherstellen. Die Sichtbarkeit gilt für das aktuelle Fenster dieser Sitzung; die Systemmenüleiste von macOS bleibt verfügbar.

Aktivieren Sie **Tastenkürzel in der macOS-Menüleiste anzeigen** unter [Globale Einstellungen → Tastatur](settings/keyboard.md), um die Kürzel dort einzublenden.

## Datei

Wenn die Bestätigung zum Schließen aller Tabs geöffnet ist, bleiben beim Abbrechen alle Tabs und ihre aktive Verbindung geöffnet.

| Element | Verknüpfung | Beschreibung |
| --- | --- | --- |
| Neuer Tab | ++ctrl+t++ | Öffnen Sie die Schnellverbindung in einem neuen Terminal-Tab |
| Neue Inkognito-Sitzung… | | Öffnet die Schnellverbindung; der Tab, den sie öffnet, ist eine [Inkognito-Sitzung](../features/session-isolation.md#inkognito-sitzungen), egal was die Verbindung festlegt. Ausgegraut, wenn Ihre Organisation Inkognito-Sitzungen verbietet |
| Tab umbenennen… | | Dem aktiven Terminal-Tab statt des Verbindungsnamens oder des [Titels, den seine Shell gesetzt hat](../features/terminal.md#titel-aus-der-shell), einen eigenen Namen geben; ein leerer Name zeigt diesen wieder an. Verfügbar, solange ein Terminal-Tab aktiv ist. Siehe [Arbeiten mit Tabs](../features/terminal.md#arbeiten-mit-tabs) |
| Tab schließen | ++ctrl+w++ | Schließen Sie die aktive Terminal-Registerkarte |
| Andere Tabs schließen | | Alle anderen Tabs des aktuellen Fensters schließen; der aktive Tab bleibt geöffnet. Fragt einmal nach, wenn einige der zu schließenden Terminals geteilte Bereiche oder einen laufenden Befehl haben. Derselbe Eintrag steht im Rechtsklickmenü eines Terminal-Tabs. Siehe [Arbeiten mit Tabs](../features/terminal.md#arbeiten-mit-tabs) |
| Tabs rechts davon schließen | | Die Tabs hinter dem aktiven Tab schließen, der geöffnet bleibt. Fragt wie „Andere Tabs schließen“ nach. Derselbe Eintrag steht im Rechtsklickmenü eines Terminal-Tabs |
| Alle Tabs schließen | | Alle Tabs im aktuellen Fenster schließen; „Geschlossenen Tab wieder öffnen“ holt die Terminal-Tabs zurück |
| Geschlossenen Tab wieder öffnen | ++ctrl+alt+shift+t++ | Den zuletzt geschlossenen Terminal-Tab (oder die Tabs, die ein Befehl gemeinsam geschlossen hat) mit einer neuen Sitzung wieder öffnen; ausgegraut, solange es nichts wieder zu öffnen gibt. Derselbe Eintrag steht im Rechtsklickmenü eines Terminal-Tabs. Siehe [Arbeiten mit Tabs](../features/terminal.md#arbeiten-mit-tabs) |
| Zuletzt geschlossen ▸ | | Was Sie geschlossen haben, das Neueste zuerst, auch vor dem letzten Beenden von korTTY: ein Tab, die Tabs, die ein Befehl gemeinsam geschlossen hat, oder *Fenster: …* für die Tabs eines geschlossenen Fensters. Wählen Sie einen Eintrag, um ihn wieder zu öffnen; **Liste leeren** leert die Liste |
| Neues Fenster | ++ctrl+shift+n++ | Öffnen Sie ein zusätzliches, unabhängiges Hauptfenster |
| Fenster schließen | ++ctrl+shift+w++ | Schließen Sie das aktuelle Fenster |
| Projekt öffnen… | ++ctrl+o++ | Ein gespeichertes Projekt wiederherstellen: Sein erstes Fenster ersetzt die Tabs dieses Fensters, jedes weitere Fenster öffnet sich in einem neuen Fenster, und jedes Fenster erhält seine Position, Größe, Tabs und seinen aktiven Tab zurück. Siehe [Fenster](../features/projects.md#fenster) |
| Zuletzt verwendet ▸ | | Unter **Verbindungen** die gespeicherten Verbindungen, die Sie zuletzt verwendet haben (bis zu 10, die neueste zuerst, wie oben in der Schnellverbindung), die jeweils einen Tab öffnen, der sich wie **Verbinden** im Connection-Manager anmeldet; unter **Projekte** die Projekte, die Sie zuletzt geöffnet oder gespeichert haben (bis zu 10), gefolgt von den übrigen Projekten in `~/.kortty/projects`, die sich jeweils wie *Projekt öffnen…* öffnen. Dateien, die nicht mehr existieren, werden ausgelassen. **Liste leeren** leert das Menü, ohne eine Verbindung oder eine Projektdatei zu löschen. Siehe [Zuletzt verwendet](../features/projects.md#zuletzt-verwendet) |
| Projekt speichern… | ++ctrl+s++ | Speichern Sie jedes offene Fenster mit seiner Position, Größe und seinen Tabs als Projekt (`.kortty`) |
| Vorherige Sitzung wiederherstellen | | Öffnen Sie die Fenster und Tabs wieder, die korTTY vor diesem Start geöffnet hatte und die es während des Betriebs selbst speichert: Das erste Fenster öffnet sich in diesem Fenster, wenn es keine Tabs hat, sonst in einem neuen Fenster, und jedes weitere Fenster in einem neuen Fenster; Tabs, die ein Passwort, einen neuen temporären SSH-Schlüssel oder den gesperrten Tresor brauchen, warten in der Wiederherstellungsleiste. Ausgegraut, solange es keine vorherige Sitzung gibt und nachdem Sie sie einmal wiederhergestellt haben. Siehe [Vorherige Sitzung](../features/projects.md#vorherige-sitzung) |
| Backup erstellen… | ++ctrl+shift+b++ | Erstellen Sie ein verschlüsseltes Backup (ZIP-Passwort oder GPG) |
| Sicherung importieren… | | Wiederherstellung aus einer Sicherungsdatei |
| Aufhören | ++ctrl+q++ | Beenden Sie korTTY |

Verbindungs-Einträge (Schnellverbindung, Verwalten/Importieren/Exportieren von Verbindungen) befinden sich im [Verbindungen](#verbindungen)-Menü.

## Bearbeiten

| Element | Verknüpfung | Beschreibung |
| --- | --- | --- |
| Schneiden | ++ctrl+x++ | Ausschneiden (deaktiviert für Anschlusslaschen) |
| Kopie | ++ctrl+c++ | Kopieren Sie die Terminalauswahl |
| Paste | ++ctrl+v++ | In das Terminal einfügen |
| Suchen… | ++ctrl+f++ | Suche im aktiven Tab (Terminal-Scrollback oder geöffneter Editor). Auf Windows und Linux sendet ein fokussiertes Terminal ++ctrl+f++ an die Shell, also öffnen Sie Suchen aus diesem Menü oder dem Rechtsklick-Menü des Terminals dort |
| In allen Terminals suchen… | ++ctrl+shift+comma++ | Terminalausgaben in offenen Fenstern, Tabs und Terminalbereichen durchsuchen und [zu einem Treffer springen](../features/terminal.md#find-in-all-terminals) |
| Schnellauswahl | ++ctrl+shift+space++ | Jede Webadresse, jeden Pfad, jede E-Mail-Adresse, UUID, IP-Adresse, jeden Git-Hash und jede Zahl mit vier oder mehr Ziffern im fokussierten Terminalbereich sowie jeden Treffer [eigener Muster](../features/terminal.md#eigene-muster-und-kurzelbuchstaben) mit einem Kürzel versehen; tippen Sie ein Kürzel, um dessen Text zu kopieren, oder ++shift++ und das Kürzel, um eine Web- oder E-Mail-Adresse oder in SSH- und lokalen Shell-Tabs einen Dateipfad im Snippet-Editor zu öffnen. Außerhalb von Terminal-Tabs deaktiviert, siehe [Schnellauswahl](../features/terminal.md#schnellauswahl) |
| Vorheriger Prompt | ++ctrl+shift+up++ | Den fokussierten Terminalbereich zum Prompt vor dem aktuellen scrollen, anhand der Markierungen einer für die [Shell-Integration](../features/shell-integration.md) eingerichteten Shell; geht das nicht, nennt die Statusleiste den Grund. Außerhalb von Terminal-Tabs deaktiviert |
| Nächster Prompt | ++ctrl+shift+down++ | Den fokussierten Terminalbereich zum nächsten Prompt scrollen, den seine Shell markiert hat, oder nach dem letzten zurück ans Ende. Außerhalb von Terminal-Tabs deaktiviert |
| Letzte Ausgabe auswählen | | Auswählen, was der zuletzt beendete Befehl im fokussierten Terminalbereich ausgegeben hat, anhand der Markierungen einer für die [Shell-Integration](../features/shell-integration.md#ausgabe-eines-befehls-auswahlen-und-kopieren) eingerichteten Shell; die Statusleiste meldet, was ausgewählt wurde oder warum nichts. Außerhalb von Terminal-Tabs deaktiviert |
| Letzte Ausgabe kopieren | | In die Zwischenablage kopieren, was der zuletzt beendete Befehl im fokussierten Terminalbereich ausgegeben hat, ohne die Auswahl zu ändern. Außerhalb von Terminal-Tabs deaktiviert |

## Verbindungen

| Artikel | Beschreibung |
| --- | --- |
| Schnellverbindung… | Verbinden Sie sich mit einem Host ohne zu speichern (++ctrl+k++) |
| Verbindungen verwalten… | Öffnen Sie den Connection-Manager (Baum, Suche, Bearbeiten) (++ctrl+m++) |
| Sitzungsprozesse… | Listet die [Sitzungsprozesse](../features/session-isolation.md#ssh-sitzungen-in-einem-session-worker) isolierter SSH-Sitzungen mit Speicher, CPU-Anteil und Laufzeit auf und ermöglicht es, einen Prozess zu beenden |
| SSH-Tunnelmanager | Stellen und überwachen dedizierte SSH-Tunnelverbindungen |
| Importieren… | Verbindungen von anderen Clients importieren |
| Export… | Exportverbindungen |
| SFTP-Client… | Öffnen Sie den Dual-Panel SFTP-Dateimanager (++ctrl+shift+u++) |
| SFTP hier öffnen | Öffnen Sie den SFTP-Dateimanager über die eigene SSH-Sitzung des fokussierten Terminalbereichs, in dem Ordner, in dem sich dessen Shell befindet |

## Konfiguration

| Artikel | Beschreibung |
| --- | --- |
| Sicherheit ▸ | Der Tresor, der Credential-Manager, der GPG-Key- und SSH-Key-Manager sowie die bekannte Hosts-Liste; siehe [Sicherheit](#sicherheit) unten |
| Globale Einstellungen… | Öffnen Sie das Dialogfeld für die globalen Einstellungen (alle Tabs), ++ctrl+comma++ |
| System-Ruhezustand verhindern | Aktivieren Sie unter macOS und Windows die aktivitätsbasierte Verhinderung des System-Ruhezustands. Der Computer bleibt nur dann wach, wenn ein Terminal angeschlossen ist, ein aktivierter Scheduler-Job in Zukunft ausgeführt wird oder ausgeführt wird oder eine KI-Anfrage ausgeführt wird. Wenn keine dieser Aktivitäten erfolgt, bleibt der Systemschlaf auch dann verfügbar, wenn das Element überprüft wird. Der Display-Ruhezustand ist davon nicht betroffen. Unter Linux ist das Element sichtbar, aber deaktiviert. |

Für jede einzelne Einstellung siehe die [Settings-Referenz ](settings/index.md).

### Sicherheit

| Element | Verknüpfung | Beschreibung |
| --- | --- | --- |
| Tresor entsperren… | | Das Master-Passwort eingeben, um gespeicherte Geheimnisse zu entsperren, wenn die Abfrage beim Start ausgeschaltet ist (ausgegraut, solange der Tresor entsperrt ist) |
| Zugangsdaten… | ++ctrl+shift+m++ | Gespeicherte Zugangsdaten verwalten (verschlüsselt). Die Tastenkombination funktioniert auch, wenn ein Terminal den Fokus hat |
| GPG-Schlüssel… | ++ctrl+shift+g++ | GPG-Schlüssel verwalten, die für die Backup-Verschlüsselung verwendet werden |
| SSH-Schlüssel… | ++ctrl+shift+i++ | SSH-Schlüssel und Passphrasen verwalten |
| Bekannte Hosts… | | Vertrauenswürdige SSH-Hostschlüssel prüfen, durchsuchen und entfernen |

## Tools

![Tools menu](../assets/screenshots/main/menu-tools.png)

| Artikel | Beschreibung |
| --- | --- |
| Snippet-Manager… | Erstellen, bearbeiten, organisieren, senden und exportieren Sie Befehls-Snippets in einem Arbeitsbereich: die Bibliothek und die Snippets, die Sie als Tabs bearbeiten, jeweils mit ihrer gespeicherten Vollständigen Code-Analyse (++ctrl+shift+s++) |
| Neues Snippet-Manager-Fenster | Öffnet einen weiteren Snippet-Manager als eigenes Fenster, ebenfalls im Tab-Modus, um beispielsweise eine Vollständige Code-Analyse auf einem zweiten Bildschirm anzuzeigen, während die Terminals weiterhin nutzbar bleiben |
| JobScheduler… | Planen Sie Hintergrundbefehle / Snippets / KI-Agenten / KI-Swarm / SFTP / Rsync-Jobs (++ctrl+shift+j++) |
| Videoverwaltung… | Verwalten Sie Terminalaufzeichnungen und exportieren Sie sie als WebM/MKV über `ffmpeg` (++ctrl+shift+v++) |
| Terminalaufzeichnung starten/stoppen | Aufzeichnung des aktiven Terminals umschalten (++ctrl+shift+e++) |
| Logdatei-Manager… | Durchsuchen, filtern, anzeigen, exportieren (optional auf einen Zeitbereich gekürzt) und löschen der von [Terminal-Protokollierung](../features/terminal.md#logdatei-manager) (++ctrl+shift+x++) |
| Sitzungsjournale… | Manage [session journals](../features/session-journal.md): Suchen, Öffnen, Umbenennen, Beschreiben, Exportieren und Löschen sowie Festlegen der Journaloptionen (++ctrl+alt+j++) |
| Sitzungsjournal starten/stoppen | Toggle the session journal of the active terminal tab; starting mid-session imports the existing scrollback (++ctrl+alt+t++) |
| Journal-Screenshot hinzufügen | Erstellen Sie einen Schnappschuss des aktiven Terminals in das laufende Sitzungsjournal (++ctrl+alt+c++) |
| ASCII Art… | Zwei Tabs in einem Dialog: **Text-Banner** rendert Text als FIGlet-Banner in mehreren Schriftstilen, **KI-Bild** lässt ein KI-Profil ein Motiv als ASCII-Art zeichnen (++ctrl+shift+a++) |

Die drei Einträge im Sitzungsjournal bleiben sichtbar, werden jedoch deaktiviert, wenn eine [Unternehmensrichtlinie](../features/session-journal.md#unternehmensrichtlinie) die Funktion des Sitzungsjournals ablehnt.

## AI

![AI menu](../assets/screenshots/main/menu-ai.png)

| Artikel | Beschreibung |
| --- | --- |
| KI-Manager… | Verwalten Sie KI-Profile, integrierte GGUF-Modelle, RAG-Wissensspeicher, KI-Skills, Text- und Coding-Rollen sowie [KI-Agent Design](../features/ai-agent-designs.md) (++ctrl+shift+y++) |
| Gespeicherte Chats… | Öffnen Sie die gespeicherten KI-Chatgespräche direkt in ihrem eigenen Fenster; ein erneutes Aufrufen bringt das vorhandene Fenster nach vorne |
| KI-Agent… | Öffnen des Terminal-KI-Agents Öffnen des Terminal-KI-Agents (++ctrl+alt+a++) |
| KI-Planung… | Öffnen des KI-Planungsworkflows Öffnen des KI-Planungsworkflows (++ctrl+alt+p++) |
| KI-Schwarm… | Senden Sie eine KI-Aufgabe an viele Server und vergleichen Sie die Antworten (++ctrl+alt+s++) |

Der **KI-Manager** öffnet sich standardmäßig in einem Fenster, das Sie parallel zum Hauptfenster verwenden können. Wenn Sie den KI-Manager erneut aufrufen, erscheint das bereits geöffnete Fenster im Vordergrund. Der ausgewählte Reiter bleibt unterstrichen, wenn Sie den Fokus auf eines seiner Bedienelemente verschieben.

![KI-Manager with Local Models selected and persistently underlined](../assets/screenshots/ai/local-models.png)

## Plugins

| Artikel | Beschreibung |
| --- | --- |
| Terminal-Effekte… | Terminal-Effekt-Plugins aktivieren/deaktivieren, konfigurieren, importieren/exportieren |

## Ansicht

| Element | Verknüpfung | Beschreibung |
| --- | --- | --- |
| Befehlspalette… | ++ctrl+shift+p++ | Öffnen Sie die [Befehlspalette](../features/command-palette.md), um durch Eingabe eines Teils des Namens einen beliebigen Menübefehl oder einen Terminalbefehl wie **Puffer löschen** zu finden und auszuführen, zu einem offenen Tab zu wechseln, eine gespeicherte Verbindung herzustellen oder ein Snippet im Terminal auszuführen; das Tastaturkürzel funktioniert auch, wenn ein Terminal den Fokus hat und die Menüleiste ausgeblendet ist, und schließt die Palette wieder |
| Snippet-Palette… | keines (weisen Sie unter [Einstellungen → Tastatur](settings/keyboard.md) eines zu) | Öffnen Sie die Befehlspalette mit bereits eingegebenem `$`, sodass sie nur die [Snippets](../features/command-palette.md#snippet-palette) auflistet und das gewählte im fokussierten Bereich des Terminals ausführt; ein zugewiesenes Tastenkürzel funktioniert auch, während ein Terminal den Fokus hat, und schließt die Palette wieder |
| Dashboard anzeigen | ++ctrl+shift+d++ | Schalten Sie das Verbindungs-Dashboard um |
| Show Command Timestamps | ++ctrl+shift+t++ | Schalten Sie die Inline-Befehlszeitstempel um |
| Menüleiste anzeigen | ++ctrl+shift+l++ | Die Menüleiste innerhalb des Fensters für diese Sitzung umschalten; standardmäßig sichtbar, ebenfalls über die Kontextmenüe der jeweiligen Symbolleisten verfügbar |
| Icon-Aktionsleiste | — | Zeigen oder verbergen Sie die Aktionszeile über der Menüleiste unabhängig von der Verbindungszeile; gespeichert über Fenster und Neustarts |
| Verbindungsleiste | — | Zeigen oder verbergen Sie die gespeicherte-Server- und Gruppenzeile unabhängig von der Aktionszeile; eine leere Verbindungszeile bleibt außerhalb der Anpassung verborgen |
| Einsteiger-Werkzeugleiste | — | Zeigen Sie wichtige Aktionen in der Werkzeugebäude und speichern die gesamte gesparte Layout |
| File Browser ▸ Show on Left | ++ctrl+shift+k++ | Docken Sie das Lokal an [Dateibrowser](../features/file-browser.md) links vom Terminal; Wenn Sie die aktive Seite deaktivieren, wird sie ausgeblendet |
| Dateibrowser ▸ Rechts anzeigen | ++ctrl+shift+r++ | Docken Sie das Lokal an [Dateibrowser](../features/file-browser.md) rechts vom Terminal; Wenn Sie die aktive Seite deaktivieren, wird sie ausgeblendet |
| KI-Agent-Panel ▸ Unten / Links andocken / Rechts andocken | | Wählen Sie, wo sich das KI-Agent-Aktivitätspanel befindet |
| KI-Agent-Panel ▸ In Spotlight fragen … | | Öffnet ein Feld in der Mitte des fokussierten Terminals, das den KI-Agenten mit einem wählbaren Profil befragt (das [Spotlight](../features/ai-agent-designs.md#schwebende-anzeigen)) |
| KI-Agent-Panel ▸ Statusleiste ein- oder ausblenden | | Blenden Sie die [Statusanzeige](../features/ai-agent-designs.md#weitere-statusanzeigen) des fokussierten Terminals nach dem Ausblenden erneut ein, oder blenden Sie sie aus |
| KI-Agent-Panel ▸ Design ... | | Öffnen Sie den Reiter [KI-Agent Design](../features/ai-agent-designs.md) im KI-Manager |
| Live-Journal ▸ Links andocken / Rechts andocken | | Andocken des [Live-Journal-Panel](../features/session-journal.md#das-live-journal-panel) neben dem Terminal; Auswahl der aktiven Seite versteckt es |
| Live-Journal ▸ Anzeigen/Ausblenden | ++ctrl+alt+l++ | Schalten Sie das Live-Journal-Panel auf seiner zuletzt verwendeten Seite (standardmäßig rechts) |
| Coding-Agents ▸ Links andocken / Rechts andocken | | Andocken Sie das [Coding-Agents-Panel](../features/coding-agents.md#das-coding-agents-panel) neben dem Terminal; die Auswahl der aktiven Seite blendet es aus. |
| Coding-Agents ▸ Ein-/Ausblenden | ++ctrl+alt+g++ | Blenden Sie das Coding-Agents-Panel auf seiner zuletzt verwendeten Seite ein oder aus (standardmäßig rechts) |
| Coding-Agents ▸ Nächster wartender Agent | ++ctrl+alt+n++ | Holen Sie den nächsten Coding-Agent, der auf eine Entscheidung wartet, über Fenster hinweg nach vorne |
| Seitenleiste Remote-Dateien ▸ Links andocken / Rechts andocken | | Docken Sie das [Remote-Dateien-Seitenleiste](../features/terminal.md#seitenleiste-remote-dateien) Neben den Fenstern jedes Terminal-Tabs; das Deaktivieren der aktiven Seite versteckt sie. Wird angeboten, wenn der aktive Tab ein SSH-Fenster hat oder die Seitenleiste aktiviert ist. |
| Seitenleiste Remote-Dateien ▸ Seitenleiste Remote-Dateien ein-/ausblenden | | Die Seitenleiste Remote-Dateien rechts einblenden oder ausblenden; beim Ausblenden wird zuerst nachgefragt, solange Übertragungen der Seitenleiste laufen |
| Vergrößern | ++alt+plus++ | Erhöhen Sie die Schriftgröße des Terminals |
| Herauszoomen | ++alt+minus++ | Verringern Sie die Schriftgröße des Terminals |
| Zoom zurücksetzen | ++alt+0++ | Setzen Sie die Schriftgröße des Terminals zurück |
| Hintergrundtransparenz | | Schieberegler (0–100 %), der den Terminalhintergrund auf dem Desktop durchscheinen lässt, während der Text scharf bleibt; Jeder geteilte Bereich erbt den Wert. Der Wert bleibt über Neustarts hinweg gespeichert; Der Vollbildmodus macht den Hintergrund des Terminals vorübergehend undurchsichtig und stellt den Wert wieder her, wenn Sie ihn verlassen. Das Ein- und Ausschalten erfordert einen Neustart. Die Statusleiste zeigt daher einen Hinweis an, wenn Sie diesen Schwellenwert überschreiten. Wird nur in der Menüleiste im Fenster angezeigt. |
| Bereiche ▸ Bereich teilen | ++ctrl+shift+o++ | Teilen Sie den fokussierten Bereich des aktiven Terminal-Tabs auf dem eigenen Server dieses Bereichs, wie es **Rechts teilen (gleicher Server)** oder **Unten teilen (gleicher Server)** in seinem Rechtsklickmenü tut: Der neue Bereich kommt nach rechts, wenn der Bereich breit ist, und nach unten, wenn er hoch ist, und erhält den Tastaturfokus (siehe [Vorgänge aufteilen](../features/terminal.md#vorgange-aufteilen)). Unter macOS ist die Taste ++cmd+shift+o++ |
| Bereiche ▸ Rechts teilen / Unten teilen | | Teilen Sie den fokussierten Bereich auf dem eigenen Server dieses Bereichs, wobei der neue Bereich immer rechts / unten erscheint |
| Bereiche ▸ Bereich schließen | | Schließen Sie den fokussierten Bereich des aktiven Tabs ohne Nachfrage; die Tastatur wechselt in den ersten verbleibenden Bereich. Deaktiviert, solange der Tab nur einen Bereich hat |
| Bereiche ▸ Zum Bereich links / rechts / darüber / darunter | ++ctrl+alt+left++ / ++ctrl+alt+right++ / ++ctrl+alt+up++ / ++ctrl+alt+down++ | Setzen Sie den Tastaturfokus auf den [geteilten Bereich](../features/terminal.md#vorgange-aufteilen) auf dieser Seite des fokussierten Bereichs im aktiven Tab; am Rand des Tabs geschieht nichts. Verfügbar, solange der aktive Tab zwei oder mehr Bereiche hat. Unter macOS sind die Tasten ++cmd+option++ mit einer Pfeiltaste |
| Bereiche ▸ Nächster Bereich / Vorheriger Bereich | | Setzen Sie den Tastaturfokus auf den nächsten oder vorherigen Bereich des aktiven Tabs; nach dem letzten geht es wieder von vorn los |
| Bereiche ▸ Bereich maximieren | ++ctrl+shift+enter++ | Lassen Sie den fokussierten Bereich des aktiven Tabs den ganzen Tab ausfüllen, oder zeigen Sie wieder alle seine Bereiche; das Häkchen zeigt, ob ein Bereich maximiert ist. Teilen, Schließen oder Verschieben eines Bereichs und das Wechseln des Fokus in einen anderen Bereich zeigen ebenfalls wieder alle Bereiche (siehe [Vorgänge aufteilen](../features/terminal.md#vorgange-aufteilen)). Verfügbar, solange der aktive Tab zwei oder mehr Bereiche hat. Unter macOS ist die Taste ++cmd+shift+enter++ |
| Bereiche ▸ Broadcast an alle Bereiche dieses Tabs | | Schalten Sie den [Broadcast-Modus](../features/terminal.md#broadcast-modus) des aktiven Tabs ein oder aus, wie es *Extras → Broadcast-Modus* im Rechtsklickmenü eines Bereichs tut; das Häkchen zeigt, ob er eingeschaltet ist. Zum Einschalten sind zwei oder mehr Bereiche nötig |
| Multi-Exec ▸ Diesen Bereich einbeziehen | | Lassen Sie den fokussierten Bereich des aktiven Terminal-Tabs an [Multi-Exec](../features/terminal.md#multi-exec) teilnehmen, sodass das, was Sie darin tippen, auch an die anderen teilnehmenden Bereiche in jedem Tab und Fenster geht, oder nehmen Sie ihn wieder heraus; das Häkchen zeigt, ob er teilnimmt. *Extras → Multi-Exec: Diesen Bereich einbeziehen* im Rechtsklickmenü eines Bereichs tut dasselbe für diesen Bereich |
| Multi-Exec ▸ Alle Bereiche dieses Tabs einbeziehen | | Lassen Sie jeden Bereich des aktiven Terminal-Tabs an Multi-Exec teilnehmen, oder nehmen Sie alle heraus, wenn bereits alle teilnehmen; das Häkchen zeigt, ob sie teilnehmen. Das Rechtsklickmenü des Tabs hat denselben Eintrag |
| Multi-Exec ▸ Alle Terminals dieses Fensters einbeziehen | | Lassen Sie jeden Bereich jedes Terminal-Tabs dieses Fensters an Multi-Exec teilnehmen |
| Multi-Exec ▸ Multi-Exec beenden | | Nehmen Sie jeden Bereich jedes Fensters aus Multi-Exec heraus, wie es **Beenden** in der Statusleiste tut. Verfügbar, solange ein Bereich teilnimmt |
| Hervorhebung ▸ Hervorhebung ein | ++ctrl+shift+h++ | Schalten Sie die [Hervorhebung von Schlüsselwörtern](../features/highlighting.md) für den fokussierten Bereich des aktiven Tabs ein oder aus; beim Wiedereinschalten kehrt der Regelsatz zurück, den der Bereich zuletzt gezeigt hat. Gilt nur für die laufende Sitzung |
| Hervorhebung ▸ Keine / Regelsatz | | Wählen Sie den Regelsatz, den der fokussierte Bereich zeigt: **Keine**, einen mitgelieferten Regelsatz (**Fehler und Warnungen**, **Netzwerkadressen**, **Netzwerkgeräte**) oder einen eigenen. Gilt nur für die laufende Sitzung |
| Hervorhebung ▸ Regelsätze verwalten… | | Öffnen Sie den [Regelsatz-Editor](../features/highlighting.md#ihre-eigenen-regelsatze), um eigene Regelsätze anzulegen, zu ändern, zu duplizieren oder zu löschen und die mitgelieferten anzusehen; er öffnet sich mit dem Regelsatz, den der fokussierte Bereich zeigt |
| Terminal-Effekt ▸ | | Wählen Sie den [Terminal-Effekt](../features/terminal-effect-plugins.md) des aktiven Terminal-Tabs: **Keine** oder einen der installierten Effekt-Plugins. Das Untermenü ist ausgegraut, solange Terminal-Effekte ausgeschaltet sind; der Animationsgeschwindigkeits-Schieberegler unter den Plugins ist nur aktiviert, wenn ein Plugin aktiv ist |
| Vollbild | ++f12++ | Fenster-Vollbild umschalten |
| Nur Terminal-Vollbild | ++ctrl+shift+f++ | Zeigt das gesamte korTTY-Fenster an – einschließlich Menüs, Registerkarten und Statusleiste – in der vorherigen Fenstergröße und zentriert auf einem leeren Vollbildhintergrund, wodurch der Desktop und andere Fenster ausgeblendet werden |
| Terminal-Bildlaufleisten im Vollbildmodus ausblenden | | Bildlaufleisten auch im Vollbildmodus ausblenden |

In **Nur korTTY Applikationsfenster**, ist die Umgebung immer rein schwarz.

## Teamarbeit

| Artikel | Beschreibung |
| --- | --- |
| Teamwork-Einstellungen… | Gemeinsam genutzte Verbindungsquellen und Synchronisierung konfigurieren |

## Hilfe

| Element | Verknüpfung | Beschreibung |
| --- | --- | --- |
| Anleitung | ++f1++ | Öffnen Sie diese Dokumentation innerhalb von korTTY |
| Über korTTY | | Versions- und Projektinformationen |

Die Anleitung verfügt über eigene Schaltflächen für die Textgröße im oberen linken Bereich ihres Fensters: `A-`, der aktuelle Prozentsatz, und `A+`. Das Klicken auf den Prozentsatz setzt den Wert zurück. Die gleichen drei Aktionen können über Tastenkombinationen durchgeführt werden: ++cmd+plus++, ++cmd+minus++, ++cmd+0++. korTTY erinnert sich an die Größe, wobei diese die gesamte Fensterfläche ausfüllt – die Seite und, wenn sie geöffnet ist, den nebenstehenden KI-Suche-Panel. Siehe [Anleitung-Textgröße](settings/appearance.md#textgroe-der-anleitung).

Screenshots und Diagramme werden durch Klicken vergrößert: Das Bild wird über der Seite in der größtmöglichen Größe geöffnet, die das Fenster zulässt, mit den Schaltflächen **−** / ***+** und einem Prozentsatz, der es auf die angepasste Größe zurücksetzt. Zoomen Sie weiter, um eine einzelne Einstellungszeile zu lesen, ziehen Sie das Bild zum Schwenken und schließen Sie es mit *×**, ++esc++ oder einem Klick neben dem Bild. ++ctrl++ und der Radzoom ebenfalls. Dasselbe funktioniert auch im Online-Ratgeber.

## JobScheduler Status

Dieses Menü befindet sich nach **Hilfe** und erscheint nur, wenn die Option **Jobs-Anzeige in der Menüleiste anzeigen** des [JobScheduler](../features/jobscheduler.md) aktiviert ist und ein geplanter Eintrag aktiv ist. Es beginnt immer mit **JobScheduler öffnen…**. Während Jobs laufen listet es einen **Laufende Jobs**-Kopf, eine Statuszeile pro Job und ein **Abbrechen**-Element pro Job; die Abbrechen-Elemente funktionieren ohne Fenster. Darunter listet **Nächste Jobs** die wartenden geplanten Jobs mit ihren Startzeiten.

## macOS Dock & Menüleiste

Unter macOS läuft die gepackte App weiterhin im Hintergrund (damit der JobScheduler geplante Jobs ausführen kann), auch nachdem das letzte Fenster geschlossen wurde. korTTY fügt daher zwei zusätzliche Einstiegspunkte hinzu, damit es erreichbar – und beendet – bleibt, auch wenn kein Fenster geöffnet ist:

- **Dock-Icon-Menü** — Rechtsklick auf das Dock-Symbol von korTTY für schnelle Aktionen: **Neues Fenster**, **Neuer Tab im aktuellen Fenster**, **Verbindungen verwalten…**, **Projekt öffnen…**, **Anleitung**, **Über korTTY** und **Beenden**.
- **Menüleisten-(Status-)Symbol** – ein Taskleistensymbol mit **Neues Fenster** und **Beenden**; Durch Klicken auf das Symbol wird ein neues Fenster geöffnet.

Beide bieten ein zuverlässiges **Beenden**, selbst wenn jedes Fenster geschlossen ist.

Die Menüleiste oben auf dem Bildschirm bleibt ebenfalls bestehen, wenn Sie das letzte Fenster schließen, und solange kein korTTY-Fenster den Fokus hat, kann sie noch die Menüleiste eines Fensters sein, das Sie geschlossen haben. Ihre Einträge wirken dann im zuletzt verwendeten korTTY-Fenster, das in den Vordergrund kommt, oder öffnen zuerst ein neues Fenster, wenn keines geöffnet ist: **Neuer Tab** öffnet dort die Schnellverbindung, **Verbindungen verwalten...** den Connection-Manager. **Neues Fenster**, **Beenden**, **Ruhezustand verhindern**, **Multi-Exec beenden** und das Abbrechen eines laufenden Jobs brauchen kein Fenster. **Tab schließen**, **Alle Tabs schließen**, **Fenster schließen**, **Bereich schließen**, **Ausschneiden**, **Kopieren**, **Einfügen**, **Broadcast an alle Bereiche dieses Tabs** und die drei Einträge **… einbeziehen** von *Ansicht → Multi-Exec* bewirken aus der Menüleiste eines geschlossenen Fensters nichts, sodass sie in einem Fenster, das Sie gerade nicht sehen, nie einen Tab oder Bereich schließen, nichts einfügen und nicht ändern, wohin Ihre Eingabe geht.
