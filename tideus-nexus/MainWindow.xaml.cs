using Microsoft.Win32;
using System.Diagnostics;
using System.IO;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Controls.Primitives;
using System.Windows.Media;
using System.Windows.Media.Animation;
using System.Windows.Threading;

namespace TideusNexus;

public partial class MainWindow : Window
{
    private const string RunKeyPath = @"Software\Microsoft\Windows\CurrentVersion\Run";
    private const string RunValueName = "TideusNexus";

    private readonly List<WindowCandidate> _windowCandidates = new();
    private readonly List<DockedWindow> _dockedWindows = new();
    private readonly List<ProcessOption> _processOptions = new();
    private readonly List<CheckBox> _cpuCoreChecks = new();
    private readonly Dictionary<int, (TimeSpan Cpu, DateTime SampledAt)> _processCpuSamples = new();
    private readonly DispatcherTimer _telemetryTimer;
    private ulong? _previousIdle;
    private ulong? _previousKernel;
    private ulong? _previousUser;
    private int _refreshCounter;
    private bool _initializing;
    private bool _refreshingProcesses;

    public MainWindow()
    {
        InitializeComponent();

        WindowCombo.ItemsSource = _windowCandidates;
        ProcessCombo.ItemsSource = _processOptions;

        _telemetryTimer = new DispatcherTimer { Interval = TimeSpan.FromSeconds(1) };
        _telemetryTimer.Tick += (_, _) =>
        {
            RefreshTelemetry();
            _refreshCounter++;
            if (_refreshCounter >= 5)
            {
                _refreshCounter = 0;
                RefreshProcesses();
                RemoveClosedWindows();
            }
        };

        WindowScroll.SizeChanged += (_, _) => UpdateCardLayout();
        Loaded += MainWindow_Loaded;
        Closing += (_, _) =>
        {
            _telemetryTimer.Stop();
            DetachAllWindows();
        };
        PreviewKeyDown += MainWindow_PreviewKeyDown;
    }

    private void MainWindow_Loaded(object sender, RoutedEventArgs e)
    {
        _initializing = true;
        try
        {
            if (Resources["AmbientMotion"] is Storyboard motion)
                motion.Begin(this, true);

            BuildCpuCoreChoices();
            AutoStartCheck.IsChecked = IsAutoStartEnabled();
            TopMostCheck.IsChecked = Topmost;
            HardwareInfoText.Text = $"{Environment.ProcessorCount} logical CPU threads • Windows {Environment.OSVersion.Version}";

            RefreshWindows();
            RefreshProcesses();
            RefreshTelemetry();
            UpdateCardLayout();
            _telemetryTimer.Start();
            StatusText.Text = "Sẵn sàng. Hãy mở ứng dụng hoặc gắn một cửa sổ đang chạy.";
        }
        finally
        {
            _initializing = false;
        }
    }

    private void MainWindow_PreviewKeyDown(object sender, System.Windows.Input.KeyEventArgs e)
    {
        if (e.Key == System.Windows.Input.Key.F5)
        {
            RefreshWindows();
            RefreshProcesses();
            e.Handled = true;
        }
        else if (e.Key == System.Windows.Input.Key.Escape && _dockedWindows.Count > 0)
        {
            StatusText.Text = "Nhấn nút Tách trên từng khung để đưa cửa sổ trở về Desktop.";
        }
    }

    private void BuildCpuCoreChoices()
    {
        CpuCorePanel.Children.Clear();
        _cpuCoreChecks.Clear();

        var coreCount = Math.Clamp(Environment.ProcessorCount, 1, 64);
        for (var index = 0; index < coreCount; index++)
        {
            var check = new CheckBox
            {
                Content = $"CPU {index}",
                IsChecked = true,
                Margin = new Thickness(0, 0, 10, 7),
                Foreground = new SolidColorBrush(Color.FromRgb(188, 207, 228)),
                FontSize = 9,
                Tag = index,
                ToolTip = $"Cho phép tiến trình sử dụng logical processor {index}"
            };
            _cpuCoreChecks.Add(check);
            CpuCorePanel.Children.Add(check);
        }
    }

