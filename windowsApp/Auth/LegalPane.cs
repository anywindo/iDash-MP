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
        var age = new CheckBox { Content = Ui.Body(app.Tr("legal.ageConfirm")) };
        var accepted = new CheckBox { Content = Ui.Body(app.Tr("login.legalAgreePrefix")) };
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
        submit.HorizontalAlignment = HorizontalAlignment.Stretch;
        submit.IsEnabled = false;
        void Sync() => submit.IsEnabled = age.IsChecked == true && accepted.IsChecked == true;
        foreach (var box in new[] { age, accepted })
        {
            box.Checked += (_, _) => Sync();
            box.Unchecked += (_, _) => Sync();
        }
        var logout = Ui.Link(app.Tr("common.logout"), async (_, _) => await app.SignOut());
        logout.HorizontalAlignment = HorizontalAlignment.Center;
        var mark = Ui.Brand(48);
        mark.HorizontalAlignment = HorizontalAlignment.Left;
        Content = Ui.Centered(Ui.Column(
            mark,
            Ui.Stack(4, Ui.Title(app.Tr("legal.acceptTitle")), Ui.Hint(app.Tr("legal.acceptIntro"))),
            Ui.Stack(4, age, accepted),
            submit,
            logout
        ));
    }
}

internal sealed class LegalScreen : UserControl
{
    public LegalScreen(AppState app, string slug, Action? back = null)
    {
        var doc = LegalDocs.Load(app.Language, slug);
        var found = doc.ValueKind == JsonValueKind.Object;
        var title = found && doc.TryGetProperty("title", out var t) ? t.GetString() ?? slug : slug;
        var description = found && doc.TryGetProperty("description", out var d) ? d.GetString() : null;
        var column = Ui.Column();
        if (back != null) column.Children.Add(Ui.Button(app.Tr("mobile.back"), (_, _) => back(), glyph: Glyph.Back));
        column.Children.Add(Ui.Header(title, description));
        if (found && doc.TryGetProperty("sections", out var sections))
        {
            foreach (var section in sections.EnumerateArray())
            {
                var body = Ui.Stack(8);
                if (section.TryGetProperty("heading", out var heading)) body.Children.Add(Ui.Strong(heading.GetString() ?? ""));
                if (section.TryGetProperty("paragraphs", out var paragraphs))
                    foreach (var p in paragraphs.EnumerateArray()) body.Children.Add(Readable(p.GetString() ?? ""));
                if (section.TryGetProperty("bullets", out var bullets))
                    foreach (var b in bullets.EnumerateArray())
                    {
                        var bullet = Readable("•  " + b.GetString());
                        bullet.Margin = new Thickness(8, 0, 0, 0);
                        body.Children.Add(bullet);
                    }
                column.Children.Add(Ui.Card(body));
            }
        }
        Content = Ui.Scroll(column);
    }

    static TextBlock Readable(string text)
    {
        var block = Ui.Body(text);
        block.IsTextSelectionEnabled = true;
        return block;
    }
}
