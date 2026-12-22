# Verbindungen

korTTY verwaltet SSH-, Mosh-, [Telnet](#telnet-verbindungen)-, **lokale Shell**- und [serielle](serial.md) Verbindungen über drei Einstiege: **Schnellverbindung**, **Connection-Manager** und gespeicherte **Projekte**.

![Connection flow](../assets/diagrams/connection-flow.svg)

## Schnellverbindung

Öffnen Sie die Schnellverbindung mit ++ctrl+k++ oder über **Verbindungen → Schnellverbindung…**. Geben Sie für SSH Host, Port, Benutzername und Authentifizierung an. Wählen Sie für Telnet **Telnet** und geben Sie Host und Port ein. Aktivieren Sie **Verbindung speichern**, um das Profil beim Verbinden zu behalten. Häufig verwendete Verbindungen erscheinen als Schaltflächen und lassen sich per Live-Suche filtern. Wählen Sie ein gespeichertes Profil über die Auswahlliste mit Suchfeld. Die Suche findet Name, Host oder [Tag](#tags) und unterstützt `*` als Platzhalter. Ein Tag erscheint in der Liste und in den Tooltips der Schaltflächen neben dem Profilnamen (🏷).

Wählen Sie **Seriell** unter **Protokoll**, um die seriellen Port- und Leitungseinstellungen anzuzeigen. Beim Wechsel zu einem anderen Protokoll werden diese Felder ausgeblendet.

## Connection-Manager

**Verbindungen → Verbindungen verwalten…** (oder die Connection-Manager-Schaltfläche der Symbolleiste) öffnet den Connection-Manager. Die **Bibliothek** links wählt aus, welche Verbindungen die Mitte anzeigt, die Mitte zeigt sie als **Liste** oder als **Netzplan**, und der **Inspektor** rechts zeigt alles zur ausgewählten Verbindung oder zum Ordner. Das Suchfeld oben rechts verengt die Auswahl der Bibliothek; es vergleicht Name, Host, IP-Adresse oder [Tag](#tags), wobei `*` als Platzhalter dient. Die Symbolleiste darüber gruppiert die Aktionen wie die Symbolleiste: **Verbindung** (neu, bearbeiten, duplizieren, löschen), **Ordner** (neuer Ordner, Ordner umbenennen, letzten Move rückgängig machen), **Austausch** (importieren, exportieren, [einen Überblick exportieren](#exportieren-einer-ubersicht)) und **Teamwork** (aktualisieren, gelöschte wiederherstellen). Jeder Button benennt sich in einem Tooltip. Das Kontextmenü eines Ordners setzt außerdem dessen **Sitzungs-Isolation**-Stufe für jede Verbindung darin, die keine eigene festlegt (siehe [Ein Niveau wählen](session-isolation.md#eine-stufe-wahlen)).

![The Connection Manager: library on the left, the list of connections in the middle, the inspector of the selected connection on the right](../assets/screenshots/main/connection-manager.png)

### Bibliothek

| Eintrag | Zeigt |
| --- | --- |
| **Alle Verbindungen** | Jede gespeicherte Verbindung, in ihren Ordnern, und darunter die Verbindungen Ihrer [teamwork](teamwork.md)-Quellen in einem **Teamwork-Verbindungen**-Zweig. |
| **Favoriten** | Die Verbindungen, die Sie mit dem Stern markiert haben, im Inspektor oder im Kontextmenü einer Verbindung (**Favorit an/aus**). Favoriten werden auf diesem Computer gespeichert und niemals exportiert. |
| **Zuletzt verwendet** | Die 15 zuletzt verwendeten Verbindungen. |
| **Gerade offen** | Die Verbindungen mit einem geöffneten Terminal-Tab in einem beliebigen Fenster. |
| **Ordner** | Ein Eintrag pro Ordner, Unterordner eingerückt darunter, jeweils mit seiner Tab-Farbe und der Anzahl der enthaltenen Verbindungen; die Auswahl eines Ordners zeigt ihn mit seinen Unterordnern. |
| **Tags** | Ein Chip pro Tag; die Auswahl eines Chips zeigt die Verbindungen mit diesem Tag, eine erneute Auswahl zeigt alle. |
| **Teamwork-Verbindungen** | Nur die Verbindungen Ihrer Teamwork-Quellen, mit der Authentifizierung für alle Teamwork-Verbindungen oberhalb der Liste. |

**Alle Verbindungen**, **Favoriten**, **Zuletzt verwendet**, **Gerade offen** und die Tags zeigen lokale und Teamwork-Verbindungen gemeinsam an. Eine Teamwork-Verbindung trägt ein kleines Personen-Symbol nach ihrem Namen, in der Liste und im Netzplan, und bleibt an jeder Stelle, an der sie erscheint, schreibgeschützt: sie kann nicht bearbeitet, dupliziert, getaggt oder verschoben werden, und **Löschen** blendet sie lediglich auf diesem Computer aus. Ein Ordner der Bibliothek zeigt immer nur lokale Verbindungen an.

### Liste und Netzplan

**Liste** zeigt die ausgewählten Verbindungen in ihren Ordnern, mit Linien von jedem Ordner zu seinen Verbindungen und Unterordnern; ein leerer Ordner zeigt keine Einträge darunter. Jede Zeile zeigt das Protokoll (Server für SSH, Wellen für Mosh, ein Laptop für eine lokale Shell, ein Stecker für einen seriellen Port) mit dem [OS-Symbol](#os-symbole) der Verbindung in ihrer Ecke, den Namen, `user@host`, das Tag, einen Stern für einen Favoriten und kleine Markierungen für einen Jump-Server, Tunnel, eine eigene Isolationsebene, Inkognito und eine ausgeschaltete Host-Key-Prüfung; ein grüner Punkt und eine Anzahl bedeuten, dass die Verbindung offene Tabs hat. Ziehen Sie eine Verbindung auf einen Ordner, um sie dort zu verschieben; **Rückgängig** in der Symbolleiste nimmt den letzten Vorgang zurück. Doppelklicken Sie eine Verbindung, um die Verbindung herzustellen.

**Netzplan** zeigt dieselben Verbindungen auf einem Netzplan: eine gestrichelte Zone pro Ordner in der Tab-Farbe des Ordners, ein Knoten pro Verbindung und dieser Computer links. Orange gestrichelte Linien zeigen den Weg über einen Jump-Server, der die gespeicherte Verbindung mit diesem Host ist, wenn es eine gibt, andernfalls ein eigener Knoten; türkis gepunktete Linien zeigen Tunnel, die ebenfalls unter diesem Computer aufgeführt sind. Klicken Sie auf einen Knoten, um ihn auszuwählen, doppelklicken Sie, um die Verbindung herzustellen, und ziehen Sie ihn in eine andere Zone, um die Verbindung in diesen Ordner zu verschieben (**Rückgängig** nimmt sie zurück). **Jump-Wege** und **Tunnel** zeigen oder verstecken die Linien, **−**, **+** und **Anpassen** zoomen, und ++ctrl++ mit dem Mausrad zoomt ebenfalls. Teamwork-Verbindungen erhalten eigene Zonen und gestrichelte Knoten und können nicht verschoben werden. Der Netzplan wird automatisch angeordnet; nichts davon wird gespeichert.

**PDF** speichert den Netzplan als Vektor-PDF mit dem korTTY-Logo, einem Titel, der Legende und dem Datum. Wählen Sie **Querformat** oder **Hochformat** sowie einen Titel; korTTY ordnet die Zonen so an, dass die Seite in dieser Ausrichtung gefüllt wird, und setzt auf weiteren Seiten fort, wenn der Netzplan in einer lesbaren Größe nicht auf eine Seite passt.

![The map: Production with its jump server and tunnel, the other folders below](../assets/screenshots/main/connection-manager-map.png)

Klicken Sie auf eine Zone, um alle ihre sichtbaren Verbindungen auszuwählen. Um das Gruppenmenü zu öffnen, klicken Sie mit der rechten Maustaste auf die Zone oder fokussieren Sie ihre Überschrift und drücken Sie ++enter++.

- **Alle … Verbindungen in separaten Tabs öffnen** öffnet einen Terminal-Tab pro Verbindung.
- **Alle … Verbindungen in einem Tab (Raster) öffnen** öffnet ein Raster von Terminals in einem einzelnen Tab.
- **Split-Anordnung auswählen** bietet **Nebeneinander (horizontal)**, **Untereinander (vertikal)** und **Raster**.

Jedes Terminal hat seine eigene Sitzung. Die Verbindungen starten parallel nach eventuellen Anmeldeaufforderungen. Andere Verbindungen bleiben aktiv, auch wenn ein Server nicht erreichbar ist. Die Bibliothek und Suchfilter bestimmen, welche Verbindungen sichtbar sind. Ein geteilter Tab kann bis zu 32 Terminals enthalten. Verwenden Sie separate Tabs für größere Gruppen.

![Group actions in the Production zone](../assets/screenshots/main/connection-map-group-menu.png)

![Four Production SSH sessions in one grid tab](../assets/screenshots/main/connection-map-group-grid.png)

### Inspektor

Der Inspektor zeigt die ausgewählte Verbindung: deren Ordner und Tag, deren Adresse, Protokoll, Anmeldung und OS-Symbol, den Weg von diesem Computer über den Jump-Server zum Server mit seinen Tunneln darunter, die Isolationsebene und die Host-Key-Prüfung sowie wie oft sie in den letzten 14 Tagen verwendet wurde, ein Balken pro Tag. **Verbinden**, der SFTP-Manager, **Bearbeiten**, **Duplizieren** und der Stern wirken direkt darauf. Darunter ändern **Name**, **Tag** und **OS-Symbol** die Verbindung, ohne den Editor zu öffnen; ++enter++ wendet einen geänderten Namen oder Tag an. Ein ausgewählter Ordner zeigt seine Tab-Farbe, Isolationsebene und Host-Key-Prüfung mit Schaltflächen zum Umbenennen, zum Setzen der Tab-Farbe oder zum Erstellen eines Unterordners. Eine Teamwork-Verbindung wird nur-lesbar angezeigt, mit der Quelle, aus der sie stammt.

Für gesicherte SSH-Verbindungen wählen Sie **SSH-Verbindung diagnostizieren**, um die DNS-Auflösung, die TCP-Reachabilität, den SSH-Handshaken, das Vertrauen in Host-Schlüssel und die gespeicherten Authentifizierungen zu überprüfen. Mit einem Bastion beziehen sich DNS und TCP auf den ersten Hop. Wählen Sie **Linux-Serverüberwachung**, um CPU-, Speicher-, Root-Dateisystemnutzung, Last, Uptime und Netzwerkempfang/Sendebenutzung über eine authentifizierte SSH-Sitzung zu sammeln. Der Überwachungsgraph zeigt die neuesten 120 Prozentsätze und hervorhebt ein konfigurierbares Nutzungsthreshold. Aktivieren Sie **Prozesse, fehlende Dienste und Docker-Container**, um eine begrenzte Lesebibliothek zu sammeln, wenn die erforderlichen Serverbefehle verfügbar sind. Schließen Sie den Dialog, um Überwachung einzustellen. Beide Werkzeuge verwenden gespeicherte Benutzerkreden und die üblichen Host-Schlüsselprüfungen. Ein Tastaturinteraktives Anmelden, das Benutzerinput erfordert, muss möglicherweise in einem Terminal abgeschlossen werden.

![Live Linux server monitoring](../assets/screenshots/main/linux-monitoring.png)

### OS-Symbole

Eine Verbindung kann das Symbol des Betriebssystems anzeigen, das auf ihrem Server läuft, in der Ecke ihrer Zeile, im Netzplan, im Inspektor und im PDF. korTTY zeichnet eigene Symbole für Windows XP, Windows 10, Windows 11, Windows Server, macOS, Linux, Red Hat, Rocky Linux, AlmaLinux, CentOS, Fedora, Debian, Ubuntu, Linux Mint, Arch Linux, SUSE, ChromeOS, Oracle Solaris, IBM AIX, HP-UX, DEC, FreeBSD, OpenBSD und IBM z/OS. Wählen Sie eines unter **OS-Symbol** im Inspektor oder auf dem *Verbindung*-Tab des Verbindungs-Editors aus, oder für mehrere Verbindungen gleichzeitig im Kontextmenü (**OS-Symbol**).

**Eigene Symbole…** (neben der Symbolauswahl und am Ende des Kontextmenüs) fügt eigene Symbole hinzu: Wählen Sie eine PNG-, JPG-, GIF- oder SVG-Datei aus und vergeben Sie einen Namen. korTTY speichert eine Kopie als 128-Pixel-PNG im `os-badges`-Ordner des Konfigurationsverzeichnisses, sodass die ursprüngliche Datei verschoben oder gelöscht werden kann. Benennen Sie ein Symbol dort um oder löschen Sie es; Verbindungen, deren Symbol gelöscht wurde, zeigen keins an.

### Exportieren einer Übersicht

**Übersicht exportieren** in der *Austausch*-Gruppe der Symbolleiste oder im Kontextmenü der ausgewählten Verbindungen oder eines Ordners erstellt eine Übersicht Ihrer Server als **JSON**, **YAML**, **TOML** oder **XML**, für Dokumentation oder Skripte. Wählen Sie die Verbindungen (die ausgewählten oder die des Ordners, die der Manager gerade anzeigt, oder alle einschließlich Teamwork-Verbindungen), das Format und die Teile jedes Eintrags:

| Teil | Inhalt |
| --- | --- |
| Grundlagen (immer) | Name, Protokoll, Host, Port und Benutzer; für eine lokale Shell deren Befehl und Startverzeichnis; für eine serielle Verbindung deren Port und Leitungseinstellungen anstelle von Host, Port und Benutzer |
| Ordner, Tag, Tab-Farbe, Favorit | Der Ordnerpfad, das Tag, die Tab-Farbe und ob die Verbindung ein Favorit ist |
| Anmeldemethode | Passwort, SSH-Schlüssel, keyboard-interactive, temporärer Schlüssel oder keine, mit dem Namen der gespeicherten Zugangsdaten oder des SSH-Schlüssels |
| Jump-Server | Host, Port, Benutzer und Anmeldeverfahren eines aktivierten Jump-Servers |
| Tunnel | Typ, lokale und entfernte Hosts und Ports sowie Beschreibung jedes aktivierten Tunnels |
| Terminal-Einstellungen | Terminal-Emulation, Zeichenkodierung, Hervorhebungsregelwerk, Terminal-Effekt, Timeout und Wiederholungen |
| Isolation, Inkognito, Host-Key-Prüfung | Die eigene Sitzungs-Isolation, Inkognito und Host-Key-Prüfung der Verbindung |
| Nutzung | Wann die Verbindung zuletzt verwendet wurde und wie oft |
| Quelle | Lokal oder Teamwork, mit der Teamwork-Quelle |
| OS-Symbol | Der Name des OS-Symbols der Verbindung |

Eine Vorschau zeigt die erste Verbindung so, wie sie in der Datei enthalten sein wird. Passwörter, Passphrasen und Schlüssel werden niemals geschrieben. Die Übersicht ist keine Importdatei; um Verbindungen in ein anderes korTTY zu verschieben, verwenden Sie **Export** und **Import**.

### Anmelden

**Verbinden** im Connection-Manager meldet sich bei der ausgewählten Verbindung in dieser Reihenfolge an:

1. korTTY prüft zuerst die [Serverzugriffsrichtlinie](../reference/enterprise-policy.md#server-zugriffskontrolle) Ihrer Organisation. Bei einem gesperrten Server oder Jump-Server erscheint die Richtlinienmeldung, bevor korTTY Sie nach irgendetwas fragt.
2. Eine gemeinsam genutzte [Teamarbeit](teamwork.md)-Verbindung, die weder Anmeldeinformationen noch einen SSH-Schlüssel angibt, verwendet die Standardauthentifizierung des Teams.
3. Eine Verbindung mit einem temporären SSH-Schlüssel verwendet diesen Schlüssel wieder, solange er noch gültig ist, und fragt nach einem neuen, sobald er abgelaufen ist. Sie fragt auch dann nach einem neuen, wenn der Tresor gesperrt ist und korTTY den gespeicherten Schlüssel nicht entschlüsseln konnte, statt eine SSH-Schlüssel-Authentifizierung ohne Schlüssel zu versuchen.
4. Eine lokale Shell, eine serielle Verbindung und die SSH-Schlüssel-Authentifizierung verbinden sich ohne Passwort.
5. Andernfalls verwendet korTTY das gespeicherte Passwort, zuerst aus den hinterlegten Anmeldeinformationen der Verbindung und dann aus der Verbindung selbst, und fragt nach dem Passwort, wenn keines gespeichert ist; **OK** bleibt ausgegraut, bis Sie eines eingeben. Liegt das gespeicherte Passwort im gesperrten Tresor, bietet korTTY zuerst **Tresor entsperren…** an (siehe [Später den Tresor entsperren](security.md#spater-den-tresor-entsperren)); wenn Sie ihn nicht entsperren, bittet korTTY Sie stattdessen, das Passwort einzugeben.

Wenn Sie eine dieser Fragen abbrechen, wird kein Tab geöffnet. **Duplizieren** im Kontextmenü eines Terminal-Tabs meldet sich auf dieselbe Weise an und fragt daher ebenfalls nach einem neuen temporären SSH-Schlüssel, wenn der Schlüssel des Tabs abgelaufen ist. Eine gespeicherte oder Teamwork-Verbindung, die Sie in der [Befehlspalette](command-palette.md#verbinden) auswählen (++ctrl+shift+p++, ++cmd+shift+p++ unter macOS, dann `@` und ein Teil ihres Namens), meldet sich auf dieselbe Weise an, ebenso eine Verbindung, die Sie unter [*Datei → Zuletzt verwendet*](projects.md#zuletzt-verwendet) auswählen. **Geschlossenen Tab wieder öffnen** und *Datei → Zuletzt geschlossen* melden sich ebenfalls so an, mit der gespeicherten Verbindung in ihrem aktuellen Stand (siehe [Arbeiten mit Tabs](terminal.md#arbeiten-mit-tabs)). Das Öffnen eines [Projekts](projects.md#tabs-die-auf-sie-warten) meldet jeden Tab in derselben Reihenfolge an, fragt aber von sich aus nichts: Ein Tab, der ein Passwort, einen neuen temporären SSH-Schlüssel oder den gesperrten Tresor braucht, wartet in einer Leiste mit **Verbinden…** und **Tresor entsperren…**, und ein blockierter Server oder eine gelöschte Verbindung wird dort aufgeführt, statt einen Dialog anzuzeigen.

## Verbindung erstellen/bearbeiten

Der Verbindungseditor verfügt über folgende Registerkarten:

| Registerkarte | Inhalt |
| --- | --- |
| Verbindung | Host, Port, Benutzername, Protokoll (SSH über TCP/IP, Mosh (mosh4j), Mosh-Client (nativ), Telnet, Lokale Shell oder Seriell), Terminal-Emulation, **Zeichenkodierung** (Standard verwenden / UTF-8 / ISO-8859-1 / ISO-8859-15 / Windows-1252), Authentifizierung (Passwort / Schlüssel / tastaturinteraktiv), **Host-Schlüsselprüfung** (Standard verwenden / prüfen / nicht prüfen), Gruppe oder Ordner, optionaler [Tag](#tags) und [Betriebssystemsymbol](#os-symbole), **Verbindungs-Timeout** (1–300 Sekunden) und **Wiederholungen** (1–20 Versuche, wenn **Verbindungswiederholungen aktivieren** unter *Einstellungen → Terminal* eingeschaltet ist). Bei **Lokale Shell** und **Seriell** sind Host, Port, Benutzername und Authentifizierung deaktiviert. **Seriell** bietet eigene Felder für Schnittstelle und Leitungsparameter (siehe [Serielle Verbindungen](serial.md#einstellungen)). Für **Telnet** sind nur Host und Port erforderlich. Siehe [Zeichenkodierung](#zeichenkodierung). |
| Terminal-Einstellungen | **Globale Terminal-Einstellungen verwenden** oder **Eigene Einstellungen für diese Verbindung** mit verbindungsabhängigen Farben, Schriftart und ANSI/TrueColor-Handhabung (siehe [Eigene Terminaleinstellungen](#eigene-terminaleinstellungen)), dem **Terminal-Verhalten** Abschnitt mit dem [Tab-Farbe](#tab-farbe), der [Schlüsselworthervorhebung](#hervorhebung-von-schlusselwortern) Regelset und das [Einfüge-Schutz](#einfugeschutz), und darunter die Zeilen zur Sitzungs-Isolation mit dem [Isolationsebene, strikter Terminalmodus und Incognito-Schalter](session-isolation.md), Terminal-Effekt |
| SSH-Tunnel | Lokale / Remote- / dynamische Portweiterleitung |
| Jump Server | Bastion-Host-Verkettung |
| Terminal-Logging | Schreibt den Terminal-Ausgang dieser Verbindung in eine Datei – Ordner, Format, tägige Rotation, Kompression und Aufbewahrung. Siehe [Terminal-Logging](terminal.md#terminal-logging). |
| Journal | Pro Verbindung [Sitzungsjournal](session-journal.md): Aktivieren Sie das Journaling für diese Verbindung und konfigurieren Sie das Capture-Log und die KI-Zusammenfassung |
| Fenstergeometrie | Gespeicherte Größe/Position für diese Verbindung |
| KI | Verbindungsbezogene KI-Standardwerte: das [KI-Profil](ai-assistant.md), **KI-Agent für diese Verbindung deaktivieren** für Systeme wie Produktionsserver, auf denen der Agent keine Befehle ausführen darf (siehe [Verbindungen ohne Agent](ai-tools.md#verbindungen-ohne-agent)), das [KI-Agent Design](ai-agent-designs.md#ein-design-pro-verbindung), in dem Agent-Läufe angezeigt werden, und die KI-Skills, die von den KI-Funktionen des Terminals auf dieser Verbindung verwendet werden, mit einem Suchfeld über der Liste, das nach Name, Beschreibung und Tags filtert |

Acht Registerkarten passen in einem schmalen Fenster nicht mehr in eine Zeile. Neben dem Menü am rechten Ende der Registerkartenleiste, das per Name zu einer Registerkarte springt, hat die Zeile über den Registerkarten zwei Pfeil-Buttons, die zur vorherigen und zur nächsten Registerkarte wechseln, und ein Zähler wie *3 / 8* zeigt, wo Sie sind; auf der ersten und der letzten Registerkarte ist ein Pfeil ausgegraut. Mit ++ctrl+tab++ und ++ctrl+shift+tab++ (oder ++ctrl+page-down++ und ++ctrl+page-up++) wechseln Sie per Tastatur ebenso, auch wenn der Cursor in einem Feld steht.

### Eigene Terminaleinstellungen

Der obere Teil der Registerkarte *Terminal-Einstellungen* legt fest, woher das Terminal-Aussehen der Verbindung stammt. **Globale Terminal-Einstellungen verwenden**, die Vorgabe für jede neue Verbindung, folgt *Einstellungen → Terminal* und den dortigen Farben, sodass eine spätere Änderung dort auch diese Verbindung ändert; die Felder darunter zeigen dann die globalen Werte und lassen sich nicht bearbeiten. **Eigene Einstellungen für diese Verbindung** gibt Thema, Schriftart, Größe, Text- und Hintergrundfarbe, den Schalter für die Terminal-Farben, **Tab ohne Nachfrage schließen** und **Befehls-Zeitstempel anzeigen** zur Bearbeitung frei, ausgehend von den Werten, die in diesem Moment gelten. Das Speichern im Connection-Manager wendet die Auswahl auf die offenen Tabs der Verbindung in jedem Fenster an, und auch neue und wiederverbundene Tabs verwenden sie. Wechseln Sie zurück zu den globalen Einstellungen, werden wieder die globalen Werte angezeigt, und die Verbindung folgt nach dem Speichern *Einstellungen → Terminal*; wechseln Sie vor dem Speichern erneut zu eigenen Einstellungen, kehren die zuvor eingegebenen Werte zurück, während nach dem Speichern mit den globalen Einstellungen eine spätere Auswahl von **Eigene Einstellungen für diese Verbindung** wieder von den globalen Werten dieses Moments ausgeht. Der Abschnitt **Terminal-Verhalten** und der Terminal-Effekt gelten in beiden Fällen.

Verbindungen, die von früheren Versionen gespeichert wurden, verwenden nach dem Update weiterhin die globalen Einstellungen, auch wenn ihre Registerkarte *Terminal-Einstellungen* noch Werte von damals enthält: Diese Werte wurden nie angewendet, daher schaltet korTTY sie nicht von selbst ein. Wählen Sie **Eigene Einstellungen für diese Verbindung** und speichern Sie, um einer solchen Verbindung ihr eigenes Aussehen zu geben. Dasselbe gilt für Exporte und Teamwork-Dateien, die von früheren Versionen geschrieben wurden; jetzt geschriebene Exporte und Teamwork-Dateien enthalten die Auswahl jeder Verbindung.

In der [Schnellverbindung](#schnellverbindung) zeigt der Abschnitt **Terminal-Darstellung** die Werte, die die Verbindung verwenden würde; ändern Sie sie dort, wird diese Sitzung damit dargestellt, und eine neue Verbindung, die mit **Verbindung speichern** gespeichert wird, behält sie als eigene Einstellungen. Bei einer gespeicherten Verbindung, die aus der Liste ausgewählt wurde, gilt eine geänderte Darstellung nur für diese Sitzung, und die gespeicherte Verbindung bleibt unverändert.

### Zeichenkodierung

**Zeichenkodierung** legt fest, wie korTTY dekodiert, was die Sitzung dieser Verbindung ausgibt und wie Sie eingeben und einfügen, für Server deren Programme noch ISO-8859-1, ISO-8859-15 oder Windows-1252 statt UTF-8 schreiben. **Standard verwenden** folgt [Einstellungen → Terminal → Kodierung](../reference/settings/terminal.md#hinweise) für SSH-Verbindungen und bedeutet UTF-8 für lokale Shells. Mosh funktioniert nur mit UTF-8, daher ist das Dropdown bei Mosh-Verbindungen gesperrt und daneben steht eine entsprechende Notiz. Die Auswahl wird mit der Verbindung gespeichert, bleibt bei Duplizieren, Exportieren und Importieren erhalten und gilt beim nächsten Verbinden oder Wiederverbinden des Tabs.

### Hervorhebung von Schlüsselwörtern

Der Abschnitt **Terminal-Verhalten** der Registerkarte *Terminal-Einstellungen* wählt den Regelsatz für die [Hervorhebung von Schlüsselwörtern](highlighting.md#regelsatz-pro-verbindung), den die Terminals dieser Verbindung zeigen: **Standard verwenden** folgt dem Standard-Regelsatz unter *Einstellungen → Terminal*, **Keiner** lässt sie ohne Hervorhebung, oder Sie wählen einen mitgelieferten oder einen eigenen Regelsatz, zum Beispiel **Netzwerkgeräte** für Switches. Der Abschnitt gilt unabhängig davon, ob die Verbindung eigene Terminal-Einstellungen verwendet, und auch, wenn Terminal-Effekte ausgeschaltet sind. Die Wahl wird mit der Verbindung gespeichert und bleibt beim Duplizieren, Exportieren und Importieren erhalten, und beim Speichern im Connection-Manager gilt sie sofort für die geöffneten Terminals der Verbindung. Ein Regelsatz, der für einen einzelnen Bereich in einem Menü oder mit ++ctrl+shift+h++ (++cmd+shift+h++ auf macOS) gewählt wurde, hat für diesen Bereich weiterhin Vorrang.

### Einfügeschutz

Der Abschnitt **Terminal-Verhalten** der Registerkarte *Terminal-Einstellungen* kann einer Verbindung einen eigenen [Einfügeschutz](terminal.md#einfugeschutz) geben, zum Beispiel damit ein Produktionsserver vor jedem Einfügen mit Zeilenumbruch nachfragt, während Ihre anderen Verbindungen den Standard behalten:

- **Bei mehrzeiligem Einfügen warnen** — **Standard verwenden** folgt *Einstellungen → Terminal → Einfügeschutz* und nennt dessen aktuelle Wahl; oder wählen Sie **Aus**, **Außer das Programm verwendet Bracketed Paste** oder **Immer**. **Immer** ist die richtige Wahl für Produktionsserver: Ob ein Programm Bracketed Paste verwendet, teilt der Server mit, und jede Ausgabe kann das behaupten. **Aus** schaltet für diese Verbindung auch die Warnung vor Steuerzeichen ab.
- **Pause nach jeder eingefügten Zeile** — setzen Sie den Haken bei **Eigene Pause statt des Standards** und stellen Sie 0 bis 1.000 ms ein, damit eingefügter Text in diese Verbindung Zeile für Zeile gesendet wird, etwa für einen Switch oder Konsolenserver, der zu schnell eintreffende Eingaben verliert (siehe [Einfügen in langsame Geräte](terminal.md#einfugen-in-langsame-gerate)). Mit Haken fügt 0 in diese Verbindung sofort ein, selbst wenn *Einstellungen → Terminal* eine Pause festlegt; ohne Haken gilt die Pause aus *Einstellungen → Terminal*, und das Feld nennt sie.

Wenn die [Unternehmensrichtlinie](../reference/enterprise-policy.md#ruleterminal) Ihrer Organisation mit `paste-warning` eine Mindestwarnung festlegt, wird die eigene Warnung einer Verbindung, die seltener nachfragt, auf diese angehoben. Die Größenprüfung, **Warnen, wenn eingefügter Text größer ist als**, stammt immer aus *Einstellungen → Terminal*. Jeder Bereich folgt seiner eigenen Verbindung, sodass ein Bereich, den **Rechts teilen (neue Verbindung)** oder **Unten teilen (neue Verbindung)** zu einem anderen Server geöffnet hat, den Einfügeschutz dieses Servers verwendet. Das Speichern im Connection-Manager gilt für das nächste Einfügen in die offenen Terminals der Verbindung in jedem Fenster. Wenn die eigene Warnung einer Verbindung nachfragt, sagt die Einfügebestätigung, dass die Verbindung sie festlegt, statt auf *Einstellungen → Terminal* zu verweisen; ein Einfügen, das nur wegen seiner Größe nachfragt, verweist weiterhin auf *Einstellungen → Terminal*. Die Auswahl wird mit der Verbindung gespeichert und bleibt beim Duplizieren, Exportieren und Importieren erhalten; eine importierte Verbindung bringt die Werte der Datei mit, aus der sie stammt, prüfen Sie sie also im Editor.

!!! warning "Gemeinsame Verbindungen können die Warnung nur verschärfen"
    Eine [Teamarbeit](teamwork.md)-Verbindung kann in der gemeinsamen Datei einen eigenen Einfügeschutz mitbringen. Ihre Warnung gilt nur, wenn sie häufiger nachfragt als Ihre eigene Einstellung; wer die Datei pflegt, kann also einen Produktionsserver vor jedem mehrzeiligen Einfügen nachfragen lassen, aber nie eine Warnung ausschalten, die Sie gewählt haben; der Verbindungseditor weist bei einer solchen Verbindung darauf hin. Ihre Pause nach jeder eingefügten Zeile gilt wie angegeben, weil eine Pause das Einfügen nur verlangsamt und ++esc++ es abbricht. Eine Teamwork-Verbindung behält die Werte, die sie beim Öffnen ihres Terminals hatte.

### KI-Memory einer Verbindung

Der **KI**-Tab des Verbindungs-Editors enthält **Verbindungs-Memory bearbeiten...**, das das Memory dieser Verbindung öffnet. Seine Regeln werden nur mit den KI-Anfragen und Agenten-Läufen für diese Verbindung gesendet, neben dem globalen Memory. Die Schaltfläche ist verfügbar, sobald die Verbindung gespeichert wurde, da das Memory der Verbindung unter ihrer gespeicherten Identität abgelegt wird. Siehe [KI-Memory](ai-memory.md).

## Tags

Jede gespeicherte Verbindung kann optional kommagetrennte **Schlüsselwörter** tragen -- ein Bezeichnung wie `prod`, `staging` oder ein Kundenname -- unabhängig von der Hierarchie der Gruppenordner. Setzen Sie es auf die *Verbindung*-Taste des Verbindungseiteneditors (nach dem Gruppentitel), oder in Bulk im Connection-Manager. Schlüsselwörter werden mit der Verbindung in `connections.xml` gespeichert und übernehmen sich bei Wiederherstellung, Export und Import.

- **Sichtbar** — Getaggte Verbindungen zeigen ein Tag-Chip nach ihrem Namen in der Connection-Manager-Liste und ein 🏷-Abzeichen im Dropdown der gespeicherten Verbindungen in der Schnellverbindung; das Tag erscheint auch im Tooltip der häufig genutzten Schnellknöpfe. Die Bibliothek des Connection-Manager enthält ein Chip pro Tag, das nur die Verbindungen mit diesem Tag anzeigt.
- **Durchsuchbar** — Die Suche im Connection-Manager (lokale und Teamwork-Verbindungen) sowie die Suche nach gespeicherten Verbindungen in der Schnellverbindung berücksichtigen sowohl Tags als auch Namen und Hosts.
- **Massenzuweisung/-entfernung** – Wählen Sie einen oder mehrere Server aus und wählen Sie **Tag zuordnen** aus dem Kontextmenü, um sie in einem Schritt zu taggen. Die Eingabeaufforderung ist vorab ausgefüllt, wenn alle ausgewählten Verbindungen bereits dasselbe Tag haben. Durch das Löschen dieses vorab ausgefüllten Werts wird das Tag entfernt. **Tag entfernen** löscht das Tag und ist nur aktiviert, solange die Auswahl mindestens eine markierte Verbindung enthält. Die gleichen zwei Einträge im Kontextmenü eines Ordners gelten für jede Verbindung in diesem Ordner, einschließlich Unterordnern.
- **Nach Tag exportieren** – Sobald mindestens ein Tag vorhanden ist, bietet das Exportdialogfeld des Connection-Managers die Option **Zu exportierende Verbindungen**: Behalten Sie die vorab ausgewählten Verbindungen bei oder exportieren Sie **alle Verbindungen mit diesen Tags** – wählen Sie ein oder mehrere Tags aus der Liste aus, die Verbindungsanzahl des Headers folgt der Auswahl live und die Schaltfläche „Exportieren“ bleibt deaktiviert, solange nichts übereinstimmt.

Tippen Sie `tag:production AND linux AND NOT maintenance` im Connection-Manager-Suche ein, um genaue Schlüsselwortnamen zu kombinieren. AND bindet enger als OR und NICHT ausschließt einen Schlüsselwort. Schlüsselwörter werden ohne Rücksicht auf Fälle gesucht.

## Tab-Farbe

Eine **Tab-Farbe** markiert jeden Terminal-Tab einer Verbindung mit einem kleinen farbigen Punkt vor seinem Titel und einem 3 Pixel breiten Rahmen derselben Farbe um sein Terminal, sodass sich ein Produktionsserver auf einen Blick von Testrechnern abhebt. Sie legen sie im Verbindungseditor auf dem Tab *Terminal-Einstellungen* im Abschnitt **Terminal-Verhalten** fest: aktivieren Sie **Tabs dieser Verbindung farbig markieren** und wählen Sie die Farbe. Die Farbauswahl bietet Rot, Orange, Gelb, Grün, Blau, Lila und Grau als benutzerdefinierte Farben an, und jede andere Farbe funktioniert ebenfalls. Der Abschnitt gilt unabhängig davon, ob die Verbindung eigene Terminal-Einstellungen verwendet, und bleibt erhalten, wenn Terminal-Effekte ausgeschaltet sind. Deaktivieren Sie das Kontrollkästchen, um die Farbe zu entfernen.

- **Farbpunkt für Screenreader** — Screenreader nennen die Verbindung, den Farbnamen, den Farbcode und die Herkunft der Farbe.
- **Rahmen um das Terminal** — der Rahmen umschließt den gesamten Tab-Inhalt, einschließlich aller geteilten Bereiche und der Statusleisten. Er belegt auf jeder Seite 3 Pixel, daher ändert das Setzen oder Entfernen einer Farbe die Größe der offenen Terminals der Verbindung, und Vollbildprogramme zeichnen sich neu. Um nur den Punkt zu behalten, schalten Sie **Terminal in der Tab-Farbe seiner Verbindung umrahmen** in den [Fenster-Einstellungen](../reference/settings/window.md#tabs) aus.
- **Sofort wirksam** — Speichern im Connection-Manager färbt die offenen Tabs dieser Verbindung in allen Fenstern neu ein, ebenso die geteilten Bereiche, in denen sie läuft, und das Entfernen der Farbe entfernt Punkt und Rahmen. Dasselbe gilt für eine Ordnerfarbe und für das Verschieben einer Verbindung in einen anderen Ordner. Tabs, die aus einer gespeicherten Verbindung über die Schnellverbindung, **Duplizieren**, **Geschlossenen Tab wieder öffnen** oder ein [Projekt](projects.md) geöffnet werden, zeigen ebenfalls ihre Farbe.
- **Statusfarben bleiben** — der gelbe Tab während des Verbindungsaufbaus und der dunkelrote Tab einer fehlgeschlagenen oder verlorenen Verbindung funktionieren wie bisher; Punkt und Rahmen werden zusätzlich angezeigt und ersetzen sie nie.
- **Geteilte Bereiche anderer Verbindungen** — ein Bereich, den **Rechts teilen (neue Verbindung)** oder **Unten teilen (neue Verbindung)** zu einer Verbindung geöffnet hat, deren Tab-Farbe von der des Tabs abweicht, und jeder von ihm auf demselben Server geteilte Bereich erhält an seinem Rand einen 3 Pixel breiten Rahmen in seiner eigenen Farbe, innerhalb des Tab-Rahmens: Ein Produktionsbereich im Tab eines Testservers ist zum Beispiel rot umrahmt. Dieser Rahmen liegt über dem Rand des Bereichs, ändert also nie die Größe des Terminals, und der [Fokusring](terminal.md#vorgange-aufteilen) des Bereichs rückt nach innen. Wenn Sie auf den Tab zeigen, nennt der Tooltip jede weitere Verbindung einmal. Screenreader nennen für jeden markierten Bereich die Verbindung und die Farbe. Ein Bereich ohne zugewiesene Farbe hat keinen Rahmen. Die Rahmen folgen denselben Regeln wie die Farbe des Tabs, einschließlich Ordner- und Umgebungsfarben, ändern sich mit ihr beim Speichern und verschwinden, wenn **Terminal in der Tab-Farbe seiner Verbindung umrahmen** ausgeschaltet ist.
- **Mit der Verbindung gespeichert** — die Farbe wird in `connections.xml` als `#RRGGBB` gespeichert und bleibt beim Duplizieren, Exportieren und Importieren erhalten. Ein Wert, der keine Hex-Farbe ist, wird ignoriert.
- **Farbe aus dem Ordner** — eine Verbindung ohne eigene Tab-Farbe kann die Farbe ihres Ordners (ihrer Gruppe) im Connection-Manager übernehmen; so lassen sich auch Server markieren, bei denen Sie sich mit einem SSH-Schlüssel und ohne gespeicherte Anmeldeinformationen anmelden. Klicken Sie mit der rechten Maustaste auf den Ordner, wählen Sie **Tab-Farbe...**, aktivieren Sie **Tabs der Verbindungen dieses Ordners farbig markieren** und wählen Sie die Farbe; ein Punkt hinter dem Ordnernamen zeigt sie an, und wenn Sie den Haken entfernen, wird sie entfernt. Unterordner übernehmen die Farbe ebenfalls, sofern sie keine eigene haben; wenn Sie also *Produktion* färben, ist auch *Produktion/DB* markiert, und der Dialog nennt die Farbe, die ein Ordner von einem übergeordneten Ordner übernimmt. Screenreader nennen am Farbpunkt auch den Ordnernamen. Kein Ordner hat eine Farbe, bis Sie eine auswählen.
- **Ordner umbenannt, gelöscht oder neu angeordnet** — beim Umbenennen behält ein Ordner seine Farbe und die Farben seiner Unterordner; benennen Sie ihn in einen Ordner um, der bereits eine Farbe hat, bleibt die Farbe dieses Ordners erhalten. Das Löschen eines Ordners entfernt seine Farbe zusammen mit seinen Verbindungen, sodass ein neuer Ordner gleichen Namens ohne Farbe beginnt. Ziehen Sie eine Verbindung in einen anderen Ordner oder ändern Sie ihre Gruppe im Verbindungseditor, erhalten ihre offenen Tabs sofort die Farbe des neuen Ordners.
- **Farbe aus der Umgebung der Anmeldeinformationen** — eine Verbindung ohne eigene Tab-Farbe und ohne Ordnerfarbe kann die Farbe der Umgebung ihrer gespeicherten Anmeldeinformationen übernehmen, zum Beispiel Rot für jede Verbindung, die sich mit Anmeldeinformationen aus der Produktion anmeldet. Geben Sie der Umgebung in der Anmeldeinformationsverwaltung unter **Umgebungen...** eine Farbe, siehe [Umgebungen und Tab-Farben](security.md#umgebungen-und-tab-farben). Screenreader nennen am Farbpunkt auch den Namen der Umgebung.
- **Welche Farbe gewinnt** — zuerst kommt die eigene Farbe der Verbindung, dann die Farbe ihres Ordners oder des nächsten übergeordneten Ordners mit einer Farbe, dann die Farbe der Umgebung ihrer Anmeldeinformationen. Ordnerfarben werden in `global-settings.xml` gespeichert, nicht bei den Verbindungen, daher nimmt eine exportierte Verbindung die Farbe ihres Ordners nicht mit.

!!! warning "Gemeinsam genutzte Verbindungen bringen ihre eigene Farbe mit"
    Eine [Teamarbeit](teamwork.md)-Verbindung zeigt die Farbe, die in der gemeinsamen Datei steht, sodass derjenige, der diese Datei pflegt, entscheidet, wie ihre Tabs markiert werden. Diese Farbe hat auch Vorrang vor der Farbe Ihrer eigenen Zugangsdaten-Umgebung. Ihre Ordnerfarben gelten nie für Teamwork-Verbindungen, weil die gemeinsame Datei bestimmt, in welchem Ordner sie liegen. Betrachten Sie die Farbe als Hinweis, nicht als Beweis dafür, auf welchem Server Sie sich befinden: Der Tooltip nennt weiterhin die Verbindung, ebenso der Tab-Titel, es sei denn, Sie haben den Tab umbenannt oder seine [Shell hat einen Titel gesetzt](terminal.md#titel-aus-der-shell).

## Protokolle

=== "SSH"
    Standard-SSH über Apache MINA SSHD. Unterstützt Passwort-, Public-Key- und keyboard-interactive-Authentifizierung, Keep-Alive und OSC-8-Hyperlinks für Web- und Mailadressen, die sich mit ++cmd++ / ++ctrl++ + Klick öffnen (siehe [Links in der Terminalausgabe](terminal.md#links-in-der-terminalausgabe)).

=== "Mosh"
    Roaming, latenzfreundlicher Mosh-Transport (mosh4j). Das Mosh-Backend ist in nativen Builds gebündelt; Bestehende Verbindungen benötigen keine Migration.

=== "Mosh-Client (nativ)"
    Roaming Mosh-Sitzung mit dem `mosh-client` Programm, das auf diesem Computer installiert ist, angezeigt in einem Terminal-Tab. korTTY startet die Sitzung über SSH selbst und übergibt dann den Bildschirm an `mosh-client`, das auf dem `PATH` sein muss (installieren Sie es mit Ihrem Systempaketmanager, z. B. Homebrew, apt oder dnf). Eine Verbindung zu einem Server hinter einem [ Sprungserver](jump-server.md) wird verweigert, weil die Mosh-Sitzung über UDP läuft, das der Tunnel des Sprungservers nicht transportieren kann. Mit [ Sitzungs-Isolation](session-isolation.md) kann dieses Protokoll ebenfalls in einer Betriebssystem-Sandbox ausgeführt werden.

=== "Telnet"
    Öffnet ein unverschlüsseltes Terminal über das Netzwerk. Siehe [Telnet-Verbindungen](#telnet-verbindungen) unten.

=== "Lokale Shell"
    Öffnet die **lokale Maschine**-Shell in einem Terminal-Tab (ohne Netzwerk) über einen pty4j-gebackenen Pseudoterminal. Host, Port, Benutzername und Authentifizierung sind nicht erforderlich. Siehe unten [Lokale Shell](#lokale-shell).

=== "Seriell"
    Öffnet ein Terminal auf einem **seriellen Port** dieses Computers (COM-Port, `/dev/ttyUSB0`, ein USB-zu-Seriell-Adapter), mit pro Verbindung einstellbarer Geschwindigkeit, Datenformat, Flusssteuerung und dem, was ++enter++ sendet. Host, Port, Benutzername und Authentifizierung werden nicht verwendet. Siehe [Serielle Verbindungen](serial.md).

## Telnet-Verbindungen

Wählen Sie **Telnet** unter **Protokoll** in der **Schnellverbindung** oder im **Connection-Manager**. Geben Sie einen Hostnamen oder eine IP-Adresse und einen TCP-Port ein. Der Standardport ist `23`. Wenn Sie das Protokoll wechseln, passt korTTY den Standardport an und behält einen individuell eingetragenen Port bei. Falls das Gerät eine Anmeldung verlangt, geben Sie Ihre Anmeldedaten direkt im Terminal ein.

!!! warning "Telnet ist unverschlüsselt"
    Telnet überträgt den gesamten Terminalverkehr im Klartext, einschließlich Ihrer Eingaben bei der Anmeldung. Dialog und Tab kennzeichnen die Verbindung als unverschlüsselt. SSH-Passwort- und Schlüsselfelder, Host-Schlüsselprüfung, SFTP, Tunnel und Jump-Server stehen für Telnet-Profile nicht zur Verfügung.

Die **Terminal-Emulation** bestimmt die lokale Darstellung und den Terminaltyp, den korTTY an den Server meldet. korTTY handelt das Echo mit dem Server aus und übermittelt die Breite und Höhe des Terminals, wenn der Server die Telnet-Fenstergrößenoption akzeptiert. Verwenden Sie **Zeichenkodierung**, wenn ein älteres Gerät eine andere Kodierung benötigt. In der Schnellverbindung finden Sie diese Einstellung im Abschnitt **Verbindungs-Timeout**. Wenn der Server die Verbindung schließt, bietet korTTY an, sie erneut aufzubauen.

Verwenden Sie Telnet für Server oder Netzwerkkonsolen, die Telnet unterstützen. Für Geräte, die direkt am Computer angeschlossen sind, siehe [Serielle Verbindungen](serial.md). Die [Unternehmensrichtlinie](../reference/enterprise-policy.md#rulefeatures) kann Telnet sperren und zulässige Hosts und Ports festlegen. Telnet läuft innerhalb von korTTY. Wenn die Richtlinie eine Prozess- oder Sandbox-Isolierung verlangt, lässt sich die Sitzung nicht öffnen.

## SSH Agent Authentifizierung

För eine SSH-Verbindung wöhlen Sie die Öffentliche-Schlüssellautoren-Authentifizierung und klicken Sie auf **SSH-Agent** neben dem Schlüsseldatei-Feld. Wählen Sie OpenSSH för den laufenden lokalen OpenSSH-Agent (oder das Windows-OpenSSH-Leitungsgerät oder der Unix-`SSH_AUTH_SOCK`-Socket), oder Pageant auf Windows. Die Schnellverbindungsschlüsselwählern bietet diese Agenten ebenfalls an. Der Agent speichert die privaten Schlüssel und signiert die Authentifizierungsanfragen lokal. korTTY ermöglicht keine SSH-Agent-Forwarding. Der Agent muss bereits laufen mit einer geeigneten Identität geladen sein und kann nach Bedarf für Genehmigung oder Hardware-Schlüsselinteraktion nach seiner eigenen Konfiguration fragen.

Agentauthentifizierung funktioniert für SSH-Terminals, isolierte Sitzungsarbeiter, SFTP, Überwachung, Tunnel und geplante SSH-Verbindungen. Für eine externe Rsync-Aufgabe mit Pageant startet man Pageant mit `--openssh-config ~/.ssh/pageant.conf` (verwenden Sie den tatsächlichen absoluten Dateipfad auf Windows), und installiert Windows OpenSSH. korTTY liest die generierte lokale `IdentityAgent`-Röhre aus diesem Datei.

## SSH-Hostschlüsselüberprüfung

Interactive Terminal- und SFTP-Verbindungen verwenden denselben TOFU-Hostschlüsselspeicher (Trust-on-First-Use). Mosh verwendet es auch für den SSH-Bootstrap. Die Vertrauenswürdigkeit wird durch den normalisierten Hostnamen und Port bestimmt, sodass verschiedene gespeicherte Verbindungen zum selben Endpunkt eine gemeinsame Entscheidung treffen.

Bei der ersten Verbindung zeigt korTTY den Schlüsselalgorithmus und den OpenSSH-SHA-256-Fingerabdruck an. Verifizieren Sie diesen Fingerabdruck mit dem Serveradministrator, bevor Sie **Ja** auswählen; **Nein** ist die sichere Standardeinstellung. Ein übereinstimmender Schlüssel wird bei späteren Verbindungen stillschweigend akzeptiert. Wenn der Server einen anderen Schlüssel präsentiert, blockiert korTTY die Verbindung hart, zeigt den erwarteten und angebotenen Fingerabdruck an und versucht nicht erneut, da ein wiederholter Versuch einen möglichen Man-in-the-Middle-Angriff nicht lösen kann. Ein geänderter Schlüssel wird niemals automatisch ersetzt.

Wenn ein Server legitimerweise neu aufgebaut wurde, bietet die Warnung „SSH-Host-Schlüssel wurde geändert“ eines Terminal-Tabs oder des SFTP-Managers neben **Schließen**, das die Standardauswahl bleibt, die Option **Prüfen und ersetzen…** an. Die Prüfung zeigt den derzeit vertrauenswürdigen Schlüssel und den neuen Schlüssel, jeweils mit ihrem Algorithmus und SHA-256-Fingerabdruck. **Schlüssel ersetzen und verbinden** bleibt deaktiviert, bis Sie **Ich habe den neuen Fingerabdruck mit dem Serveradministrator verifiziert** ankreuzen, und **Abbrechen** ist die Standardtaste, sodass ++enter++ niemals bestätigt. Nach Ihrer Bestätigung ersetzt korTTY den vertrauenswürdigen Key und die gleiche Verbindung bleibt aktiv. Der Ersatz gelingt nur, solange der vertrauenswürdige Key noch derselbe ist, den Sie überprüft haben: wenn ein anderes Fenster ihn in der Zwischenzeit geändert oder entfernt hat, bleibt die Verbindung blockiert und Sie verbinden sich erneut, um den aktuellen Key zu prüfen. Ein geänderter Key eines Jump-Servers erhält die gleiche Prüfung, wenn die Verbindung von einem Terminal-Tab oder dem SFTP-Manager geöffnet wurde.

Andere Verbindungen bieten niemals die Ersetzung an, sodass nichts ohne Ihre Aufmerksamkeit auf einen Prüfdialog wartet: das SSH-Bootstrap von Mosh-Sitzungen, Remote-Editoren und Bildbetrachter, die mit einem Projekt wiederhergestellt wurden, sowie andere Hintergrundübertragungen. Ihre Benachrichtigung verweist stattdessen auf **Konfiguration → Sicherheit → Bekannte Hosts…**. Während eine Unternehmensrichtlinie `enforce-host-key-check` setzt, kann korTTY weder einen vertrauenswürdigen Key ersetzen noch entfernen; die Benachrichtigung sagt dies, und Ihr Administrator muss den Key aktualisieren.

**Konfiguration → Sicherheit → Bekannte Hosts…** listet jeden vertrauenswürdigen Schlüssel mit Host, Port, Algorithmus, SHA-256-Fingerabdruck und dem Zeitpunkt der Vertrauensstellung. Das Suchfeld filtert nach Host, Port, Algorithmus oder Fingerabdruck und ignoriert die Groß-/Kleinschreibung. **Entfernen…** fordert eine Bestätigung an, wobei **Nein** die Standardauswahl ist, und löscht den Schlüssel nur, wenn er noch den angezeigten Fingerabdruck besitzt; die nächste Verbindung zu diesem Server zeigt erneut die Erstverwendungsmeldung an. Wenn der Speicher nicht gelesen werden kann, zeigt das Dialogfeld den Fehler an und bietet keine Aktionen.

Das erste Benutzerprompt kann für Hosts, bei denen es nicht gewünscht ist, deaktiviert werden – setzen Sie **Host-Key-Prüfung** im Verbindungsersteller auf der *Verbindung*-Registerkarte oder in der Schnellverbindung (**Standard verwenden** / **Verifizieren** / **Nicht verifizieren**), pro Gruppe über das Kontextmenü des Connection-Managers oder global unter **Einstellungen → Terminal**. Die Entspannung ist auf Akzeptanz neuer beschränkt: Ein unbekannter Schlüssel wird ohne Prompt festgelegt, ein Schlüssel, der von einem bereits für diesen Host festgelegten abweicht, wird jedoch weiterhin blockiert. Siehe [Entspannung der Host-Key-Prüfung](security.md#lockere-uberprufung-des-hostschlussels).

Die interaktiven Pins werden atomar in `~/.kortty/ssh-host-keys.properties` gespeichert, wobei ein Cross-Process-Locking verwendet wird, sodass zwei korTTY-Fenster sich nicht gegenseitig überschreiben können. Das Entfernen des letzten vertrauenswürdigen Schlüssels löscht die Datei, die korTTY als leeren Speicher behandelt. Diese auf Endpunkten basierenden Pins sind getrennt von den auf der Verbindungs-ID basierenden Pins, die vom unbemannten JobScheduler SSH, SFTP und Rsync verwendet werden.

Wenn eine neue geteilte Verbindung geöffnet wird, wird der SSH-Handshake auf einem Worker ausgeführt, während ein Fortschrittsdialog dafür sorgt, dass die JavaFX-Schnittstelle reagiert. Dadurch können sowohl die Hostschlüsselbestätigung als auch die interaktive Tastaturauthentifizierung abgeschlossen werden, ohne dass die Benutzeroberfläche blockiert wird.

## Lokale Shell

Eine **Lokale Shell**-Verbindung erzeugt ein lokales Pseudo-Terminal (PTY) auf Ihrem eigenen Computer, anstatt eine Verbindung zu einem Remote-Host herzustellen. Sie ist sowohl in der **Schnellverbindung** als auch im **Connection-Manager** auswählbar; für diese Verbindungen sind Host, Port, Benutzername und Authentifizierung nicht erforderlich (und in den Dialogen deaktiviert), und es wird keine Passwortabfrage angezeigt.

### Eine Shell auswählen

| Plattform | Optionen |
| --- | --- |
| Windows | **PowerShell** (Standard) oder **cmd.exe**. **Git Bash**, **Cygwin** und **WSL** werden ebenfalls als Voreinstellungen angeboten – allerdings nur, wenn sie tatsächlich installiert sind (Git Bash/Cygwin werden über ihre üblichen Installationsorte / `PATH` erkannt; WSL erscheint nur, wenn `wsl.exe` vorhanden und mindestens eine Distribution installiert ist). |
| macOS / Linux | **Zsh** und **Bash** werden auf macOS angeboten und **Bash** auf Linux (**ksh** auf Solaris), wobei der erste für eine neue Verbindung ausgewählt wird. Ein **Eigener Befehl** leer gelassen startet Ihr `$SHELL`, wobei auf `/bin/zsh` oder `/bin/bash` zurückgegriffen wird. |

Ein Freiformfeld **Benutzerdefinierter Befehl** akzeptiert jede ausführbare Datei mit Argumenten (z. B. `pwsh.exe`, `wsl.exe -d Ubuntu`, ein Git-Bash-Pfad) und ein optionales **Startverzeichnis** kann festgelegt werden. Der Befehlsparser erkennt Anführungszeichen, sodass Shell-Pfade, die Leerzeichen enthalten – wie `"C:\Program Files\Git\bin\bash.exe"` – korrekt gestartet werden.

**Shell-Integration automatisch hinzufügen**, unterhalb des Startverzeichnisses startet bash, zsh oder fish mit korTTY's [Shell-Integration](shell-integration.md#local-shells) ohne ein Snippet in Ihren Startdateien, die korTTY nie ändert: die Shell führt zuerst Ihre eigenen Startdateien aus und dann den Snippet von korTTY, sodass Sie zwischen Prompten wechseln und sehen können, wie jeder Befehl beendet wurde. Es ist deaktiviert, bis Sie es aktivieren; die Zeile darunter sagt, wann die ausgewählte Shell es nicht erhalten kann, und es gilt nie für SSH- oder Mosh-Verbindungen oder für über Teamwork geteilte Verbindungen; ein Export lässt es zurück. Während **Verwenden Sie die Befehlsmarkierungen von Shells, die für die Shell-Integration eingerichtet sind (OSC 133).** in *Einstellungen → Terminal* ausgeschaltet ist, bleibt das Kästchen anklickbar, aber die Zeile darunter sagt, dass korTTY nichts hinzufügt, bis die Einstellung wieder aktiviert ist.

Wenn korTTY über sein Flatpak-Paket ausgeführt wird, wird die lokale Shell auf dem Host über `flatpak-spawn --host` gestartet, einschließlich des ausgewählten Startverzeichnisses und des Terminalgebietsschemas. Das Paket verfügt über Host-Dateisystemzugriff, sodass Terminaldateiaktionen Hostpfade verwenden können. Da die Sandbox-seitige Prozess-ID zu `flatpak-spawn` und nicht zur Host-Shell gehört, verwendet die Verfolgung des aktuellen Verzeichnisses vertrauenswürdige absolute Eingabeaufforderungspfade, anstatt `/proc/<pid>/cwd` zu lesen. Wenn kein sicherer Hostpfad eingerichtet werden kann, werden pfadabhängige Aktionen mit einem expliziten Fehler beendet.

### Ausführen unter einem anderen Windows-Benutzerkonto

Wählen Sie in der Schnellverbindung unter Windows **Lokale Shell** und dann **Ausführen als**. **Aktueller Benutzer (korTTY-Tab)** startet wie gewohnt ein Terminal. **Administrator** öffnet die ausgewählte Shell nach Bestätigung der Windows-Benutzerkontensteuerung direkt in einem korTTY-Tab. Unter **Anderer Benutzer** geben Sie ein Windows-Konto wie `DOMAIN\user` oder `.\Administrator` ein. Windows fragt in einem Anmeldedialog nach dem Kennwort. Alle drei Optionen verwenden das integrierte Terminal, wobei Sitzungen mit erhöhten Rechten oder einem anderen Konto entsprechend gekennzeichnet sind. Die Benutzerauswahl gilt für die aktuelle Sitzung und wird nicht in der Verbindung gespeichert. Der Prozess des anderen Kontos verwendet dessen Umgebung und Home-Verzeichnis, sofern kein Startverzeichnis angegeben ist.

### Terminalfunktionen in lokalen Shells

Terminal-Logging und -Aufzeichnung sowie die KI-Eingabe/Daten-Hooks funktionieren für lokale Shells über eine gemeinsame `ObservableTtyConnector`-Schnittstelle. Getippte und eingeklebte Agentenanfragen nutzen denselben byteebenen Eingabepfad, und Terminaldateiaktionen sowie lokale Agentenläufe folgen dem aktuellen Verzeichnis der interaktiven Shell. Bei macOS/Linux wird das Prozessverzeichnis des lokalen Systems verwendet. Auf Windows melden cmd und Git Bash das native Arbeitsverzeichnis mit ihrem Prompt zurück, und PowerShell verwendet absolute Prompt-Pfade. WSL, Cygwin und benutzerdefinierte Befehle werden im besten Fall unterstützt, wenn ihr Shell-Pfad-Namespace vom Dateisystem des Hosts abweicht. Falls ein Verzeichnis nicht sicher abgebildet werden kann, meldet korTTY einen Fehler. Funktionen, die von einem SSH-Kanal abhängen, bleiben SSH-Only.

!!! note "AI Agent in lokalen Shells"
    Der **KI-Agent** und die **KI-Planung** laufen ebenfalls in lokalen Shells unter Windows, macOS und Linux – siehe [KI-Assistenz](ai-assistant.md#ai-agent-und-ki-planung).

Eine lokale Shell kann ebenfalls von korTTY und den anderen Tabs isoliert werden, in ihrem eigenen Prozess oder in einer Betriebssystem-Sandbox, mit der **Isolation** Einstellung ihrer Verbindung oder ihres Ordners; siehe [Sitzungs-Isolierung](session-isolation.md). Eine sandboxed lokale Shell speichert ihre Historie und temporären Dateien in einem eigenen Ordner, der beim Ende der Sitzung entfernt wird.

## Tunnels und Sprungserver

- **SSH-Tunnel** – Ports über die Verbindung weiterleiten: **lokal** (`-L`), **remote** (`-R`) oder **dynamisch / SOCKS** (`-D`).
- **Jump-Server (Bastion)** – Leiten Sie die Verbindung über einen Zwischenhost weiter; Sowohl SSH-Terminal- als auch SFTP-Sitzungen springen darüber. Siehe [Jump Server](jump-server.md).

![Jump server flow](../assets/diagrams/jump-server-flow.svg)

## Import von anderen Clients

**Verbindungen → Importieren…** liest Verbindungsdateien von **MTPuTTY**, **MobaXterm** und **PuTTY Connection Manager**, mit Gruppenfilterung und Anmeldeinformationsverarbeitung.

Telnet-Verbindungsdaten lassen sich als PuTTY Connection Manager CSV oder als MobaXterm-Lesezeichen importieren und exportieren. Verwenden Sie das native korTTY-XML-Format, um korTTY-spezifische Einstellungen wie Terminal-Emulation und Zeichenkodierung zu erhalten.

Beide Eingabepunkte akzeptieren auch OpenSSH-Konfigurationsdateien mit den Namen `config`, `*.sshconfig` oder `*.conf`. Der Importer löst explizite Host-Aliase, Wildcard-Standardwerte, HostName, Benutzer, Port, die erste Identitätsdatei, das Standard-`IdentityAgent SSH_AUTH_SOCK`-Einstellung und kommagetrennte oder verschachtelte Proxy-Jump-Aliase und -Adressen. Top-Level-Include-Dateien, einschließlich Dateinamen-Globen, werden relativ zur ausgewählten Konfigurationsverzeichnis gelesen. Match-B blocks, ProxyCommand, bedingte Einschlüsse, cyclische Proxy-Jump-Routen und spezielle Identitätsagent-Sockets erfordern manuelle Einstellung; der Import berichtet über einen Fehler anstatt direkt zu verbinden. Identitätsdateien bleiben auf dem Disk und jede Schlüsselpassphrase muss separat konfiguriert werden.

!!! note "Mehr folgt"
    Diese Seite ist Teil des Scaffolded-Anleitungs. Als nächstes wird die vollständige Funktionsbibliothek – SFTP, Snippets, JobScheduler, KI-Assistent und -Tools, Terminalaufzeichnung, Sicherheit und die vollständigen Einstellungstabellen – ausgefüllt.
