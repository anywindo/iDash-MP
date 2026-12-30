using System.Text.Json;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;

namespace IDash;

internal static class LegalDocs
{
    public static JsonElement Load(string language, string slug)
    {
        var raw = Assets.Text($"legal/{language}.json");
        using var doc = JsonDocument.Parse(raw);
        return doc.RootElement.TryGetProperty(slug, out var item) ? item.Clone() : default;
    }
}

internal sealed class LegalGate : UserControl
{
    public LegalGate(AppState app)
    {
        var age = new CheckBox { Content = app.Tr("legal.ageConfirm") };
        var accepted = new CheckBox { Content = app.Tr("login.legalAgreePrefix") };
        var submit = Ui.Button(app.Tr("legal.acceptSubmit"), async (_, _) =>
        {
            if (age.IsChecked != true || accepted.IsChecked != true) return;
            await app.Run(async () =>
            {
                await app.Call("acceptLegal");
                await app.BootAsync();
                return null;
            });
        }, accent: true);
        Content = Ui.Scroll(Ui.Column(
            Ui.Title(app.Tr("legal.acceptTitle")),
            Ui.Hint(app.Tr("legal.acceptIntro")),
            age,
            accepted,
            submit,
            Ui.Button(app.Tr("common.logout"), async (_, _) => await app.SignOut())
        ));
    }
}

internal sealed class LegalScreen : UserControl
{
    public LegalScreen(AppState app, string slug)
    {
        var doc = LegalDocs.Load(app.Language, slug);
        var column = Ui.Column(Ui.Title(doc.ValueKind == JsonValueKind.Object && doc.TryGetProperty("title", out var title) ? title.GetString() ?? slug : slug));
        if (doc.ValueKind == JsonValueKind.Object && doc.TryGetProperty("description", out var description))
            column.Children.Add(Ui.Hint(description.GetString() ?? ""));
        if (doc.ValueKind == JsonValueKind.Object && doc.TryGetProperty("sections", out var sections))
        {
            foreach (var section in sections.EnumerateArray())
            {
                if (section.TryGetProperty("heading", out var heading)) column.Children.Add(Ui.Body(heading.GetString() ?? ""));
                if (section.TryGetProperty("paragraphs", out var paragraphs))
                    foreach (var p in paragraphs.EnumerateArray()) column.Children.Add(Ui.Body(p.GetString() ?? ""));
                if (section.TryGetProperty("bullets", out var bullets))
                    foreach (var b in bullets.EnumerateArray()) column.Children.Add(Ui.Hint("• " + b.GetString()));
            }
        }
        Content = Ui.Scroll(column);
    }
}
