# Run PowerShell as Administrator. Rules apply only to Private networks.
$ErrorActionPreference = "Stop"
$rules = @(
  @{ Name="LangXeko Java TCP"; Protocol="TCP"; Port="25565" },
  @{ Name="LangXeko Bedrock UDP"; Protocol="UDP"; Port="19132" },
  @{ Name="LangXeko Bedrock TCP"; Protocol="TCP"; Port="19132" }
)
foreach ($r in $rules) {
  Get-NetFirewallRule -DisplayName $r.Name -ErrorAction SilentlyContinue | Remove-NetFirewallRule
  New-NetFirewallRule -DisplayName $r.Name -Direction Inbound -Action Allow -Protocol $r.Protocol -LocalPort $r.Port -RemoteAddress LocalSubnet -Profile Private | Out-Null
}
Get-NetFirewallRule -DisplayName "LangXeko Manager LAN" -ErrorAction SilentlyContinue | Remove-NetFirewallRule
New-NetFirewallRule -DisplayName "LangXeko Manager LAN" -Direction Inbound -Action Allow -Protocol TCP -LocalPort 8787 -RemoteAddress LocalSubnet -Profile Private | Out-Null
Write-Host "Da tao firewall rules cho LAN/Wi-Fi rieng. Khong mo trang quan tri ra Internet."
