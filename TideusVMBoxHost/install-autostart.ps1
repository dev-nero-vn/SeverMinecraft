$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$start = Join-Path $root "start-host.ps1"
if (-not (Test-Path $start)) { throw "Khong tim thay start-host.ps1." }
$taskName = "TIDEUS VM BOX Host"
$argument = '-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File "' + $start + '"'
$action = New-ScheduledTaskAction -Execute "powershell.exe" -Argument $argument -WorkingDirectory $root
$trigger = New-ScheduledTaskTrigger -AtLogOn
$principal = New-ScheduledTaskPrincipal -UserId $env:USERNAME -LogonType Interactive -RunLevel Limited
$settings = New-ScheduledTaskSettingsSet -StartWhenAvailable -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries -ExecutionTimeLimit (New-TimeSpan -Seconds 0)
Register-ScheduledTask -TaskName $taskName -Action $action -Trigger $trigger -Principal $principal -Settings $settings -Force | Out-Null
Write-Host "Da them TIDEUS VM BOX Host vao Startup cua tai khoan Windows." -ForegroundColor Green
Write-Host "Host tu mo khi ban dang nhap Windows. PC van phai bat va khong duoc Sleep de VM chay 24/7."
