using System.Runtime.InteropServices;
using System.Windows.Interop;

namespace TideusNexus;

/// <summary>
/// Hosts an existing top-level Windows HWND as a child of a WPF HwndHost.
/// The original style and parent are restored when the user detaches the window.
/// </summary>
public sealed class NativeWindowHost : HwndHost
{
    private readonly IntPtr _targetWindow;
    private IntPtr _originalParent;
    private IntPtr _originalStyle;
    private bool _captured;
    private bool _detached;

    public NativeWindowHost(IntPtr targetWindow)
    {
        if (targetWindow == IntPtr.Zero || !NativeMethods.IsWindow(targetWindow))
            throw new ArgumentException("The selected window no longer exists.", nameof(targetWindow));

        _targetWindow = targetWindow;
        HorizontalAlignment = System.Windows.HorizontalAlignment.Stretch;
        VerticalAlignment = System.Windows.VerticalAlignment.Stretch;
        Focusable = true;
    }

    protected override HandleRef BuildWindowCore(HandleRef hwndParent)
    {
        if (!NativeMethods.IsWindow(_targetWindow))
            throw new InvalidOperationException("The target application closed before it could be attached.");

        _originalParent = NativeMethods.GetParent(_targetWindow);
        _originalStyle = NativeMethods.GetWindowLongPtr(_targetWindow, NativeMethods.GWL_STYLE);
        _captured = true;
        _detached = false;

        long style = _originalStyle.ToInt64();
        style |= NativeMethods.WS_CHILD | NativeMethods.WS_VISIBLE;
        style &= ~(NativeMethods.WS_POPUP |
                   NativeMethods.WS_CAPTION |
                   NativeMethods.WS_THICKFRAME |
                   NativeMethods.WS_MINIMIZEBOX |
                   NativeMethods.WS_MAXIMIZEBOX |
                   NativeMethods.WS_SYSMENU);

        NativeMethods.SetWindowLongPtr(_targetWindow, NativeMethods.GWL_STYLE, new IntPtr(style));
        NativeMethods.SetParent(_targetWindow, hwndParent.Handle);
        NativeMethods.SetWindowPos(_targetWindow, IntPtr.Zero, 0, 0,
            Math.Max(1, (int)ActualWidth), Math.Max(1, (int)ActualHeight),
            NativeMethods.SWP_NOZORDER | NativeMethods.SWP_NOACTIVATE |
            NativeMethods.SWP_FRAMECHANGED | NativeMethods.SWP_SHOWWINDOW);
        NativeMethods.ShowWindow(_targetWindow, NativeMethods.SW_SHOW);

        return new HandleRef(this, _targetWindow);
    }

    protected override void DestroyWindowCore(HandleRef hwnd)
    {
        RestoreOriginalWindow();
    }

    public void DetachNow()
    {
        RestoreOriginalWindow();
    }

    public void RestoreOriginalWindow()
    {
        if (_detached || !_captured)
            return;

        _detached = true;
        if (!NativeMethods.IsWindow(_targetWindow))
            return;

        NativeMethods.SetParent(_targetWindow, _originalParent);
        NativeMethods.SetWindowLongPtr(_targetWindow, NativeMethods.GWL_STYLE, _originalStyle);
        NativeMethods.SetWindowPos(_targetWindow, IntPtr.Zero, 0, 0, 0, 0,
            NativeMethods.SWP_NOZORDER | NativeMethods.SWP_NOACTIVATE |
            NativeMethods.SWP_FRAMECHANGED | NativeMethods.SWP_SHOWWINDOW);
        NativeMethods.ShowWindow(_targetWindow, NativeMethods.SW_RESTORE);
    }
}
