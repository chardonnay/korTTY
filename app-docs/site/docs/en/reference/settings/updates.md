---
title: Updates
---

# Updates

Configure automatic update checking and the frequency at which korTTY queries GitHub for new releases. Open via **Configuration → Global Settings → Updates**; stored in `~/.kortty/global-settings.xml`.

![Updates settings tab](../../assets/screenshots/settings/updates.png)

| Setting | Type | Values | Default | Stored as |
| --- | --- | --- | --- | --- |
| Check automatically for KorTTY updates | toggle | — | On | `updateChecksEnabled` |
| Check interval | slider | 1–30 days | 1 day | `updateCheckIntervalDays` |

!!! note
    Automatic update checks run silently in the background and only display a notification dialog when a newer compatible version is available. Manual update checks are available via the **About** dialog at any time.

## Downloading and installing an update

korTTY selects the native release asset that matches the current operating system, processor architecture and package type, downloads it to the platform's normal Downloads directory and verifies the SHA-256 digest published by GitHub before making the file available. A Flatpak installation only accepts a matching `.flatpak` bundle; it never offers a DEB, RPM, pacman package or portable archive as an in-place replacement.

Flatpak bundles are downloaded but not installed automatically. After the download, korTTY shows the exact host-terminal command, equivalent to the following example, and keeps the downloaded path selectable:

```bash
flatpak install --user ./kortty-Linux-<version>-<architecture>.flatpak
```

The GitHub release page remains available through the guide if the package manager requires additional confirmation or a system-wide installation.

## Mandatory enterprise updates

On an enrolled Java client, the administrator can require a minimum version immediately or after a grace period. The client shows the deadline and the approved download page. An expired deadline closes a running client. At the next launch the update window opens before terminal sessions, jobs or the local control API start. Install the approved version and restart korTTY.

The client checks the enterprise server on startup and every 30 seconds while running. A previously verified deadline also applies offline. The first managed launch needs a connection to verify the update policy. The personal update-check interval applies independently.
