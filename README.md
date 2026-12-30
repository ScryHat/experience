# Experience

A Minecraft mod (26.1 to 26.4, patches included) for **Fabric** and **NeoForge** that lets you change how much experience
players gain and what each level costs. It is built from one codebase with [Architectury](https://docs.architectury.dev/)
(build tooling only: players don't need Architectury API).

**Installing it changes nothing.** Until you change something, experience works like in the base game.

**Why:** the game takes payment in whole levels, and in the base game high levels are cheap enough that an experience farm can
stock up hundreds of them to spend over time. If each level costs much more than the last, saving up is a waste and spending
early is the better deal. Levels themselves still mean nothing more than they do in the base game.

Only the server needs the mod. For single-player, install it in your game. On Fabric it needs
[Fabric API](https://modrinth.com/mod/fabric-api).

## Commands
For operators. They are part of the game's own `/experience`, so `/xp scaling` works too. Changes count right away. Players keep
the level that they have, and how full their bar is.

| Command | What it does |
|---|---|
| `/experience scaling` | Shows the settings of this world |
| `/experience scaling gain <percent>` | How much of the base game's experience players gain. 100 is all of it, 50 is half |
| `/experience scaling mode <mode>` | Picks what levels cost: `vanilla`, `linear`, `compounding` or `soft_cap` |
| `/experience scaling set <value> <number>` | Changes a number of a mode, such as `/experience scaling set soft_cap.growth_percent 5` |
| `/experience scaling check [levels]` | Shows how much experience it takes to earn back spent levels, next to the base game. Without a number it is 3, the usual price of a top enchantment at an enchanting table. `max` means that levels cost the most they can |
| `/experience scaling mob <mob>` | Shows how much experience a mob gives, and how many you have to kill for your next level. See [Mobs](#mobs) |
| `/experience scaling reset` | Back to the base game, with all numbers at their starting values |

## Modes
Each keeps its own numbers, so switching back and forth loses nothing.

| Mode | What a level costs | Numbers |
|---|---|---|
| `vanilla` | What it does in the base game | `cost_percent` 100 |
| `linear` | A fixed amount more than the last | `first_level` 7, `added_per_level` 3 |
| `compounding` | A percentage more than the last, from the start | `first_level` 7, `growth_percent` 9 |
| `soft_cap` | The base game's up to `start_level`. After that, a percentage more than the last | `start_level` 30, `growth_percent` 10 |

`soft_cap` is the one to try first against hoarding: nothing changes up to level 30, which is all that an enchanting table asks for.
These are the points that it takes with the starting numbers:

| | `vanilla` | `linear` | `compounding` | `soft_cap` |
|---|---|---|---|---|
| Reach level 30 | 1,395 | 1,515 | 954 | 1,395 |
| Reach level 50 | 5,345 | 4,025 | 5,706 | 7,810 |
| Reach level 100 | 30,970 | 15,550 | 429,960 | 884,794 |
| Earn back 3 levels spent at 30 | 306 | 273 | 235 | 306 |
| Earn back 3 levels spent at 50 | 822 | 453 | 1,318 | 1,874 |
| Earn back 3 levels spent at 100 | 2,172 | 903 | 97,970 | 219,967 |
| **Level from a farm that makes 500 levels in the base game** | 500 | 833 | 110 | 101 |

`linear` makes saving up *easier* than in the base game, unless you raise `added_per_level`. With `added_per_level` 0, every level
costs the same. A level never costs less than 1 point or more than 10 million.

## What the gain counts for
Experience from orbs, whatever they come from, and from advancements. Not for the game's own `/experience add` and `set`, which
do exactly what they say. Mending repairs as much as in the base game. Fractions become a chance: at 50%, an orb of 1 point gives
a point half of the time.

Orbs that a player drops by dying count as well. In the base game they are worth 7 points for each level, but at most 100.

## Mobs
`/experience scaling mob zombie` shows what a zombie gives in the base game, what players get of it if the gain isn't 100%, and
how many kills your next level takes. If babies or bigger ones give a different amount, they have a line of their own. It works
for mobs of other mods too, unless they give their experience in a way of their own.

Not counted is what depends on the single mob: each piece of equipment that it spawned with is worth 1 to 3 points more, except
for animals and piglins. A mob only gives experience if a player hurt it shortly before it died.

## Settings
Each world has its settings in `scryhatexperience.json` in its folder. Edit it and run `/reload`, or use the commands. Comments
work, but a command that changes something writes the file anew without them.

```json
{
	"gain_percent": 100,
	"mode": "vanilla",
	"modes": {
		"vanilla": { "cost_percent": 100 },
		"linear": { "first_level": 7, "added_per_level": 3 },
		"compounding": { "first_level": 7, "growth_percent": 9 },
		"soft_cap": { "start_level": 30, "growth_percent": 10 }
	}
}
```

What you leave out has its starting value. If the file can't be read, experience stays as it was, and the log says why. Changing
something with a command then keeps a copy, as `scryhatexperience.json.broken`.

## Requirements
- JDK 25 (Eclipse Temurin)

## Layout
- `common/`: the mod itself. Plain Minecraft code only.
- `fabric/`: the Fabric entrypoint, `fabric.mod.json` and the tests (`src/gametest`, not in the release jar).
- `neoforge/`: the NeoForge entrypoint and `META-INF/neoforge.mods.toml`.
- `versions/`: a file for each Minecraft version the mod is released for.

The little code that differs between Minecraft versions is in `common/src/mc<version>`, named after the first version it is
for. Each file in `versions/` says which one it uses.

## Build & run
```
./gradlew build releaseJars          # release jars, staged in build/release/<MC version>:
                                     #   scryhatexperience_<MC version>_fabric_<version>.jar
                                     #   scryhatexperience_<MC version>_neoforge_<version>.jar
./gradlew :fabric:runClient          # launch Minecraft with the mod on Fabric
./gradlew :neoforge:runClient        # ... or on NeoForge
./gradlew :fabric:runGametest        # headless game tests
.github/neoforge_test.sh             # checks the settings on a NeoForge server
```

These use Minecraft 26.4. Add e.g. `-Pminecraft=26.2` to any of them for another version.

### Minecraft versions
Each major Minecraft version has a file in `versions/` with the versions of Minecraft, Fabric Loader, Fabric API and
NeoForge to build with. Its jars are built for the first release of that version and also run on its patches.
Add `-Pnewest_patch` to any run command to use the newest patch instead; CI tests both. When a new patch comes out,
update `minecraft_patches` and the `newest_*` versions in the file. Only if a patch breaks the mod does it need jars of its own.

To support another major version, add a file to `versions/`, and the version to the test matrix in
`.github/workflows/release.yml`.

## Releasing
1. Set `mod_version` in `gradle.properties` and add the version to `CHANGELOG.md`.
2. In the same pull request, add or change `release.json`, with a changelog in plain text:

   ```json
   {"version":"1.2.3","channel":"stable","changelog":"Fixes a crash when reopening a world."}
   ```

Once that is on `main` and the tests pass, CI publishes the jars as a release of this repository. The
[download site](https://mcmods.scryhat.com/) picks it up within about six hours. A published version is never replaced: use a new
version for fixes. More about it: [scryhat-mc-mods](https://github.com/ScryHat/scryhat-mc-mods#publishing-a-mod-release).
