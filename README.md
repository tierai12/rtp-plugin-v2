# BiomeRTP 1.1.1

BiomeRTP is a Paper plugin for Minecraft 1.21.11. It provides a GUI and commands for joining separate random-teleport queues for five biome destinations.

## Requirements

- Paper 1.21.11
- Java 21 JDK
- Internet access for the first build (Gradle and the Paper API dependency are downloaded)

Multiverse-Core is optional. BiomeRTP uses Bukkit's loaded-world API, so the destination worlds must already be loaded by Paper/Multiverse and their names must match `config.yml`.

## Build on Windows

1. Install a Java 21 JDK and make sure `java -version` reports version 21.
2. Extract this project folder.
3. Double-click `build.bat`, or open PowerShell in this folder and run:

   ```powershell
   .\build.ps1
   ```

The script uses an installed Gradle if one is available. Otherwise, it downloads Gradle 8.14.3 into your user `.gradle` directory. Gradle then downloads the Paper API dependency. The output JAR is:

`build\libs\BiomeRTP-1.1.1.jar`

The first build requires internet access. Subsequent builds can reuse the downloaded Gradle distribution and dependency cache.

## Build manually with Gradle

If Gradle 8.14.3 or newer is already installed and available on PATH:

```powershell
gradle clean build
```

## Install

1. Stop the server.
2. Copy `build/libs/BiomeRTP-1.1.1.jar` into the server's `plugins` folder.
3. Start the server once to generate `plugins/BiomeRTP/config.yml`.
4. Edit the five world names in `config.yml` so they exactly match the worlds loaded on your server.
5. Restart the server.

## Commands

- `/rtp` — open the destination GUI.
- `/rtp <mushroom|plains|desert|end|badlands>` — join that destination queue.
- `/rtpqueue <destination>` — join a destination queue.
- `/rtpqueue status` — show your current queue position.
- `/rtpqueue leave` — leave your current queue.
- `/rtp reload` — reload the configuration (requires `biomertp.admin`).

Permission nodes:

- `biomertp.use` — default: everyone.
- `biomertp.admin` — default: operators.

## Destination behavior

Each destination has its own queue. A player can only be in one BiomeRTP queue at a time. The plugin searches around the configured world's spawn, checks the requested biome, world border, floor and two blocks of player space, then teleports the player asynchronously to a candidate location. Players are removed from their queue when they disconnect.

The plugin does not create worlds. Create/load the destination worlds separately and set their exact names in `config.yml`.

## GitHub Actions

The included workflow builds the plugin with Java 21 and Gradle 8.14.3 and uploads the JAR as a workflow artifact.