    private void RefreshWindows_Click(object sender, RoutedEventArgs e) => RefreshWindows();

    private void RefreshWindows()
    {
        var previousHandle = (WindowCombo.SelectedItem as WindowCandidate)?.Handle;
        var found = NativeMethods.FindVisibleWindows(Process.GetCurrentProcess().Id)
            .Where(candidate => _dockedWindows.All(item => item.Candidate.Handle != candidate.Handle))
            .ToList();

        _windowCandidates.Clear();
        _windowCandidates.AddRange(found);

        WindowCombo.Items.Refresh();
        if (previousHandle != null)
            WindowCombo.SelectedItem = _windowCandidates.FirstOrDefault(item => item.Handle == previousHandle);
        if (WindowCombo.SelectedIndex < 0 && _windowCandidates.Count > 0)
            WindowCombo.SelectedIndex = 0;

        StatusText.Text = $"Đã quét được {_windowCandidates.Count} cửa sổ có thể gắn.";
    }

    private async void LaunchApp_Click(object sender, RoutedEventArgs e)
    {
        var dialog = new OpenFileDialog
        {
            Title = "Chọn ứng dụng Windows để mở",
            Filter = "Ứng dụng Windows (*.exe)|*.exe|Tất cả tệp (*.*)|*.*",
            CheckFileExists = true,
            Multiselect = false
        };

        if (dialog.ShowDialog(this) != true)
            return;

        try
        {
            var launched = Process.Start(new ProcessStartInfo(dialog.FileName) { UseShellExecute = true });
            StatusText.Text = $"Đã gửi yêu cầu mở {Path.GetFileName(dialog.FileName)}. Đang chờ cửa sổ xuất hiện...";
            await Task.Delay(1300);
            RefreshWindows();

            if (launched != null)
            {
                var candidate = _windowCandidates.FirstOrDefault(item => item.ProcessId == launched.Id);
                if (candidate != null)
                    WindowCombo.SelectedItem = candidate;
            }
        }
        catch (Exception ex)
        {
            MessageBox.Show(this, $"Không thể mở ứng dụng.\n\n{ex.Message}", "TIDEUS NEXUS",
                MessageBoxButton.OK, MessageBoxImage.Warning);
        }
    }

    private void AttachWindow_Click(object sender, RoutedEventArgs e)
    {
        if (WindowCombo.SelectedItem is not WindowCandidate candidate)
        {
            MessageBox.Show(this, "Chọn một cửa sổ trong danh sách trước.", "TIDEUS NEXUS",
                MessageBoxButton.OK, MessageBoxImage.Information);
            return;
        }

        DockWindow(candidate);
    }

    private void AttachAllWindows_Click(object sender, RoutedEventArgs e)
    {
        var candidates = _windowCandidates.ToList();
        if (candidates.Count == 0)
        {
            MessageBox.Show(this, "Không có cửa sổ mới để gắn. Hãy bấm Quét cửa sổ trước.", "TIDEUS NEXUS",
                MessageBoxButton.OK, MessageBoxImage.Information);
            return;
        }

        var answer = MessageBox.Show(this,
            $"Gắn {candidates.Count} cửa sổ đang hiển thị vào workspace?\n\nBạn có thể tách từng cửa sổ bất cứ lúc nào.",
            "Gắn nhiều cửa sổ", MessageBoxButton.YesNo, MessageBoxImage.Question);

        if (answer != MessageBoxResult.Yes)
            return;

        var attached = 0;
        foreach (var candidate in candidates)
        {
            if (DockWindow(candidate, showErrors: false))
                attached++;
        }

        StatusText.Text = $"Đã gắn {attached} cửa sổ. Workspace không đặt giới hạn cứng số khung.";
        RefreshWindows();
    }

