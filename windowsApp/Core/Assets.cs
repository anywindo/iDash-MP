namespace IDash;

internal static class Assets
{
    public static readonly string Root = Find();

    static string Find()
    {
        var beside = Path.Combine(AppContext.BaseDirectory, "assets");
        if (Directory.Exists(beside)) return beside;
        var dir = new DirectoryInfo(AppContext.BaseDirectory);
        for (var i = 0; i < 8 && dir != null; i++, dir = dir.Parent)
        {
            var candidate = Path.Combine(dir.FullName, "shared", "assets");
            if (Directory.Exists(candidate)) return candidate;
        }
        return beside;
    }

    public static string PathOf(string path) => Path.Combine(Root, path.Replace('/', Path.DirectorySeparatorChar));

    public static string Text(string path)
    {
        try { return File.ReadAllText(PathOf(path)); }
        catch { return "{}"; }
    }

    public static byte[]? Bytes(string path)
    {
        try { return File.ReadAllBytes(PathOf(path)); }
        catch { return null; }
    }
}
