---
title: Virus protection
---

# Virus protection

When you open a server file in the Snippet Editor, korTTY can ask a local scanner to check the file before displaying its contents. The same protection covers file transfers in both directions. A detected threat always blocks the affected file.

![When korTTY checks files and how it handles each scanner result](../assets/diagrams/antivirus-flow.svg)

## Set up a scanner

1. Choose **Set up virus protection…** at startup or under **Configuration → Global Settings → Security**. You can also click the scan status in the status bar.
2. Select a detected scanner or keep **Automatic selection**. Choose **Test scanner**. The test uses harmless sample text to check that the scanner can return a result.
3. After the test succeeds, choose **Next**. All actions start selected. Clear any optional checks you do not need, choose how to handle incomplete scans and select **Save**.

Choose **Remind me later** to see the prompt at the next start. **Keep disabled** dismisses it until you choose to set up protection yourself. Without a mandatory policy, you can continue working without a scanner. To turn scanning off later, clear **Enable virus protection** and save.

### Scanner selection

Automatic selection uses the first installed, permitted option in the order below. An installed product may still need a license, permissions, a running service or current signatures. Check the test result before relying on it.

| Scanner | Platforms | Interface |
| --- | --- | --- |
| Windows AMSI | Windows | Registered antimalware provider |
| ClamAV | Windows, Linux, macOS | `clamscan` |
| ESET Endpoint | Windows, Linux, macOS | `ecls` or `odscan` |
| Sophos | Windows, Linux | Intercept X CLI or `avscanner` |
| Avast Business | Windows, Linux, macOS | `ashCmd` or `scan` |
| WithSecure Elements | Linux | `fsanalyze` |

### Installing ClamAV

If ClamAV is missing and your organization permits installation, choose **Install ClamAV…**. Confirm the request and any system permission prompts. Installation uses Windows Package Manager, Homebrew on macOS or the distribution package manager on supported Linux systems. A Flatpak cannot install ClamAV on the host. If setup fails, ask your administrator to provide a scanner accessible to korTTY.

The initial installation needs internet access to obtain the software and signature databases. Leave **Update ClamAV signatures automatically** selected to use an existing update service or have korTTY run FreshClam at startup and every four hours while open. If the ClamAV database is more than seven days old, korTTY treats the scan as incomplete. Other products manage their own updates.

## What gets checked

| Action | When korTTY checks the content |
| --- | --- |
| Open in editor, File preview, Compare files | Before showing selected data, including remote files reopened with a session |
| Downloads, Drag to desktop | After receiving the complete file, before releasing it to the destination or another application |
| Uploads, Write changes back | Before sending the file or saving edited content to the server |
| Scheduled uploads, Scheduled downloads | Per file, including both directions of SFTP synchronization |

The same rules apply to the terminal file sidebar, dropped files, snippet copies to a terminal directory and SFTP copies that pass through korTTY. When more than one rule applies, a mandatory check takes priority. Commands you type directly into a shell are outside these controls.

korTTY prefers checking data in memory. A scanner that needs a file path or a transfer that needs a stable copy can use private temporary storage. korTTY removes temporary scan copies after use and checks for abandoned folders at startup. Review your scanner’s own policies for quarantine, cloud analysis and logging before opening sensitive data.

## Read the result

- **No detection** lets the action proceed. It does not guarantee that the file is safe to run.
- **Threat blocked** stops the affected file. A blocked download leaves the existing target intact. By default the remaining files continue. Select **Stop the entire batch on detection** to stop the transfer instead.
- **Incomplete** means the scanner could not provide a complete result. Check scanner availability, access rights, signature updates and file size. For example, the AMSI adapter accepts up to 64 MiB per file and the ClamAV adapter up to 512 MiB.

For an incomplete scan, **Block the action** is the default. **Ask before continuing** asks once for the current decision. **Continue with a warning** allows an unchecked operation. These choices cannot release a detected threat or override a mandatory scan. Review the transfer summary for blocked or unchecked files.

!!! note "Background jobs"
    The [JobScheduler](jobscheduler.md) records blocked actions in the journal. If a job or a drag to the desktop would need an answer, the operation is blocked instead of waiting for a dialog. External rsync does not expose each file to the scanner, so a mandatory check prevents the job from starting.

## Managed computers

A [company policy](../reference/enterprise-policy.md) can require checks for specific actions, limit scanner selection, control installation and updates, and determine how errors and detections affect a transfer. Locked options show **Managed by your organization**. If the required scanner is unavailable, contact your administrator. A successful scan does not override existing transfer or editing restrictions.
