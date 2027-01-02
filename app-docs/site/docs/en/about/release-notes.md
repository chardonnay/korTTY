# Release notes

What changed in the current release. The version this guide was built for is shown in the footer.

## v2.31.0

- Restoring the previous session now keeps encrypted terminal output after a normal exit by default. Existing settings stay unchanged. The first checkpoint starts sooner to reduce output loss after a crash. See [Restoring the output](../features/projects.md#restoring-the-output).

### Virus protection

- Use a local scanner to check files before opening them or transferring them through korTTY, including scheduled SFTP jobs. Administrators can require checks and restrict scanner selection. See [Virus protection](../features/antivirus.md).

### LM Studio

- When applying code improvements, korTTY now separates the answer from the reasoning even if the LM Studio CLI omits the opening tag.

### Interactive walkthroughs

- The built-in guide now shows interactive dialogs and step descriptions in German when korTTY is set to German and in English for all other languages.

### Windows terminals

- korTTY now detects coding agents launched through scripts and keeps tracking them when Git Bash loses the link to the parent process.

### AI setup and MiniMax

- The setup wizard shows provider logos and gives long descriptions enough room to wrap.
- MiniMax M4 and M3.1 Flash use adaptive thinking. Flash supports reasoning effort up to Max and uses less effort for snippet analysis, diagrams and improvements.

### Mosh

- Updated Mosh4J to 2.0.6 for both bundled and dynamically loaded sessions.
