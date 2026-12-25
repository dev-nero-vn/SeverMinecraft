param(
    [string]$RepositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path,
    [string]$OutputDirectory = ""
)
$ErrorActionPreference = "Stop"
function SaveUtf8([string]$Path, [string]$Text) {
    [IO.File]::WriteAllText($Path, $Text, [Text.UTF8Encoding]::new($false))
}
$RepositoryRoot = (Resolve-Path $RepositoryRoot).Path
$archive = Join-Path $RepositoryRoot "winqemufrontend-main.zip"
if (!(Test-Path $archive)) { throw "Missing winqemufrontend-main.zip in repository root." }

$work = Join-Path ([IO.Path]::GetTempPath()) ("TideusNexus-" + [Guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $work -Force | Out-Null
Expand-Archive -LiteralPath $archive -DestinationPath $work -Force
$sln = Get-ChildItem -LiteralPath $work -Filter "WinQemu.sln" -File -Recurse | Select-Object -First 1
if (!$sln) { throw "WinQemu.sln was not found inside winqemufrontend-main.zip." }

$root = $sln.Directory.FullName
$app = Join-Path $root "src\App\WinQemu.App.csproj"
$xamlPath = Join-Path $root "src\App\MainWindow.xaml"
$presetPath = Join-Path $root "src\Core\Presets\GuestPresetCatalog.cs"
$propsPath = Join-Path $root "Directory.Build.props"
foreach ($file in @($app, $xamlPath, $presetPath, $propsPath)) {
    if (!(Test-Path $file)) { throw "Missing expected source file: $file" }
}

$brandDir = Join-Path $root "assets\brand"
New-Item -ItemType Directory -Path $brandDir -Force | Out-Null
python (Join-Path $PSScriptRoot "generate_brand.py") $brandDir
if ($LASTEXITCODE -ne 0) { throw "Logo generation failed." }

$props = [IO.File]::ReadAllText($propsPath, [Text.Encoding]::UTF8)
$props = $props.Replace("<Company>WinQEMU Contributors</Company>", "<Company>Tideus Studio</Company>")
$props = $props.Replace("<Product>WinQEMU Frontend</Product>", "<Product>TIDEUS NEXUS - Virtual PC Workspace</Product>")
SaveUtf8 $propsPath $props

$project = [IO.File]::ReadAllText($app, [Text.Encoding]::UTF8)
$project = $project.Replace("<AssemblyName>WinQemu.App</AssemblyName>", "<AssemblyName>TideusNexus</AssemblyName>")
SaveUtf8 $app $project

$xaml = [IO.File]::ReadAllText($xamlPath, [Text.Encoding]::UTF8)
$replacements = @{
    'Title="WinQEMU — Virtual Machine Manager"' = 'Title="TIDEUS NEXUS — Máy tính ảo"'
    '<TextBlock Text="WinQEMU"' = '<TextBlock Text="TIDEUS NEXUS"'
    'Content="Library"' = 'Content="Máy ảo"'
    'Content="New VM"' = 'Content="Tạo máy ảo"'
    'Content="Guest Display"' = 'Content="Màn hình ảo"'
    'Content="Hardware Editor"' = 'Content="Phần cứng"'
    'Content="Snapshots &amp; Clone"' = 'Content="Điểm lưu &amp; Bản sao"'
    'Content="Multi-Arch &amp; ISO"' = 'Content="Hệ điều hành &amp; ISO"'
    'Content="Settings"' = 'Content="Cài đặt"'
    'Text="Virtual Machines"' = 'Text="Không gian máy ảo"'
    'Text="Create a Virtual Machine"' = 'Text="Tạo máy ảo mới"'
    'Text="Browse ISO"' = 'Text="Chọn tệp ISO"'
    'Text="Guest Preset"' = 'Text="Mẫu hệ điều hành"'
    'Text="Virtual Machine Name"' = 'Text="Tên máy ảo"'
    'Text="3. Hardware Resources (Memory, CPU, Disk Size)"' = 'Text="3. Tài nguyên máy ảo (RAM, CPU, ổ đĩa)"'
    'Text="Memory (MiB) — Recommended: 4096 MiB"' = 'Text="RAM (MiB) — Đề xuất: 4096 MiB"'
    'Text="Virtual CPUs — Recommended: 4"' = 'Text="CPU ảo — Đề xuất: 2"'
    'Text="Virtual Disk (GiB) — Recommended: 32 GiB"' = 'Text="Ổ đĩa ảo (GiB) — Đề xuất: 64 GiB"'
    'Content="Create VM"' = 'Content="Tạo máy ảo"'
    'Text="Create &amp; Start VM"' = 'Text="Tạo và khởi động máy ảo"'
    'Text="Advanced Hardware Editor"' = 'Text="Cấu hình phần cứng nâng cao"'
    'Text="Save Hardware Changes"' = 'Text="Lưu cấu hình phần cứng"'
    'Text="Snapshots &amp; Virtual Machine Cloning"' = 'Text="Điểm lưu và nhân bản máy ảo"'
    'Text="Settings, Runtime Management &amp; Diagnostics"' = 'Text="Cài đặt, bộ máy ảo và chẩn đoán"'
    'Text="Install QEMU"' = 'Text="Cài QEMU"'
    'Text="Enable WHPX"' = 'Text="Bật tăng tốc WHPX"'
    'Text="Save Preferences"' = 'Text="Lưu cài đặt"'
    'Text="Start VM"' = 'Text="Khởi động máy ảo"'
    'Text="Pause"' = 'Text="Tạm dừng"'
    'Text="Force Off"' = 'Text="Tắt ngay"'
    'PlaceholderText="Search VMs, OS, arch..."' = 'PlaceholderText="Tìm máy ảo, hệ điều hành, kiến trúc..."'
}
foreach ($key in $replacements.Keys) { $xaml = $xaml.Replace($key, $replacements[$key]) }
$xaml = $xaml.Replace('<Grid x:Name="MainRootGrid" SizeChanged=', '<Grid x:Name="MainRootGrid" Background="#070914" SizeChanged=')

$stars = '<Canvas Grid.RowSpan="3" IsHitTestVisible="False"><Ellipse Canvas.Left="170" Canvas.Top="105" Width="3" Height="3" Fill="#B9D7FF" Opacity="0.55"/><Ellipse Canvas.Left="420" Canvas.Top="205" Width="2" Height="2" Fill="#8CEBFF" Opacity="0.48"/><Ellipse Canvas.Left="690" Canvas.Top="85" Width="3" Height="3" Fill="#D8C7FF" Opacity="0.50"/><Ellipse Canvas.Left="980" Canvas.Top="180" Width="2" Height="2" Fill="#B9D7FF" Opacity="0.45"/><Ellipse Canvas.Left="1190" Canvas.Top="95" Width="3" Height="3" Fill="#8CEBFF" Opacity="0.42"/><Ellipse Canvas.Left="250" Canvas.Top="390" Width="2" Height="2" Fill="#D8C7FF" Opacity="0.42"/><Ellipse Canvas.Left="560" Canvas.Top="470" Width="3" Height="3" Fill="#B9D7FF" Opacity="0.50"/><Ellipse Canvas.Left="850" Canvas.Top="360" Width="2" Height="2" Fill="#8CEBFF" Opacity="0.50"/><Ellipse Canvas.Left="1100" Canvas.Top="510" Width="3" Height="3" Fill="#D8C7FF" Opacity="0.42"/><Ellipse Canvas.Left="1300" Canvas.Top="690" Width="2" Height="2" Fill="#B9D7FF" Opacity="0.55"/></Canvas>'
$rowDefinitionsClose = "        </Grid.RowDefinitions>"
$rowDefinitionsIndex = $xaml.IndexOf($rowDefinitionsClose)
if ($rowDefinitionsIndex -lt 0) { throw "Root Grid.RowDefinitions closing tag was not found." }
$insertAt = $rowDefinitionsIndex + $rowDefinitionsClose.Length
$xaml = $xaml.Insert($insertAt, [Environment]::NewLine + "        " + $stars)
SaveUtf8 $xamlPath $xaml

$preset = [IO.File]::ReadAllText($presetPath, [Text.Encoding]::UTF8)
$start = $preset.IndexOf('Id: "windows-11"')
$finish = $preset.IndexOf('Id: "windows-10"')
if ($start -lt 0 -or $finish -le $start) { throw "Windows 11 guest preset not found." }
$before = $preset.Substring(0, $start)
$block = $preset.Substring($start, $finish - $start)
$after = $preset.Substring($finish)
$block = $block.Replace("RecommendedMemoryMiB: 8192", "RecommendedMemoryMiB: 4096")
$block = $block.Replace("RecommendedVcpus: 4", "RecommendedVcpus: 2")
$block = $block.Replace('Subtitle: "UEFI + TPM 2.0 + Secure Boot · Q35 · WHPX hardware acceleration"', 'Subtitle: "TIDEUS 16 GB profile · 2 vCPU / 4 GB RAM · UEFI + TPM 2.0 + WHPX"')
SaveUtf8 $presetPath ($before + $block + $after)

if ([string]::IsNullOrWhiteSpace($OutputDirectory)) { $OutputDirectory = Join-Path $RepositoryRoot "artifacts\TideusNexus-Windows-x64" }
if (!(Split-Path $OutputDirectory -IsAbsolute)) { $OutputDirectory = Join-Path $RepositoryRoot $OutputDirectory }
if (Test-Path $OutputDirectory) { Remove-Item $OutputDirectory -Recurse -Force }
New-Item -ItemType Directory -Path $OutputDirectory -Force | Out-Null

$recommenderPath = Join-Path $root "src\Core\Presets\ResourceRecommender.cs"
$recommender = [IO.File]::ReadAllText($recommenderPath, [Text.Encoding]::UTF8)
$condition = "if (preset.RecommendedMemoryMiB > maxSafeRamMiB)"
if (-not $recommender.Contains($condition)) {
    throw "ResourceRecommender memory warning condition was not found."
}
$recommender = $recommender.Replace(
    $condition,
    "if (preset.RecommendedMemoryMiB >= maxSafeRamMiB)"
)
$oldMessage = 'warning = $"Recommended memory ({preset.RecommendedMemoryMiB / 1024.0:0.#} GB) was adjusted to {recRamMiB / 1024.0:0.#} GB to keep enough memory free for Windows.";'
$newMessage = 'warning = $"Guest memory is {recRamMiB / 1024.0:0.#} GB, at the safe budget of {maxSafeRamMiB / 1024.0:0.#} GB for this host. Keep background applications limited while the VM runs.";'
if (-not $recommender.Contains($oldMessage)) {
    throw "ResourceRecommender warning message was not found."
}
$recommender = $recommender.Replace($oldMessage, $newMessage)
SaveUtf8 $recommenderPath $recommender

dotnet test (Join-Path $root "WinQemu.sln") -c Release
if ($LASTEXITCODE -ne 0) { throw "WinQEMU source tests failed." }
dotnet publish $app -c Release -r win-x64 -p:Platform=x64 --self-contained true -p:DebugType=embedded -o $OutputDirectory
if ($LASTEXITCODE -ne 0) { throw "TIDEUS NEXUS publish failed." }
if (!(Test-Path (Join-Path $OutputDirectory "TideusNexus.exe"))) { throw "TideusNexus.exe missing from publish output." }

Copy-Item (Join-Path $root "LICENSE") $OutputDirectory -Force
Copy-Item (Join-Path $root "THIRD_PARTY_NOTICES.md") $OutputDirectory -Force
$aboutLines = @(
    "TIDEUS NEXUS - VIRTUAL PC WORKSPACE",
    "Based on the WinQEMU source code (MIT). Original license and third-party notices are included.",
    "",
    "Recommended Windows 11 guest profile for this 16 GB host:",
    "- 2 virtual CPUs",
    "- 4096 MiB RAM",
    "- 64 GiB dynamically growing QCOW2 disk",
    "- Auto accelerator (WHPX when available)",
    "- UEFI, Secure Boot and TPM 2.0",
    "",
    "Virtual CPU and RAM are portions of host hardware, not additional hardware.",
    "Keep memory available for host Windows. Avoid a heavy VM and five Roblox clients at the same time.",
    "Use official Windows installation media."
)
SaveUtf8 (Join-Path $OutputDirectory "TIDEUS-NEXUS-ABOUT.txt") ($aboutLines -join [Environment]::NewLine)
Write-Host "TIDEUS NEXUS output: $OutputDirectory"
