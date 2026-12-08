# Release notes

What changed in the current release. The version this guide was built for is shown in the footer.

## v2.27.0

### Terminal and Dashboard

- Enrolled clients report recent AI model use for the aggregate inventory in the server console.
- Enrolled Java clients show the deadline for a required update and open the approved download page. After the deadline they require the approved version to resume work.
- The Enterprise tab shows centrally assigned connections, maintenance notices and the activation status of signed rule profiles. Managed profiles can restrict both destination and jump hosts.
- Enrolled devices report their korTTY and operating system versions for the server's privacy-controlled group member view.

- The tab bar shows named brackets over adjacent sessions in the same group, an underline under the active tab, and dividers between tabs. Toggle **Group tabs in the tab bar** from the tab bar menu or Window settings.
- The Dashboard connects sessions to their group with branch lines and highlights the active session with a close button.
- Hover over a terminal tab to see its connection, creation time, and the status of incognito mode, sandboxing, and process isolation.
- When the vault is unlocked, korTTY checkpoints each terminal pane for crash recovery, including split panes. Keeping terminal output after a normal exit is optional.
- On macOS, the **Close All Tabs** confirmation stays attached to the main window. Repeated quit requests share one confirmation sequence.
- The log export dialog opens large enough to show all options when the screen has enough room.

### Connections

- Quick Connect shows serial port and line settings only when you select **Serial**.

### AI

- **AI Agent Design** now has its own tab in the **AI Manager**.

### Dependencies

- Updated the DOMPurify version bundled with Monaco to 3.5.1.
- Updated Mermaid to 12.4.1, CommonMark and its strikethrough extension to 0.33.0, zstd-jni to 1.6.0-1, the Gradle wrapper to 9.9.3, and the Node.js build runtime to 24.23.0.

!!! info "Earlier releases"
    See the [GitHub releases page](https://github.com/chardonnay/korTTY/releases) for earlier releases.
