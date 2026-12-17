$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$run = Join-Path $PSScriptRoot "run_windows.bat"
$action = New-ScheduledTaskAction -Execute "cmd.exe" -Argument ('/c "' + $run + '"') -WorkingDirectory $root
$trigger = New-ScheduledTaskTrigger -AtLogOn -User $env:USERNAME
Register-ScheduledTask -TaskName "LangXeko Server Manager" -Action $action -Trigger $trigger -Description "Start Lang Xeko Minecraft server manager at Windows sign-in" -RunLevel Limited -Force | Out-Null
Write-Host "Da cai tu khoi dong khi dang nhap Windows."
