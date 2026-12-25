# Release notes

What changed in the current release. The version this guide was built for is shown in the footer.

## v2.29.0

### Video Manager

- Preview a recording beside the list and drag the timeline to scan forward or backward.

### Global Settings and toolbar

- Use the same grouped editors for all 21 pages from the overview, live preview, topic tree, search and toolbar. Preview terminal colors and fonts, pin favorites and review changes. Search for individual options, resolve conflicts and set up automatic backups with the assistant.
- Drag the right edge of a toolbar group to resize it. Double-click to restore automatic width.

### AI Manager

- Check token budgets, assign roles, compare profiles, preview request paths and test connections in one window. Search by model or profile and edit timeouts directly from the results.

- Manage local models in tiles or a list, compare configurations, monitor memory and queue downloads.

### Snippet Manager

- Switch between Editor, Analysis, Compare, Send and Flow in each tab. The compact library groups favorites and folders, with the sortable table still available. Toggle properties to make room for code.

### JobScheduler

- Find jobs by name, preview upcoming runs, move start times in the weekly calendar and inspect dependencies without leaving the editor.

### Terminal

- Terminal-only Fullscreen now surrounds the korTTY window with pure black.
- Command Prompt and Git Bash now report their current Windows directory so selected local files can be opened in the Snippet Editor after changing directories.
- Concurrent SSH terminals use fewer Windows network handles and less memory, with virtual threads for session monitoring and terminal controls created on demand.
- Added shell integration for interactive PowerShell with PSReadLine, including command boundaries, exit status and working-directory reporting.

### SSH administration and workspace

- Import OpenSSH host aliases, included configurations and multi-hop ProxyJump settings.
- Authenticate to up to eight bastions with separate passwords, key passphrases or SSH agents and route terminal, SFTP and scheduled connections through the full chain.
- Authenticate with OpenSSH agents and Pageant. Remember the vault password in the operating system credential store when automatic unlocking is enabled.
- Diagnose SSH connections, monitor basic Linux metrics and operate dedicated SSH tunnels.
- Open a whole Connection Manager map zone in separate tabs or in one tab with horizontal, vertical or grid split panes.
- Fixed a Windows-specific asynchronous socket shutdown error when closing SSH sessions, including multiple split terminals.
- Filter and select SSH connections using Boolean tag expressions. Run scheduled commands, snippets and Swarm scripts in rolling batches with a canary and health checks.
- Retain disconnected SSH split panes, reopen saved project output read-only and choose a beginner toolbar.

!!! info "Earlier releases"
    See the [GitHub releases page](https://github.com/chardonnay/korTTY/releases) for earlier releases.
