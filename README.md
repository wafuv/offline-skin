# Offline Skin

Offline Skin is a client-side Fabric mod for Minecraft Java Edition. Look up a skin by username, preview it on your character, or apply it to your Minecraft account.

## Supported versions

- Minecraft 1.21.4–1.21.11, including every stable patch in that range.
- Minecraft 26.1, 26.1.1, 26.1.2, 26.2, and 26.3.
- Minecraft 26.4-rc-1 has a separate release candidate build.

Download the JAR for your version from [GitHub Releases](https://github.com/wafuv/offline-skin/releases/latest).

## Installation

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) 0.20.1 or newer for your Minecraft version.
2. Put the matching Offline Skin JAR and [Fabric API](https://modrinth.com/mod/fabric-api) in your `mods` folder. Remove any older Offline Skin or PirateSkin JAR before installing.
3. Launch Minecraft with Fabric and join a world. Offline Skin will look up the skin for your in-game username.

Minecraft 1.21.x requires Java 21 or newer. Minecraft 26.x requires Java 25 or newer.

## Commands

| Command | What it does |
| --- | --- |
| `/offlineskin set <username>` | Previews a skin in your client and saves the username. |
| `/offlineskin publish <username>` | Applies the skin to your Minecraft account. Restart the game and rejoin the server to see the update. |
| `/offlineskin reset` | Switches back to looking up your own username. |

For example, run `/offlineskin publish Notch` while signed in to your Minecraft Java account. Other players can see your new skin on servers that use Minecraft profile skins. Press `F5` to see your character in third person.

The original `/pirateskin` command is also available as an alias.

## Languages

Offline Skin follows your Minecraft language setting. It includes English (US and UK), Russian, Ukrainian, German, French, Spanish (Spain and Mexico), Polish, and Brazilian Portuguese. Other language settings fall back to English.

## Build from source

With JDK 25, run the Gradle wrapper from PowerShell with the Minecraft version you want to target.

```powershell
.\gradlew.bat build '-PminecraftVersion=1.21.4'
.\gradlew.bat build '-PminecraftVersion=26.1.2'
```

The JAR goes to `build/libs`. For Minecraft 1.21.x, use the JAR without the `-dev` suffix.
