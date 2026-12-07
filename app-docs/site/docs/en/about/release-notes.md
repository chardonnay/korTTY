# Release notes

What changed in the current release. The version this guide was built for is shown in the footer.

## v2.26.2

### AI

- **AI Agent Design** is now a tab in the **AI Manager**.

### Connections

- Quick Connect and the Connection Manager support Telnet profiles for network terminals and legacy console servers. The tab identifies Telnet as unencrypted, and administrators can disable it in enterprise policy.
- Quick Connect now shows serial port and line settings only when you select the Serial protocol.

### Security

- Updated Guava to 33.7.2-jre and the Monaco build to DOMPurify 3.4.18 and esbuild 0.28.2.
- The offline guide renders search-result text and status messages as plain text. Documentation tooling handles identifiers safely, and the session process monitor uses a fixed system path.

### Terminal

- Restoring the previous session after a crash now brings back the last checkpoint of each terminal pane, including split panes, when the vault is unlocked. Keeping output after a normal exit is optional.

- A named bracket above adjacent sessions shows their tab group. Right-click the tab bar and toggle **Group tabs in the tab bar**, or change the same option in Window settings. The Dashboard shows group branches and highlights the active session with a close button.
- The terminal tab tooltip shows icons and the current status for incognito mode, sandboxing and process isolation.
- Hover over a terminal tab to see its connection and the local date and time it was created.

- On macOS, **Close All Tabs** keeps its confirmation attached to the main window. Repeated quit requests share a single confirmation sequence.

- Renamed **Monitor for Silence** to **Monitor for Inactivity** in the terminal tab menu, command palette, and notification settings across all supported languages.
- Exporting selected log lines now keeps the format options open until you confirm, so you can convert selected JSON entries to XML before choosing where to save them.
- The log export dialog opens large enough to show all options when the screen has enough room.
