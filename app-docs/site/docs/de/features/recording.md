---
title: Terminalaufzeichnung
---

# Terminalaufzeichnung

KorTTY zeichnet Terminalsitzungen als kompakte Wiedergabedateien mit optionaler Farberfassung und Videoexport auf. Sitzungsaufzeichnungen erfassen Änderungen des Bildschirmzustands und Zeitereignisse ohne kontinuierliche Pixelerfassung, wodurch sie effizient und portabel sind.

## Aufnahmeformat und Speicherung

Die Terminalaufzeichnung speichert Sitzungsdaten in komprimierten JSONL-Wiedergabedateien, eine pro Terminal-Tab-Sitzung:

- **Wiedergabedateiformat**: `.korttyrec.jsonl.gz` (JDK/GZIP-Streaming-komprimiert)
- **Legacy-Format**: `.korttyrec.jsonl`-Dateien bleiben lesbar (unkomprimiert)
- **Standardspeicher**: `~/.kortty/recordings`
- **Inhalt**: Änderungen des Bildschirmstatus, Zeitereignisse und optionale Farbläufe
- **Video**: Nie direkt aufgezeichnet; WebM/VP9 und MKV/FFV1 Dateien stammen nur aus [Ein Replay exportieren](#videos-exportieren)

!!! note
    Aufnahmen erfassen nicht kontinuierlich Pixel und werden nicht über das Netzwerk gestreamt. Die Dateigröße hängt von der Aktivitätsstufe ab und davon, ob die Farberfassung aktiviert ist.

## Konfiguration

### Aufnahme aktivieren

Um die Aufzeichnung nach jedem App-Neustart verfügbar zu machen:

1. Öffnen Sie **Einstellungen > Video**
2. Aktivieren Sie **Terminalaufzeichnung nach App-Neustart aktivieren**
3. Klicken Sie auf **Speichern**

Klappen Sie oben in der Videoverwaltung **Einstellungen** auf, um die Aufnahme zu konfigurieren und den ffmpeg-Status zu prüfen. So aktivieren Sie die Aufnahme bis zum Beenden von korTTY.

1. Öffnen Sie **Tools > Video-Manager**
2. Wählen Sie **Terminalaufzeichnung für diese App-Sitzung aktivieren**
3. Klicken Sie auf **Speichern**

### Speicher und Verhalten konfigurieren

Legen Sie unter **Tools > Video Manager** die folgenden Optionen fest:

| Option | Beschreibung |
|--------|-------------|
| **Speicherpfad** | Verzeichnis, in dem Wiedergabedateien gespeichert werden (Standard: `~/.kortty/recordings`) |
| **Standardbereich** | Aufzeichnung des aktiven Splits nur oder des gesamten Tabs |
| **Bei inaktivem Terminal automatisch pausieren** | Aufzeichnung anhalten, wenn das Terminal inaktiv ist |
| **Inaktivitätsschwelle (Sekunden)** | Sekunden Inaktivität vor Pausieren (Standard: 20) |
| **Terminalfarben in neuen Aufnahmen erfassen** | Terminalstil pro Zelle in neue Aufnahmen einbeziehen |
| **ffmpeg-Pfad** | Pfad zur lokalen `ffmpeg`-Binärdatei für den Videoexport |

!!! tip
    Aktivieren Sie die Farberfassung *vor* der Aufnahme, wenn Sie möchten, dass exportierte Videos die Terminalfarben genau wiedergeben. Vorhandene Aufnahmen ohne Farbdaten können weiterhin exportiert werden, die Farben bleiben jedoch nicht erhalten.

### ffmpeg-Konfiguration

Der Videoexport erfordert eine lokale `ffmpeg`-Installation:

1. Geben Sie unter **Tools > Video Manager** den vollständigen Pfad zu `ffmpeg` ein (oder lassen Sie das Feld leer, um die automatische Erkennung zu ermöglichen).
2. Klicken Sie auf **Prüfen**, um die Verfügbarkeit zu überprüfen
3. Wenn `ffmpeg` nicht gefunden wird, bleibt der Videoexport deaktiviert, aber die Wiedergabewiedergabe und andere Funktionen funktionieren normal

Wenn sich `ffmpeg` unter macOS und Linux in Ihrem PATH befindet, erkennt KorTTY es automatisch. Unter Windows müssen Sie möglicherweise den vollständigen Pfad angeben.

## Eine Sitzung aufzeichnen

### Aufnahme starten

1. Öffnen oder fokussieren Sie eine SSH-Terminal-Registerkarte
2. Wenn die Aufzeichnung aktiviert ist, klicken Sie in der Terminalleiste auf **Aufzeichnung starten** oder:
   - Wählen Sie **Extras > Terminalaufzeichnung starten/stoppen**, oder
   - Press ++ctrl+shift+e++ (++cmd+shift+e++ auf macOS)
3. Wenn die Registerkarte geteilte Anschlüsse enthält, wählen Sie:
   - **Aktive Teilung** – Nur den fokussierten Terminalbereich aufzeichnen
   - **Whole tab** — alle sichtbaren Aufteilungen aufzeichnen

Das Steuerelement in der Terminalleiste ist ausgeblendet, bis die Aufzeichnung aktiviert oder der Menüpunkt/die Verknüpfung verwendet wird.

Eine [Inkognito-Sitzung](session-isolation.md#inkognito-sitzungen) wird nie aufgezeichnet: Wenn man in einer startet, erscheint die Meldung *Incognito-Sitzungen werden nicht aufgezeichnet.* stattdessen.

### Stoppen Sie die Aufnahme

- Klicken Sie in der Terminalleiste auf **Aufnahme beenden**, oder
- Press ++ctrl+shift+e++ (++cmd+shift+e++ auf macOS)

### Mehrere Segmente

Starten und stoppen Sie die Aufnahme so oft wie nötig auf derselben Registerkarte. Alle Segmente werden an dieselbe Wiedergabedatei angehängt, bis die Registerkarte geschlossen wird. Bei jedem Aufnahmestart/-stopp wird ein neues Segment in der Datei erstellt.

## Videos exportieren

Das Standardformat **HTML** erstellt eine einzelne Offline-Datei mit Browserplayer, Zeitleiste, Wiedergabegeschwindigkeit und anklickbaren Abschnitten. Die Datei enthält komprimierten Terminaltext und die Beschriftungen überlappender Abschnitte. Ziehen Sie in einem aktuellen Browser mit der Maus über den Text, um die Wiedergabe anzuhalten und den Text zu kopieren. Das Terminal passt sich automatisch dem Browserfenster an. Wählen Sie **Vollbild**, um den gesamten Bildschirm zu nutzen, und drücken Sie Esc zur Rückkehr. Sie können **Pausen überspringen** im Browser jederzeit umschalten. Zeitleiste und Abschnitte verwenden die ursprünglichen Zeiten relativ zum Schnittbeginn. Öffnen Sie die Datei direkt in einem Browser mit aktiviertem JavaScript. WebM und MKV benötigen ffmpeg.

### Exportoptionen

1. Öffnen Sie **Tools > Video-Manager**
2. Wählen Sie eine `.korttyrec.jsonl.gz`-Wiedergabedatei aus
3. Prüfen Sie, ob ffmpeg den gewünschten Encoder unterstützt
4. Klicken Sie auf **Exportieren**. Wählen Sie für ein ZIP-Archiv mit AES-256 einen gespeicherten Zugang mit Passwort oder für eine .gpg-Datei einen gespeicherten GPG-Empfänger. GPG erfordert eine lokale gpg-Installation. Entschlüsseln oder entpacken Sie die Datei vor der Wiedergabe. Lassen Sie die Verschlüsselung für die direkte Wiedergabe ausgeschaltet.
5. Im Exportdialog:
   - Wählen Sie **Gesamte Aufzeichnung exportieren** oder geben Sie einen benutzerdefinierten Zeitraum an
   - Ziehen Sie die beiden Marken unter der Vorschau oder klicken Sie an der Abspielposition auf **Start** und **Ende**. Geben Sie genaue Zeiten im Format MM:SS.mmm ein. Spielen Sie den Abschnitt zur Kontrolle ab. **Pausen überspringen** begrenzt die Dauer jedes Bildes nach dem Schnitt auf zwei Sekunden. Die Auswahl gilt nur für diesen Export.
   - Werte, die über die Wiedergabedauer hinausgehen, werden abgelehnt
   - Wählen Sie, ob **Terminalfarben einbezogen werden** (nur verfügbar, wenn die Wiedergabe Farbdaten enthält)
   - Wählen Sie das Ausgabeformat: **WebM/VP9** oder **MKV/FFV1**
   - Wählen Sie den Ausgabeort

### Exportfortschritt

Während des Exports wird in einem Fortschrittsdialog Folgendes angezeigt:

- Aktuelle Phase (Frame-Rendering, Videokodierung)
- Fortschrittsbalken
- Geschätzte verbleibende Zeit

Beim Export wird die aufgezeichnete Terminalgeometrie verwendet, um das Zuschneiden breiter Terminalbildschirme zu vermeiden. Wenn die Geometrie nicht verfügbar ist, berechnet KorTTY eine Legacy-Fallback-Größe.

## Aufnahmen ansehen und verwalten

### Sehen Sie sich eine Wiederholung an

Suchen Sie über der Liste nach Namen, Kategorien oder Text in den Notizen. Auch Teile eines Begriffs werden gefunden. Groß- und Kleinschreibung spielt keine Rolle. Leeren Sie das Suchfeld, um alle Aufnahmen zu sehen. Wählen Sie links eine Aufnahme aus, um rechts die Vorschau zu sehen. Ziehen Sie die Trennlinie, um die Größe der Vorschau anzupassen. Ziehen Sie den Regler auf der Zeitleiste vor oder zurück, um die Terminalausgabe zu prüfen. Beim Loslassen läuft die Wiedergabe weiter, wenn sie vorher lief. War sie angehalten, bleibt das gewählte Bild stehen. Ein Doppelklick auf eine Aufnahme öffnet den Player und startet die Wiedergabe. Die Vorschau funktioniert ohne ffmpeg. Aktivieren Sie **Pausen überspringen** in der Vorschau oder im Player, um jedes Bild bei normaler Geschwindigkeit höchstens zwei Sekunden anzuzeigen. Die Zeitleiste zeigt die ursprünglichen Zeitangaben. korTTY speichert die Auswahl sofort für beide Ansichten. Die Option ist standardmäßig ausgeschaltet.

So öffnen Sie ein separates Fenster für genaue Zeitsprünge.

1. Öffnen Sie **Tools > Video-Manager**
2. Wählen Sie eine `.korttyrec.jsonl.gz`-Wiedergabedatei aus
3. Klicken Sie auf **Anzeigen**, um die Wiedergabe im integrierten Viewer zu öffnen
4. Verwenden Sie die Timeline-Steuerelemente:
   - **Timeline-Schieberegler** – Ziehen Sie ihn, um zu einer beliebigen Position zu springen
   - **Zeitsprung** – Geben Sie `5` für Minute 5 und `5:30` für 5 Minuten 30 Sekunden ein
   - **Geschwindigkeit** – Stellen Sie die Wiedergabegeschwindigkeit zwischen 1x und 20x ein

### Markierte Abschnitte

Klappen Sie **Markierte Abschnitte** unter der Vorschau auf. Ziehen Sie die Marken oder wählen Sie **Start** und **Ende** an der Abspielposition. Geben Sie bei Bedarf eine Notiz ein und klicken Sie auf **Hinzufügen**. Wählen Sie einen gespeicherten Abschnitt aus, um ihn anzuspringen. **Speichern** aktualisiert den Abschnitt und **Löschen** entfernt ihn. Klappen Sie den Bereich zu, um die gesamte Aufnahme abzuspielen. Im Exportdialog übernimmt die Auswahl eines Abschnitts beide Schnittmarken.

### Notizen und Kategorien

Wählen Sie eine Aufnahme und klicken Sie auf **Notizen und Kategorien**. Suchen Sie nach Kategorien und markieren Sie beliebig viele. Die Auswahl bleibt beim Filtern erhalten. Geben Sie einen neuen Namen ein und wählen Sie **Hinzufügen**, um ihn zu markieren. Geben Sie Notizen ein und klicken Sie auf **Speichern**. Entfernen Sie das Häkchen und speichern Sie, um eine Zuordnung aufzuheben. **Löschen** entfernt eine Kategorie sofort aus dem Katalog des Ordners. Ist sie noch zugewiesen, zeigt der Dialog alle betroffenen Aufnahmen an. Die Kategorien erscheinen unter dem Namen der Aufnahme. Bewegen Sie den Mauszeiger über den Eintrag, um die Notizen zu lesen. Leeren Sie beide Felder und speichern Sie, um die Angaben zu entfernen.

korTTY speichert die Angaben in einer lokalen .metadata.json-Datei neben der Aufnahme. Beim Umbenennen oder Löschen in der Videoverwaltung wird die Begleitdatei ebenfalls umbenannt oder gelöscht. Kopieren Sie bei einer manuellen Übertragung beide Dateien zusammen.

### Eine Wiederholung umbenennen

1. Wählen Sie unter **Tools > Video-Manager** eine Wiedergabe aus.
2. Klicken Sie auf **Umbenennen**
3. Geben Sie einen neuen Dateinamen ein
4. Die Datei wird im Speicherordner umbenannt

### Eine Wiederholung löschen

1. Wählen Sie unter **Tools > Video-Manager** eine Wiedergabe aus.
2. Klicken Sie auf **Löschen**
3. Bestätigen Sie den Löschvorgang

## Aufzeichnung von Ereignissen und JSONL-Format

Wiedergabedateien enthalten zeitgestempelte Ereignisse im JSONL-Format (ein Ereignis pro Zeile, gzip-komprimiert). Das dekomprimierte JSONL kann Folgendes enthalten:

| Veranstaltung | Beschreibung |
|-------|-------------|
| `recording_start` | Aufnahmesitzung hat begonnen |
| `screen` | Änderung des Bildschirmstatus (kann `styleRuns` mit Vordergrund-/Hintergrundwerten umfassen) |
| `auto_pause` | Aufnahme wegen Inaktivität pausiert |
| `auto_resume` | Aufnahme nach Inaktivität fortgesetzt |
| `recording_stop` | Aufnahme manuell gestoppt |
| `session_closed` | Terminal-Tab geschlossen |

Jedes Bildschirmereignis umfasst Terminalinhalte, Abmessungen und optionale Farbstilläufe. Text innerhalb eines anklickbaren OSC-8-Links wird mit den Farben, dem Fettdruck und der invertierten Darstellung aufgezeichnet, mit denen er ausgegeben wurde, auch wenn sie sich mitten im Link ändern.

## Tipps und Best Practices

- **Große Terminalfenster**: Die Terminalgeometrie wird aufgezeichnet, sodass Breitbildschirme ohne Beschneiden korrekt exportiert werden
- **Farbgenauigkeit**: Aktivieren Sie die Farberfassung vor der Aufnahme, wenn Sie Videos mit Terminalfarben exportieren möchten
- **Leerlaufpause**: Die automatische Pause hilft, die Dateigröße bei langen Leerlaufzeiten zu reduzieren; Aktivieren Sie es, es sei denn, Sie müssen das genaue Timing beibehalten
- **Split-Scope-Auswahl**: Wählen Sie bei jedem Aufzeichnungstart Ihren Aufnahmebereich (aktiver Split vs. ganzer Tab), um Ihrem Arbeitsablauf zu entsprechen.
- **Legacy-Dateien**: Alte `.korttyrec.jsonl`-Wiedergabedateien (unkomprimiert) sind im Video-Manager weiterhin lesbar