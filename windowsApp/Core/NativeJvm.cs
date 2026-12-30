#if IDASH_JVM
using System.Buffers.Binary;
using System.Collections.Concurrent;
using System.Diagnostics;
using System.Runtime.InteropServices;
using System.Text;

namespace IDash;

/// <summary>
/// Calls the Kotlin core running in a child JVM process. Used on Windows ARM64, where
/// Kotlin/Native cannot produce IDashCore.dll. Keeps the same surface as Native.cs.
/// The frame layout matches JvmHost.kt.
/// </summary>
internal static class Native
{
    const byte Request = 0, StoreReply = 1;
    const byte Response = 0, FailureKind = 1, StoreCall = 2, Event = 3;

    sealed class Writer
    {
        readonly MemoryStream _buffer = new();

        public Writer(byte kind, long id) { Byte(kind); Long(id); }
        public Writer Byte(byte v) { _buffer.WriteByte(v); return this; }
        public Writer Bool(bool v) => Byte(v ? (byte)1 : (byte)0);
        public Writer Int(int v) { Span<byte> b = stackalloc byte[4]; BinaryPrimitives.WriteInt32BigEndian(b, v); _buffer.Write(b); return this; }
        public Writer Long(long v) { Span<byte> b = stackalloc byte[8]; BinaryPrimitives.WriteInt64BigEndian(b, v); _buffer.Write(b); return this; }
        public Writer Double(double v) => Long(BitConverter.DoubleToInt64Bits(v));
        public Writer Bytes(byte[] v) { Int(v.Length); _buffer.Write(v); return this; }
        public Writer Str(string? v) => v == null ? Int(-1) : Bytes(Encoding.UTF8.GetBytes(v));

        public void Send(Stream stream)
        {
            Span<byte> size = stackalloc byte[4];
            BinaryPrimitives.WriteInt32BigEndian(size, (int)_buffer.Length);
            lock (stream)
            {
                stream.Write(size);
                _buffer.WriteTo(stream);
                stream.Flush();
            }
        }
    }

    sealed class Reader(byte[] data)
    {
        int _at;
        public byte Byte() => data[_at++];
        public int Int() { var v = BinaryPrimitives.ReadInt32BigEndian(data.AsSpan(_at)); _at += 4; return v; }
        public long Long() { var v = BinaryPrimitives.ReadInt64BigEndian(data.AsSpan(_at)); _at += 8; return v; }
        public string? Str()
        {
            var size = Int();
            if (size < 0) return null;
            var v = Encoding.UTF8.GetString(data, _at, size);
            _at += size;
            return v;
        }
    }

    static readonly object Gate = new();
    static Stream? _toCore;
    static volatile bool _stopped;
    static long _nextId;
    static readonly ConcurrentDictionary<long, TaskCompletionSource<Reader>> Responses = new();
    static readonly ConcurrentDictionary<long, Action<string?, string?>> Pending = new();
    static readonly ConcurrentDictionary<long, Action<string>> Notices = new();
    static Action<string?>? _session;
    static Action<string>? _change;

    static string CoreRoot()
    {
        var beside = Path.Combine(AppContext.BaseDirectory, "core");
        if (Directory.Exists(beside)) return beside;
        var dir = new DirectoryInfo(AppContext.BaseDirectory);
        for (var i = 0; i < 8 && dir != null; i++, dir = dir.Parent)
        {
            var candidate = Path.Combine(dir.FullName, "core", "build", "windowsJvm");
            if (Directory.Exists(candidate)) return candidate;
        }
        return beside;
    }

    static Stream Start()
    {
        lock (Gate)
        {
            if (_stopped) throw new InvalidOperationException("The core process stopped.");
            if (_toCore != null) return _toCore;
            var root = CoreRoot();
            var java = Path.Combine(root, "runtime", "bin", "java.exe");
            if (!File.Exists(java)) throw new FileNotFoundException("The bundled Java runtime is missing.", java);

            var info = new ProcessStartInfo(java)
            {
                UseShellExecute = false,
                CreateNoWindow = true,
                RedirectStandardInput = true,
                RedirectStandardOutput = true,
                RedirectStandardError = true,
                WorkingDirectory = root,
            };
            info.ArgumentList.Add("-XX:-UsePerfData");
            info.ArgumentList.Add("-Djava.awt.headless=true");
            info.ArgumentList.Add("-cp");
            info.ArgumentList.Add(Path.Combine("lib", "*"));
            info.ArgumentList.Add("space.arwndoprtma.ibooth.dash.bridge.JvmHost");

            var process = Process.Start(info) ?? throw new InvalidOperationException("Could not start the core process.");
            KillWithApp(process);
            process.ErrorDataReceived += (_, e) => { if (e.Data != null) Debug.WriteLine(e.Data); };
            process.BeginErrorReadLine();
            _toCore = process.StandardInput.BaseStream;
            var fromCore = process.StandardOutput.BaseStream;
            new Thread(() => Listen(fromCore)) { IsBackground = true, Name = "IDashCorePipe" }.Start();
            return _toCore;
        }
    }

