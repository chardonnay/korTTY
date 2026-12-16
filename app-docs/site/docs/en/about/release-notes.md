# Release notes

What changed in the current release. The version this guide was built for is shown in the footer.

## v2.28.0

### Terminal

- **Session Processes…** moved to **Connections** and is available as a button in the toolbar customization catalog.
- Terminal tabs show numbered connection attempts only after the first connection attempt fails.
- **Find in All Terminals…** searches visible output and retained scrollback across open windows, tabs and split panes. Press ++ctrl+shift+comma++ (++cmd+shift+comma++ on macOS) and select a result to jump to it.
- Jumping to a shell prompt refreshes the terminal scrollbar first, so it reaches the correct prompt even when a redraw is pending.
- On macOS, korTTY uses an alternate refresh timer to keep windows responsive when the native display timer stalls.

### Mosh

- Fixed dropped keystrokes in isolated Mosh sessions.

### AI Manager

- The knowledge store dialog is resizable and grows to show **Advanced**. On smaller screens the form scrolls and **Save** and **Cancel** stay visible.
- The **Local Models** tab scrolls when the window is too small to show all model and download controls.

### Keyboard

- **Global Settings → Keyboard** can show shortcut labels in the terminal right-click menu and, on macOS, in the system menu bar.

### Dependencies

- Updated SithTermFX to 1.2.9, mosh4j to 2.0.4 and Bouncy Castle to 1.87.

!!! info "Earlier releases"
    See the [GitHub releases page](https://github.com/chardonnay/korTTY/releases) for earlier releases.
