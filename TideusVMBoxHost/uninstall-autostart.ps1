$ErrorActionPreference = "Stop"
$taskName = "Zayvrix Host"
Unregister-ScheduledTask -TaskName $taskName -Confirm:$false -ErrorAction SilentlyContinue
Write-Host "Da go tac vu tu dong khoi dong Zayvrix Host."
