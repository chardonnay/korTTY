# Release notes

What changed in the current release. The version this guide was built for is shown in the footer.

## v2.28.1

### Terminal

- Windows local shells can be started as administrator from the icon toolbar, or as administrator or a different Windows account from Quick Connect, directly in a korTTY terminal tab.
- Windows terminal input sends Ctrl+D and Ctrl+L as control bytes, allowing Git Bash to handle EOF and clear-screen shortcuts.
- Idle Git Bash tabs close immediately on Windows, while tabs with running commands still ask for confirmation.

- **Session Processes…** moved to **Connections** and is available as a button in the toolbar customization catalog.
- Terminal tabs show numbered connection attempts only after the first connection attempt fails.

### AI Manager

- The knowledge store dialog is resizable and grows to show **Advanced**. On smaller screens the form scrolls and **Save** and **Cancel** stay visible.
- The **Local Models** tab scrolls when the window is too small to show all model and download controls.

### Keyboard

- **Global Settings → Keyboard** can show shortcut labels in the terminal right-click menu and, on macOS, in the system menu bar.

### Window size and position

- The Snippet Workspace and Job Scheduler save their window size and position after resizing or moving settles.

### Dependencies

- Updated the bundled formatter runtime to Node.js 24.24.0 and the Mosh protobuf runtime to 4.37.0. Also updated zip4j, JAXB, and the Gradle wrapper.

!!! info "Earlier releases"
    See the [GitHub releases page](https://github.com/chardonnay/korTTY/releases) for earlier releases.
