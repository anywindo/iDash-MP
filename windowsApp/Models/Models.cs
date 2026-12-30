using System.Text.Json;
using System.Text.Json.Serialization;

namespace IDash;

internal static class Json
{
    public static readonly JsonSerializerOptions Options = new()
    {
        PropertyNameCaseInsensitive = true,
        PropertyNamingPolicy = JsonNamingPolicy.CamelCase,
        DefaultIgnoreCondition = JsonIgnoreCondition.WhenWritingNull,
    };

    public static T Parse<T>(string raw) => JsonSerializer.Deserialize<T>(raw, Options) ?? throw new InvalidOperationException("Empty response");
    public static string Dump(object value) => JsonSerializer.Serialize(value, Options);
}

internal sealed class AppConfig
{
    public bool Configured { get; set; }
    public string SiteKey { get; set; } = "";
    public string WebUrl { get; set; } = "";
    public string Language { get; set; } = "id";
    public Dictionary<string, string> Strings { get; set; } = [];
    public string Theme { get; set; } = "system";
    public bool Sound { get; set; } = true;
    public string Email { get; set; } = "";
    public string LegalVersion { get; set; } = "";
    public List<string> LegalDocs { get; set; } = [];
    public JsonElement DefaultExport { get; set; }
    public List<RemoteCommandSpec> RemoteCommands { get; set; } = [];
    public List<KioskGroupSpec> KioskGroups { get; set; } = [];
    public Dictionary<string, JsonElement> KioskDefaults { get; set; } = [];
    public List<PresetSpec> Presets { get; set; } = [];
    public List<string> Themes { get; set; } = [];
    public List<string> ColorStyles { get; set; } = [];
    public List<string> Fonts { get; set; } = [];
    public List<string> GoogleFonts { get; set; } = [];
    public List<string> BlendModes { get; set; } = [];
    public List<List<int>> Layouts { get; set; } = [];
}

