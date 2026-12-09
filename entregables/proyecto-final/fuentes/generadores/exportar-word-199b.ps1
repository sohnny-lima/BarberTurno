param([string]$Docx, [string]$Pdf)
$ErrorActionPreference = 'Stop'
$wordInforme = $null
$docInforme = $null
$pdfTemporal = Join-Path $PSScriptRoot ('exportacion-' + [Guid]::NewGuid().ToString('N') + '.pdf')
try {
    $wordInforme = New-Object -ComObject Word.Application
    $wordInforme.Visible = $false
    $wordInforme.DisplayAlerts = 0
    $docInforme = $wordInforme.Documents.Open($Docx, $false, $false)
    'DOCX abierto.'
    foreach ($tocInforme in $docInforme.TablesOfContents) { $tocInforme.Update() | Out-Null }
    'Índice actualizado.'
    $docInforme.Repaginate()
    foreach ($tocInforme in $docInforme.TablesOfContents) { $tocInforme.UpdatePageNumbers() | Out-Null }
    $docInforme.Save()
    'DOCX guardado.'
    $docInforme.ExportAsFixedFormat($pdfTemporal, 17, $false, 0, 0, 1, 1, 0, $true, $true, 1)
    Copy-Item -LiteralPath $pdfTemporal -Destination $Pdf -Force
    Remove-Item -LiteralPath $pdfTemporal
    'PDF exportado. El recuento se comprueba al reabrir el PDF.'
} catch { Write-Output ('ERROR DE EXPORTACIÓN: ' + $_.Exception.Message); throw } finally {
    if ($docInforme) { try { $docInforme.Close($false) } catch { }; [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($docInforme) }
    if ($wordInforme) { try { $wordInforme.Quit() } catch { }; [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($wordInforme) }
    [GC]::Collect()
    [GC]::WaitForPendingFinalizers()
}
