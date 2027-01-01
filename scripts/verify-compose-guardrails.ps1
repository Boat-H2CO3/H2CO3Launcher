# H2CO3Launcher Compose architecture guardrails (no emulator/adb required).
# Usage: powershell -ExecutionPolicy Bypass -File scripts/verify-compose-guardrails.ps1
# Compatible with Windows PowerShell 5.1 and PowerShell 7+.
[CmdletBinding()]
param(
    [string]$RepoRoot = ''
)

if ([string]::IsNullOrWhiteSpace($RepoRoot)) {
    $RepoRoot = if (-not [string]::IsNullOrEmpty($PSScriptRoot)) { Split-Path -Parent $PSScriptRoot } else { (Get-Location).Path }
}
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Xml.Linq

$script:failures = New-Object System.Collections.Generic.List[string]
$script:passes = New-Object System.Collections.Generic.List[string]

function Add-Pass([string]$name, [string]$detail) {
    $script:passes.Add($name) | Out-Null
    Write-Host "[PASS] $name - $detail"
}

function Add-Fail([string]$name, [string]$detail) {
    $script:failures.Add("$name : $detail") | Out-Null
    Write-Host "[FAIL] $name - $detail" -ForegroundColor Red
}

function Get-CodeFiles {
    $roots = @('H2CO3\src') | ForEach-Object { Join-Path $RepoRoot $_ } | Where-Object { Test-Path $_ }
    return Get-ChildItem $roots -Recurse -Include *.java, *.kt -File
}

# Returns matching lines that are not pure comments (ignores leading //, *, /*).
function Find-NonCommentMatches([object[]]$files, [string]$pattern, [switch]$CaseSensitive) {
    $hits = New-Object System.Collections.Generic.List[string]
    foreach ($f in $files) {
        $lineNo = 0
        foreach ($line in [IO.File]::ReadLines($f.FullName)) {
            $lineNo++
            $trimmed = $line.TrimStart()
            if ($trimmed.StartsWith('//') -or $trimmed.StartsWith('*') -or $trimmed.StartsWith('/*')) { continue }
            if ($CaseSensitive) {
                if ($line -cmatch $pattern) { $hits.Add("$($f.FullName):$lineNo -> $trimmed") | Out-Null }
            } else {
                if ($line -match $pattern) { $hits.Add("$($f.FullName):$lineNo -> $trimmed") | Out-Null }
            }
        }
    }
    return $hits
}

# 1. Expected Gradle modules only (H2CO3, H2CO3Backend, H2CO3Core, LWJGL); Compose UI lives in the app module
$settingsFile = Join-Path $RepoRoot 'settings.gradle'
$settingsText = [IO.File]::ReadAllText($settingsFile)
$included = @([regex]::Matches($settingsText, "include\s+['\x22](:[^'\x22]+)['\x22]") | ForEach-Object { $_.Groups[1].Value } | Sort-Object)
$expected = @(':H2CO3', ':H2CO3Backend', ':H2CO3Core', ':LWJGL') | Sort-Object
if (($included -join ',') -ne ($expected -join ',')) {
    Add-Fail 'single-app-module' ("settings.gradle includes: " + ($included -join ', '))
} else {
    Add-Pass 'single-app-module' 'Only H2CO3, H2CO3Backend, H2CO3Core and LWJGL are included'
}

# 2. App namespace and Compose UI location
$appGradle = [IO.File]::ReadAllText((Join-Path $RepoRoot 'H2CO3\build.gradle'))
$composeUiDir = Join-Path $RepoRoot 'H2CO3\src\main\java\org\koishi\launcher\h2co3\compose'
if (($appGradle -match "namespace\s+['\x22]org\.koishi\.launcher\.h2co3['\x22]") -and (Test-Path $composeUiDir)) {
    Add-Pass 'app-namespace' 'H2CO3 app namespace org.koishi.launcher.h2co3, Compose UI under H2CO3/src'
} else {
    Add-Fail 'app-namespace' 'H2CO3 namespace or Compose UI directory missing'
}

$codeFiles = @(Get-CodeFiles)