    private bool DockWindow(WindowCandidate candidate, bool showErrors = true)
    {
        if (_dockedWindows.Any(item => item.Candidate.Handle == candidate.Handle))
            return false;

        if (!NativeMethods.IsWindow(candidate.Handle))
        {
            if (showErrors)
                MessageBox.Show(this, "Cửa sổ đã đóng. Hãy quét lại danh sách.", "TIDEUS NEXUS",
                    MessageBoxButton.OK, MessageBoxImage.Information);
            RefreshWindows();
            return false;
        }

        try
        {
            var host = new NativeWindowHost(candidate.Handle);
            var docked = new DockedWindow(candidate, host);
            docked.Card = CreateWindowCard(docked);
            _dockedWindows.Add(docked);
            WindowCardsPanel.Children.Add(docked.Card);
            EmptyState.Visibility = Visibility.Collapsed;
            UpdateCardLayout();
            UpdateWindowCount();

            var processIndex = _processOptions.FindIndex(option => option.ProcessId == candidate.ProcessId);
            if (processIndex >= 0)
                ProcessCombo.SelectedIndex = processIndex;

            StatusText.Text = $"Đã gắn: {candidate.ProcessName} — {candidate.Title}";
            RefreshWindows();
            return true;
        }
        catch (Exception ex)
        {
            if (showErrors)
                MessageBox.Show(this,
                    $"Không thể nhúng cửa sổ này. Một số ứng dụng dùng chế độ toàn màn hình, quyền Admin hoặc cơ chế bảo vệ riêng.\n\nChi tiết: {ex.Message}",
                    "Không thể gắn cửa sổ", MessageBoxButton.OK, MessageBoxImage.Warning);
            return false;
        }
    }

