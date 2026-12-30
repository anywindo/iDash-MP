using System.Runtime.InteropServices;
using System.Text;

namespace IDash;

/// <summary>
/// Preferences in settings.properties. On Windows the session is encrypted with DPAPI
/// under the same folder the Compose desktop client uses.
/// </summary>
internal sealed class WinStore
{
    readonly string _dir;
    readonly string _file;
    readonly string _secret;
    readonly Dictionary<string, string> _props = new(StringComparer.Ordinal);
    readonly object _gate = new();

    public WinStore()
    {
        var isolated = Environment.GetEnvironmentVariable("IDASH_DATA_DIR");
        _dir = string.IsNullOrWhiteSpace(isolated)
            ? Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "iBoothDashData")
            : isolated;
        Directory.CreateDirectory(_dir);
        _file = Path.Combine(_dir, "settings.properties");
        _secret = Path.Combine(_dir, "session.bin");
        Load();
    }

    public string? GetString(string key)
    {
        lock (_gate) return _props.TryGetValue(key, out var value) ? value : null;
    }

    public void PutString(string key, string? value)
    {
        lock (_gate)
        {
            if (value == null) _props.Remove(key);
            else _props[key] = value;
            Save();
        }
    }

    public bool GetBoolean(string key, bool fallback) => bool.TryParse(GetString(key), out var value) ? value : fallback;

    public void PutBoolean(string key, bool value) => PutString(key, value ? "true" : "false");

    public string? ReadSecret()
    {
        try
        {
            if (!File.Exists(_secret)) return null;
            var plain = Unprotect(File.ReadAllBytes(_secret));
            return plain == null ? null : Encoding.UTF8.GetString(plain);
        }
        catch
        {
            try { File.Delete(_secret); } catch { /* ignore */ }
            return null;
        }
    }

    public void WriteSecret(string? value)
    {
        try
        {
            if (value == null) File.Delete(_secret);
            else File.WriteAllBytes(_secret, Protect(Encoding.UTF8.GetBytes(value)));
        }
        catch { /* the core treats a missing session as signed out */ }
    }

    void Load()
    {
        if (!File.Exists(_file)) return;
        foreach (var raw in File.ReadAllLines(_file))
        {
            var line = raw.Trim();
            if (line.Length == 0 || line[0] is '#' or '!') continue;
            var split = line.IndexOf('=');
            if (split < 0) split = line.IndexOf(':');
            if (split <= 0) continue;
            _props[Unescape(line[..split].Trim())] = Unescape(line[(split + 1)..]);
        }
    }

    void Save()
    {
        var text = new StringBuilder();
        foreach (var (key, value) in _props.OrderBy(p => p.Key, StringComparer.Ordinal))
            text.Append(Escape(key, true)).Append('=').Append(Escape(value, false)).Append('\n');
        var tmp = _file + ".tmp";
        File.WriteAllText(tmp, text.ToString());
        File.Move(tmp, _file, true);
    }

    static string Escape(string value, bool key)
    {
        var sb = new StringBuilder();
        for (var i = 0; i < value.Length; i++)
        {
            var c = value[i];
            sb.Append(c switch
            {
                '\\' => "\\\\",
                '\n' => "\\n",
                '\r' => "\\r",
                '\t' => "\\t",
                '=' when key => "\\=",
                ':' when key => "\\:",
                ' ' when key || i == 0 => "\\ ",
                _ => c.ToString(),
            });
        }
        return sb.ToString();
    }

    static string Unescape(string value)
    {
        var sb = new StringBuilder();
        for (var i = 0; i < value.Length; i++)
        {
            if (value[i] != '\\' || i + 1 >= value.Length) { sb.Append(value[i]); continue; }
            var n = value[++i];
            sb.Append(n switch { 'n' => '\n', 'r' => '\r', 't' => '\t', 'u' when i + 4 < value.Length => Hex(value, ref i), _ => n });
        }
        return sb.ToString();
    }

    static char Hex(string value, ref int i)
    {
        var code = Convert.ToInt32(value.Substring(i + 1, 4), 16);
        i += 4;
        return (char)code;
    }

    [StructLayout(LayoutKind.Sequential)]
    struct Blob
    {
        public int Size;
        public IntPtr Data;
    }

    const int UiForbidden = 1;

    [DllImport("crypt32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
    static extern bool CryptProtectData(ref Blob input, string? description, IntPtr entropy, IntPtr reserved, IntPtr prompt, int flags, out Blob output);

    [DllImport("crypt32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
    static extern bool CryptUnprotectData(ref Blob input, IntPtr description, IntPtr entropy, IntPtr reserved, IntPtr prompt, int flags, out Blob output);

    [DllImport("kernel32.dll")]
    static extern IntPtr LocalFree(IntPtr memory);

    static byte[] Protect(byte[] plain) => Transform(plain, protect: true) ?? throw new InvalidOperationException("DPAPI protect failed");

    static byte[]? Unprotect(byte[] cipher) => Transform(cipher, protect: false);

    static byte[]? Transform(byte[] input, bool protect)
    {
        var handle = GCHandle.Alloc(input, GCHandleType.Pinned);
        try
        {
            var blob = new Blob { Size = input.Length, Data = handle.AddrOfPinnedObject() };
            var ok = protect
                ? CryptProtectData(ref blob, "iBooth Dash", IntPtr.Zero, IntPtr.Zero, IntPtr.Zero, UiForbidden, out var output)
                : CryptUnprotectData(ref blob, IntPtr.Zero, IntPtr.Zero, IntPtr.Zero, IntPtr.Zero, UiForbidden, out output);
            if (!ok) return null;
            try
            {
                var bytes = new byte[output.Size];
                Marshal.Copy(output.Data, bytes, 0, output.Size);
                return bytes;
            }
            finally { LocalFree(output.Data); }
        }
        finally { handle.Free(); }
    }
}
