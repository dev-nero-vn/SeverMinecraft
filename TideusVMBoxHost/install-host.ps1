$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$local = Join-Path $env:LOCALAPPDATA "TideusVMBox"
$src = Join-Path $local "Androidbox-src"
New-Item -ItemType Directory -Force -Path $local | Out-Null
if (-not (Get-Command git -ErrorAction SilentlyContinue)) { throw "Can Git for Windows trước." }
if (-not (Get-Command py -ErrorAction SilentlyContinue)) { throw "Can cai Python 3.12 truoc." }
$pyver = py -3.12 --version 2>$null
if (-not $pyver) { throw "Khong tim thay Python 3.12. Cai Python 3.12 roi chay lai." }
if (-not (Test-Path (Join-Path $src "androidbox\__init__.py"))) {
  if (Test-Path $src) { Remove-Item -Recurse -Force $src }
  git clone --depth 1 https://github.com/Wolklaw/Androidbox.git $src
  if ($LASTEXITCODE -ne 0) { throw "Tai ma nguon AndroidBox that bai." }
}
$venv = Join-Path $root ".venv"
if (-not (Test-Path (Join-Path $venv "Scripts\python.exe"))) { py -3.12 -m venv $venv }
$python = Join-Path $venv "Scripts\python.exe"
& $python -m pip install --upgrade pip
& $python -m pip install -r (Join-Path $src "requirements.txt")
& $python -m pip install -r (Join-Path $root "requirements.txt")
if ($LASTEXITCODE -ne 0) { throw "Cai thu vien that bai." }
Write-Host ""
Write-Host "TIDEUS VM BOX Host da cai xong." -ForegroundColor Green
Write-Host "AndroidBox source: $src"
Write-Host "Chay start-host.ps1 de mo bang quan ly."
