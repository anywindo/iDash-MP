using Microsoft.UI.Xaml;

namespace IDash;

public partial class App : Application
{
    public static Window? Main { get; private set; }

    public App()
    {
        InitializeComponent();
        UnhandledException += (_, e) =>
        {
            e.Handled = true;
            AppState.Current?.Notify(e.Message, failed: true);
        };
    }

    protected override void OnLaunched(LaunchActivatedEventArgs args)
    {
        Main = new MainWindow();
        Main.Activate();
    }
}
