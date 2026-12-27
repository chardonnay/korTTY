# AGENTS.md — korTTY contributor & AI agent guide

korTTY is a cross-platform JavaFX SSH client. This file is loaded into every AI
coding session; keep it short and authoritative.

## Versioning

The version lives in **one** place: `build.gradle.kts:12` (`version = "X.Y.Z"`).
Never hand-edit version strings anywhere else. To bump or reconcile, run:

```bash
python3 scripts/sync-version.py          # propagate to all mirrors
python3 scripts/sync-version.py --check  # CI gate: fail on drift
```

It syncs `KorTTYApplication.APP_VERSION`, the README badge, and the release-notes
heading. The docs site reads the version from the `KORTTY_VERSION` env var at
build time — no version literals appear in any Markdown page.

## Release notes

Every published GitHub release must include a clear **Downloads** section grouped by operating system and architecture, with links to every published package. `build-release.yml` generates and appends this section between the `kortty-download-guide` markers; do not remove or bypass that step when preparing a release.

The release **title is exactly the tag**, e.g. `v2.18.0` — never `korTTY v2.18.0` or `Version 2.18.0` (`gh release create "$TAG" --title "$TAG"`). `build-release.yml` resets the title to the tag whenever it updates the Downloads section.

## Commits and pull requests

Always create a dedicated branch from the latest `main` before making changes for a new task. Push that branch, open a pull request against `main`, and merge it through GitHub once required checks and reviews pass. Never push directly to `main`.

Before merging, wait for GitHub's **Automatic Dependency Submission** job (`submit-gradle`) to succeed on the latest PR head, even when optional. If the job is missing from the PR checks, look up Actions runs by head SHA. Keep the branch until the job finishes because it checks out the branch by name and GitHub can delete it on merge.

Commit messages, pull request titles and descriptions, PR comments and review replies carry **no AI-tool attribution**: no "Generated with Claude Code" / "Created by Claude Code" line, no `Co-Authored-By: Claude …` or `Claude-Session: …` trailer, no robot-emoji footer, no `---` attribution footer and no link to an agent session. Describe the change and how it was tested, nothing else.

## Documentation system

The user-facing guide is a **MkDocs Material** site under `app-docs/site/`,
authored in **English Markdown** (`docs/en/**`, the source of truth). German
(`docs/de/**`) is **generated** — never hand-edit it.

| Path | Purpose |
| --- | --- |
| `app-docs/site/docs/en/**` | Authored Markdown (one page per subsystem) |
| `app-docs/site/mkdocs*.yml` | Shared + per-language build configs |
| `app-docs/diagrams/*.svg` | Canonical hand-authored SVG diagrams |
| `app-docs/screenshots/<area>/*.png` | Live UI screenshots |
| `app-docs/doc-manifest.yaml` | **The contract**: page ↔ code ↔ i18n ↔ visuals |
| `scripts/build-docs-site.py` | Builds the offline bilingual site into `build/guide` |
| `scripts/translate_docs.py` · `translate_benchmark.py` | Generate `docs/de` (`--backend google\|lmstudio\|libretranslate`; with `--changed-since <ref>` only new/changed English lines are translated, the rest keeps its German) · benchmark a translation model — see update-docs step 10 |
| `scripts/sync-version.py` · `doc-coverage.py` · `doc-links.py` · `external-api-check.py` | Validators |
| `README.adoc` | Stays AsciiDoc — the GitHub repo landing page |

The same built site is **bundled into the app** (`/guide/**`, opened via
**Help → Manual**, `GuideViewer`) and **published to GitHub Pages**.

### Build & preview

```bash
./gradlew setupDocsVenv            # once: create .venv-docs + install MkDocs
.venv-docs/bin/python scripts/build-docs-site.py --lang en   # build (offline-checked)
./gradlew buildDocsSite            # the same, via Gradle (bundled into the app)
```

### House style

- **Markdown**, Material flavor. Use admonitions (`!!! note`), tables for
  references, `++ctrl+c++` for keys, fenced ` ```bash ` for shell. No raw HTML
  except the hero on `index.md`.
- **Don't hard-wrap prose onto multiple physical lines.** `translate_docs.py`
  translates line-by-line; a bold span or sentence split across a line break
  garbles German word order (and an indented list-item/admonition-body line
  loses its content association if the wrap lands mid-paragraph). Write each
  paragraph/bullet as one long line, matching `features/terminal.md`.
- **No version literals** in prose — the footer shows it from `KORTTY_VERSION`.
- **SVG diagrams** must match the house style: `viewBox="0 0 1280 720"`,
  `role="img"` + `<title>`/`<desc>`, a `<defs>` arrow marker + a `<style>` block
  of CSS classes; palette `.bg #07111d`, `.box` stroke `#38bdf8`, `#67e8f9`
  connectors, category-colored strokes. Validate with
  `./scripts/validate-doc-svg.sh`. Reference as `![alt](../assets/diagrams/NAME.svg)`.
