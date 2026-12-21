# Furrynix Client

[Fabric client mod](https://github.com/Webbripruner/furrynix-client) for Minecraft 1.21.11 by Furrynix. Requires Java 21, Fabric Loader 0.19.3 or newer and Fabric API.

Press **G** to open the menu. Choose **All**, **Visuals**, **HUD** or **Interface** with Ctrl+1–4. Ctrl+K focuses search, Ctrl+B collapses the sidebar and the star switches between favorites and the previous tab.

- Customize the animated sky, time, weather, fog, lighting, hand and weapon brightness, jump circles, world particles and weapon outlines. Active Iris shader packs take precedence where they control rendering.
- Position the watermark and music overlay in the HUD editor. Windows media controls use the system media session.
- Switch Russian/English, fonts, themes, accents, transparency and motion. Client preferences live in `config/furrynixclient/ui.json`.

## Install or upgrade

Get the release from your operator or use **Download** in the client. The signed link opens in your browser. Close Minecraft, then run the downloaded release with the path to your instance's existing mods directory:

```sh
java -jar furrynix-client-1.0.0-release-obf.jar "/path/to/instance/mods"
```

The installer disables previous official releases (including legacy 0.1.x builds) by appending `.disabled` before activating the download. If installing by hand instead, move any previous build out of `mods` first. Do not load two releases together.

On first launch the client copies UI settings, saved client profiles and access files from the legacy config directory if the new directory does not exist. The original files are not deleted. Existing device bindings and signed sessions remain valid with the same server and keys.

## Build

```sh
./gradlew --no-daemon clean test build obfuscateRelease
deno test supabase/functions/_shared/
```

The release is `build/libs/furrynix-client-1.0.0-release-obf.jar`. A local build without `ACCESS_ED25519_PUBLIC_KEY` can be verified but cannot grant access. See [access and release setup](SUPABASE_SETUP.md) for signing, private distribution and update rollout.
