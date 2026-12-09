param([string]$Datos, [string]$Salida, [string]$Control)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$datosPres = Get-Content -LiteralPath $Datos -Raw -Encoding utf8 | ConvertFrom-Json
$basePres = Split-Path -Parent $Datos
New-Item -ItemType Directory -Force -Path $Control | Out-Null
function Color-Pres([string]$Hex) {
    $rr = [Convert]::ToInt32($Hex.Substring(0, 2), 16)
    $gg = [Convert]::ToInt32($Hex.Substring(2, 2), 16)
    $bb = [Convert]::ToInt32($Hex.Substring(4, 2), 16)
    return $rr + 256 * $gg + 65536 * $bb
}
function Texto-Pres($Slide, [string]$Texto, $X, $Y, $W, $H, $Tam = 24, [string]$Color = '14231D', $Negrita = $false) {
    $obj = $Slide.Shapes.AddTextbox(1, $X, $Y, $W, $H)
    $obj.TextFrame.WordWrap = -1
    $obj.TextFrame.MarginLeft = 0; $obj.TextFrame.MarginRight = 0
    $obj.TextFrame.MarginTop = 0; $obj.TextFrame.MarginBottom = 0
    $obj.TextFrame.TextRange.Text = $Texto
    $obj.TextFrame.TextRange.Font.Name = 'Calibri'
    $obj.TextFrame.TextRange.Font.Size = $Tam
    $obj.TextFrame.TextRange.Font.Bold = [int]$Negrita * -1
    $obj.TextFrame.TextRange.Font.Color.RGB = Color-Pres $Color
    return $obj
}
function Nodo-Pres($Slide, [string]$Titulo, [string]$Cuerpo, $X, $Y, $W, $H) {
    $obj = $Slide.Shapes.AddShape(1, $X, $Y, $W, $H)
    $obj.Fill.ForeColor.RGB = Color-Pres 'EEF5F1'
    $obj.Line.ForeColor.RGB = Color-Pres '9FB3AA'
    $null = Texto-Pres $Slide $Titulo ($X + 12) ($Y + 10) ($W - 24) 30 23 '145C43' $true
    $null = Texto-Pres $Slide $Cuerpo ($X + 12) ($Y + 46) ($W - 24) ($H - 50) 19
}
function Linea-Pres($Slide, $X, $Y, $XX, $YY) {
    $obj = $Slide.Shapes.AddLine($X, $Y, $XX, $YY)
    $obj.Line.ForeColor.RGB = Color-Pres '145C43'; $obj.Line.Weight = 2
    $obj.Line.EndArrowheadStyle = 3
}
function Imagen-Pres($Slide, [string]$Archivo, $X, $Y, $W, $H) {
    $im = [System.Drawing.Image]::FromFile($Archivo)
    try { $ancho = $W; $alto = $W * $im.Height / $im.Width
        if ($alto -gt $H) { $alto = $H; $ancho = $H * $im.Width / $im.Height }
        $null = $Slide.Shapes.AddPicture($Archivo, 0, -1, ($X + ($W - $ancho) / 2), $Y, $ancho, $alto)
    } finally { $im.Dispose() }
}
$ppt = $null; $pres = $null
try {
    $ppt = New-Object -ComObject PowerPoint.Application
    $pres = $ppt.Presentations.Add(0)
    $pres.PageSetup.SlideWidth = 960; $pres.PageSetup.SlideHeight = 540
    foreach ($dato in $datosPres.slides) {
        $slide = $pres.Slides.Add($pres.Slides.Count + 1, 12)
        $slide.FollowMasterBackground = 0
        $slide.Background.Fill.ForeColor.RGB = Color-Pres 'FFFFFF'
        if ($dato.tipo -eq 'portada') {
            $slide.Background.Fill.ForeColor.RGB = Color-Pres '145C43'
            $null = Texto-Pres $slide $dato.titulo 55 100 850 90 62 'FFFFFF' $true
            $null = Texto-Pres $slide $dato.subtitulo 58 195 840 55 30 'FFFFFF'
            $null = Texto-Pres $slide ($dato.items -join "`r") 58 295 840 170 21 'EEF5F1'
        } else {
            $null = Texto-Pres $slide $dato.titulo 42 28 880 65 34 '145C43' $true
            $null = Texto-Pres $slide 'BarberIA · Proyecto Final' 42 510 520 20 10 '4A5A54'
            $null = Texto-Pres $slide ([string]$dato.n) 900 510 30 20 10 '4A5A54'
            $null = Texto-Pres $slide $dato.fuente 42 478 865 25 10 '4A5A54'
            if ($dato.tipo -eq 'arquitectura') {
                Nodo-Pres $slide 'Angular 22' "Vista y PWA`rPermisos de Java" 42 135 225 120
                Nodo-Pres $slide 'Spring Boot 4.1.1' "REST / DTO`rServicios y transacciones" 340 135 270 120
                Nodo-Pres $slide 'PostgreSQL 18' "RLS por negocio`rClaves y EXCLUDE" 685 135 235 120
                Linea-Pres $slide 270 193 333 193; Linea-Pres $slide 615 193 677 193
                $null = Texto-Pres $slide "MVC lógico y repositorios`rReglas de negocio en Java`rMaven incorpora interfaz y API en un jar`rInyección por constructor y pruebas" 45 305 870 160 25
            } elseif ($dato.tipo -eq 'datos') {
                Nodo-Pres $slide 'Usuario global' "Una identidad`rVarios papeles locales" 42 120 250 120
                Nodo-Pres $slide 'Negocio' "Membresía y ficha local`rContexto RLS por transacción" 350 120 290 120
                Nodo-Pres $slide 'Reserva' "Cliente / barbero / servicio`rEstado e intervalo" 690 120 230 120
                Linea-Pres $slide 295 180 342 180; Linea-Pres $slide 643 180 683 180
                $null = Texto-Pres $slide "1 Bloquear ficha y barbero en orden`r2 Revalidar disponibilidad y límites`r3 Guardar reserva, auditoría y aviso`r4 EXCLUDE protege ante solapes concurrentes" 45 290 870 160 25
            } elseif ($dato.tipo -eq 'demo') {
                Imagen-Pres $slide (Join-Path $basePres 'capturas/12-cliente-reserva-confirmar-celular.png') 42 112 180 340
                Imagen-Pres $slide (Join-Path $basePres 'capturas/74-ux3-agenda-nota-celular.png') 230 112 180 340
                Imagen-Pres $slide (Join-Path $basePres 'capturas/21-dueno-agenda-escritorio.png') 435 120 485 310
                $null = Texto-Pres $slide 'Respaldo visual local con datos ficticios' 435 435 485 30 15 '4A5A54'
            } else {
                $yy = 125
                foreach ($item in $dato.items) {
                    $null = Texto-Pres $slide ([string]$item) 48 $yy 860 62 25
                    $yy += 66
                }
            }
        }
        $slide.NotesPage.Shapes.Placeholders.Item(2).TextFrame.TextRange.Text = [string]$dato.notas
    }
    $pres.SaveAs($Salida, 24)
    $problemas = @()
    foreach ($slide in $pres.Slides) {
        foreach ($obj in $slide.Shapes) {
            if ($obj.HasTextFrame -eq -1 -and $obj.TextFrame.HasText -eq -1) {
                if ($obj.TextFrame.TextRange.BoundHeight -gt ($obj.Height + 2)) {
                    $problemas += "Texto fuera de altura: slide $($slide.SlideIndex), forma $($obj.Id)"
                }
            }
        }
        $slide.Export((Join-Path $Control ('s{0:D2}.png' -f $slide.SlideIndex)), 'PNG', 1600, 900)
    }
    $problemas | Set-Content -LiteralPath (Join-Path $Control 'ajuste-texto.txt') -Encoding utf8
    "Diapositivas: $($pres.Slides.Count); desbordes de altura: $($problemas.Count)"
} finally {
    if ($pres) { $pres.Close(); [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($pres) }
    if ($ppt) { $ppt.Quit(); [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($ppt) }
    [GC]::Collect(); [GC]::WaitForPendingFinalizers()
}
