# Makes android/store/feature-graphic.png (Google Play feature graphic, 1024 x 500) from the app icon files:
# the app name and a tagline on the left, the icon's remote drawn large on the right.
# Run from the repo folder in PowerShell:  .\tools\make-feature-graphic.ps1
# Like make-play-icon.ps1: builds an SVG and lets Microsoft Edge save it as a PNG.
param(
    [string]$Out = "android\store\feature-graphic.png",
    [string]$Name = "Steady Remote",
    [string]$Tagline = "Pair once. It reconnects by itself.",
    [string]$Edge = "${env:ProgramFiles(x86)}\Microsoft\Edge\Application\msedge.exe"
)
$ErrorActionPreference = "Stop"
$res = "android\app\src\main\res\drawable"
$a = "http://schemas.android.com/apk/res/android"

# Colors and remote shapes come from the icon's layers.
[xml]$bg = Get-Content "$res\ic_launcher_background.xml"
$bgColor = $bg.vector.path.GetAttribute("fillColor", $a)
[xml]$fg = Get-Content "$res\ic_launcher_foreground.xml"
$paths = foreach ($p in $fg.vector.group.path) {
    $d = $p.GetAttribute("pathData", $a)
    $fill = $p.GetAttribute("fillColor", $a); if (-not $fill) { $fill = "none" }
    $stroke = $p.GetAttribute("strokeColor", $a)
    $extra = if ($stroke) { " stroke=`"$stroke`" stroke-width=`"$($p.GetAttribute("strokeWidth", $a))`"" } else { "" }
    "<path d=`"$d`" fill=`"$fill`"$extra/>"
}

# The remote is drawn around (0,0) and is 188 units tall; scale 2.15 makes it about 404 px tall.
$svg = @"
<svg xmlns="http://www.w3.org/2000/svg" width="1024" height="500" viewBox="0 0 1024 500">
<rect width="1024" height="500" fill="$bgColor"/>
<g font-family="Segoe UI, Roboto, Arial, sans-serif">
  <text x="88" y="232" font-size="76" font-weight="700" fill="#1F1F23">$Name</text>
  <rect x="92" y="262" width="64" height="6" rx="3" fill="#E5484D"/>
  <text x="88" y="322" font-size="32" font-weight="400" fill="#4A4A52">$Tagline</text>
</g>
<g transform="translate(808,250) scale(2.15)">
$($paths -join "`n")
</g>
</svg>
"@
$svgFile = Join-Path $env:TEMP "tv-remote-feature-graphic.svg"
Set-Content -Path $svgFile -Value $svg -Encoding utf8

$outFull = Join-Path (Get-Location) $Out
if (Test-Path $outFull) { Remove-Item $outFull }
# Edge prints harmless warnings; don't let them stop the script. We check the file afterwards instead.
$ErrorActionPreference = "Continue"
& $Edge --headless --disable-gpu --hide-scrollbars --window-size="1024,500" --screenshot="$outFull" ("file:///" + ($svgFile -replace '\\', '/')) 2>&1 | Out-Null
Remove-Item $svgFile
if (-not (Test-Path $outFull)) { throw "Edge did not save the picture. Is Edge at: $Edge ?" }
Write-Output "Saved $Out"