- **Screenshots** live in `app-docs/screenshots/<area>/<name>.png`, captured from
  the app in the **Normal** design with a throwaway demo dataset (no real hosts,
  keys, or passwords). Register each in `doc-manifest.yaml`. Quantize every new
  capture before committing (`pngquant --quality 80-95 --speed 1 --strip --skip-if-larger
  --force --ext .png <file>`): the guide ships in every package, and `doc-links.py` rejects
  truecolor screenshots.
- Every user-facing `settings.*` / `menu.*` key is documented on exactly one page,
  declared via that page's `owns_i18n` prefix in `doc-manifest.yaml`.

## Keeping docs in sync — required after user-facing changes

Any change that adds/alters a user-facing feature, setting, menu item, dialog or
shortcut (code or `messages_*.properties`) **must** be followed by reconciling the
docs. Run the maintenance skill:

```
/update-docs
```

(see `.claude/skills/update-docs/SKILL.md`). It diffs each manifest page's
`owns_code` since its `last_synced_ref`, patches the affected pages and tables
from the i18n labels, refreshes diagrams/screenshots, and re-runs the validators.

### Interactive GUI walkthroughs

For every changed dialog, control, shortcut, theme, icon, or layout, check
`scripts/doc-mockups/scenes.json` and the matching JavaFX fixtures in
`src/test/java/de/kortty/ui/Doc*Capture.java`. Add a walkthrough for each new
feature page. For a new dialog within an existing feature, add a scenario or
extend the existing flow, and record any deliberate exclusion in the review.
Use a stable JavaFX ID when available. Derive focus from the live control bounds.
Use isolated demo data only. Run `./gradlew buildDocumentation` on a desktop and
inspect each affected step in `build/docMockups/comparison.html`. Check the
captions and interaction order even if pixel checks pass. Never edit generated
SVG or site output. Run `./gradlew stageInteractiveGuide` after review and commit the refreshed German resources. See `scripts/doc-mockups/README.md` for packaging and MSI changes.

## CI gates (`.github/workflows/docs-validate.yml`)

```bash
./scripts/validate-doc-svg.sh                                    # SVG validity
python3 scripts/sync-version.py --check                          # version drift
.venv-docs/bin/python scripts/doc-links.py                       # manifest + asset integrity
.venv-docs/bin/python scripts/doc-coverage.py --strict           # every settings/menu key documented
.venv-docs/bin/python scripts/external-api-check.py --strict     # API registry matches code + guide
```

`.coderabbit.yaml` excludes `app-docs/**` and `README.adoc` from automated review,
so these checks are the docs' only automated gate — keep `scripts/doc-*.py`
outside `app-docs/` so they stay reviewed as code.

## External HTTP APIs (`external-apis.yaml`)

Every third-party HTTP API korTTY calls at runtime is registered in
`external-apis.yaml` with the version it speaks, its endpoint, the client class,
the vendor's docs URL, and a `review_after` date. A vendor retiring a REST
version breaks no build and trips no dependency pin — it only starts failing on
users' machines, which is how a client for the long-retired Yandex Translate API
v1.5 survived in the tree. Two checks close that gap:

* `scripts/external-api-check.py --strict` (docs-validate, every PR) — the
  registered endpoint must still appear in its client class *and* in every guide
  page listed under `documented_in`. Migrating a provider without updating the
  registry and the guide fails CI.
* `.github/workflows/external-api-review.yml` (quarterly) — entries past
  `review_after` land in one tracking issue to be re-checked against the vendor's
  docs, then either migrated or re-dated.

Adding a provider or endpoint means adding an entry here in the same commit.

## Building & running the app

```bash
./gradlew run            # launch (first run builds Monaco + the guide site)
./gradlew compileJava    # quick compile check
./gradlew test           # unit tests
```

Dependencies and bundled artifacts (Monaco, mosh4j, BouncyCastle, Node) are
version-pinned with SHA-256 in `build.gradle.kts` — when changing a version,
update its pin too.

For llama.cpp the pin lives in `gradle/llama-cpp-pins.properties`, not in
`build.gradle.kts` — the `llama-runtime` workflow keys its build matrix off that file so
an unrelated build change does not rebuild all ten runtime packages. It holds the active
`tag` / `commit` / `sourceSha256` plus a `pin.<tag> = <commit>:<sha256>` row for every
tag korTTY has shipped, and the pin is enforced rather than trusted: `verifyLlamaCppPin`
fails when the active tag has no row or the row disagrees. **Bumping the tag means
adding a row.** The `llama-runtime` workflow does this automatically; a bump that only
rewrites the three active values fails its own PR. Keep those three as plain
`key = value` lines — that workflow rewrites them by regex. Changing korTTY's own llama
build logic in `build.gradle.kts` still gets checked, but as a single-leg smoke
(linux/x86_64/CPU) rather than all ten packages; a manual `workflow_dispatch` run
(`action=build`) forces the full matrix.

## Browser testing

Use Google Chrome exclusively for browser tests.
