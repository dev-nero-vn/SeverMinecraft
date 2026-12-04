$ErrorActionPreference = "Stop"
$taskName = "TIDEUS VM BOX Host"
Unregister-ScheduledTask -TaskName $taskName -Confirm:$false -ErrorAction SilentlyContinue
Write-Host "Da go tac vu tu dong khoi dong TIDEUS VM BOX Host."