internal sealed class BootResult { public bool NeedsLegal { get; set; } }
internal sealed class Account
{
    public string UserId { get; set; } = "";
    public string Email { get; set; } = "";
    public bool IsOwner { get; set; }
    public Tenant Tenant { get; set; } = new();
    public List<Membership> Memberships { get; set; } = [];
}
internal sealed class Tenant
{
    public string Id { get; set; } = "";
    public string Name { get; set; } = "";
    public int Price { get; set; }
    public int? ReprintPrice { get; set; }
    public int Expiry { get; set; }
    public bool Alerts { get; set; }
    public string Webhook { get; set; } = "";
    public string ChatId { get; set; } = "";
    public int Threshold { get; set; }
}
internal sealed class Membership
{
    public string Id { get; set; } = "";
    public string Name { get; set; } = "";
    public string Role { get; set; } = "";
}
internal sealed class StatusBadge
{
    public string Text { get; set; } = "";
    public string Tone { get; set; } = "neutral";
}
internal sealed class Option
{
    public string Id { get; set; } = "";
    public string Label { get; set; } = "";
}
internal sealed class Stat
{
    public string Label { get; set; } = "";
    public string Value { get; set; } = "";
    public string Hint { get; set; } = "";
}
internal sealed class RevenueRange
{
    public int Days { get; set; }
    public string Label { get; set; } = "";
    public string Caption { get; set; } = "";
    public string Total { get; set; } = "";
    public string Count { get; set; } = "";
    public string Split { get; set; } = "";
}
internal sealed class RevenueDay
{
    public string Id { get; set; } = "";
    public long Time { get; set; }
    public int Session { get; set; }
    public int Reprint { get; set; }
    public string Title { get; set; } = "";
}
internal sealed class OverviewAlert
{
    public string Title { get; set; } = "";
    public string Detail { get; set; } = "";
    public string Tone { get; set; } = "neutral";
    public bool Payment { get; set; }
}
internal sealed class Payment
{
    public string Id { get; set; } = "";
    public string OrderId { get; set; } = "";
    public string Status { get; set; } = "";
    public string State { get; set; } = "";
    public int AmountValue { get; set; }
    public long CreatedValue { get; set; }
    public string Amount { get; set; } = "";
    public StatusBadge Badge { get; set; } = new();
    public string Device { get; set; } = "";
    public string Type { get; set; } = "";
    public string TypeDetail { get; set; } = "";
    public string Time { get; set; } = "";
    public string ProviderId { get; set; } = "";
    public string Created { get; set; } = "";
    public string Paid { get; set; } = "";
    public string Expires { get; set; } = "";
}
internal sealed class Device
{
    public string Id { get; set; } = "";
    public string DeviceId { get; set; } = "";
    public string Name { get; set; } = "";
    public bool Online { get; set; }
    public string LastSeen { get; set; } = "";
    public List<StatusBadge> Badges { get; set; } = [];
    public StatusBadge Camera { get; set; } = new();
    public StatusBadge Printer { get; set; } = new();
    public int? PaperRemaining { get; set; }
    public int PaperCapacity { get; set; }
    public int PrintCount { get; set; }
    public bool LowPaper { get; set; }
    public bool Maintenance { get; set; }
    public string MaintenanceMessage { get; set; } = "";
    public bool FreeEvent { get; set; }
    public bool KioskActive { get; set; }
    public int? Price { get; set; }
    public int? ReprintPrice { get; set; }
    public bool Hours { get; set; }
    public string Open { get; set; } = "";
    public string Close { get; set; } = "";
    public string Summary { get; set; } = "";
    public string Meta { get; set; } = "";
    public string Platform { get; set; } = "";
    public string Disk { get; set; } = "";
    public string LogUptime { get; set; } = "";
    public string CameraLabel { get; set; } = "";
    public string PrinterName { get; set; } = "";
    public string PrinterLabel { get; set; } = "";
    public string ExportSummary { get; set; } = "";
    public JsonElement Hardware { get; set; }
    public string TemplateCounts { get; set; } = "";
    public JsonElement? Settings { get; set; }
    public bool? Reported { get; set; }
}
internal sealed class DeviceRevenue
{
    public string Id { get; set; } = "";
    public string Name { get; set; } = "";
    public string Total { get; set; } = "";
    public double Share { get; set; }
    public string Count { get; set; } = "";
}
internal sealed class CommandItem
{
    public string Id { get; set; } = "";
    public string DeviceId { get; set; } = "";
    public string Type { get; set; } = "";
    public string Status { get; set; } = "";
    public string Label { get; set; } = "";
    public string Details { get; set; } = "";
    public StatusBadge Badge { get; set; } = new();
    public bool Pending { get; set; }
    public bool KioskToggle { get; set; }
    public string Search { get; set; } = "";
}
internal sealed class Overview
{
    public List<Stat> Stats { get; set; } = [];
    public List<RevenueRange> Ranges { get; set; } = [];
    public List<RevenueDay> Series { get; set; } = [];
    public List<OverviewAlert> Alerts { get; set; } = [];
    public List<Payment> Recent { get; set; } = [];
    public List<Device> Devices { get; set; } = [];
    public List<DeviceRevenue> PerDevice { get; set; } = [];
    public List<Voucher> Vouchers { get; set; } = [];
    public string VoucherFooter { get; set; } = "";
    public List<CommandItem> Commands { get; set; } = [];
}
internal sealed class DeviceDetail
{
    public Device Device { get; set; } = new();
    public List<CommandItem> Commands { get; set; } = [];
}
internal sealed class PaymentList
{
    public List<Payment> Items { get; set; } = [];
    public List<Option> Devices { get; set; } = [];
    public int Total { get; set; }
    public List<Option> Statuses { get; set; } = [];
}
internal sealed class PaymentFilter
{
    public List<string> Ids { get; set; } = [];
    public string Summary { get; set; } = "";
}
internal sealed class ExportFile
{
    public string Name { get; set; } = "";
    public string Csv { get; set; } = "";
}
internal sealed class MediaLink
{
    public string Label { get; set; } = "";
    public string Url { get; set; } = "";
}
internal sealed class PhotoOutput
{
    public string Id { get; set; } = "";
    public string DeviceId { get; set; } = "";
    public string Name { get; set; } = "";
    public string SessionId { get; set; } = "";
    public string Device { get; set; } = "";
    public bool Active { get; set; }
    public string Media { get; set; } = "";
    public string Size { get; set; } = "";
    public string Created { get; set; } = "";
    public StatusBadge Badge { get; set; } = new();
    public string Preview { get; set; } = "";
    public string ShareUrl { get; set; } = "";
    public List<string> Photos { get; set; } = [];
    public List<MediaLink> Links { get; set; } = [];
}
internal sealed class OutputList
{
    public string Total { get; set; } = "";
    public string Active { get; set; } = "";
    public string Size { get; set; } = "";
    public List<Option> Devices { get; set; } = [];
    public List<PhotoOutput> Items { get; set; } = [];
}
internal sealed class Voucher
{
    public string Id { get; set; } = "";
    public string Code { get; set; } = "";
    public bool Active { get; set; }
    public string Discount { get; set; } = "";
    public string Usage { get; set; } = "";
    public string Details { get; set; } = "";
}
internal sealed class VoucherList
{
    public List<Voucher> Vouchers { get; set; } = [];
    public List<Option> Devices { get; set; } = [];
}
internal sealed class UsageLog
{
    public string Id { get; set; } = "";
    public string DeviceId { get; set; } = "";
    public string Type { get; set; } = "";
    public string Summary { get; set; } = "";
    public string Details { get; set; } = "";
    public StatusBadge Badge { get; set; } = new();
    public string Search { get; set; } = "";
}
internal sealed class LogList
{
    public List<Device> Devices { get; set; } = [];
    public List<CommandItem> Commands { get; set; } = [];
    public List<Option> Types { get; set; } = [];
    public List<UsageLog> Logs { get; set; } = [];
}
internal sealed class PaymentConfig
{
    public string Environment { get; set; } = "";
    public string MerchantId { get; set; } = "";
    public string? ServerKeyHint { get; set; }
    public bool IsEnabled { get; set; }
}
internal sealed class TeamMember
{
    public string Id { get; set; } = "";
    public string Email { get; set; } = "";
    public string Role { get; set; } = "";
    public bool Me { get; set; }
}
internal sealed class TemplateSummary
{
    public string Id { get; set; } = "";
    public string Name { get; set; } = "";
    public string PresetId { get; set; } = "";
    public bool Local { get; set; }
    public int Width { get; set; }
    public int Height { get; set; }
    public string Background { get; set; } = "";
    public string Frame { get; set; } = "";
    public List<List<double>> Slots { get; set; } = [];
    public StatusBadge Badge { get; set; } = new();
    public string Details { get; set; } = "";
    public string Search { get; set; } = "";
    public bool Active { get; set; }
    public string SyncMode { get; set; } = "";
    public List<string> Targets { get; set; } = [];
}
internal sealed class TemplateList
{
    public List<TemplateSummary> Local { get; set; } = [];
    public List<TemplateSummary> Cloud { get; set; } = [];
    public List<Device> Devices { get; set; } = [];
}
internal sealed class RemoteCommandSpec
{
    public string Type { get; set; } = "";
    public string Title { get; set; } = "";
    public string Desc { get; set; } = "";
}
internal sealed class KioskOptionSpec
{
    public string Key { get; set; } = "";
    public string Label { get; set; } = "";
}
internal sealed class KioskGroupSpec
{
    public string Title { get; set; } = "";
    public List<KioskOptionSpec> Options { get; set; } = [];
}
internal sealed class PresetSpec
{
    public string Id { get; set; } = "";
    public string Label { get; set; } = "";
    public string Mm { get; set; } = "";
}
internal sealed class PushResult
{
    public string Message { get; set; } = "";
    public JsonElement Payload { get; set; }
}
internal sealed class Detection
{
    public string Status { get; set; } = "";
    public string Notice { get; set; } = "";
    public List<List<double>> Slots { get; set; } = [];
}
internal sealed class Guide
{
    public bool Vertical { get; set; }
    public double Pos { get; set; }
}
internal sealed class EditorSnapshot
{
    public string? Id { get; set; }
    public string Name { get; set; } = "";
    public string Description { get; set; } = "";
    public string PresetId { get; set; } = "";
    public int Dpi { get; set; }
    public int Width { get; set; }
    public int Height { get; set; }
    public string Background { get; set; } = "";
    public string Frame { get; set; } = "";
    public List<JsonElement> Layers { get; set; } = [];
    public string Tags { get; set; } = "";
    public string Theme { get; set; } = "";
    public string ColorStyle { get; set; } = "";
    public bool IsActive { get; set; }
    public string SyncMode { get; set; } = "";
    public List<string> Targets { get; set; } = [];
    public List<string> Selection { get; set; } = [];
    public bool CanUndo { get; set; }
    public bool CanRedo { get; set; }
    public bool Dirty { get; set; }
    public bool CanPaste { get; set; }
    public List<Guide> Guides { get; set; } = [];
    public List<Guide> SnapGuides { get; set; } = [];
    public int Fits { get; set; }
    public int SlotCount { get; set; }
    public bool NeedsBake { get; set; }
    public List<Option> Devices { get; set; } = [];
}
internal sealed class LegalFile
{
    // legal json is a dictionary of documents
}
