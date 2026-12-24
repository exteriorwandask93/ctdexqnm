# Furrynix Client

[Fabric client mod](https://github.com/exteriorwandask93/ctdexqnm) for Minecraft 1.21.11 by Furrynix. Requires Java 21, Fabric Loader 0.19.3 or newer and Fabric API.

Use **Furrynix Menu** on the title screen or press **G** in game. Turn off **Interface → Furrynix main menu** to return to the vanilla title screen; the top-right controls still open settings and updates. Choose **All**, **Visuals**, **HUD** or **Interface** with Ctrl+1–4. Ctrl+K focuses search, Ctrl+B collapses the sidebar and the star switches between favorites and the previous tab.

- Customize the animated sky, time, weather, fog, lighting, hand and weapon brightness, jump circles, world particles and weapon outlines. Active Iris shader packs take precedence where they control rendering.
- **Visuals → Motion Blur** blends recent world frames without blurring the HUD or chat. It starts off; adjust the strength or assign a toggle key from the card.
- Pick an animated sky, a solid color or a local photo. Put PNG or JPEG images in `config/furrynixclient/skyboxes/` and click **Refresh**. Use **360° panorama** for equirectangular images.
- Position the watermark, Keystrokes and music overlay in the HUD editor. Click or drag the Windows media progress bar in chat or the menu to seek when the player supports it.
- Right-click a module key chip to clear it, or click it and press Backspace or Delete. Esc cancels assignment.
- On Windows, **Interface → Display** offers borderless fullscreen and a separate temporary resolution/refresh-rate switch. Both are off by default. Pick **Desktop Default** to keep the desktop mode.
- **HUD → TikTok** opens a dedicated Edge app in windowed or borderless mode. Use **Focus / Login** or the interaction key to control it. Drag the frame edges or corners in **Move & Resize TikTok**. **Restart Window** keeps your login; confirming **Log Out (Reset Account)** removes only its local profile in `config/furrynixclient/tiktok-profile/`.
- Switch Russian/English, fonts, themes, accents, transparency and motion. Client preferences live in `config/furrynixclient/ui.json`.

## Install or upgrade

The title screen checks for updates without joining a world. On a standard installation, select **Download**, then **Install & Quit**. The installer waits for Minecraft to close before replacing the release. Relaunch Minecraft after installation.

For custom storage paths, nonstandard installs or the in-game download button, the signed link opens in your browser. Close Minecraft, then run the downloaded release with the path to your instance's existing mods directory:

```sh
java -jar furrynix-client-1.3.0-release-obf.jar "/path/to/instance/mods"
```

The installer disables previous official releases (including legacy 0.1.x builds) by appending `.disabled` before activating the download. If installing by hand instead, move any previous build out of `mods` first. Do not load two releases together.

On first launch the client copies UI settings, saved client profiles and access files from the legacy config directory if the new directory does not exist. The original files are not deleted. Existing device bindings and signed sessions remain valid with the same server and keys.

## Build

```sh
./gradlew --no-daemon clean test build obfuscateRelease
deno test supabase/functions/_shared/
```

The release is `build/libs/furrynix-client-1.3.0-release-obf.jar`. A local build without `ACCESS_ED25519_PUBLIC_KEY` can be verified but cannot grant access. See [access and release setup](SUPABASE_SETUP.md) for signing, private distribution and update rollout.
