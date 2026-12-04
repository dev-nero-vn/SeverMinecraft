$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$local = Join-Path $env:LOCALAPPDATA "TideusVMBox"
$src = Join-Path $local "Androidbox-src"
$python = Join-Path $root ".venv\Scripts\python.exe"
if (-not (Test-Path $python)) { throw "Chay install-host.ps1 truoc." }
if (-not (Test-Path (Join-Path $src "androidbox\__init__.py"))) { throw "Thieu AndroidBox source. Chay install-host.ps1." }
$env:TIDEUS_ANDROIDBOX_SOURCE = $src
$env:PYTHONPATH = $src
Set-Location $root
Write-Host "TIDEUS VM BOX Host - khong dong cua so nay khi dang dung VM." -ForegroundColor Cyan
& $python -m uvicorn app:app --host 0.0.0.0 --port 8765
