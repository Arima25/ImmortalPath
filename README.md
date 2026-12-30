# Cultivation: Immortal Path

A Minecraft mod about Eastern cultivation: begin as a mortal martial artist and walk the path to immortality.

## Requirements

| What | Version |
| --- | --- |
| Minecraft (Java Edition) | 1.21.1 |
| NeoForge | 21.1.269 (the version the mod is built against) |
| Java, only to build the jar | JDK 21 |

No other mods are required. [Epic Fight](https://www.curseforge.com/minecraft/mc-mods/epic-fight-mod) is optional;
of this mod's enemies, only sect disciples use it.

## Get the jar

There is no ready-made download yet, so build it from this repository. You need [Git](https://git-scm.com/downloads)
and a [JDK 21](https://adoptium.net/temurin/releases/?version=21). The first build downloads Minecraft and NeoForge,
so it needs an internet connection and takes a while.

Windows (PowerShell):

```powershell
git clone https://github.com/Arima25/ImmortalPath.git
cd ImmortalPath
.\gradlew.bat build
```

macOS and Linux:

```bash
git clone https://github.com/Arima25/ImmortalPath.git
cd ImmortalPath
./gradlew build
```

The mod is `build/libs/immortalpath-0.1.0.jar`.

## Install

1. Download the NeoForge 21.1.269 installer from [neoforged.net](https://neoforged.net/), run it and choose
   **Install client**.
2. Open the Minecraft Launcher, pick the NeoForge profile, start the game once and close it.
3. Open your game folder. On Windows, press `Win + R` and enter `%appdata%\.minecraft`. On macOS it is
   `~/Library/Application Support/minecraft`, on Linux `~/.minecraft`.
4. Put `immortalpath-0.1.0.jar` in the `mods` folder (create it if it is missing).
5. Start the NeoForge profile again. **Cultivation: Immortal Path** should be listed under **Mods**.

If you use CurseForge, Prism Launcher or another launcher, make a 1.21.1 NeoForge instance and add the jar to that
instance's `mods` folder.

Back up any world you care about before adding the mod to it.

## Dedicated server

Install the NeoForge 21.1.269 server with the same installer (**Install server**) and put the jar in the server's
`mods` folder. Every player needs the same jar. Multiplayer has not been tested yet.

## Basic controls

- **I**: character screen (stats, arts and key bindings)
- **X**: roll
- **Right-click**: parry
