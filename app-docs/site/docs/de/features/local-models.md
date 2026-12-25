---
title: Lokale Modelle (llama.cpp und MLX)
---

# Lokale Modelle (llama.cpp und MLX)

korTTY kann lokale Sprachmodelle direkt über integrierte, modellspezifische Sidecar-Server ausführen: [GGUF](https://github.com/ggml-org/ggml/blob/master/docs/gguf.md) Modelle durch die angehefteten [lama.cpp](https://github.com/ggml-org/llama.cpp) `llama-server` auf jeder Plattform und – auf Apple Silicon Macs – [MLX](https://github.com/ml-explore/mlx) Modelle durch die offizielle [mlx-lm](https://github.com/ml-explore/mlx-lm) Server. Sie benötigen weder LM Studio, Ollama noch ein Cloud-Inferenzkonto für lokale Chat-, Text-, Codierungs-, Übersetzungs- und Einbettungs-Workloads.

Öffnen Sie **KI > KI-Manager**. Wählen Sie oben **Lokale Modelle** oder **Profile** oder **Kontext > Lokale KI**.

- **Local Models** installiert, importiert, konfiguriert, startet, stoppt und entfernt lokale Modellregistrierungen (GGUF überall, zusätzlich MLX auf Apple Silicon).
- **Lokale KI** weist Profile den Profil-Rollen Text/Übersetzung, Coding und Profil für den KI-Agenten sowie den KI-Zusammenfassungen des Sitzungsjournals zu (**Profil-Rollen**), wählt das RAG-Einbettungsmodell aus und erfasst die Aktualisierungsrichtlinie der llama.cpp-Laufzeit sowie das bevorzugte Backend (**Lokale Laufzeit**) und speichert ein optionales Hugging Face token (**Hugging Face**).
- **Profiles** erstellt ein **Integrated llama.cpp**- oder **Integrated MLX (Apple Silicon)**-Profil für ein installiertes Modell und steuert dessen Prompt-Optimierungsvoreinstellung.

Jede Aktionsschaltfläche auf der Registerkarte trägt ein entsprechendes Symbol (Installieren, Assistent, Importieren, Konfigurieren, Als Standard festlegen, Starten, Stoppen, Entfernen, Aktualisieren, Suchen, Weitere laden, Herunterladen, Anhalten, Abbrechen), und die Pausensteuerung wechselt während eines Downloads zwischen den Symbolen „Pause“ und „Fortsetzen“.

**Meine Modelle** öffnet sich in der Ansicht **Kacheln**. Wählen Sie ein Modell, um Kontextgröße, GPU-Layer und Leerlaufzeit anzupassen. **Speichern** beendet den inaktiven Server vor der Aktualisierung. Eine laufende Anfrage blockiert die Änderung. Bei MLX ist nur die Leerlaufzeit einstellbar. **Konfigurieren** öffnet den vollständigen Editor. Wechseln Sie für Mehrfachauswahl, Entfernen und Aktivitätsprotokoll zur **Liste**.

![My models](../assets/screenshots/ai/local-model-cards.png)

Die Ressourcenleiste zeigt die RAM-Belegung und den Speicherplatz auf dem Laufwerk des Modellverzeichnisses. Die VRAM-Werte stammen von unterstützten NVIDIA-Treibern mit nvidia-smi. Ein Strich kennzeichnet fehlende Messwerte. Die Diagramme zeigen den Verlauf bei geöffneter Ansicht.

**Modelle vergleichen** zeigt alle installierten Modelle oder die gemeinsam in der Liste ausgewählten Modelle. **Nur Unterschiede** blendet identische Zeilen aus. Dateigrößen und RAM-Schätzungen sind Näherungswerte, besonders bei aufgeteilten Dateien. Wählen Sie einen Modellnamen, um zu seinen Einstellungen zurückzukehren.

Die **Bibliothek** durchsucht Hugging Face. Filtern Sie nach Größe und Kompatibilität und wählen Sie eine Quantisierung für die Speicherschätzung. **Downloads** zeigt die aktuelle Datei, die Übertragungsrate und die Warteschlange. Bestätigen Sie weitere Downloads, um sie einzureihen. Sie können wartende Einträge einzeln vorziehen oder abbrechen. Beim Schließen des Managers wird die Warteschlange geleert.

![Local Models showing the sortable Hugging Face browser with format filter and a GGUF download in progress](../assets/screenshots/ai/local-models.png)

## Laufzeiten

Öffnen Sie **Laufzeiten** und wählen Sie die Karte für llama.cpp oder auf Apple Silicon auch MLX. Jede Karte zeigt die installierte Version, das Backend und den Status. Vor der Installation sehen Sie das geplante Backend. Bei **Auto** verwendet llama.cpp unter macOS Metal und unter Windows und Linux die CPU. MLX verwendet Metal.

- **Runtime installieren** oder **Runtime-Update prüfen/installieren** lädt herunter, überprüft und aktiviert das neueste kompatible Paket aus dem signierten stabilen Kanal — den llama.cpp-Index für die llama-Reihe, den `mlx-stable`-Index für die MLX-Reihe.
- **Lokales Paket importieren…** installiert eine Laufzeitpaketdatei (`.zip`), ohne sie herunterzuladen, beispielsweise auf einem Air-Gap-Computer. Die Datei wird nur akzeptiert, wenn ihr SHA-256 mit einem nicht widerrufenen Eintrag des Ed25519-signierten stabilen Index für die aktuelle Plattform übereinstimmt; Alles, was nicht vom signierten Kanal veröffentlicht wird, wird abgelehnt. Das verifizierte Paket durchläuft dann genau die gleichen Installationsmechanismen wie ein Download (Extraktionshärtung, Integritätsprüfung, Aktivierung nur im Leerlauf).
- **Remove** löscht die ausgewählte Laufzeit nach Bestätigung. Beiwagen müssen im Leerlauf sein; Installierte Modelle bleiben registriert, können aber nicht gestartet werden, bis eine Laufzeit erneut installiert wird, und die Sperrliste überlebt die Entfernung, sodass ein zurückgezogenes Paket auch bei Neuinstallationen blockiert bleibt.

!!! note "Speicher- und Netzwerkzugriff"
    Die Modellinferenz bleibt auf diesem Computer. korTTY kontaktiert Hugging Face nur, wenn Sie nach einem von Ihnen genehmigten Modell suchen oder es herunterladen. Öffentliche Repositories funktionieren ohne Token; Ein optionales Token für private oder geschlossene Repositorys wird mit dem Master-Passwort verschlüsselt. Offizielle Builds können den separat signierten Modell-/Prompt-Katalog auch über HTTPS im Hintergrund abrufen; Mit dieser Anfrage wird keine Eingabeaufforderung, kein Quelldokument oder kein Modellgewicht gesendet.

## Schneller Einrichtungsassistent

Wählen Sie **KI > KI-Manager > Lokale Modelle > Einrichtungsassistent**. Der sechsstufige Assistent umfasst Datenschutz, erkannten Systemspeicher und Backend-Anleitung, optionale rollenspezifische Empfehlungen, Lizenz- und genaue Überprüfung der Downloadgröße, verifizierte Installation und eine abschließende Zusammenfassung der Bereitschaft.

Aktivieren Sie unter **Modelle für optionale Rollen auswählen** eine beliebige Kombination aus **Text und Übersetzung**, **Coding** und **RAG-Einbettungen**. Jeder aktivierte Steckplatz verfügt über einen eigenen Empfehlungsselektor, der alle Katalogmodelle auflistet, die der erkannte Speicher für diese Rolle unterstützt, sortiert nach Präferenz, wobei der bevorzugte Standard vorab ausgewählt ist – eine echte Auswahl, kein einziger fester Vorschlag. Deaktivierte Slots bleiben unverändert. Text und Codierung teilen möglicherweise absichtlich eine kompatible Empfehlung. In diesem Fall lädt korTTY diesen GGUF nur einmal herunter und registriert ihn. Wenn Sie den Assistenten über eine Warnung wegen fehlender Einbettung öffnen, wird nur der RAG-Einbettungsslot vorab ausgewählt.

Der integrierte Bootstrap-Katalog verwendet konservative RAM-Stufen. Die Tabelle zeigt den vorausgewählten Standard pro Rolle; Der Selektor eines aktivierten Steckplatzes bietet zusätzlich jedes andere Katalogmodell an, dessen Speicherbedarf die erkannte Stufe erfüllt:

| Erkannter Speicher | Textempfehlung | Codierungsempfehlung | RAG-Einbettungen |
| --- | --- | --- | --- |
| Weniger als 16 GiB | Qwen3 1.7B, `Q4_K_M` | Qwen3 1.7B, `Q4_K_M` | Qwen3-Embedding 0.6B, `Q8_0` |
| 16–23 GiB | Qwen3 4B, `Q4_K_M` | Qwen2.5-Coder 7B Instruct `Q4_K_M` | Qwen3-Embedding 0.6B, `Q8_0` |
| 24 GiB oder mehr | Qwen3 8B, `Q4_K_M` | Qwen2.5-Coder 7B Instruct, `Q4_K_M` | Qwen3-Embedding 0.6B, `Q8_0` |

Für den RAG-Embeddings-Slot bleibt Qwen3-Embedding 0.6B `Q8_0` der vorab ausgewählte Standard auf jeder Ebene; Der Selektor bietet außerdem Qwen3-Embedding 4B `Q4_K_M` (ab 16 GiB), Qwen3-Embedding 8B `Q4_K_M` (ab 24 GiB) und – ohne Mindestspeicherbedarf – den mehrsprachigen BGE-M3 `Q8_0` und den sehr kleinen, schnellen Nomic Embed Text v1.5 `Q8_0`.

Empfehlungen sind Ausgangspunkte, keine Hardwaregarantien. Die Modelltabelle kennzeichnet die geschätzte Passform als **Bequem**, **Möglich**, **Zu groß** oder **Unbekannt**; Kontextgröße und gleichzeitige Modelle wirken sich auch auf die Speichernutzung aus.

Bevor **Install** verfügbar wird, lädt korTTY jedes ausgewählte Repository mit der festen Revision des Katalogs im Hintergrund, überprüft, ob die angeforderte Quantisierung vorhanden ist, und zeigt das angeheftete Repository, die Lizenz und die genaue kombinierte GGUF-Downloadgröße an. Sie müssen diese Werte überprüfen und akzeptieren. Eine veränderliche Repository-Revision oder fehlende Quantisierung stoppt den Assistenten, bevor ein Download beginnt.

Laufzeitinstallation, GGUF-Downloads, Verifizierung, Registrierung und Funktionstests werden asynchron ausgeführt, sodass der JavaFX-Dialog weiterhin reagiert. Die Fortschrittsansicht benennt das aktuelle Modell und die aktuelle Phase. **Installation abbrechen** stoppt an einer sicheren Grenze und behält fortsetzbare `.part`-Dateien bei, während **Wiederholen** einen fehlgeschlagenen oder abgebrochenen Lauf mit den überprüften Auswahlen neu startet.

Ein neues lokales Chat-Modell startet mit einem Laufzeitkontext von 32.768 Tokens oder mit der vom Hub gemeldeten Kontextlänge, wenn das Modell für eine kürzere Länge trainiert wurde; ein Embedding-Modell startet mit 4.096 Tokens. Ein großer Kontext benötigt deutlich mehr RAM/VRAM: Wenn ein Modell nicht geladen werden kann, verringern Sie dessen Kontext unter **Konfigurieren** oder über das **Kontextfenster** eines Integrierten llama.cpp-Profils.

Nachdem jeder ausgewählte GGUF heruntergeladen und registriert wurde, sendet der Assistent eine echte lokale Chat-Abschlussanfrage oder, für ein reines Einbettungsmodell, eine echte Einbettungsanfrage über die installierte Laufzeit. Erst nachdem alle Tests bestanden wurden, werden die ausgewählten Text-/Codierungsprofil-IDs und die RAG-Einbettungsmodell-ID atomar in `global-settings.xml` gespeichert. Es erstellt ein wiederverwendbares **Lokal: …** eingebettetes Profil, wenn ein ausgewähltes Chat-Modell keines hat, und macht das erste derartige Profil nur dann zum Standard, wenn kein Standard vorhanden ist. Ein fehlgeschlagener Test führt nicht zu einer erfolgreichen Abschlussseite oder zur Beibehaltung teilweise aktualisierter Rollenzuweisungen.

## Signiertes Modell und prompter Katalog

korTTY enthält immer einen kleinen Bootstrap-Katalog mit den Empfehlungen zur Speicherschicht und der Erkennung der Eingabeaufforderungsfamilie, die für die Offline-Einrichtung erforderlich sind. Alle neun gebündelten Modellempfehlungen enthalten einen konkreten Hugging Face-Commit mit 40 Zeichen, sodass selbst der Bootstrap niemals einen veränderlichen Repository-Kopf auflöst, wenn der Assistent später Metadaten oder GGUF-Dateien abruft. Offizielle Builds können diese Daten unabhängig von der Anwendung über `model-prompt-catalog-v1.json` und die separate Ed25519-Signatur `model-prompt-catalog-v1.sig` aktualisieren.

Bei der ersten Verwendung von Empfehlungen oder der automatischen Eingabeaufforderungserkennung lädt korTTY sofort den letzten signaturverifizierten Cache und führt höchstens eine Hintergrundaktualisierung über den festen HTTPS-Stabilkanal durch. Der Katalog kann empfohlene Modell-IDs, feste Revisionen, Quantisierungen, Rollen, RAM-Schwellenwerte und Reihenfolge sowie die Zuordnung von Modellnamen-Tokens zu integrierten Eingabeaufforderungsvoreinstellungen aktualisieren. Es kann keinen beliebigen ausführbaren Code einschleusen oder die integrierten Aktions-, Sicherheits-, JSON- oder Codeausgabeverträge von korTTY ersetzen.

Die genauen Katalogbytes werden vor der strikten Schema-v1-Analyse überprüft und unbekannte Schemafelder werden abgelehnt. Bei einem fehlgeschlagenen Download, einer ungültigen Signatur oder einem ungültigen Katalog bleibt der letzte gültige Cache unberührt. Wenn der Anwendungsbuild kein gültiges öffentliches Vertrauensstammverzeichnis für den Katalog hat, führt korTTY keine Katalognetzwerkanfrage aus, vertraut keinem vorhandenen Cache und verwendet nur den integrierten Bootstrap.

Jeder Katalog trägt auch eine positive monotone Folge. Während der Aktualisierung lehnt korTTY einen signierten Katalog ab, dessen Sequenz älter als der zuletzt akzeptierte Cache oder Bootstrap ist, und lehnt einen Katalog gleicher Sequenz mit einer anderen Version ab. Ein neu akzeptierter Katalog mit der höchsten Sequenz muss in den Atomcache geschrieben werden, bevor er aktiv wird; Der geschützte Promotion-Workflow erfordert separat, dass jede offizielle Sequenz streng größer als die Sequenz in der neuesten veröffentlichten Version sein muss, wodurch verhindert wird, dass ein korrekt signierter älterer Katalog veraltete Empfehlungen wiedergibt.

## Modelle finden und herunterladen

Der Browser [Hugging Face](https://huggingface.co/docs/hub/index) durchsucht Modellrepositorys und zeigt Repository, Format, Architektur, verfügbare Quantisierungen, Lizenz, ausgewählte Quantisierungsgröße, Kontextlänge, Veröffentlichungsalter und eine Hardwareschätzung an. Die Spalte **Alter** gibt an, wann das Repository zum ersten Mal auf dem Hub veröffentlicht wurde – angezeigt als `today`, Tage, Monate oder Jahre und `—`, wenn der Hub kein Erstellungsdatum meldet. Auf Apple Silicon wechselt ein **Format**-Selektor neben dem Suchfeld zwischen **GGUF + MLX** (Standard), **GGUF** und **MLX**; Jedes aktivierte Format behält seine eigene Cursor-Paginierung und die Spalte **Format** identifiziert jede Zeile. Andere Plattformen durchsuchen nur GGUF.

Klicken Sie auf eine Spaltenüberschrift, um die Ergebnisse nach dieser Spalte zu sortieren. Ein zweiter Klick kehrt die Richtung um und in der Überschrift wird der aktive Sortierpfeil angezeigt. Größe, Kontext und Alter werden numerisch sortiert (Repositorys ohne gemeldetes Erstellungsdatum werden zuletzt sortiert), und die Hardwareschätzung sortiert von der besten zur schlechtesten Anpassung; Die gewählte Reihenfolge bleibt bestehen, während das Laden der Hintergrundmetadaten abgeschlossen ist.

Bei aktivierter Option **Nur kompatible** ergänzt korTTY die Suchergebnisse im Hintergrund um genaue Dateimetadaten. Es blendet Einträge aus, deren Größe unbekannt ist oder deren kleinste Quantisierung den erkannten Arbeitsspeicher übersteigt. Die Statuszeile zeigt die Zahl der sichtbaren und ausgeblendeten Repositories. Wenn Sie eine Zeile auswählen, lädt korTTY die genauen Metadaten der unveränderlichen Revision. Während sich **Größe** und **Hardware-Schätzung** aktualisieren, erscheint **Wird ermittelt…**. Die gewählte Quantisierung bleibt erhalten. GGUF-Hilfsdateien für Projektoren, Quantisierungsmatrizen und spekulative Dekodierung sind von der Auswahl ausgeschlossen. **Weitere laden** setzt die Suche fort und behält bisherige Ergebnisse bei. Wählen Sie Repository und Quantisierung, prüfen Sie Lizenz und Größe und wählen Sie **Herunterladen und installieren**.

korTTY installiert nur unveränderliche Repository-Revisionen mit 40 Zeichen und genauen Dateimetadaten. Nach Bestätigung von Lizenz und Downloadgröße zeigt die untere Leiste Repository, Quantisierung, übertragene Bytes, bisherige Dauer, Übertragungsrate und Restzeit. Fortschrittsanzeige, **Pause**/**Fortsetzen** und **Abbrechen** bleiben im Manager verfügbar. Downloads verwenden `.part`-Dateien, prüfen den freien Speicherplatz, nutzen HTTP `Range` und `If-Range`, prüfen die Inhaltsprüfsumme (SHA-256 für LFS-Dateien, Git-Blob-Hash für kleine Dateien im Repository) und beachten die Reihenfolge mehrteiliger Dateien. Bei einem Abbruch, auch beim Schließen des KI-Managers, bleiben Teildaten für eine spätere Fortsetzung erhalten. korTTY lehnt Repositories ohne feste Revision und Dateien ohne Prüfsumme ab.

Ein MLX-Repository wird als ein vollständiges Verzeichnis heruntergeladen (Safetensor-Gewichte, Tokenizer und Konfigurationsdateien); Seine Quantisierung ist eine Eigenschaft auf Repository-Ebene wie `4BIT` oder `8BIT`, daher zeigt der Quantisierungsselektor genau einen Eintrag an. Wenn noch keine MLX-Runtime installiert ist, fragt korTTY, ob das Modell trotzdem heruntergeladen und registriert werden soll – es kann gestartet werden, sobald die Runtime installiert ist.

## MLX-Modelle auf Apple Silicon

Auf Apple Silicon Macs (macOS 14 oder neuer) läuft korTTY zusätzlich [MLX](https://github.com/ml-explore/mlx) models – Apples Array-Framework für maschinelles Lernen auf Apple-GPUs – durch den Beamten [mlx-lm](https://github.com/ml-explore/mlx-lm) Server. Der [mlx-Community](https://huggingface.co/mlx-community) Die Organisation auf Hugging Face veröffentlicht Tausende fertig konvertierter Modelle.

- **Registrierung und Lebenszyklus** entsprechen denen der GGUF-Modelle: Installierte MLX-Modelle erscheinen in derselben Tabelle mit dem Backend **Metal**, unterstützen **Auswahl starten**, **Auswahl stoppen**, **Entfernen** und **Konfigurieren** (Anzeigename und Entladen nach Inaktivitätszeit) und melden dieselben Laufzeitzustände.
- **Isolation** spiegelt llama.cpp wider: Jedes Modell läuft als sein eigener reiner Loopback-Sidecar mit einem zufälligen Port und einem pro Prozess generierten API-Schlüssel. korTTY bindet `mlx_lm.server` – das über keine eigene Authentifizierung verfügt – in einen eigenen Launcher ein, der jede nicht authentifizierte Anfrage außer der lokalen Gesundheitsprüfung ablehnt, den Offline-Zugriff auf Hugging Face erzwingt, geerbte Python- und Token-Umgebungsüberschreibungen entfernt und nach der konfigurierten Leerlaufzeit beendet.
- **Das MLX-Laufzeitpaket** ist sowohl vom Anwendungsinstallationsprogramm als auch von der llama.cpp-Laufzeit getrennt: ein angehefteter verschiebbarer CPython plus ein Hash-gesperrter `mlx-lm`-Radsatz, integriert in CI und veröffentlicht über denselben Ed25519-signierten Indexmechanismus wie die llama.cpp-Pakete und über dasselbe neueste Release aufgelöst. Installieren, aktualisieren, lokal importieren oder in der Tabelle **Laufzeiten** entfernen; Ohne installierte MLX-Laufzeit bleiben MLX-Modelle registriert, können aber nicht gestartet werden.
- **Profile**: Wählen Sie **Integriertes MLX (Apple Silicon)** als Profilverbindung und wählen Sie das installierte Modell aus der Liste **Lokales MLX-Modell** aus. LM-Studio-MCP-Internetmodi sind für eingebettete Profile nicht verfügbar; Das korTTY-Websuchtool funktioniert normal.
- **Reasoning-Modelle** (z. B. Qwen3-Konvertierungen) werden wie ihre GGUF-Gegenstücke behandelt: korTTY trennt die Inline-Gedankenkette von der Antwort und wiederholt automatisch eine Antwort, die nur Reasoning enthält (mit Ausnahme der dedizierten Snippet-/Workflow-Diagramm-Anfrage, die stattdessen sofort fehlschlägt).

## Vorhandene GGUF-Dateien importieren

Wählen Sie **GGUF importieren**, wählen Sie eine oder mehrere `.gguf`-Dateien und dann einen Modus:

| Modus | Verhalten |
| --- | --- |
| **Verwaltete Kopie** | Kopiert den GGUF mithilfe einer temporären Datei und atomarer Aktivierung in das Modellverzeichnis von korTTY, sofern das Dateisystem dies unterstützt. |
| **Externe Referenz** | Registriert den ursprünglichen Pfad. Durch das Verschieben oder Löschen dieser Datei ist das Modell nicht mehr verfügbar. Durch das Entfernen der Registrierung wird die externe Datei niemals gelöscht. |

Außerdem muss eine kompatible, verifizierte `llama-server`-Laufzeitumgebung installiert sein. Laufzeitpakete befinden sich separat unter `~/.kortty/llm/runtime/` und sind nicht Teil des Installationsprogramms der Basisanwendung. Wenn Sie das erste Modell herunterladen oder importieren, bietet korTTY an, die passende signierte stabile Laufzeit zu installieren, bevor Sie fortfahren. Sie können auch **Laufzeit installieren** unter **Lokale Modelle** auswählen. Der Modellmanager akzeptiert keine beliebige ausführbare Datei als Ersatz für das verifizierte Paket.

## Modelle konfigurieren und ausführen

Die Tabelle „installed-models“ enthält auch eine Spalte **Alter**: das Upstream-Veröffentlichungsdatum des Modells, das einmal zur Installationszeit erfasst wird. Modelle, die installiert wurden, bevor diese Spalte existierte, und manuell importierte GGUF-Dateien haben kein erfasstes Datum und zeigen `—` an.

Wählen Sie ein installiertes Modell aus und wählen Sie **Konfigurieren**. Die verfügbaren Einstellungen sind bewusst typisiert und begrenzt; Beliebige Serverargumente werden nicht akzeptiert. Beim Speichern zuerst wird der Laufzeitmanager aufgefordert, das Modell zu stoppen. Wenn dieses Modell eine Anfrage verarbeitet, lehnt korTTY die Änderung ab und lässt sowohl den laufenden Sidecar als auch die persistente Konfiguration unberührt; Versuchen Sie es erneut, nachdem die Anfrage abgeschlossen ist.

| Einstellung | Werte | Standard |
| --- | --- | --- |
| Backend | Auto, CPU, Metall, Vulkan | Auto |
| Kontextgröße | 512–2.097.152 Tokens; kann auch aus dem **Kontextfenster** eines Profils des Integrierten llama.cpp in **KI-Manager > Profile** übernommen werden | 32.768 für ein Chat-Modell (weniger, wenn es für weniger trainiert wurde), 4.096 für ein Embedding-Modell |
| CPU-Threads | 0–1.024; `0` bedeutet automatisch | automatisch |
| GPU-Schichten | -1–10.000; `-1` bedeutet automatisch | automatisch |
| Entladen nach | 1–1.440 Minuten oder **Niemals** | 10 Minuten |

The per-model backend describes how that model should run. In **KI-Manager > Local AI > Local runtime**, **Preferred runtime backend** controls which signed native package is installed and updated: macOS offers Auto, CPU, and Metal; Windows/Linux offer Auto, CPU, and Vulkan. **Automatic (keep active backend)** preserves the already active backend during updates. For a first installation, Auto prefers Metal and falls back to CPU on macOS; on Windows and Linux it prefers CPU and falls back to Vulkan only when no compatible CPU package is published. An explicitly selected backend requires an exact compatible package and never changes to another backend silently.

Verwenden Sie die Mehrfachauswahl und **Auswahl starten**, um mehrere verschiedene Modelle gleichzeitig zu laden. Profile, die auf dasselbe installierte Modell und dieselbe Laufzeitkonfiguration verweisen, teilen sich einen authentifizierten Sidecar. Die Tabelle meldet `STOPPED`, `STARTING`, `LOADING`, `READY`, `BUSY`, `SLEEPING` oder `FAILED`.

Sie können ein installiertes Modell mit **Als Standard festlegen** in der Aktionsleiste oder im Rechtsklickmenü der Tabelle als **Standardmodell** markieren. **Standard löschen** im selben Menü entfernt die Markierung. Das Standardmodell wird mit einem führenden ★ in der Spalte „Name“ angezeigt und ist beim Öffnen des Managers vorab ausgewählt, sodass die Aktionen „Starten/Konfigurieren/Stoppen“ standardmäßig darauf abzielen. Dies ist nur eine praktische Markierung für den Manager – es ändert nichts daran, welches KI-Profil der Agent, Chat oder andere KI-Funktionen verwendet; diese folgen weiterhin der KI-Profilkonfiguration.

Falls ein ausgewähltes Metal- oder Vulkan-Modell ein anderes Paket als die aktive Runtime erfordert, bietet korTTY an, das passende signierte Paket herunterzuladen, zu verifizieren und zu aktivieren, ohne aktuelle Anfragen zu unterbrechen. Dasselbe gilt, wenn Sie ein Modell **Konfigurieren** und mit Metal oder Vulkan speichern, während ein anderes Paket aktiv ist, da das Backend des Modells allein das Paket nicht ändert: Ein Vulkan-Modell im CPU-Paket läuft auf der CPU. Bei Ablehnung bleibt das aktive Paket erhalten, und dies wird in der Statuszeile angezeigt. Modelle, die inkompatible GPU-Runtimes erfordern, müssen separat mit dem passenden bevorzugten Backend gestartet werden.

Solange eine solche Abweichung besteht, zeigt die Spalte **Backend** beide Werte, zum Beispiel `Vulkan (runtime: CPU)`. Ein Modell, das eine Chat- oder Agentenanfrage auf einem nicht passenden Paket startet, wird weiterhin ausgeführt, und korTTY schreibt eine Warnung, in der beide Backends benannt werden, in `kortty.log`.

Nach der konfigurierten Leerlaufzeit gibt llama.cpp die Modelltensoren aus RAM/VRAM frei und korTTY markiert das Modell als schlafend, während der Lightweight-Prozess beibehalten wird. Die nächste Anfrage erwirbt eine Laufzeitmiete und aktiviert das Modell automatisch. **Ausgewählter Stopp** beendet nur inaktive Beiwagen; Eine aktive Generierung wird niemals durch eine Modellentfernung oder eine normale Stoppanforderung unterbrochen.

Um diese Aktivität sichtbar zu machen, zeichnet korTTY die Anforderung und den Modell-Lebenszyklus in `kortty.log` auf (unter dem im **Konfiguration > Globale Einstellungen > Logging** konfigurierten Log-Verzeichnis, Standard `~/.kortty/logs`). Jede KI-Anforderung protokolliert eine `AI request sent`-Zeile und eine passende `AI request done` / `AI request failed`-Zeile mit der Aktion, dem Anbieter, dem Modell, **dem tatsächlich von der Anforderung genutzten Denk-Level** (`reasoningEffort=`), ungefähren Eingabegröße, Dauer und Tokenanzahl — nur Metadaten, niemals Prompt oder Antworttext. Lokale Modelle protokollieren zusätzlich, wenn ein Modell `Loaded`, `Unloaded … (sleeping)` nach der Leerlauf-Zeitüberschreitung oder `Unloaded … sidecar stopped`, für beide llama.cpp- und MLX-Runtimes ist. Diese Zeilen sowie die `AI request sent` und `AI request done`-Zeilen sind `INFO`; eine fehlgeschlagene Anforderung wird als `WARN`-Zeile protokolliert.

Vom Modell selbst gemeldete Fehler werden ebenfalls protokolliert, sodass eine fehlgeschlagene Anfrage allein anhand des Protokolls diagnostiziert werden kann:

- `AI request failed` trägt den eigenen Fehlertext des Servers (seinen `error.message` oder den rohen Antworttext, wenn er nicht JSON ist) und hängt `| caused by: …` für jede verschachtelte Nachricht an, was einen abgelehnten Anforderungsparameter von einem entladenen Modell oder einem nicht erreichbaren Endpunkt unterscheidet.
- Ein Verbindungstest, bei dem das Modell ablehnt, protokolliert den Grund als `Embedded llama.cpp connection test failed` oder `Embedded MLX connection test failed`; zuvor sah der Aufrufer nur einen fehlgeschlagenen Test ohne Erklärung.
- Wenn die im Profil gespeicherte Reasoning-Ebene nicht die vom Modell angebotene ist, protokolliert korTTY eine Warnung mit der Nennung der konfigurierten Ebene, der stattdessen verwendeten Ebene und der tatsächlich verfügbaren Ebenen und sendet dann die Anfrage auf der Ersatzebene. Ohne diese Zeile würde die Anfrage stillschweigend auf einer anderen Ebene ausgeführt werden, als der KI-Manager anzeigt.
- Ein lokaler Sidecar, der nicht startet oder unerwartet beendet wird, protokolliert das Ende seines eigenen Serverprotokolls, sodass die Fehlerausgabe der Laufzeit ebenfalls in `kortty.log` landet.

## Text-, Codierungs-, Übersetzungs- und Einbettungsrollen

Wählen Sie in **KI-Manager > Lokale KI > Profil-Rollen** separate Profile für **Text und Übersetzung**, **Coding** und **Profil für den KI-Agenten**. Belässt eine Auswahl bei **Standard-KI-Profil verwenden**, bleibt der normale Fallback erhalten. Derselbe Abschnitt enthält außerdem einen **Sitzungsjournal-Profil**-Wähler, der ausschließlich für die KI-Zusammenfassungen des [Session-Journal](session-journal.md) verwendet wird – die Rollen Text/Codierung gelten dort nicht; belassen Sie ihn beim Standardprofil, es sei denn, das Journal soll mit einem anderen Modell ausgeführt werden. Terminal-Zusammenfassungen, Problemlösung, Fragen, Beschreibungen und Übersetzung verwenden die Rolle Text; Snippet-Generierung, Vervollständigung, Analyse, Sicherheitskorrekturen und Workflow-Generierung verwenden die Rolle Codierung. Terminal-Ausführungen des KI-Agenten verwenden die Rolle **Profil für den KI-Agenten**, die auf die Rolle Codierung zurückfällt, wenn sie leer gelassen wird.

Die Profilauflösung folgt der spezifischsten verfügbaren Option: ein explizit ausgewähltes Profil, dann ein sicherheitsspezifisches Profil oder ein Verbindungsprofil, sofern anwendbar, dann die Text-/Coding-Rolle, dann das Standardprofil. Eine Terminal-Agent-Ausführung übernimmt zuerst das in ihrem Setup-Dialog gewählte oder im Agent-Befehl benannte Profil, dann das eigene KI-Profil der Verbindung, dann die Rolle für das Profil des KI-Agenten, dann die Coding-Rolle, dann das Standardprofil. Derselbe Rollenmechanismus funktioniert mit eingebetteten, remote HTTP- oder lokalen CLI-Profilen; eine Rolle erzwingt kein lokales Modell.

Dynamic UI translation can use a translation profile of the kind **KI-Übersetzung** unter **Konfiguration > Globale Einstellungen > Übersetzung**. Mit seinem KI-Profil auf *Standard* belassen, sendet dieser Pfad die Übersetzungsanfrage an das zugewiesene eingebettete Textprofil und erfordert keinen API-Schlüssel eines Übersetzungsanbieters.

Die **RAG-Einbettungsmodell-ID** identifiziert das installierte lokale Modell, das zur Vektorisierung von Wissensspeicherdokumenten und -suchen verwendet wird. Verwenden Sie ein dediziertes Einbettungs-GGUF anstelle eines Chat-Modells, es sei denn, dieses Modell unterstützt explizit die Einbettungsroute und die konfigurierten Vektordimensionen.

## Prompte Optimierung

Jedes KI-Profil verfügt über eine Voreinstellung für **Prompte Optimierung**. **Auto (Modellerkennung)** verwendet die Modellnamenzuordnung des verifizierten Katalogs, dessen Bootstrap Qwen-, DeepSeek-, Mistral/Mixtral-, Gemma-, Phi-, GPT-OSS- und Llama-Namen erkennt; **Allgemein** fügt keine familienspezifische Anleitung hinzu. Sie können auch jede Familienvoreinstellung erzwingen, wenn ein Modellname ungewöhnlich ist.

Voreinstellungen fügen kurze Kompatibilitätsanweisungen nach dem Aktionsvertrag und den KI-Skills von korTTY hinzu und behalten gleichzeitig die bestehenden strengen JSON-, Code-Payload- und Sicherheitsanforderungen bei. Die GGUF-Chat-Vorlagen selbst bleiben in der Verantwortung von llama.cpp. Die Voreinstellung fordert unterstützte Modelle auf, nur das angeforderte Endformat zurückzugeben und Reasoning-Spuren aus JSON-/Code-Antworten fernzuhalten.

## Runtime-Isolation und Updates

Jede geladene Konfiguration startet `llama-server` auf `127.0.0.1` mit einem zufälligen Port und einem pro Prozess generierten API-Schlüssel. korTTY übergibt einen festen Modellpfad, entfernt geerbte `LLAMA_ARG_*`- und Hugging Face-Token-Überschreibungen und startet den angehefteten Server im Offline-Modus sowie deaktivierter Web-Benutzeroberfläche, Agent, UI-MCP-Proxy und Slot-Endpunkt. Chat und Einbettungen verwenden authentifizierte OpenAI-kompatible lokale Routen.

Chat-Sidecars behalten die standardmäßige Reasoning-Analyse des Servers bei, die sowohl Reasoning-Modelle im `<think>`-Stil (deren Gedankenkette separat zurückgegeben wird) als auch Kanal-/Harmony-Modelle wie gpt-oss (die diese Analyse erfordern, um überhaupt eine endgültige Antwort zu liefern) korrekt verarbeitet. Der angeheftete Server kann immer noch gelegentlich eine ganze Antwort mit einem HTTP 500 („entspricht nicht dem erwarteten … Format“) antworten, wenn eine Antwort mehrdeutig geparst wird; korTTY wiederholt einen lokalen Serverfehler, eine leere Antwort oder eine reine Reasoning-Antwort einmal automatisch, bevor es sie meldet (für die dedizierte Snippet-/Workflow-Diagramm-Anfrage wird nur ein Serverfehler erneut versucht) und entfernt defensiv alle Reasoning-Markierungen, die in den Inhalt eindringen.

Der Laufzeit-Build ist unabhängig vom Anwendungsinstallationsprogramm. `gradle/llama-cpp-pins.properties` pinnt das Upstream-Tag llama.cpp, das vollständige Commit und das Quellarchiv SHA-256 (plus den Verlauf der versendeten Pins), während `build.gradle.kts` die API-Vertragsversion und die korTTY-Paketrevision beibehält. Das korTTY-Repository erkennt Kandidaten und validiert seine quellseitige native Matrix, enthält jedoch kein Veröffentlichungstoken oder Laufzeitsignaturschlüssel. Der öffentliche [korTTY llama.cpp-Laufzeitkanal](https://github.com/chardonnay/kortty-llama-runtimes) besitzt eine explizite, von Menschen gesendete stabile Veröffentlichung: Er erstellt den überprüften Quell-Commit neu, führt Authentifizierung, Chat/Vervollständigung, Einbettungen, JSON-Schema, Sleep/Wake und Parallel-Sidecar-Rauchtests für jedes Paket sowie einen separaten Qdrant-Vertrag aus und veröffentlicht unveränderliche Deskriptoren mit seinem eigenen `github.token` mit eigenem Gültigkeitsbereich erst nach Eintritt in die geschützte Signaturumgebung. CUDA ist kein v1-Backend.

Das Aktualisierungsformat verwendet die getrennte Ed25519-Signatur `runtime-index-v1.sig` über die exakten Bytes von `runtime-index-v1.json`. Jeder Eintrag bindet die Laufzeit-ID, das Upstream-Tag und den Commit, die API-Vertragsversion, die korTTY-Mindestversion, die Plattform, die Architektur, das Backend, die komprimierte Größe, SHA-256, die HTTPS-URL, den ausführbaren Pfad und den Sperrstatus. Der öffentliche Verifizierungsschlüssel ist bei `config/trust/llama-runtime-ed25519-public.pem` überprüfbar und in normale lokale und Release-Builds eingebettet; Eine optionale CI- oder Gradle-Überschreibung muss genau mit dieser angehefteten Identität übereinstimmen. Ein fehlender oder ungültiger Vertrauensstamm, eine nicht übereinstimmende Überschreibung, Indexsignatur, Paketgröße oder ein Paket-Hash stoppen den Vorgang, bevor nicht vertrauenswürdiger Code aktiviert wird.

Ein Paket wird neben der aktiven Version installiert und vor der Aktivierung lokal mit einem begrenzten `llama-server --version`-Start überprüft. Die Aktivierung und die atomare Neubindung registrierter Modelle erfolgen nur, während alle lokalen Rückschlüsse inaktiv sind. Der Kandidat bleibt dann **bis zum ersten Start**, bis ein echter GGUF-gestützter Server seine authentifizierte API erreicht: Bei Erfolg wird er in den fehlerfreien Verlauf befördert, während der erste fehlgeschlagene echte Start die neueste, nicht widerrufene vorherige Laufzeit wiederherstellt, betroffene Modelle erneut bindet, das fehlgeschlagene Paket entfernt und die Laufzeitverwaltung neu startet. Die beiden neuesten fehlerfreien Installationen bleiben erhalten und ein Paket, das während der aktiven Arbeit bereitgestellt wird, wird nach Abschluss der Anforderungen erneut versucht. Release CI führt vor der Veröffentlichung die tiefergehenden authentifizierten Chat-, Einbettungs-, JSON-Schema-, Sleep/Wake- und Parallel-Sidecar-Vertragstests durch.

Für die Überprüfungen **Benachrichtigen** und **Stabile Updates automatisch installieren** wird sofort eine verifizierte Indexentfernung erzwungen. korTTY behält zunächst die widerrufenen Laufzeit-/Installations-IDs in einer dauerhaften Denylist bei und schreibt eine paketlokale Quarantänemarkierung, löscht dann den aktiven Zeiger, stoppt seine Sidecars, entfernt widerrufene Versionen aus dem Rollback-Verlauf und ersetzt betroffene Modellbindungen durch eine nicht ausführbare Markierung. Sowohl das Laufzeitinstallationsprogramm als auch jeder neue Prozessstart konsultieren diese Wächter, sodass eine unterbrochene Bereinigung oder ein veralteter `models.xml`-Eintrag die zurückgezogene ausführbare Datei nicht neu starten kann. Die lokale KI bleibt blockiert, bis ein kompatibler signierter Ersatz installiert wird; Das Hauptfenster und der Status „Lokale Modelle“ geben Auskunft über die widerrufene Laufzeit und ob ein verifizierter Ersatz verfügbar ist. **Off** führt keine Netzwerkprüfung durch und kann daher erst dann von einer neu veröffentlichten Auszahlung erfahren, wenn der Benutzer die Überprüfung des signierten Index explizit überprüft oder aktiviert.

Die MLX-Laufzeitumgebung (Apple Silicon) verfügt über keine Quarantänemarkierung pro Modell, da MLX-Modelle an ein Modellverzeichnis und nicht an die Laufzeit gebunden sind. Seine Durchsetzung löscht den aktiven Zeiger, stoppt jeden MLX-Sidecar und zeichnet die zurückgezogene ID in einer dauerhaften Sperrliste auf, sodass sie nie wieder installiert oder reaktiviert werden kann. Registrierte MLX-Modelle bleiben registriert, können jedoch erst gestartet werden, wenn eine nicht widerrufene MLX-Laufzeit installiert ist.

Die Einzelauswahl **Laufzeitaktualisierungen (llama.cpp & MLX)** steuert die automatische Prüfung, die mit korTTY und bei jedem Speichern der Einstellung gestartet wird, und gilt für **beide** eingebettete Laufzeiten:

| Richtlinie | Startverhalten |
| --- | --- |
| **Aus** | Führt für keine Laufzeit eine Netzwerkanforderung zur Laufzeitaktualisierung durch. Nicht widerrufene installierte Laufzeiten bleiben nutzbar, während jede bereits lokal persistente Entnahme erzwungen bleibt. |
| **Benachrichtigen** (Standard) | Überprüft den signierten stabilen Index jeder installierten Laufzeit und zeigt eine Benachrichtigung an, wenn ein kompatibles Update für eine **installierte** Laufzeit verfügbar ist (llama.cpp und, auf Apple Silicon, MLX), ohne es automatisch zu installieren. Ohne installierte Laufzeit erscheint kein Popup; Das verfügbare Paket wird weiterhin unter „Lokale Modelle“ aufgeführt. Eine verifizierte Entnahme einer der beiden Laufzeiten wird sofort erzwungen. |
| **Stabile Updates automatisch installieren** | Lädt ein kompatibles stabiles Paket für jede Laufzeit herunter, überprüft, installiert und aktiviert es, einschließlich eines sicheren Ersatzes für eine zurückgezogene aktive Version; Eine ausgelastete Laufzeit verschiebt die Aktualisierung, anstatt eine aktive Anforderung zu unterbrechen. |

Die Schaltfläche zeigt **Laufzeit installieren**, wenn für die ausgewählte Laufzeit kein geprüftes Paket vorliegt, sonst **Laufzeit-Update prüfen/installieren**. Sie prüft und installiert die stabile Version auch dann, wenn die automatische Aktualisierung auf **Aus** oder **Benachrichtigen** steht. Ein wöchentlicher Workflow ermittelt mögliche Versionen. Die Freigabe erfolgt nach bewusster Prüfung jeder Version.

**Andere Version…** stellt die ausgewählte Runtime auf eine beliebige Version um, die der signierte stabile Kanal für diesen Computer noch anbietet – typischerweise zurück auf eine ältere, wenn eine neuere Runtime Probleme verursacht. Die Liste kennzeichnet die neueste, die aktive und die angeheftete Version; zurückgezogene Versionen werden nie aufgeführt. Die Wahl einer anderen als der neuesten Version **heftet** sie an: Update-Prüfungen behalten diese Version unter jeder Richtlinie bei, während Rückrufe weiterhin durchgesetzt werden, und die Tabelle **Laufzeiten** zeigt **Angeheftet** mit der Version an. Die Wahl der neuesten Version, **Anheftung lösen** oder **Runtime-Update prüfen/installieren** folgt wieder dem stabilen Kanal. Zieht der signierte Kanal eine angeheftete Version zurück, entfernt korTTY die Anheftung, damit eine sichere Runtime installiert werden kann. Ein Versionswechsel von llama.cpp durchläuft dieselbe Integritätsprüfung, dieselbe Aktivierung nur im Leerlauf und denselben ausstehenden ersten Start wie ein Update; MLX behält nur die aktive Version auf der Festplatte, daher lädt ein Zurückwechseln das verifizierte Paket erneut herunter.

## Dateien und Sicherungsverhalten

| Pfad | Zweck | In einem korTTY-Backup enthalten? |
| --- | --- | --- |
| `~/.kortty/global-settings.xml` | Eingebettete Profile, Text-/Codierungszuweisungen, Einbettungsmodell-ID, Laufzeit-Backend/Update-Richtlinie, verschlüsseltes Hugging Face-Token | Ja |
| `~/.kortty/llm/models.xml` | Lokale GGUF-Modellregistrierungen und typisierte Laufzeiteinstellungen | Ja |
| `~/.kortty/llm/mlx-models.json` | Lokale MLX-Modellregistrierungen (Apple Silicon) | Ja |
| `~/.kortty/llm/models/` | Verwaltete GGUF-Gewichte | Nein; Laden Sie sie herunter oder kopieren Sie sie erneut |
| `~/.kortty/llm/mlx/models/` | Verwaltete MLX-Modellverzeichnisse | Nein; Laden Sie sie erneut herunter |
| `~/.kortty/llm/mlx/runtime/` | Regenerierbare MLX-Laufzeitpakete (gepinnt CPython + mlx-lm) | NEIN; Installieren Sie ein kompatibles Paket neu |
| `~/.kortty/llm/runtime/` | Regenerierbare llama.cpp-Pakete und Metadaten aktiver Pakete | NEIN; Installieren Sie ein kompatibles Paket neu |
| `~/.kortty/llm/catalog/last-valid-catalog-v1.json` | Regenerierbarer, signaturverifizierter Modell-/Prompt-Katalog-Cache | Nein; korTTY kehrt zum Bootstrap zurück und aktualisiert ihn erneut |
| `~/.kortty/llm/run/` | Temporäre Beiwagenschlüssel und Protokolle | Nein |

## Fehlerbehebung

**Es ist keine llama.cpp-Laufzeitumgebung installiert**
: Öffnen Sie **KI > KI-Manager > Lokale Modelle** und wählen Sie **Laufzeit installieren** oder akzeptieren Sie die Installationsaufforderung, wenn Sie ein Modell herunterladen oder importieren. korTTY lädt das passende signierte stabile Paket herunter; Das Anwendungsinstallationsprogramm enthält absichtlich keine native Laufzeit.

**Eine signierte Laufzeitprüfung oder Installation schlägt fehl**
: Bestätigen Sie, dass dieser korTTY-Build den offiziellen öffentlichen Schlüssel des Laufzeitkanals enthält, dass HTTPS-Zugriff auf den stabilen Index und das Paket verfügbar ist und dass die Plattform/Backend-Kombination veröffentlicht ist. korTTY schlägt fehl, geschlossen zu werden, anstatt einen fehlenden Vertrauensstamm, eine ungültige Signatur, eine nicht übereinstimmende Prüfsumme, einen inkompatiblen API-Vertrag oder eine Laufzeitquarantäne zu umgehen. Der Laufzeitaktualisierungskoordinator zeichnet die vollständige Fehlerursache und den Stack-Trace in `kortty.log` unter dem Protokollverzeichnis auf, das unter **Konfiguration > Globale Einstellungen > Protokollierung** (Standard `~/.kortty/logs`) konfiguriert ist, auch wenn der Manager eine kürzere Statusmeldung anzeigt.

**Die Update-Prüfung kann den Laufzeitkanal nicht erreichen**
: Ein Gerät, das offline ist, hinter einem Captive Portal steht oder dessen Verbindung noch nicht aktiv ist, meldet keinen Fehler: die Start-Überprüfung endet mit der Meldung, dass der signierte Runtime-Kanal nicht erreicht werden konnte, bereits installierte Runtimes bleiben nutzbar, jede bereits lokal persistente Rücknahme bleibt durchgesetzt, und die Prüfung läuft einfach beim nächsten Anwendungsstart oder wenn die Update-Richtlinie erneut gespeichert wird. Ein nicht erreichbarer Kanal wird als einzelne Informationszeile in `kortty.log` aufgezeichnet, anstatt als Fehler mit Stack-Trace, weil ein nicht erreichbarer Server nichts über den eigenen Zustand von korTTY aussagt. Eine Installation, die Sie selbst starten, meldet dennoch den nicht erreichbaren Kanal im Status Lokale Modelle, sodass eine absichtliche Aktion niemals stillschweigend fehlschlägt.

**Die Laufzeit wird als widerrufen gemeldet**
: Öffnen Sie **KI > KI-Manager > Lokale Modelle** und installieren Sie den angebotenen verifizierten Ersatz. Entfernen Sie nicht die Paketmarkierung und bearbeiten Sie `models.xml` nicht: Die dauerhafte Sperrliste blockiert weiterhin die Installation und widerrufene Versionen sind absichtlich nicht für ein Rollback oder eine Neuinstallation geeignet. Wenn kein kompatibler Ersatz aufgeführt ist, bleibt die lokale KI nicht verfügbar, bis der stabile Kanal einen für diese Plattform/dieses Backend veröffentlicht.

**Eine neue Runtime-Version verursacht Probleme**
: Wählen Sie die Runtime unter **KI > KI-Manager > Lokale Modelle** aus, wählen Sie **Andere Version…** und installieren Sie die vorherige Version. Sie bleibt angeheftet, sodass Update-Prüfungen sie nicht erneut aktualisieren; wählen Sie die neueste Version oder **Anheftung lösen**, sobald eine korrigierte Version verfügbar ist.

**Runtime installieren endet mit einem Fehlerdialog zum Health-Check**
: Bevor eine heruntergeladene Runtime aktiviert wird, führt korTTY `llama-server --version` einmal aus. Schlägt dies fehl, wird das Paket wieder entfernt und ein Fehlerdialog benennt den Grund: den Exit-Code, den Windows-Loader-Status, für den er steht (zum Beispiel `0xC0000135`, eine DLL, die die Runtime benötigt, fehlt), und den Anfang der Programmausgabe. Dieselbe Zeile wird in `kortty.log` geschrieben. Eine fehlende DLL oder Bibliothek deutet auf ein fehlerhaftes Paket und nicht auf Ihren Computer hin: Melden Sie die Meldung und versuchen Sie in der Zwischenzeit über **Andere Version…** eine andere Version.

**Eine neue Laufzeit wird beim ersten Modellstart zurückgesetzt**
: Der leichte `--version`-Check ist bestanden, aber der erste echte GGUF-unterstützte authentifizierte API-Start fehlgeschlagen. korTTY stellt das neueste gesunde, nicht zurückgerufene Paket wieder her, wenn verfügbar, und der Status von Lokale Modelle meldet, dass die Ersatzruntime ihre Gesundheitsprüfung nicht bestanden hat; prüfen Sie den Fehler der Lokale Modelle, die Modell/Backend-Kompatibilität und die Speicher-Einstellungen, bevor Sie das Update erneut versuchen.

**Ein Modell verbleibt in `FAILED`**
: Stellen Sie sicher, dass GGUF und die ausführbare Datei noch vorhanden sind, dass die ausführbare Datei ausführbar ist und dass das ausgewählte Backend auf diesem Computer verfügbar ist. Reduzieren Sie die Kontextgröße oder gleichzeitige Modelle, wenn der System- oder GPU-Speicher nicht ausreicht.

**Ein MLX-Modell kann nicht gestartet werden**
: MLX erfordert einen Apple Silicon Mac mit macOS 14 oder neuer und ein installiertes korTTY MLX-Laufzeitpaket unter `~/.kortty/llm/mlx/runtime/`. Registrierte MLX-Modelle bleiben ohne Laufzeit aufgelistet, melden jedoch beim Start die Meldung „fehlende Laufzeit“. Das Laufzeitpaket wird über den signierten Laufzeitkanal veröffentlicht; Entwickler können mit `scripts/build-mlx-runtime-local.sh` ein unsigniertes lokales Paket erstellen.

**Der Setup-Funktionstest schlägt nach der Installation fehl**
: Der GGUF bleibt registriert, sodass Sie ihn einsehen können. Bestätigen Sie, dass das passende signierte Laufzeit-Backend aktiv ist, reduzieren Sie den Modellkontext oder die GPU-Ebenen, wenn der Speicher knapp ist, und versuchen Sie es erneut, indem Sie das Modell starten. Einbettungstests erfordern zusätzlich lesbare GGUF-Einbettungsdimensionsmetadaten.

**Ein geschlossenes Hugging Face-Repository gibt einen Autorisierungsfehler zurück**
: Accept the repository terms on Hugging Face, unlock the korTTY master-password vault, and save an authorized token under **KI-Manager > Local AI > Hugging Face**. The token is sent only to the trusted Hugging Face host, not to redirected storage hosts.

**Ein Download kann nicht fortgesetzt werden**
: Wenn sich das ETag oder die unveränderlichen Dateimetadaten des Repositorys geändert haben, startet korTTY diese Datei neu, anstatt inkompatible Bytes anzuhängen. Bei einer Prüfsummenabweichung wird die ungültige Teildatei gelöscht.

## Weiterführende Literatur

- [lama.cpp](https://github.com/ggml-org/llama.cpp) – die Inferenz-Engine hinter den GGUF-Beiwagen von korTTY, einschließlich der [`llama-server` Dokumentation](https://github.com/ggml-org/llama.cpp/tree/master/tools/server).
- [Spezifikation des GGUF-Formats](https://github.com/ggml-org/ggml/blob/master/docs/gguf.md) – das Einzeldatei-Modellformat von llama.cpp; dessen [Quantisierungsübersicht](https://github.com/ggml-org/llama.cpp/blob/master/tools/quantize/README.md) erläutert Bezeichnungen wie `Q4_K_M`.
- [Apple MLX](https://github.com/ml-explore/mlx) Und [mlx-lm](https://github.com/ml-explore/mlx-lm) – Apples Framework für maschinelles Lernen für Apple Silicon und sein offizieller Sprachmodellserver, der von den MLX-Sidecars von korTTY verwendet wird.
- [Hugging Face Hub-Dokumentation](https://huggingface.co/docs/hub/index) – Repositorys, Revisionen, Gated-Modelle und Zugriffstokens; MLX-Konvertierungen werden unten gesammelt [mlx-Community](https://huggingface.co/mlx-community).
