$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
py -3 -m pip install --upgrade pip pyinstaller
py -3 -m PyInstaller --onefile --windowed --clean --noconfirm --name TideusCraft tideuscraft.py
if ($LASTEXITCODE -ne 0) { throw "PyInstaller build failed" }
Write-Host "Build complete: dist\TideusCraft.exe"
