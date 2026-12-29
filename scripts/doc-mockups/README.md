# Interactive korTTY guide

Run `./gradlew buildDocumentation` from the checkout on a desktop with a working JavaFX display, the normal korTTY build dependencies, Python 3.11+ with venv and Google Chrome. On Windows use `gradlew.bat`. The first run creates a dedicated Python environment under the build directory using py on Windows or python3 elsewhere. It needs access to a package index. For a pre-provisioned environment install the dependencies in requirements.txt and pass `-PdocMockups.python=/absolute/path/to/python`. Gradle offline mode does not disable pip.

| Task | Result under build/docMockups |
| --- | --- |
| generateDocMockups | generated/ui with animated SVG data, generated/originals with matching reference images |
| generateDocComparison | comparison.html, a portable viewer with playback and synchronized zoom |
| verifyDocMockups | verification.json with RGB mean absolute error per frame |
| renderDocumentation | Rendered site for the checks below |
| verifyDocTables | Check the generated tables at 1600, 1100, 390 and 320 CSS pixels |
| verifyDocDiagrams | Check both SVG themes for clipped or overlapping labels, label collisions with borders or connectors, and curved arrows |
| verifyDocZoom | Test diagram and mockup zoom, rendering, resize and dismissal up to 5120 × 2160 |
| buildDocumentation | site/index.html (German) and en/site/index.html (English) |

The desktop build task depends on buildDocumentation. Use `-PdocMockups=false` for a build without GUI captures or `-PdocMockups=true` to opt in on CI with a display. The direct tasks always run their dependencies. Gradle tracks the compiled application, resources, test fixtures and scene IDs. Use `--rerun-tasks` after changing desktop fonts, scale or graphics settings.

The interactive German and English editions ship by default in IDE runs, normal JARs and installers. Review both comparison.html and en/comparison.html. Then run `./gradlew stageInteractiveGuide` and commit both sets of resources with the UI changes. `stageGuideIntoResources` and docs auto-commit reuse the reviewed scenes when rebuilding pages, without a display. For a one-off preview of fresh captures use `./gradlew jar -PdocMockups.bundle=true`. GitHub Pages and kortty.app publish the same German guide after changes reach main. Web visitors can search locally and store favorites in the current browser per origin. Browser data is unencrypted and independent of the desktop profile. The English translation templates retain their existing theme. English scene scripts remain outside the translated prose. Locally translated guides use those same English scenes, including older copies opened in the app. The comparison and raw captures stay out of the application. The question button passes a draft to the native panel when available. It never submits a question to a provider.

## Changing a walkthrough

1. Reconcile the English feature page, translation, doc-manifest.yaml and navigation in mkdocs.yml. Register the page without its extension in scenes.json. Each page has a unique ID, batch, title and three narrated steps. Add the English title and captions under the same ID in english.json. Use the zero-based anchors map to override localized text, prefixes or geometry when the English controls differ. Both languages use the same frame sequence. CI checks the entire features directory plus the introductory and reference scenes.
2. Use the existing test fixtures in src/test/java/de/kortty/ui. DocFeatureCapture handles the Settings, Assistant, Tools and Terminal batches. DocDialogCapture handles the startup and standalone dialogs. RemoteSidebarScreenshotGenerator and SftpManagerScreenshotGenerator cover the Browser and Transfer batches. A new dialog needs an explicit safe path through its UI. Never operate on a real profile or send commands to a live server. The SFTP fixture binds only to loopback with a temporary host key, a random password, an isolated virtual filesystem and no command factory.
3. Export each required state with DocSceneExport.shot. A step's frame suffix is empty for the initial frame, then typically -1 or -2. Several steps can point to the same frame. Prefer a unique JavaFX node ID (`node`). Otherwise use the control class (`control`), a German label (`text`) or an unambiguous prefix. For repeated matches, declare the expected count (`matches`) and zero-based index (`nth`). Bounds follow the live element. For a region surrounding a label, `offset` supplies relative x and y plus width and height in JavaFX units. No stale absolute fallback is used if a target disappears.
4. Run `./gradlew buildDocumentation` and inspect the relevant steps in comparison.html at 1:1 and 200%. Check that each cue follows the intended field, the action is meaningful, and all visible data is fictional. Chrome compares every frame against the screenshot captured in the same JavaFX run, with the pointer and highlights hidden. An average absolute RGB difference above 6 is reported and above 12 fails the task. This checks rendering fidelity. It cannot judge whether a caption is correct or whether a UI design change was intentional.
5. The exporter rebuilds text and shapes as vectors. Embedded terminals, canvases and WebViews retain rendered layers. Missing data, changed anchor counts, missing feature pages, or broken assets fail the build. Run `python -B scripts/doc-mockups/test_mockups.py` in the mockup environment for focused regression tests.

## Windows Installer

Windows Installer is independent of JavaFX. The first two installation states are regenerated from windows.py and the two MSI bitmaps. Their reference images in windows/ are native Windows Installer previews, not live captures during a Gradle run. After an MSI layout or branding change, open WelcomeDlg and VerifyReadyDlg from the new package in Windows Installer preview mode, refresh both JPEGs and MSI artwork, update windows.py and setupBox, and review the comparison before release. Never run an installation as part of this build.

### Personal favorites

Use the star beside a heading to save a section, or use Favoriten in the top bar to save the current page. Both search dialogs match the custom name, original heading and note. Keep page paths and heading IDs stable to preserve deep links.

The German guide in korTTY uses the profile vault to encrypt all entries, including paths and deletion markers, in `guide-favorites.enc`. When the unlocked guide reads a legacy `guide-favorites.json`, it verifies the encrypted file before removing the old one. Earlier copies, exports and browser storage are unaffected. The standalone site uses unencrypted browser storage. Neither store is part of the AI search index.

Choose **Favoriten → Sync einrichten …** once on each device. The device-local path in `guide-sync-folder.txt` stays out of profile backups. While korTTY runs with the vault unlocked, it merges on startup, after edits and every minute, including when the guide is closed. Unavailable folders are retried automatically. Use **Ordner ändern …** to switch folders or **Sync ausschalten** to forget the path and keep both copies. Use the same personal master password and let the folder finish syncing before switching devices. Different sections merge independently. For the same section the latest device timestamp wins, including deletions. Keep clocks aligned. After changing the password on all devices start with a new folder. The former folder remains encrypted with the previous password. The profile backup also includes the encrypted store. Nothing is published to Teamwork.

### Table layout regression check

All three checks run automatically in `buildDocumentation` and fail the build on errors. To run just one, use `./gradlew verifyDocTables` or `./gradlew verifyDocZoom`. For an existing site, run python scripts/doc-mockups/audit_tables.py build/docMockups/site with the mockup environment. Chrome checks every article table at four viewport widths for overflow, invisible cells and mid-word wrapping.