    static void Listen(Stream fromCore)
    {
        try
        {
            var size = new byte[4];
            while (true)
            {
                fromCore.ReadExactly(size);
                var frame = new byte[BinaryPrimitives.ReadInt32BigEndian(size)];
                fromCore.ReadExactly(frame);
                var r = new Reader(frame);
                var kind = r.Byte();
                var id = r.Long();
                switch (kind)
                {
                    case Response:
                        if (Responses.TryRemove(id, out var ok)) ok.TrySetResult(r);
                        break;
                    case FailureKind:
                        if (Responses.TryRemove(id, out var failed)) failed.TrySetException(new InvalidOperationException(r.Str()));
                        break;
                    case StoreCall:
                        var op = r.Byte();
                        var key = r.Str() ?? "";
                        var value = r.Str();
                        string? reply = null;
                        try { reply = Store(op, key, value); }
                        catch (Exception e) { Debug.WriteLine(e); }
                        new Writer(StoreReply, id).Str(reply).Send(_toCore!);
                        break;
                    case Event:
                        var eventKind = r.Byte();
                        var a = r.Str();
                        OnEvent(eventKind, id, a, r.Str());
                        break;
                }
            }
        }
        catch (Exception e)
        {
            Debug.WriteLine(e);
        }
        finally
        {
            _stopped = true;
            foreach (var id in Responses.Keys)
                if (Responses.TryRemove(id, out var waiting)) waiting.TrySetException(new InvalidOperationException("The core process stopped."));
            foreach (var token in Pending.Keys)
                if (Pending.TryRemove(token, out var done)) done(null, "The core process stopped.");
        }
    }

    static string? Store(byte op, string key, string? value)
    {
        var store = AppState.Store;
        switch (op)
        {
            case 0: return store.GetString(key);
            case 1: store.PutString(key, value); return null;
            case 2: return bool.TryParse(store.GetString(key), out var flag) ? (flag ? "true" : "false") : null;
            case 3: store.PutBoolean(key, value == "true"); return null;
            case 4: return store.ReadSecret();
            case 5: store.WriteSecret(value); return null;
            case 6: return Assets.Text(key);
            default: return null;
        }
    }

    static void OnEvent(byte kind, long id, string? a, string? b)
    {
        switch (kind)
        {
            case 0:
                if (_session is { } session) AppState.Ui(() => session(a));
                break;
            case 1:
                if (_change is { } change) AppState.Ui(() => change(a ?? ""));
                break;
            case 2:
                if (Notices.TryGetValue(id, out var notice)) AppState.Ui(() => notice(a ?? ""));
                break;
            case 3:
                if (Pending.TryRemove(id, out var done)) done(a, b);
                break;
        }
    }

    static Reader Send(byte op, Action<Writer>? args = null)
    {
        var stream = Start();
        var id = Interlocked.Increment(ref _nextId);
        var response = new TaskCompletionSource<Reader>(TaskCreationOptions.RunContinuationsAsynchronously);
        Responses[id] = response;
        try
        {
            var w = new Writer(Request, id).Byte(op);
            args?.Invoke(w);
            w.Send(stream);
            if (_stopped) throw new InvalidOperationException("The core process stopped.");
            return response.Task.GetAwaiter().GetResult();
        }
        finally
        {
            Responses.TryRemove(id, out _);
        }
    }

    static void Async(byte op, Action<Writer> args, Action<string?, string?> done)
    {
        var token = Interlocked.Increment(ref _nextId);
        Pending[token] = done;
        try
        {
            Send(op, w => { args(w); w.Long(token); });
        }
        catch
        {
            Pending.TryRemove(token, out _);
            throw;
        }
    }

    static Task<string> Result(byte op, Action<Writer> args, string fallback)
    {
        var tcs = new TaskCompletionSource<string>(TaskCreationOptions.RunContinuationsAsynchronously);
        Async(op, args, (ok, err) =>
        {
            if (err != null) tcs.TrySetException(new InvalidOperationException(err));
            else tcs.TrySetResult(ok ?? fallback);
        });
        return tcs.Task;
    }

    static Task Failure(byte op, Action<Writer> args)
    {
        var tcs = new TaskCompletionSource(TaskCreationOptions.RunContinuationsAsynchronously);
        Async(op, args, (err, stopped) =>
        {
            var message = err ?? stopped;
            if (message != null) tcs.TrySetException(new InvalidOperationException(message));
            else tcs.TrySetResult();
        });
        return tcs.Task;
    }

