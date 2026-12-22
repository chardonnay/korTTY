# korTTY shell integration for interactive PowerShell with PSReadLine.
# Add to the end of $PROFILE after prompt customizations.
if ($env:TERM -ne 'dumb' -and [Environment]::UserInteractive -and
    (Get-Module PSReadLine) -and -not $global:__kortty_si_loaded) {
    $global:__kortty_si_loaded = $true
    $global:__kortty_si_running = $false
    $global:__kortty_si_esc = [char]27
    $global:__kortty_si_bel = [char]7
    $global:__kortty_si_original_prompt = (Get-Command prompt -CommandType Function).ScriptBlock

    function global:prompt {
        $success = $?
        $nativeExit = $global:LASTEXITCODE
        if ($global:__kortty_si_running) {
            $code = if ($success) { 0 } elseif ($nativeExit -and
                $nativeExit -ne $global:__kortty_si_previous_exit) { $nativeExit } else { 1 }
            [Console]::Write("$global:__kortty_si_esc]133;D;$code$global:__kortty_si_bel")
            $global:__kortty_si_running = $false
        }
        if ($PWD.Provider.Name -eq 'FileSystem') {
            try {
                $uri = [Uri]::new($PWD.ProviderPath)
                if ($uri.IsFile) {
                    $path = $uri.AbsolutePath
                    [Console]::Write("$global:__kortty_si_esc]7;file://$([Environment]::MachineName)$path$global:__kortty_si_bel")
                }
            } catch {}
        }
        [Console]::Write("$global:__kortty_si_esc]133;A$global:__kortty_si_bel")
        $original = & $global:__kortty_si_original_prompt
        return "$original$global:__kortty_si_esc]133;B$global:__kortty_si_bel"
    }

    Set-PSReadLineKeyHandler -Key Enter -ScriptBlock {
        param($key, $arg)
        $line = $null
        $cursor = 0
        [Microsoft.PowerShell.PSConsoleReadLine]::GetBufferState([ref]$line, [ref]$cursor)
        $tokens = $null
        $errors = $null
        if (-not [string]::IsNullOrWhiteSpace($line)) {
            [void][System.Management.Automation.Language.Parser]::ParseInput($line, [ref]$tokens, [ref]$errors)
            if (-not ($errors | Where-Object IncompleteInput)) {
                $global:__kortty_si_previous_exit = $global:LASTEXITCODE
                $global:__kortty_si_running = $true
                [Console]::Write("$global:__kortty_si_esc]133;C$global:__kortty_si_bel")
            }
        }
        [Microsoft.PowerShell.PSConsoleReadLine]::AcceptLine($key, $arg)
    }
}
