# Release notes

What changed in the current release. The version this guide was built for is shown in the footer.

## v2.28.2

### Terminal

- Windows local shells can be started as administrator from the icon toolbar, or as administrator or a different Windows account from Quick Connect, directly in a korTTY terminal tab.
- Windows terminal input sends Ctrl+D and Ctrl+L as control bytes, allowing Git Bash to handle EOF and clear-screen shortcuts.
- Idle Git Bash tabs close immediately on Windows, while tabs with running commands still ask for confirmation.
- Terminal-only Fullscreen now surrounds the korTTY window with pure black.
- Command Prompt and Git Bash now report their current Windows directory so selected local files can be opened in the Snippet Editor after changing directories.
- Concurrent SSH terminals use fewer Windows network handles and less memory, with virtual threads for session monitoring and terminal controls created on demand.

### Mosh

- Mosh sessions close cleanly when the remote shell ends (for example via `exit` or Ctrl+D), including delivery of the final terminal output.

### SSH administration and workspace

- Import OpenSSH host aliases, included configurations and multi-hop ProxyJump settings.
- Authenticate to up to eight bastions with separate passwords, key passphrases or SSH agents and route terminal, SFTP and scheduled connections through the full chain.
- Authenticate with OpenSSH agents and Pageant. Remember the vault password in the operating system credential store when automatic unlocking is enabled.
- Diagnose SSH connections, monitor basic Linux metrics and operate dedicated SSH tunnels.
- Open a whole Connection Manager map zone in separate tabs or in one tab with horizontal, vertical or grid split panes.
- Fixed a Windows-specific asynchronous socket shutdown error when closing SSH sessions, including multiple split terminals.
- Match multiple tags and execute command or snippet jobs and Swarm scripts with a canary, health checks and rolling batches.
- Retain disconnected SSH split panes, reopen saved project output read-only and choose a beginner toolbar.

### Dependencies

- Updated Mosh4J to 2.0.5 and its protobuf runtime to 4.37.1.
- Updated Mermaid to 13.0.0 and fixed its registration in the bundled diagram renderer.
- Updated Apache MINA SSHD to 2.21.0, Logback to 1.6.10, XZ to 1.13, zstd-jni to 1.6.0-2, and the llama.cpp runtime source pin to b13566.

!!! info "Earlier releases"
    See the [GitHub releases page](https://github.com/chardonnay/korTTY/releases) for earlier releases.
