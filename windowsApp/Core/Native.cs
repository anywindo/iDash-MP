#if !IDASH_JVM
using System.Runtime.InteropServices;
using System.Text;

namespace IDash;

/// <summary>
/// Calls the Kotlin core. Callbacks arrive on the core thread and must copy strings
/// before returning. Do not call back into the DLL from a callback.
/// </summary>
internal static class Native
{
    const string Dll = "IDashCore";

    [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
    delegate IntPtr GetStringFn(IntPtr key);
    [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
    delegate void PutStringFn(IntPtr key, IntPtr value);
    [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
    delegate int GetBooleanFn(IntPtr key, int fallback);
    [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
    delegate void PutBooleanFn(IntPtr key, int value);
    [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
    delegate IntPtr ReadSecretFn();
    [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
    delegate void WriteSecretFn(IntPtr value);
    [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
    delegate IntPtr ReadAssetFn(IntPtr path);
    [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
    delegate void SessionFn(IntPtr user);
    [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
    delegate void ChangeFn(IntPtr table);
    [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
    delegate void CallDoneFn(IntPtr result, IntPtr error);
    [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
    delegate void ErrorFn(IntPtr error);
    [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
    delegate void PairFn(IntPtr message, IntPtr error);
    [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
    delegate void TextFn(IntPtr text);

    static readonly GetStringFn GetString = key => Keep(ref _getString, AppState.Store.GetString(Utf8(key)));
    static readonly PutStringFn PutString = (key, value) => AppState.Store.PutString(Utf8(key) ?? "", Utf8(value));
    static readonly GetBooleanFn GetBoolean = (key, fallback) => AppState.Store.GetBoolean(Utf8(key) ?? "", fallback != 0) ? 1 : 0;
    static readonly PutBooleanFn PutBoolean = (key, value) => AppState.Store.PutBoolean(Utf8(key) ?? "", value != 0);
    static readonly ReadSecretFn ReadSecret = () => Keep(ref _secret, AppState.Store.ReadSecret());
    static readonly WriteSecretFn WriteSecret = value => AppState.Store.WriteSecret(Utf8(value));
    static readonly ReadAssetFn ReadAsset = path => Keep(ref _asset, Assets.Text(Utf8(path) ?? ""));
    static SessionFn? _session;
    static ChangeFn? _change;
    static IntPtr _getString, _secret, _asset;

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern void idash_open(GetStringFn getString, PutStringFn putString, GetBooleanFn getBoolean, PutBooleanFn putBoolean, ReadSecretFn readSecret, WriteSecretFn writeSecret, ReadAssetFn readAsset);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern void idash_observe(SessionFn onSession, ChangeFn onChange);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl, CharSet = CharSet.Ansi)]
    static extern void idash_call(byte[] method, byte[] args, CallDoneFn done);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern IntPtr idash_voucher_code();

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl, CharSet = CharSet.Ansi)]
    static extern int idash_css_color(byte[] css, int fallback);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl, CharSet = CharSet.Ansi)]
    static extern long idash_editor_open(byte[] scope);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern void idash_editor_close(long id);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern void idash_editor_notice(long id, TextFn? notice);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl, CharSet = CharSet.Ansi)]
    static extern void idash_editor_load(long id, byte[]? templateId, ErrorFn done);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern IntPtr idash_editor_snapshot(long id);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl, CharSet = CharSet.Ansi)]
    static extern void idash_editor_perform(long id, byte[] command, byte[] args);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl, CharSet = CharSet.Ansi)]
    static extern IntPtr idash_editor_intern(long id, byte[] src);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl, CharSet = CharSet.Ansi)]
    static extern IntPtr idash_editor_resolve(long id, byte[] src);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern IntPtr idash_editor_hit(long id, double x, double y, double slop);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl, CharSet = CharSet.Ansi)]
    static extern void idash_editor_begin_drag(long id, byte[] layer);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl, CharSet = CharSet.Ansi)]
    static extern void idash_editor_drag(long id, byte[] mode, double x, double y, double threshold);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern void idash_editor_end_drag(long id);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl, CharSet = CharSet.Ansi)]
    static extern void idash_editor_save(long id, byte[]? baked, ErrorFn done);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern void idash_editor_sync(long id, PairFn done);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern void idash_editor_detect(long id, byte[] rgba, int length, int width, int height, TextFn done);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern void idash_editor_detect_none(long id, int width, int height, TextFn done);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern void idash_editor_frame_preset(long id, int width, int height, out int outWidth, out int outHeight);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern void idash_editor_wizard_size(long id, int width, int height, out int outWidth, out int outHeight);

    // Keep in-flight callbacks alive until the core finishes.
    static readonly List<Delegate> Live = [];

    public static void Open()
    {
        idash_open(GetString, PutString, GetBoolean, PutBoolean, ReadSecret, WriteSecret, ReadAsset);
    }

    public static void Observe(Action<string?> onSession, Action<string> onChange)
    {
        _session = user =>
        {
            var id = Utf8(user);
            AppState.Ui(() => onSession(id));
        };
        _change = table =>
        {
            var name = Utf8(table) ?? "";
            AppState.Ui(() => onChange(name));
        };
        idash_observe(_session, _change);
    }

    public static Task<string> Call(string method, string args)
    {
        var tcs = new TaskCompletionSource<string>(TaskCreationOptions.RunContinuationsAsynchronously);
        CallDoneFn done = (result, error) =>
        {
            var err = Utf8(error);
            var ok = Utf8(result);
            if (err != null) tcs.TrySetException(new InvalidOperationException(err));
            else tcs.TrySetResult(ok ?? "null");
        };
        Hold(done);
        idash_call(Z(method), Z(args), done);
        return tcs.Task;
    }

    public static string VoucherCode() => Utf8(idash_voucher_code()) ?? "";

    public static int CssColor(string css, int fallback) => idash_css_color(Z(css), fallback);

    public static long EditorOpen(string scope) => idash_editor_open(Z(scope));

    public static void EditorClose(long id) => idash_editor_close(id);

    public static void EditorNotice(long id, Action<string>? notice)
    {
        if (notice == null)
        {
            idash_editor_notice(id, null);
            return;
        }
        TextFn fn = text =>
        {
            var message = Utf8(text) ?? "";
            AppState.Ui(() => notice(message));
        };
        Hold(fn);
        idash_editor_notice(id, fn);
    }

    public static Task EditorLoad(long id, string? templateId)
    {
        var tcs = new TaskCompletionSource(TaskCreationOptions.RunContinuationsAsynchronously);
        ErrorFn done = error =>
        {
            var err = Utf8(error);
            if (err != null) tcs.TrySetException(new InvalidOperationException(err));
            else tcs.TrySetResult();
        };
        Hold(done);
        idash_editor_load(id, templateId == null ? null : Z(templateId), done);
        return tcs.Task;
    }

    public static string EditorSnapshot(long id) => Utf8(idash_editor_snapshot(id)) ?? "{}";

    public static void EditorPerform(long id, string command, string args) => idash_editor_perform(id, Z(command), Z(args));

    public static string EditorIntern(long id, string src) => Utf8(idash_editor_intern(id, Z(src))) ?? src;

    public static string EditorResolve(long id, string src) => Utf8(idash_editor_resolve(id, Z(src))) ?? src;

    public static string? EditorHit(long id, double x, double y, double slop) => Utf8(idash_editor_hit(id, x, y, slop));

    public static void EditorBeginDrag(long id, string layer) => idash_editor_begin_drag(id, Z(layer));

    public static void EditorDrag(long id, string mode, double x, double y, double threshold) => idash_editor_drag(id, Z(mode), x, y, threshold);

    public static void EditorEndDrag(long id) => idash_editor_end_drag(id);

    public static Task EditorSave(long id, string? baked)
    {
        var tcs = new TaskCompletionSource(TaskCreationOptions.RunContinuationsAsynchronously);
        ErrorFn done = error =>
        {
            var err = Utf8(error);
            if (err != null) tcs.TrySetException(new InvalidOperationException(err));
            else tcs.TrySetResult();
        };
        Hold(done);
        idash_editor_save(id, baked == null ? null : Z(baked), done);
        return tcs.Task;
    }

    public static Task<string> EditorSync(long id)
    {
        var tcs = new TaskCompletionSource<string>(TaskCreationOptions.RunContinuationsAsynchronously);
        PairFn done = (message, error) =>
        {
            var err = Utf8(error);
            if (err != null) tcs.TrySetException(new InvalidOperationException(err));
            else tcs.TrySetResult(Utf8(message) ?? "");
        };
        Hold(done);
        idash_editor_sync(id, done);
        return tcs.Task;
    }

    public static Task<string> EditorDetect(long id, byte[] rgba, int width, int height)
    {
        var tcs = new TaskCompletionSource<string>(TaskCreationOptions.RunContinuationsAsynchronously);
        TextFn done = text => tcs.TrySetResult(Utf8(text) ?? "{}");
        Hold(done);
        idash_editor_detect(id, rgba, rgba.Length, width, height, done);
        return tcs.Task;
    }

    public static Task<string> EditorDetectNone(long id, int width, int height)
    {
        var tcs = new TaskCompletionSource<string>(TaskCreationOptions.RunContinuationsAsynchronously);
        TextFn done = text => tcs.TrySetResult(Utf8(text) ?? "{}");
        Hold(done);
        idash_editor_detect_none(id, width, height, done);
        return tcs.Task;
    }

    public static (int W, int H) FramePreset(long id, int width, int height)
    {
        idash_editor_frame_preset(id, width, height, out var w, out var h);
        return (w, h);
    }

    public static (int W, int H) WizardSize(long id, int width, int height)
    {
        idash_editor_wizard_size(id, width, height, out var w, out var h);
        return (w, h);
    }

    static void Hold(Delegate fn)
    {
        lock (Live)
        {
            Live.Add(fn);
            if (Live.Count > 64) Live.RemoveRange(0, Live.Count - 32);
        }
    }

    static IntPtr Keep(ref IntPtr slot, string? value)
    {
        if (slot != IntPtr.Zero) Marshal.FreeCoTaskMem(slot);
        slot = value == null ? IntPtr.Zero : Marshal.StringToCoTaskMemUTF8(value);
        return slot;
    }

    static string? Utf8(IntPtr ptr) => ptr == IntPtr.Zero ? null : Marshal.PtrToStringUTF8(ptr);

    static byte[] Z(string value)
    {
        var bytes = Encoding.UTF8.GetBytes(value);
        var z = new byte[bytes.Length + 1];
        Buffer.BlockCopy(bytes, 0, z, 0, bytes.Length);
        return z;
    }
}
#endif