    private Border CreateWindowCard(DockedWindow docked)
    {
        var outer = new Border
        {
            Background = new SolidColorBrush(Color.FromRgb(17, 29, 46)),
            BorderBrush = new SolidColorBrush(Color.FromRgb(44, 68, 93)),
            BorderThickness = new Thickness(1),
            CornerRadius = new CornerRadius(11),
            Margin = new Thickness(7),
            Padding = new Thickness(8),
            HorizontalAlignment = HorizontalAlignment.Stretch,
            VerticalAlignment = VerticalAlignment.Stretch
        };

        var layout = new Grid();
        layout.RowDefinitions.Add(new RowDefinition { Height = new GridLength(38) });
        layout.RowDefinitions.Add(new RowDefinition { Height = new GridLength(1, GridUnitType.Star) });

        var header = new Grid { Margin = new Thickness(2, 0, 2, 7) };
        header.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        header.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });

        var labels = new StackPanel { Orientation = Orientation.Vertical, VerticalAlignment = VerticalAlignment.Center };
        labels.Children.Add(new TextBlock
        {
            Text = docked.Candidate.Title,
            FontSize = 10,
            FontWeight = FontWeights.SemiBold,
            Foreground = new SolidColorBrush(Color.FromRgb(229, 239, 251)),
            TextTrimming = TextTrimming.CharacterEllipsis,
            ToolTip = docked.Candidate.Title
        });
        labels.Children.Add(new TextBlock
        {
            Text = $"{docked.Candidate.ProcessName}  •  PID {docked.Candidate.ProcessId}",
            FontSize = 8,
            Foreground = new SolidColorBrush(Color.FromRgb(125, 149, 174)),
            Margin = new Thickness(0, 2, 0, 0)
        });
        Grid.SetColumn(labels, 0);
        header.Children.Add(labels);

        var actions = new StackPanel { Orientation = Orientation.Horizontal, VerticalAlignment = VerticalAlignment.Center };
        actions.Children.Add(CreateCardButton("—", "Thu nhỏ cửa sổ", () => MinimizeDockedWindow(docked)));
        actions.Children.Add(CreateCardButton("□", "Khôi phục cửa sổ", () => RestoreDockedWindow(docked)));
        actions.Children.Add(CreateCardButton("↗", "Tách và trả cửa sổ về Desktop", () => DetachDockedWindow(docked)));
        actions.Children.Add(CreateCardButton("×", "Đóng ứng dụng", () => CloseDockedWindow(docked), isDanger: true));
        Grid.SetColumn(actions, 1);
        header.Children.Add(actions);

        Grid.SetRow(header, 0);
        layout.Children.Add(header);

        var hostFrame = new Border
        {
            Background = new SolidColorBrush(Color.FromRgb(5, 9, 15)),
            BorderBrush = new SolidColorBrush(Color.FromRgb(35, 55, 75)),
            BorderThickness = new Thickness(1),
            CornerRadius = new CornerRadius(7),
            ClipToBounds = true,
            Child = docked.Host
        };
        Grid.SetRow(hostFrame, 1);
        layout.Children.Add(hostFrame);

        outer.Child = layout;
        return outer;
    }

    private static Button CreateCardButton(string caption, string tooltip, Action action, bool isDanger = false)
    {
        var button = new Button
        {
            Content = caption,
            ToolTip = tooltip,
            Width = 25,
            Height = 24,
            Padding = new Thickness(0),
            Margin = new Thickness(2, 0, 0, 0),
            FontSize = 10,
            Background = new SolidColorBrush(isDanger
                ? Color.FromRgb(66, 30, 42)
                : Color.FromRgb(27, 48, 69)),
            BorderBrush = new SolidColorBrush(isDanger
                ? Color.FromRgb(125, 55, 70)
                : Color.FromRgb(55, 83, 111))
        };
        button.Click += (_, _) => action();
        return button;
    }

    private void MinimizeDockedWindow(DockedWindow docked)
    {
        if (NativeMethods.IsWindow(docked.Candidate.Handle))
        {
            NativeMethods.ShowWindow(docked.Candidate.Handle, NativeMethods.SW_MINIMIZE);
            StatusText.Text = $"Đã thu nhỏ {docked.Candidate.ProcessName}. Dùng nút □ để khôi phục.";
        }
    }

    private void RestoreDockedWindow(DockedWindow docked)
    {
        if (NativeMethods.IsWindow(docked.Candidate.Handle))
        {
            NativeMethods.ShowWindow(docked.Candidate.Handle, NativeMethods.SW_RESTORE);
            NativeMethods.SetWindowPos(docked.Candidate.Handle, IntPtr.Zero, 0, 0, 0, 0,
                NativeMethods.SWP_NOZORDER | NativeMethods.SWP_NOACTIVATE | NativeMethods.SWP_SHOWWINDOW);
            StatusText.Text = $"Đã khôi phục {docked.Candidate.ProcessName}.";
        }
    }

    private void DetachDockedWindow(DockedWindow docked)
    {
        RemoveDockedWindow(docked, restoreToDesktop: true);
        StatusText.Text = $"Đã tách {docked.Candidate.ProcessName} và trả cửa sổ về Desktop.";
    }

    private void CloseDockedWindow(DockedWindow docked)
    {
        var answer = MessageBox.Show(this,
            $"Đóng ứng dụng {docked.Candidate.ProcessName}? Ứng dụng có thể hỏi lưu công việc trước khi thoát.",
            "Đóng ứng dụng", MessageBoxButton.YesNo, MessageBoxImage.Question);
        if (answer != MessageBoxResult.Yes)
            return;

        if (NativeMethods.IsWindow(docked.Candidate.Handle))
            NativeMethods.PostMessage(docked.Candidate.Handle, NativeMethods.WM_CLOSE, IntPtr.Zero, IntPtr.Zero);

        RemoveDockedWindow(docked, restoreToDesktop: true);
        StatusText.Text = $"Đã gửi lệnh đóng {docked.Candidate.ProcessName}.";
    }

    private void RemoveDockedWindow(DockedWindow docked, bool restoreToDesktop)
    {
        if (restoreToDesktop)
        {
            try { docked.Host.DetachNow(); }
            catch { /* The target process may already have exited. */ }
        }

        if (docked.Card != null)
            WindowCardsPanel.Children.Remove(docked.Card);
        _dockedWindows.Remove(docked);
        UpdateWindowCount();
        EmptyState.Visibility = _dockedWindows.Count == 0 ? Visibility.Visible : Visibility.Collapsed;
        RefreshWindows();
    }

    private void DetachAllWindows_Click(object sender, RoutedEventArgs e) => DetachAllWindows();

    private void DetachAllWindows()
    {
        foreach (var docked in _dockedWindows.ToList())
            RemoveDockedWindow(docked, restoreToDesktop: true);

        WindowCardsPanel.Children.Clear();
        UpdateWindowCount();
        EmptyState.Visibility = Visibility.Visible;
        StatusText.Text = "Đã tách toàn bộ cửa sổ.";
    }

    private void RemoveClosedWindows()
    {
        var closed = _dockedWindows.Where(item => !NativeMethods.IsWindow(item.Candidate.Handle)).ToList();
        foreach (var docked in closed)
            RemoveDockedWindow(docked, restoreToDesktop: false);
    }

    private void UpdateWindowCount()
    {
        WindowCountText.Text = $"{_dockedWindows.Count} cửa sổ đang gắn";
    }

    private void LayoutCombo_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (!IsLoaded)
            return;
        UpdateCardLayout();
    }

    private void UpdateCardLayout()
    {
        if (WindowCardsPanel == null)
            return;

        var columns = 2;
        if (LayoutCombo?.SelectedItem is ComboBoxItem item &&
            int.TryParse(item.Content?.ToString(), out var chosen))
            columns = Math.Clamp(chosen, 1, 4);

        WindowCardsPanel.Columns = columns;
        var cardHeight = columns switch
        {
            1 => 565d,
            2 => 405d,
            3 => 330d,
            _ => 280d
        };

        foreach (var docked in _dockedWindows)
        {
            if (docked.Card != null)
                docked.Card.Height = cardHeight;
        }
    }

    private void RefreshProcesses()
    {
        var selectedPid = (ProcessCombo.SelectedItem as ProcessOption)?.ProcessId;
        var found = new List<ProcessOption>();

        foreach (var process in Process.GetProcesses())
        {
            try
            {
                if (process.Id == Environment.ProcessId)
                    continue;

                var memory = process.WorkingSet64;
                if (memory < 2 * 1024 * 1024)
                    continue;

                found.Add(new ProcessOption(process.Id, process.ProcessName, memory));
            }
            catch
            {
                // The process may exit or be protected while the list is refreshed.
            }
            finally
            {
                process.Dispose();
            }
        }

        var ordered = found
            .OrderBy(option => option.Name, StringComparer.CurrentCultureIgnoreCase)
            .ThenBy(option => option.ProcessId)
            .Take(300)
            .ToList();

        _refreshingProcesses = true;
        try
        {
            _processOptions.Clear();
            _processOptions.AddRange(ordered);
            ProcessCombo.Items.Refresh();

            if (selectedPid.HasValue)
                ProcessCombo.SelectedItem = _processOptions.FirstOrDefault(option => option.ProcessId == selectedPid.Value);
            if (ProcessCombo.SelectedIndex < 0 && _processOptions.Count > 0)
                ProcessCombo.SelectedIndex = 0;
        }
        finally
        {
            _refreshingProcesses = false;
        }

        UpdateSelectedProcessStats();
    }

    private void ProcessCombo_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (_refreshingProcesses)
            return;

        LoadSelectedProcessSettings();
        UpdateSelectedProcessStats();
    }

    private void LoadSelectedProcessSettings()
    {
        if (ProcessCombo.SelectedItem is not ProcessOption option)
            return;

        try
        {
            using var process = Process.GetProcessById(option.ProcessId);
            PriorityCombo.SelectedIndex = process.PriorityClass switch
            {
                ProcessPriorityClass.BelowNormal => 0,
                ProcessPriorityClass.Normal => 1,
                ProcessPriorityClass.AboveNormal => 2,
                ProcessPriorityClass.High => 3,
                _ => 1
            };

            var mask = unchecked((ulong)process.ProcessorAffinity.ToInt64());
            foreach (var check in _cpuCoreChecks)
            {
                var index = (int)check.Tag;
                check.IsChecked = index < 64 && (mask & (1UL << index)) != 0;
            }
        }
        catch
        {
            foreach (var check in _cpuCoreChecks)
                check.IsChecked = true;
            PriorityCombo.SelectedIndex = 1;
        }
    }

    private void ApplyProcessSettings_Click(object sender, RoutedEventArgs e)
    {
        if (ProcessCombo.SelectedItem is not ProcessOption option)
        {
            MessageBox.Show(this, "Hãy chọn một tiến trình trước.", "TIDEUS NEXUS",
                MessageBoxButton.OK, MessageBoxImage.Information);
            return;
        }

        try
        {
            using var process = Process.GetProcessById(option.ProcessId);
            var chosenPriority = (PriorityCombo.SelectedItem as ComboBoxItem)?.Tag?.ToString() ?? "Normal";
            process.PriorityClass = chosenPriority switch
            {
                "BelowNormal" => ProcessPriorityClass.BelowNormal,
                "AboveNormal" => ProcessPriorityClass.AboveNormal,
                "High" => ProcessPriorityClass.High,
                _ => ProcessPriorityClass.Normal
            };

            ulong selectedMask = 0;
            foreach (var check in _cpuCoreChecks)
            {
                if (check.IsChecked == true && check.Tag is int index && index < 64)
                    selectedMask |= 1UL << index;
            }

            if (selectedMask == 0)
                throw new InvalidOperationException("Bạn phải chọn ít nhất một lõi CPU.");

            var allowedMask = unchecked((ulong)process.ProcessorAffinity.ToInt64());
            selectedMask &= allowedMask;
            if (selectedMask == 0)
                throw new InvalidOperationException("Lõi CPU vừa chọn không nằm trong tập lõi tiến trình được phép dùng.");

            process.ProcessorAffinity = new IntPtr(unchecked((long)selectedMask));
            StatusText.Text = $"Đã áp dụng ưu tiên {process.PriorityClass} và CPU affinity cho {option.Name}.";
        }
        catch (Exception ex)
        {
            MessageBox.Show(this,
                $"Không áp dụng được cấu hình tiến trình. Một số tiến trình hệ thống cần quyền cao hơn.\n\n{ex.Message}",
                "Không thể áp dụng", MessageBoxButton.OK, MessageBoxImage.Warning);
        }
    }

    private void OptimizeMemory_Click(object sender, RoutedEventArgs e)
    {
        if (ProcessCombo.SelectedItem is not ProcessOption option)
        {
            MessageBox.Show(this, "Chọn tiến trình cần tối ưu bộ nhớ trước.", "TIDEUS NEXUS",
                MessageBoxButton.OK, MessageBoxImage.Information);
            return;
        }

        var answer = MessageBox.Show(this,
            $"Yêu cầu Windows thu hồi working set của {option.Name}?\n\nỨng dụng có thể chậm trong lần truy cập dữ liệu tiếp theo. Thao tác này không tạo RAM vật lý mới.",
            "Tối ưu bộ nhớ", MessageBoxButton.YesNo, MessageBoxImage.Question);
        if (answer != MessageBoxResult.Yes)
            return;

        var processHandle = NativeMethods.OpenProcess(
            NativeMethods.PROCESS_QUERY_INFORMATION | NativeMethods.PROCESS_SET_QUOTA,
            false, option.ProcessId);

        if (processHandle == IntPtr.Zero)
        {
            MessageBox.Show(this, "Không mở được tiến trình. Có thể tiến trình đã đóng hoặc cần quyền cao hơn.",
                "Tối ưu RAM thất bại", MessageBoxButton.OK, MessageBoxImage.Warning);
            return;
        }

        try
        {
            if (!NativeMethods.EmptyWorkingSet(processHandle))
                throw new InvalidOperationException($"Windows từ chối yêu cầu (mã lỗi {System.Runtime.InteropServices.Marshal.GetLastWin32Error()}).");

            StatusText.Text = $"Đã gửi yêu cầu thu hồi working set cho {option.Name}.";
            RefreshProcesses();
            RefreshTelemetry();
        }
        catch (Exception ex)
        {
            MessageBox.Show(this, ex.Message, "Tối ưu RAM thất bại",
                MessageBoxButton.OK, MessageBoxImage.Warning);
        }
        finally
        {
            NativeMethods.CloseHandle(processHandle);
        }
    }

    private void UpdateSelectedProcessStats()
    {
        if (ProcessCombo.SelectedItem is not ProcessOption option)
        {
            SelectedProcessStatsText.Text = "Chưa chọn tiến trình.";
            return;
        }

        try
        {
            using var process = Process.GetProcessById(option.ProcessId);
            SelectedProcessStatsText.Text =
                $"Đang dùng {process.WorkingSet64 / 1024d / 1024d:0} MB RAM • {process.Threads.Count} luồng • PID {option.ProcessId}";
        }
        catch
        {
            SelectedProcessStatsText.Text = "Tiến trình đã đóng hoặc không thể đọc thông tin.";
        }
    }

    private void RefreshTelemetry()
    {
        try
        {
            if (NativeMethods.GetSystemTimes(out var idle, out var kernel, out var user))
            {
                var idleNow = idle.ToUInt64();
                var kernelNow = kernel.ToUInt64();
                var userNow = user.ToUInt64();

                if (_previousIdle.HasValue && _previousKernel.HasValue && _previousUser.HasValue)
                {
                    var idleDelta = idleNow - _previousIdle.Value;
                    var kernelDelta = kernelNow - _previousKernel.Value;
                    var userDelta = userNow - _previousUser.Value;
                    var total = kernelDelta + userDelta;
                    var usage = total == 0 ? 0 : Math.Clamp((double)(total - idleDelta) / total * 100d, 0d, 100d);

                    CpuBar.Value = usage;
                    CpuValueText.Text = $"{usage:0}%";
                    HeaderCpuText.Text = $"{usage:0}%";
                }

                _previousIdle = idleNow;
                _previousKernel = kernelNow;
                _previousUser = userNow;
            }
        }
        catch
        {
            CpuValueText.Text = "N/A";
        }

        try
        {
            var memory = new NativeMethods.MEMORYSTATUSEX
            {
                dwLength = (uint)System.Runtime.InteropServices.Marshal.SizeOf<NativeMethods.MEMORYSTATUSEX>()
            };

            if (NativeMethods.GlobalMemoryStatusEx(ref memory) && memory.ullTotalPhys > 0)
            {
                var used = memory.ullTotalPhys - memory.ullAvailPhys;
                var percentage = Math.Clamp((double)used / memory.ullTotalPhys * 100d, 0d, 100d);
                var usedGb = used / 1024d / 1024d / 1024d;
                var totalGb = memory.ullTotalPhys / 1024d / 1024d / 1024d;

                RamBar.Value = percentage;
                RamValueText.Text = $"{usedGb:0.0} / {totalGb:0.0} GB";
                HeaderRamText.Text = $"{percentage:0}%";
                HardwareInfoText.Text = $"{Environment.ProcessorCount} logical CPU threads • {totalGb:0.0} GB RAM tổng • Còn trống {memory.ullAvailPhys / 1024d / 1024d / 1024d:0.0} GB";
            }
        }
        catch
        {
            RamValueText.Text = "N/A";
        }

        UpdateSelectedProcessStats();
    }

    private void WorkspaceNav_Click(object sender, RoutedEventArgs e)
    {
        WindowScroll.ScrollToTop();
        StatusText.Text = "Không gian cửa sổ đang hoạt động.";
    }

    private void PerformanceNav_Click(object sender, RoutedEventArgs e)
    {
        PerformanceCard.BringIntoView();
        StatusText.Text = "Theo dõi tải CPU, RAM và điều chỉnh tiến trình.";
    }

    private void SettingsNav_Click(object sender, RoutedEventArgs e)
    {
        SettingsCard.BringIntoView();
        StatusText.Text = "Cài đặt workspace.";
    }

    private void AutoStartCheck_Changed(object sender, RoutedEventArgs e)
    {
        if (_initializing || !IsLoaded)
            return;

        try
        {
            using var key = Registry.CurrentUser.CreateSubKey(RunKeyPath);
            if (AutoStartCheck.IsChecked == true)
            {
                var executable = Environment.ProcessPath;
                if (string.IsNullOrWhiteSpace(executable))
                    throw new InvalidOperationException("Không xác định được đường dẫn ứng dụng.");
                key?.SetValue(RunValueName, $"\"{executable}\"");
                StatusText.Text = "Đã bật khởi chạy cùng Windows.";
            }
            else
            {
                key?.DeleteValue(RunValueName, false);
                StatusText.Text = "Đã tắt khởi chạy cùng Windows.";
            }
        }
        catch (Exception ex)
        {
            MessageBox.Show(this, $"Không đổi được cài đặt khởi động: {ex.Message}", "Cài đặt",
                MessageBoxButton.OK, MessageBoxImage.Warning);
        }
    }

    private bool IsAutoStartEnabled()
    {
        try
        {
            using var key = Registry.CurrentUser.OpenSubKey(RunKeyPath, false);
            return key?.GetValue(RunValueName) is string value && !string.IsNullOrWhiteSpace(value);
        }
        catch
        {
            return false;
        }
    }

    private void TopMostCheck_Changed(object sender, RoutedEventArgs e)
    {
        if (TopMostCheck != null)
            Topmost = TopMostCheck.IsChecked == true;
    }

    private void TaskManager_Click(object sender, RoutedEventArgs e)
    {
        try
        {
            Process.Start(new ProcessStartInfo("taskmgr.exe") { UseShellExecute = true });
        }
        catch (Exception ex)
        {
            MessageBox.Show(this, $"Không mở được Task Manager: {ex.Message}", "TIDEUS NEXUS",
                MessageBoxButton.OK, MessageBoxImage.Warning);
        }
    }

    private void Help_Click(object sender, RoutedEventArgs e)
    {
        MessageBox.Show(this,
            "TIDEUS NEXUS — Native Windows Workspace\n\n" +
            "• Mở ứng dụng bằng nút Mở ứng dụng hoặc quét cửa sổ đang chạy.\n" +
            "• Gắn cửa sổ vào khung để điều khiển bằng chuột và bàn phím ngay trong app.\n" +
            "• Mỗi khung có nút thu nhỏ, khôi phục, tách hoặc đóng riêng. Số khung không bị giới hạn cứng; số lượng thực tế tùy RAM/CPU.\n" +
            "• CPU affinity và mức ưu tiên chỉ điều chỉnh cách Windows lập lịch cho tiến trình.\n" +
            "• Tối ưu RAM chỉ yêu cầu Windows thu hồi working set, không làm tăng RAM vật lý.\n\n" +
            "Lưu ý: Một số game, ứng dụng toàn màn hình, ứng dụng chạy quyền Administrator hoặc dùng cơ chế bảo vệ riêng có thể không hỗ trợ nhúng. Hãy thử chế độ cửa sổ (Windowed) nếu cần.",
            "Giới thiệu TIDEUS NEXUS", MessageBoxButton.OK, MessageBoxImage.Information);
    }
}
