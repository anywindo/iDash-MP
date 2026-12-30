# iBooth Dash (Kotlin Multiplatform)

Native iBooth Dash client built on a shared Kotlin Multiplatform core. Android tablets use Compose Multiplatform, Windows uses WinUI, and macOS uses SwiftUI. Android phones get a compact layout automatically.

| Module | Contents |
| --- | --- |
| `core` | Data layer, presentation and formatting, and template editor logic |
| `shared` | Compose UI, Compose template editor, and shared assets (`shared/assets`) |
| `androidApp` | Android application (minSdk 26) |
| `desktopApp` | Compose desktop application for development on any OS |
| `windowsApp` | WinUI application for Windows |
| `macosApp` | SwiftUI application for macOS |

## Setup

Copy `local.properties.example` to `local.properties` and fill in the Supabase URL, publishable key, and Turnstile site key. Builds need JDK 17 or newer; the desktop installer needs a JDK that includes `jpackage`.

Each setting is read from the first source that provides it:

1. Gradle property, e.g. `-Psupabase.url=...`
2. Environment variable: `SUPABASE_URL`, `SUPABASE_PUBLISHABLE_KEY`, `TURNSTILE_SITE_KEY`, `DASH_API_URL`
3. `local.properties`

## Android

```sh
./gradlew :androidApp:installDebug
adb shell am start -n space.arwndoprtma.ibooth.dash/.MainActivity
```

## Windows

Requires Windows 10 version 1809 or newer, the .NET 10 SDK, and a JDK.

```powershell
windowsApp\build.ps1
```

The app is written to `windowsApp/publish/IDash.exe`. The script links `core` as `IDashCore.dll` and publishes a self-contained WinUI build. The session is encrypted with Windows DPAPI under `%LOCALAPPDATA%\iBoothDashData`. Launching with `IDASH_DATA_DIR` set keeps a test session out of that folder.

For Windows on ARM, pass `arm64`:

```powershell
windowsApp\build.ps1 release arm64
```

That build is written to `windowsApp/publish-arm64/IDash.exe`. Kotlin/Native cannot target Windows ARM64, so the app runs `core` in a child process on an ARM64 Java runtime bundled under `core/`. The runtime is trimmed from the JDK that runs the build when that JDK is ARM64. Otherwise the script uses `IDASH_ARM64_JDK` or downloads an ARM64 JDK into `core/build/jdk-arm64`.

The Turnstile check is embedded in the sign-in form, so Windows does not use the `/auth/desktop-verify` page.

The Compose desktop app remains available for development on any OS:

```sh
./gradlew :desktopApp:run
```

Its Windows installers are still built with `.\gradlew.bat :desktopApp:packageMsi` and `.\gradlew.bat :desktopApp:packageExe`. That Compose build signs in through the browser page `/auth/desktop-verify`, which returns the token over a one-time `127.0.0.1` callback.

### Shortcuts

| Keys | Action |
| --- | --- |
| Esc, Alt+Left | Back |
| F5, Ctrl+R | Refresh |
| Ctrl+S | Save template |
| Ctrl+Z / Ctrl+Y | Undo / redo |
| Ctrl+C, Ctrl+V, Ctrl+D | Copy, paste, duplicate |
| Ctrl+G, Ctrl+A | Group, select all |
| Arrows (Shift for 10 px) | Nudge |
| Delete | Delete selected layers |
| H / V | Pan / select tool |
| Mouse wheel, Shift+wheel, middle drag | Zoom and pan |
| Ctrl+= / Ctrl+- / Ctrl+0 | Zoom in, zoom out, fit |

## macOS

Requires an Apple silicon Mac, macOS 26 or newer, and Xcode 27 or newer.

```sh
macosApp/build.sh          # debug build
macosApp/build.sh run      # build and open
macosApp/build.sh release  # optimized build
```

The app is written to `macosApp/build/iBooth Dash.app`. The script links `core` as the `IDashCore` framework and forwards extra arguments to Gradle, e.g. `macosApp/build.sh debug -Pdash.apiUrl=http://localhost:3000`. It signs with the first Apple Development identity, or ad hoc when there is none. Set `CODESIGN_IDENTITY` to choose another. Distribution to other Macs needs a Developer ID signature and notarization.

The Turnstile check is embedded in the sign-in form, so macOS does not use the `/auth/desktop-verify` page. The session is stored in the login keychain. To open the sources in Xcode, build once and then open `macosApp/Package.swift`.

Because macOS has no WebP encoder, imported images and flattened frames are stored as PNG, or as JPEG for large opaque images. Transparent images over the size limit are downscaled.

| Keys | Action |
| --- | --- |
| Cmd+R / Cmd+[ | Refresh / back |
| Cmd+N | New template |
| Cmd+O | Upload frame |
| Cmd+S / Cmd+Shift+S | Save template / save and sync |
| Cmd+W | Leave the editor |
| Cmd+Z / Cmd+Shift+Z | Undo / redo |
| Cmd+C, Cmd+V, Cmd+D | Copy, paste, duplicate |
| Cmd+G / Cmd+Shift+G / Cmd+A | Group / ungroup / select all |
| Cmd+] / Cmd+[ | Bring forward / send backward |
| Arrows (Shift for 10 px) | Nudge |
| Delete, Esc, Return | Delete, deselect, edit text |
| H / V | Pan / select tool |
| Shift-click or Cmd-click | Add to selection |
| Hold Option while dragging | Disable snapping |
| Drag from a ruler | Add a guide (double-click it to remove) |
| Pinch or mouse wheel | Zoom |
| Cmd+= / Cmd+- / Cmd+0 | Zoom in, zoom out, fit |

## Tests

```sh
./gradlew :core:jvmTest :shared:desktopTest
(cd macosApp && swift test)   # after build.sh has linked the framework
```

`IDASH_TEST_SERVER=1 swift test` also decodes every screen's data from a local test backend. It signs in as `owner@studio.com` and pushes kiosk settings, so it only runs against a framework built for `localhost` or `127.0.0.1`. Launching the app with `IDASH_DATA_DIR=<folder>` keeps test sessions out of the keychain.

## Backend

- Reads go directly to Supabase under the existing row-level security policies.
- Changes go through the iBooth Dash API at `dash.apiUrl`, authenticated with the user's Supabase access token and the `X-Tenant-Id` header.

To test against a local dashboard server over adb:

```sh
adb reverse tcp:3000 tcp:3000
# set dash.apiUrl=http://localhost:3000 in local.properties
```
