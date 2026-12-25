namespace TideusNexus;

public sealed class WindowCandidate
{
    public WindowCandidate(IntPtr handle, int processId, string processName, string title)
    {
        Handle = handle;
        ProcessId = processId;
        ProcessName = processName;
        Title = title;
    }

    public IntPtr Handle { get; }
    public int ProcessId { get; }
    public string ProcessName { get; }
    public string Title { get; }
    public string DisplayName => $"{Title}  —  {ProcessName} (PID {ProcessId})";
}

public sealed class ProcessOption
{
    public ProcessOption(int processId, string name, long workingSetBytes)
    {
        ProcessId = processId;
        Name = name;
        WorkingSetBytes = workingSetBytes;
    }

    public int ProcessId { get; }
    public string Name { get; }
    public long WorkingSetBytes { get; }
    public string DisplayName => $"{Name}  (PID {ProcessId} • {WorkingSetBytes / 1024d / 1024d:0} MB)";
}

public sealed class DockedWindow
{
    public DockedWindow(WindowCandidate candidate, NativeWindowHost host)
    {
        Candidate = candidate;
        Host = host;
    }

    public WindowCandidate Candidate { get; }
    public NativeWindowHost Host { get; }
    public System.Windows.Controls.Border? Card { get; set; }
}
