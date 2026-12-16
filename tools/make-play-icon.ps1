# Makes android/store/play-icon-512.png (the Google Play listing icon) from the app's own icon files,
# so the store picture always matches the launcher icon.
# Run from the repo folder in PowerShell:  .\tools\make-play-icon.ps1
# How: Android vector paths use the same path language as SVG, so we turn the icon's two layers
# into one SVG file and let Microsoft Edge save a screenshot of it.
param(
    [string]$Out = "android\store\play-icon-512.png",
    [int]$Px = 512,
    # How much of the 108 dp icon canvas to show. Phones show about the middle 72 dp; 78 leaves a little air.
    [double]$ShowDp = 78,
    [string]$Edge = "${env:ProgramFiles(x86)}\Microsoft\Edge\Application\msedge.exe"
)
$ErrorActionPreference = "Stop"
$res = "android\app\src\main\res\drawable"
$a = "http://schemas.android.com/apk/res/android"

# Background color: the fill of the background layer's square.
[xml]$bg = Get-Content "$res\ic_launcher_background.xml"
$bgColor = $bg.vector.path.GetAttribute("fillColor", $a)

# Foreground: copy every path (and the group's move to the middle) into SVG.
[xml]$fg = Get-Content "$res\ic_launcher_foreground.xml"
$view = [double]$fg.vector.GetAttribute("viewportWidth", $a)
$group = $fg.vector.group
$tx = $group.GetAttribute("translateX", $a); $ty = $group.GetAttribute("translateY", $a)
$paths = foreach ($p in $group.path) {
    $d = $p.GetAttribute("pathData", $a)
    $fill = $p.GetAttribute("fillColor", $a); if (-not $fill) { $fill = "none" }
    $stroke = $p.GetAttribute("strokeColor", $a)
    $width = $p.GetAttribute("strokeWidth", $a)
    $extra = if ($stroke) { " stroke=`"$stroke`" stroke-width=`"$width`"" } else { "" }
    "<path d=`"$d`" fill=`"$fill`"$extra/>"
}

# Show the middle $ShowDp of the 108 dp canvas.
$size = $view * $ShowDp / 108
$start = ($view - $size) / 2
$svg = @"
<svg xmlns="http://www.w3.org/2000/svg" width="$Px" height="$Px" viewBox="$start $start $size $size">
<rect x="0" y="0" width="$view" height="$view" fill="$bgColor"/>
<g transform="translate($tx,$ty)">
$($paths -join "`n")
</g>
</svg>
"@
$svgFile = Join-Path $env:TEMP "tv-remote-play-icon.svg"
Set-Content -Path $svgFile -Value $svg -Encoding utf8

$outFull = Join-Path (Get-Location) $Out
if (Test-Path $outFull) { Remove-Item $outFull }
# Edge prints harmless warnings; don't let them stop the script. We check the file afterwards instead.
$ErrorActionPreference = "Continue"
& $Edge --headless --disable-gpu --hide-scrollbars --window-size="$Px,$Px" --screenshot="$outFull" ("file:///" + ($svgFile -replace '\\', '/')) 2>&1 | Out-Null
Remove-Item $svgFile
if (-not (Test-Path $outFull)) { throw "Edge did not save the picture. Is Edge at: $Edge ?" }

# Google Play wants the icon as a 32-bit PNG (with an alpha channel); Edge saves 24-bit. Convert it.
Add-Type -AssemblyName System.Drawing
$src = [System.Drawing.Image]::FromFile($outFull)
$argb = New-Object System.Drawing.Bitmap $src.Width, $src.Height, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$g = [System.Drawing.Graphics]::FromImage($argb)
$g.DrawImage($src, 0, 0, $src.Width, $src.Height)
$g.Dispose(); $src.Dispose()
$argb.Save($outFull, [System.Drawing.Imaging.ImageFormat]::Png)
$argb.Dispose()
Write-Output "Saved $Out"
