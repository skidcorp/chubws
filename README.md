# chubws

BedWars quality-of-life mod for **PikaNetwork**, Minecraft 1.8.9 (Ornithe). Its features stay off on every other server.

chubws is a fork of [HyBedWars](https://github.com/TomekoYT/HyBedWars) by Tomeko, rebuilt for PikaNetwork.

## Installation

You need:

- Minecraft 1.8.9 with [Ornithe](https://ornithemc.net) (Fabric Loader 0.20.1 or newer), or a 1.8.9 Ornithe instance in [OneClient](https://github.com/Polyfrost/OneClient)
- Java 25 or newer to run the game
- [Ornithe Standard Libraries (OSL)](https://modrinth.com/mod/osl) 0.22.2 or newer
- [OneConfig](https://modrinth.com/mod/oneconfig) 1.9.0 or newer, with the dependencies listed on its page

Download `chubws-<version>-1.8.9_ornithe.jar` from this repository's Releases page and put it in the instance's `mods` folder together with OSL and OneConfig.

## Configuration

Run `/chubws` in game, or open chubws from OneConfig or Mod Menu. The HUDs are added, moved and configured through **Edit HUD** in the top left corner of the OneConfig screen.

## Features

| Feature | What it does | Where to configure it |
| --- | --- | --- |
| Middle-click shop | Buys what you click without picking it up onto the cursor; never buys on its own | Resources |
| Resource display | Iron, gold, diamonds and emeralds in your inventory and Ender Chest | HUD |
| Upgrades & traps | Team upgrades and traps bought this game | HUD |
| Teammate HUD | Teammates' health and who is dead; `?` when the health is unknown | HUD |
| Teammate death sound | Plays the sound you choose when a teammate dies | Teammates |
| Block notifier | Plays the sound you choose when your blocks run low, and again when the last one is gone | Location |
| Height limit, map and mode | One text HUD each | HUD |
| Mining Fatigue notification | Notifies you when you get Mining Fatigue | Potion Effects |
| Height overlay | Darkens blocks at the build limit | Restylers |
| Colored beds | Beds in their team's color | Restylers |
| Bed status HUD | Every team, and whether its bed still stands (✔), is gone (✘) or the team is out | HUD |
| Bed labels | The team's name floating above its bed | Restylers |
| Hardcore hearts | Hardcore hearts once your bed is gone | Restylers |
| Hide armor | Hides leather armor | Restylers |

## Known limitations

PikaNetwork has no public mod API, so chubws reads what the server sends to every client. What is detected, how, and what could not be confirmed is in [docs/PIKA_PROTOCOL.md](docs/PIKA_PROTOCOL.md).

- The server doesn't publish the build limit. Set **Build Limit Y** under Restylers to use the height overlay and the Height Limit HUD.
- A teammate's health is only known while the server sends it, otherwise the HUD shows `?`.
- Ender Chest amounts are from the last time you opened the chest.
- Whether the shop accepts a middle click as a purchase is not confirmed. If clicks stop buying, turn off **Use Middle Click in Shop**.
- Bed colors are worked out from the shopkeepers, wool and players near each bed. A bed that can't be told apart keeps the vanilla look.
- Upgrades bought before you joined or rejoined a match are not known.

## Building

With JDK 25 installed:

```sh
./gradlew build
```

This also runs the tests. The mod is written to `build/libs/chubws-<version>-1.8.9_ornithe.jar`; the `-sources` JAR next to it is not a mod. The first build takes several minutes because it sets up Minecraft. Override the version with `-Pmod_version=1.2.3`.

## Releasing

Push a version tag. GitHub Actions builds the JAR with that version and attaches it to a new GitHub Release:

```sh
git tag v1.2.3
git push origin v1.2.3
```

## Credits

chubws is built on [HyBedWars](https://github.com/TomekoYT/HyBedWars) by [Tomeko](https://github.com/TomekoYT) and its contributors:

- [Wyvest](https://github.com/Wyvest) - Block Notifier, Colored Beds, Mining Fatigue Notifier, Config descriptions improvements
- [ooTruffle](https://github.com/ooTruffle) - Height Limit, Map Name, Game Mode and Upgrades HUDs
- [ArtixBTW](https://github.com/ArtixBTW) - HUD improvements, Config improvements, Hide Armor
- [raconmeow](https://github.com/raconmeow) - Middle Click in Shop improvements
- [Sammi Deftu](https://github.com/Deftu) - OneConfig 1.9.0 migration
- [Luna](https://github.com/lunaynx) - OneConfig mod toggle support
- [kimoVoid](https://github.com/kimoVoid) - Session Tracker HUD

## License

[GPL-3.0](LICENSE), the same as HyBedWars.
