# Makes android/store/play-icon-512.png (Google Play listing icon) from the same shapes as the app icon.
# Run in PowerShell:  .\tools\make-play-icon.ps1 -Out android\store\play-icon-512.png
param([string]$Out, [int]$Px = 512, [double]$Crop = 78)
# Draws the app icon (same shapes as ic_launcher_*.xml, 108-unit canvas) into a square PNG.
# Crop = how many of the 108 units around the center to show.
Add-Type -AssemblyName System.Drawing
$s = $Px / $Crop
$o = (108 - $Crop) / 2
function P([double]$x, [double]$y) { New-Object System.Drawing.PointF ([float](($x - $o) * $s)), ([float](($y - $o) * $s)) }

$bmp = New-Object System.Drawing.Bitmap $Px, $Px
$g = [System.Drawing.Graphics]::FromImage($bmp)
$g.SmoothingMode = 'AntiAlias'
$top = [System.Drawing.Color]::FromArgb(255, 0x2B, 0x2B, 0x30)
$bot = [System.Drawing.Color]::FromArgb(255, 0x10, 0x10, 0x12)
# Gradient over the full 108 canvas, as in the app.
$brush = New-Object System.Drawing.Drawing2D.LinearGradientBrush (P 54 0), (P 54 108), $top, $bot
$g.FillRectangle($brush, 0, 0, $Px, $Px)

$white = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::White)
$d = 4 / [math]::Sqrt(2)
foreach ($turn in 0..3) {
    $pts = New-Object System.Collections.Generic.List[System.Drawing.PointF]
    # Outer arc, then inner arc back, as points. "up" piece: u = |x| + d, rotated by turn.
    foreach ($ring in @(@{r = 26; dir = 1 }, @{r = 16; dir = -1 })) {
        $r = $ring.r
        $xEdge = (-$d + [math]::Sqrt(2 * $r * $r - $d * $d)) / 2
        $a0 = [math]::Atan2($xEdge + $d, -$xEdge)   # angle of the left end (x left, up)
        $a1 = [math]::Atan2($xEdge + $d, $xEdge)
        $n = 40
        for ($i = 0; $i -le $n; $i++) {
            $t = if ($ring.dir -eq 1) { $i / $n } else { 1 - $i / $n }
            $a = $a0 + ($a1 - $a0) * $t
            $x = $r * [math]::Cos($a); $up = $r * [math]::Sin($a)
            $sx = $x; $sy = -$up
            for ($k = 0; $k -lt $turn; $k++) { $tmp = $sx; $sx = -$sy; $sy = $tmp }
            $pts.Add((P (54 + $sx) (54 + $sy)))
        }
    }
    $g.FillPolygon($white, $pts.ToArray())
}

$pen = New-Object System.Drawing.Pen $top, ([float](2 * $s))
$pen.StartCap = 'Round'; $pen.EndCap = 'Round'; $pen.LineJoin = 'Round'
$g.DrawLines($pen, [System.Drawing.PointF[]]@((P 50.5 34.75), (P 54 31.25), (P 57.5 34.75)))
$g.DrawLines($pen, [System.Drawing.PointF[]]@((P 73.25 50.5), (P 76.75 54), (P 73.25 57.5)))
$g.DrawLines($pen, [System.Drawing.PointF[]]@((P 57.5 73.25), (P 54 76.75), (P 50.5 73.25)))
$g.DrawLines($pen, [System.Drawing.PointF[]]@((P 34.75 57.5), (P 31.25 54), (P 34.75 50.5)))

$red = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(255, 0xE5, 0x39, 0x35))
$c = P 45 45
$g.FillEllipse($red, $c.X, $c.Y, [float](18 * $s), [float](18 * $s))

$bmp.Save($Out, [System.Drawing.Imaging.ImageFormat]::Png)
$g.Dispose(); $bmp.Dispose()
