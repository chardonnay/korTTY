# Release notes

What changed in the current release. The version this guide was built for is shown in the footer.

## v2.28.2

### Terminal

- Windows local shells can be started as administrator from the icon toolbar, or as administrator or a different Windows account from Quick Connect, directly in a korTTY terminal tab.
- Windows terminal input sends Ctrl+D and Ctrl+L as control bytes, allowing Git Bash to handle EOF and clear-screen shortcuts.
- Idle Git Bash tabs close immediately on Windows, while tabs with running commands still ask for confirmation.
- Terminal-only Fullscreen now surrounds the korTTY window with pure black.

### Mosh

- Mosh sessions close cleanly when the remote shell ends (for example via `exit` or Ctrl+D), including delivery of the final terminal output.

### Dependencies

- Updated Mosh4J to 2.0.5 and its protobuf runtime to 4.37.1.
- Updated Mermaid to 13.0.0 and fixed its registration in the bundled diagram renderer.
- Updated Apache MINA SSHD to 2.21.0, Logback to 1.6.10, XZ to 1.13, zstd-jni to 1.6.0-2, and the llama.cpp runtime source pin to b13566.

!!! info "Earlier releases"
    See the [GitHub releases page](https://github.com/chardonnay/korTTY/releases) for earlier releases.
