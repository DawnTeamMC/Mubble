# 🏃 Mubble: Platformer Movement

An optional movement layer for Mubble, in the spirit of 3D platformers: chained jumps, backflips, long jumps, ground pounds, dives, rolls, wall jumps, ledge grabs and spins, with an orbit camera. It keeps vanilla's hitboxes, collisions and server rules, and a player nothing gives it to plays vanilla.

- Mod id `mubble_platformer`, nested in the Mubble jar. Its content keeps the `mubble` namespace.
- Depends on Mubble's core. Optional: [Controlify](https://modrinth.com/mod/controlify) for controller bindings, its button guide and rumble; [Mod Menu](https://modrinth.com/mod/modmenu) for the settings screen.

## Documentation

The wiki pages in [`docs/platformer_movement`](../docs/platformer_movement), published on the [Modded Minecraft Wiki](https://moddedmc.wiki), are for players and pack makers alike: the moves, the controls and the camera, then giving the layer to players, commands, profiles, tags, animations and sounds.

## How it works

- **Moves are code, numbers are data.** Each move (`move/`) is a state of one simulation (`sim/`), shared by the client and the server. Profiles, a dynamic registry, give every move its numbers.
- **Client prediction, server validation.** The client steps the simulation every tick and sends each step with its input. The server (`server/PlatformerValidator`) replays it from the reported start, checks the result, and sends back or corrects what the input cannot explain.
- **Who gets what.** Sources, from items or commands, and unlocks decide, per player, the profile and which moves are available (`access/`).
- **Client side** (`src/client`): input sampled every frame, the orbit camera, its silhouette and its aim over the shoulder, JSON keyframe animations played with vanilla's animation system, sounds and particles, the settings, and the Controlify integration (`compat/controlify`).

From another module, such as a power-up:

- `PlatformerSources.add` and `remove` give and take a source: a profile and moves, with a priority and an expiry.
- `PlatformerUnlocks.unlock` and `lock` change the moves a player owns.
- The `mubble:platformer_movement` item component gives the layer from an item.
- `PoundableBlock` (core) is how a block reacts to a ground pound landing on it.
- `LocalPlatformerDriver.INPUT_OVERRIDE` and `AFTER_STEP`, on the client, feed the steps of the local player and see what they did.

## Working on it

| Task | Command |
|---|---|
| Play in a dev client | `./gradlew :mubble-testmod:runClient` (add `-Pcontrolify` and `-Pmodmenu` to load those mods) |
| Regenerate data (profiles, tags, translations, guide rules) | `./gradlew :mubble-platformer:runDatagen` |
| Unit tests | `./gradlew :mubble-test:test` |
| Game tests | `./gradlew :mubble-test:runGameTest`, or a subset with `-PgameTestFilter='mubble-gametest:platformer*'` |

The tests of the module live in `mubble-test`, under `platformer` packages. Generated files in `src/generated` are not committed: run the datagen after changing what it generates.
