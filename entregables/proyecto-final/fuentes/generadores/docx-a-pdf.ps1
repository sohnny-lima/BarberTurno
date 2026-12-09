param([string]$Docx, [string]$Pdf)
$ErrorActionPreference = 'Stop'
& (Join-Path $PSScriptRoot 'exportar-word-199b.ps1') -Docx $Docx -Pdf $Pdf