$oldR = @(Find-NonCommentMatches $codeFiles 'org\.koishi\.launcher\.h2co3library\.R')
if ($oldR.Count -eq 0) { Add-Pass 'ui-r-package' 'No legacy h2co3library.R imports' } else { Add-Fail 'ui-r-package' ($oldR -join "`n") }

# 3. Rikka / legacy window-dialog dependencies and appcompat exclude guard
$gradleFiles = Get-ChildItem $RepoRoot -Filter 'build.gradle' -File -Recurse | Where-Object { $_.FullName -notmatch '\\build\\' }
$badGradle = New-Object System.Collections.Generic.List[string]
foreach ($gf in $gradleFiles) {
    $t = [IO.File]::ReadAllText($gf.FullName)
    if ($t -match 'dev\.rikka\.rikkax') { $badGradle.Add("$($gf.FullName): rikkax dependency") | Out-Null }
    if ($t -match "exclude\s+group:\s*['\x22]androidx\.appcompat['\x22]") { $badGradle.Add("$($gf.FullName): appcompat exclude") | Out-Null }
}
if ($badGradle.Count -eq 0) { Add-Pass 'no-rikka-or-appcompat-exclude' 'Gradle clean' } else { Add-Fail 'no-rikka-or-appcompat-exclude' ($badGradle -join "`n") }

$rikkaHits = @(Find-NonCommentMatches $codeFiles 'import\s+(dev\.rikka|rikka)\.|extends\s+MaterialDialog|extends\s+MaterialActivity|:\s*MaterialDialog\s*\(' -CaseSensitive)
$legacyDialogSymbolHits = @(Find-NonCommentMatches $codeFiles '\bH2CO3LauncherDialog\b' -CaseSensitive)
if ($rikkaHits.Count -eq 0 -and $legacyDialogSymbolHits.Count -eq 0) {
    Add-Pass 'h2compose-dialog-only' 'No Rikka / MaterialDialog / MaterialActivity / H2CO3LauncherDialog symbols'
} else {
    Add-Fail 'h2compose-dialog-only' (($rikkaHits + $legacyDialogSymbolHits) -join "`n")
}

# 4. Legacy XML dialog view factory and legacy Compose bridges
$createViewHits = @(Find-NonCommentMatches $codeFiles '\bcreateDialogView\s*\(' -CaseSensitive)
$bareObserveHits = @(Find-NonCommentMatches $codeFiles '(?<![A-Za-z0-9_])observeAsState\s*\(' -CaseSensitive)
if ($createViewHits.Count -eq 0 -and $bareObserveHits.Count -eq 0) {
    Add-Pass 'lifecycle-aware-compose-bridges' 'createDialogView = 0, bare observeAsState() = 0'
} else {
    Add-Fail 'lifecycle-aware-compose-bridges' (($createViewHits + $bareObserveHits) -join "`n")
}

$fakeFxComposeFiles = Get-ChildItem (Join-Path $RepoRoot 'H2CO3\src') -Recurse -Filter 'FakeFxCompose.kt' -File -ErrorAction SilentlyContinue
if (@($fakeFxComposeFiles).Count -eq 0) { Add-Pass 'no-fakefx-compose-legacy' 'FakeFxCompose.kt removed' } else { Add-Fail 'no-fakefx-compose-legacy' 'FakeFxCompose.kt still exists' }

# 5. Legacy Host naming
$legacyHostHits = @(Find-NonCommentMatches $codeFiles '\bLegacy[A-Za-z0-9]*Host\b' -CaseSensitive)
if ($legacyHostHits.Count -eq 0) { Add-Pass 'no-legacy-host-naming' 'App*Host naming consistent' } else { Add-Fail 'no-legacy-host-naming' ($legacyHostHits -join "`n") }

