<p align="center">
  <img src="app/ui/icon.svg" width="88" alt="Reze Client logo">
</p>

<h1 align="center">Reze Client</h1>

<p align="center">A free Minecraft: Java Edition launcher for Windows, with Fabric, a performance mod pack and its own in-game menu.</p>

---

## What it does

- **One-click play.** Installs Minecraft, Fabric and Java for you, then starts the game.
- **Fast by default.** Adds Sodium, Lithium, FerriteCore, ImmediatelyFast, Entity Culling, ModernFix and more from Modrinth, picks the right build for your Minecraft version, and starts Java with tuned G1 flags.
- **FPS modes.** Performance, Balanced or Quality, written into the game's video settings each launch.
- **Mods section.** See every mod you have, switch any off, remove the ones you added, and search Modrinth to install new mods (with the mods they need) without leaving the launcher.
- **Reze menu in game.** Press **Right Shift** for Reze's own menu: FPS, CPS, ping, keystrokes, armor, potions, coordinates, clock, memory and server on your HUD, plus Fullbright, Zoom, Toggle Sprint, No Hurt Shake, No Wobble and Steady FOV. Drag any HUD element where you want it with **Edit HUD**.
- **Microsoft sign-in with a code.** Reze shows a short code, you enter it at microsoft.com/link, and Reze finishes signing in. Your password never goes through the launcher. You can also play offline.
- **Updates built in.** Reze checks GitHub Releases when it opens and installs new versions for you (see [RELEASING.md](RELEASING.md)).
- **Five themes** (Fuse, Neon, Frost, Venom, Ash) shared by the launcher and the in-game menu.

## Download

Get **Reze-Client-Setup.exe** from [Releases](../../releases). It installs into your user folder (no admin rights needed), downloads Python 3.12, and adds Start menu and desktop shortcuts. Uninstall from Windows Settings, Apps.

Windows may warn you the first time because the installer isn't code-signed yet: choose **More info**, then **Run anyway**.

## Microsoft sign-in

Signing in with Microsoft needs an Azure app ID that Mojang has approved for the Minecraft API. If you build Reze yourself:

1. Register an app at [portal.azure.com](https://portal.azure.com) (App registrations, personal Microsoft accounts allowed).
2. Under **Authentication**, turn on **Allow public client flows**.
3. Ask for Minecraft API access at [aka.ms/mce-reviewappid](https://aka.ms/mce-reviewappid).
4. Put the Application (client) ID in Reze under **Settings, Microsoft sign-in app**.

## Project layout

| Folder | What's in it |
| --- | --- |
| `app/` | The launcher: Python backend (`reze/`) and the window's HTML, CSS and JS (`ui/`). |
| `mod/` | The Reze Fabric mod for Minecraft 1.21.11 (Right Shift menu and HUD). |
| `setup/` | The installer, in Go with a custom-drawn window (GDI+). |
| `stub/` | `Reze Client.exe`, which starts the launcher with the bundled Python. |
| `tools/` | Build scripts: icons, Windows resources, the full installer build. |

## Building

You need Linux or WSL with **Go 1.24+**, **JDK 21+**, **Python 3.11+** with Playwright (for rendering the icon), `zip`, `unzip` and `git`.

```sh
sh tools/build.sh
```

This builds the Reze mod, downloads the Windows Python packages, and writes `dist/Reze-Client-Setup.exe`. Pushing a `v*` tag does the same on GitHub Actions and publishes a release.

The mod is compiled without Gradle: `mod/build.sh` compiles against small stub classes and then remaps the bytecode to Fabric's intermediary names using the [yarn](https://github.com/FabricMC/yarn) mappings for 1.21.11 (cloned to `/tmp/yarn` by the build script).

## Credits

- Mods in the pack are downloaded from [Modrinth](https://modrinth.com) and belong to their authors.
- [minecraft-launcher-lib](https://codeberg.org/JakobDev/minecraft-launcher-lib) for installing and launching Minecraft.
- [Fabric](https://fabricmc.net) and the yarn mappings.
- [Inter](https://rsms.me/inter/) font by Rasmus Andersson (SIL Open Font License), used in the Right Shift menu.

Reze Client is not an official Minecraft product and is not approved by or associated with Mojang or Microsoft.

## License

[MIT](LICENSE)