    public static void Open() => Send(0);

    public static void Observe(Action<string?> onSession, Action<string> onChange)
    {
        _session = onSession;
        _change = onChange;
        Send(1);
    }

    public static Task<string> Call(string method, string args) => Result(2, w => w.Str(method).Str(args), "null");

    public static string VoucherCode() => Send(3).Str() ?? "";

    public static int CssColor(string css, int fallback) => Send(4, w => w.Str(css).Int(fallback)).Int();

    public static long EditorOpen(string scope) => Send(5, w => w.Str(scope)).Long();

    public static void EditorClose(long id)
    {
        Notices.TryRemove(id, out _);
        Send(6, w => w.Long(id));
    }

    public static void EditorNotice(long id, Action<string>? notice)
    {
        if (notice == null) Notices.TryRemove(id, out _);
        else Notices[id] = notice;
        Send(7, w => w.Long(id).Bool(notice != null));
    }

    public static Task EditorLoad(long id, string? templateId) => Failure(8, w => w.Long(id).Str(templateId));

    public static string EditorSnapshot(long id) => Send(9, w => w.Long(id)).Str() ?? "{}";

    public static void EditorPerform(long id, string command, string args) => Send(10, w => w.Long(id).Str(command).Str(args));

    public static string EditorIntern(long id, string src) => Send(11, w => w.Long(id).Str(src)).Str() ?? src;

    public static string EditorResolve(long id, string src) => Send(12, w => w.Long(id).Str(src)).Str() ?? src;

    public static string? EditorHit(long id, double x, double y, double slop) =>
        Send(13, w => w.Long(id).Double(x).Double(y).Double(slop)).Str();

    public static void EditorBeginDrag(long id, string layer) => Send(14, w => w.Long(id).Str(layer));

    public static void EditorDrag(long id, string mode, double x, double y, double threshold) =>
        Send(15, w => w.Long(id).Str(mode).Double(x).Double(y).Double(threshold));

    public static void EditorEndDrag(long id) => Send(16, w => w.Long(id));

    public static Task EditorSave(long id, string? baked) => Failure(17, w => w.Long(id).Str(baked));

    public static Task<string> EditorSync(long id) => Result(18, w => w.Long(id), "");

    public static Task<string> EditorDetect(long id, byte[] rgba, int width, int height) =>
        Result(19, w => w.Long(id).Bytes(rgba).Int(width).Int(height), "{}");

    public static Task<string> EditorDetectNone(long id, int width, int height) =>
        Result(20, w => w.Long(id).Int(width).Int(height), "{}");

    public static (int W, int H) FramePreset(long id, int width, int height) => Size(Send(21, w => w.Long(id).Int(width).Int(height)));

    public static (int W, int H) WizardSize(long id, int width, int height) => Size(Send(22, w => w.Long(id).Int(width).Int(height)));

    static (int W, int H) Size(Reader r)
    {
        var w = r.Int();
        return (w, r.Int());
    }

    // A job object ends the core process even if the app is terminated abruptly.
    static IntPtr _job;

    static void KillWithApp(Process process)
    {
        _job = CreateJobObjectW(IntPtr.Zero, null);
        if (_job == IntPtr.Zero) return;
        var limits = new JobExtendedLimits { Basic = new JobBasicLimits { LimitFlags = 0x2000 } };
        SetInformationJobObject(_job, 9, ref limits, Marshal.SizeOf<JobExtendedLimits>());
        AssignProcessToJobObject(_job, process.Handle);
    }

    [StructLayout(LayoutKind.Sequential)]
    struct JobBasicLimits
    {
        public long PerProcessUserTimeLimit, PerJobUserTimeLimit;
        public uint LimitFlags;
        public UIntPtr MinimumWorkingSetSize, MaximumWorkingSetSize;
        public uint ActiveProcessLimit;
        public UIntPtr Affinity;
        public uint PriorityClass, SchedulingClass;
    }

    [StructLayout(LayoutKind.Sequential)]
    struct JobExtendedLimits
    {
        public JobBasicLimits Basic;
        public ulong ReadOps, WriteOps, OtherOps, ReadBytes, WriteBytes, OtherBytes;
        public UIntPtr ProcessMemoryLimit, JobMemoryLimit, PeakProcessMemoryUsed, PeakJobMemoryUsed;
    }

    [DllImport("kernel32.dll", CharSet = CharSet.Unicode)]
    static extern IntPtr CreateJobObjectW(IntPtr attributes, string? name);

    [DllImport("kernel32.dll")]
    static extern bool SetInformationJobObject(IntPtr job, int infoClass, ref JobExtendedLimits info, int length);

    [DllImport("kernel32.dll")]
    static extern bool AssignProcessToJobObject(IntPtr job, IntPtr process);
}
#endif