# 6. UI XML layout whitelist (only native KeycodeView input matrix retained)
$allowedLayouts = @('dialog_select_keycode.xml', 'view_keyboard.xml')
$layoutDirs = @('H2CO3\src\main\res') | ForEach-Object { Join-Path $RepoRoot $_ } | Where-Object { Test-Path $_ } | Get-ChildItem -Directory -Filter 'layout*'
$badLayouts = New-Object System.Collections.Generic.List[string]
foreach ($ld in $layoutDirs) {
    foreach ($xml in (Get-ChildItem $ld.FullName -Filter '*.xml' -File)) {
        if ($allowedLayouts -notcontains $xml.Name) { $badLayouts.Add($xml.FullName) | Out-Null }
    }
}
if ($badLayouts.Count -eq 0) { Add-Pass 'layout-xml-whitelist' 'Only KeycodeView matrix XML retained' } else { Add-Fail 'layout-xml-whitelist' ($badLayouts -join "`n") }

# 7. Dynamic img_* drawable protection contract
$drawableNames = @{}
$drawDirs = @('H2CO3\src\main\res') | ForEach-Object { Join-Path $RepoRoot $_ } | Where-Object { Test-Path $_ } | Get-ChildItem -Directory -Filter 'drawable*'
foreach ($dd in $drawDirs) {
    foreach ($f in (Get-ChildItem $dd.FullName -File)) {
        $drawableNames[[IO.Path]::GetFileNameWithoutExtension($f.Name)] = $true
    }
}
$referencedImgs = @{}
foreach ($cf in $codeFiles) {
    $txt = [IO.File]::ReadAllText($cf.FullName)
    foreach ($m in [regex]::Matches($txt, '"(img_[A-Za-z0-9_]+)"')) { $referencedImgs[$m.Groups[1].Value] = $true }
}
$missingImgs = @($referencedImgs.Keys | Where-Object { -not $drawableNames.ContainsKey($_) })
if ($missingImgs.Count -eq 0 -and $referencedImgs.Count -gt 0) {
    Add-Pass 'img-drawable-contract' "$($referencedImgs.Count) dynamic img_* drawables present"
} else {
    Add-Fail 'img-drawable-contract' "Missing dynamic drawables: $($missingImgs -join ', ')"
}

# 8. strings_<feature>.xml naming, duplicate keys and orphan translation keys
$resRoot = Join-Path $RepoRoot 'H2CO3\src\main\res'
$allValuesDirs = Get-ChildItem $resRoot -Directory | Where-Object { $_.Name -eq 'values' -or $_.Name -match '^values-[a-zA-Z]' }
$defKeys = @{}
$badStrings = New-Object System.Collections.Generic.List[string]
foreach ($vd in $allValuesDirs) {
    $seen = @{}
    foreach ($sf in (Get-ChildItem $vd.FullName -Filter 'strings*.xml' -File)) {
        if ($sf.Name -notmatch '^strings(_[a-z0-9]+)*\.xml$') {
            $badStrings.Add("Invalid strings file name: $($sf.FullName)") | Out-Null
        }
        $doc = [System.Xml.Linq.XDocument]::Load($sf.FullName)
        foreach ($s in $doc.Root.Elements('string')) {
            $k = $s.Attribute('name').Value
            if ($seen.ContainsKey($k)) { $badStrings.Add("Duplicate key '$k' in $($vd.FullName)") | Out-Null }
            $seen[$k] = $true
            if ($vd.Name -eq 'values') { $defKeys[$k] = $true }
        }
    }
}
foreach ($vd in $allValuesDirs) {
    if ($vd.Name -eq 'values') { continue }
    foreach ($sf in (Get-ChildItem $vd.FullName -Filter 'strings*.xml' -File)) {
        $doc = [System.Xml.Linq.XDocument]::Load($sf.FullName)
        foreach ($s in $doc.Root.Elements('string')) {
            $k = $s.Attribute('name').Value
            if (-not $defKeys.ContainsKey($k)) { $badStrings.Add("Orphan string key '$k' in $($sf.FullName)") | Out-Null }
        }
    }
}
if ($badStrings.Count -eq 0) { Add-Pass 'strings-convention' 'Feature shards named/namespaced cleanly, no duplicates or orphans' } else { Add-Fail 'strings-convention' ($badStrings -join "`n") }

Write-Host ""
Write-Host ("Compose guardrails summary: {0} passed, {1} failed" -f $script:passes.Count, $script:failures.Count)
if ($script:failures.Count -gt 0) { exit 1 }
exit 0