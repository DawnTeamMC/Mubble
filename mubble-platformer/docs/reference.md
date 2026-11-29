# Platformer movement: technical reference

How the platformer movement layer is given to players, the data it reads and the tools it comes with, for pack makers and developers. How it plays is documented for players on the wiki, in [`docs/platformer_movement`](../../docs/platformer_movement).

When nothing gives a player the layer, nothing changes for them: vanilla movement, vanilla jump, vanilla camera, vanilla animations.

The layer is a module of its own, `mubble-platformer` (mod id `mubble_platformer`), built on top of the core. Its content keeps the `mubble` namespace, so ids, commands and data read the same as the rest of Mubble.

## How a player gets it

Movement is **resolved per player** from three things:

- **Sources** — `{source_id, profile?, moves, priority, expiry?}`, stored on the player (`mubble:platformer_sources` attachment, kept on death) or given by worn items. A command, a minigame or a datapack adds and removes them.
- **Unlocks** — the moves a player owns (`mubble:platformer_unlocks` attachment, kept on death), given by `/platformer unlock`, by the `mubble:platformer_move` quest reward, or by code (`PlatformerUnlocks.unlock`).
- **The profile** — the numbers the moves run with, chosen by the source with the highest priority that names one (ties go to the source id sorting last).

For each move, the modes of every source that names it combine as **deny > force > enable**:

| Mode | Effect |
|---|---|
| `deny` | The move is never available, whoever else allows it. Items cannot deny. |
| `force` | The move is available, owned or not. |
| `enable` | The move is available if the player owns it. |
| *(nothing)* | The move is not available. |

The layer is **on** when a profile is chosen *and* at least one move is available. An item enabling every move does nothing for a player who owns none. Walking, falling and landing are not moves of their own and are always there once the layer is on. Parts of a move follow it: owning `ground_pound` also gives `ground_pound_land`, `ledge_grab` gives `ledge_climb`, `dive` gives `rollout`.

`#mubble:speed` moves need food when the profile says so (`costs.hunger_gates_speed_moves`): at 6 food or less, as for sprinting, they are unavailable.

### Suspension

The layer steps aside, and vanilla takes over, while the player is dead, sleeping, riding, a spectator, gliding with an elytra, flying, or in lava, and while changing dimension. It picks up again on the next tick it can. Water and climbing are not among these: the layer swims and climbs, see [Swimming](#swimming) and [Climbing](#climbing).

### The item component

`mubble:platformer_movement` gives the layer while the item is in one of its slots:

```json
"mubble:platformer_movement": {
  "profile": "mubble:overworld",
  "slots": "feet",
  "moves": { "#mubble:all": "enable" }
}
```

`moves` keys are moves (`mubble:dive`) or tags (`#mubble:aerial`); values are `enable` or `force`. Each item is a source with id `<item namespace>:equipment/<slot>/<item path>` and priority 0.

## Profiles

Profiles are a dynamic registry, `mubble:platformer_profile`, read from `data/<namespace>/mubble/platformer_profile/<name>.json` and synced to clients when they join. Two ship:

| Profile | Use | Differences |
|---|---|---|
| `mubble:overworld` | Survival | run 0.34 b/t, jumps at 0.9×, safety ceiling 2 b/t, full interaction, costs food, fall damage with 3 extra safe blocks |
| `mubble:trial` | Minigames, parkour | run 0.40 b/t, full jumps, safety ceiling 4 b/t, combat only, free, no fall damage |

A data pack reload (`/reload`) re-reads every profile file and sends the new values to every client: players keep moving with the new numbers without rejoining.

```jsonc
{
  "physics": {
    "ground": { "walk_speed": 0.216, "run_speed": 0.34, "accel_ticks": 8, "decel_ticks": 4, "turn_speed": 25,
                "over_cap_drag": 0.9, "analog_run_threshold": 0.6, "stick_deadzone": 0.1, "min_grip": 0.05 },
    "air": { "drag": 0.99, "control": 1.0, "accel_ticks": 12, "turn_speed": 12, "brake": 0.03 },
    "gravity": { "base_gravity": 0.09, "fall_multiplier": 1.6, "apex_hang_multiplier": 0.5, "apex_hang_threshold": 0.08,
                 "release_cut": 0.5, "terminal_velocity": 3.92, "jump_height_multiplier": 0.9 },
    "slope": { "window_ticks": 4, "snap_down": 1.0 },
    "bounce": { "height": 4, "ticks_to_apex": 10, "ground_pound_height": 7, "min_fall_speed": 0.2 },
    "safety_ceiling": 2.0
  },
  "grace": { "coyote_ticks": 3, "jump_buffer_ms": 150, "action_buffer_ms": 150, "chain_window_ticks": 4,
             "ledge_magnetism": 0.3, "ledge_facing_dot": 0.5, "ledge_regrab_ticks": 8, "corner_correction": 0.35,
             "wall_jump_leniency_ticks": 4, "landing_lag_ticks": 1 },
  "interaction": "full",                    // full | combat_only | none
  "costs": { "exhaustion": true, "hunger_gates_speed_moves": true },
  "fall_damage": { "multiplier": 1.0, "safe_distance_bonus": 3.0 },
  "camera": { "distance_scale": 1.0, "fov_kick_scale": 1.0 },          // optional, hints for clients
  "validation": { "position_tolerance": 0.1, "displacement_tolerance": 0.05, "impulse_window_ticks": 40,
                  "free_impulse": 0.15, "impulse_margin": 0.3,
                  "free_impulse_budget": 0.45, "free_impulse_recovery": 0.02 },   // optional, and so are the last two fields
  "moves": {
    "mubble:jump": {
      "exhaustion": 0.05,                   // food exhaustion each time the move starts
      "hands_busy": false,                  // optional, overrides the move's default
      "animation": "mubble:jump",           // optional, defaults to the id of the move
      "cues": { "start": { "sound": "mubble:platformer.jump", "volume": 0.35, "pitch": 1.6,
                           "particle": { "type": "minecraft:poof" }, "surface": true, "count": 5 } },
      "params": { "height": 2.2, "ticks_to_apex": 7, "variable": 1, "air_control": 1, "cancel_window_ticks": 3 }
    }
  }
}
```

Speeds are in blocks per tick, durations in ticks unless the name says `_ms`, heights in blocks. A move missing from `moves` is not supported by the profile, whatever the sources say. A parameter a move does not have, or out of its range, fails the profile instead of being ignored. Parameters left out take the defaults below.

**Physics.** Ground speed moves toward the stick target in `accel_ticks` (and stops in `decel_ticks`); speed above the run speed is kept and only eased off by `over_cap_drag` per tick, so a launch, a roll boost or a slope carries. Air keeps momentum (`drag` per tick); the stick only steers it above the run speed. Jumps are authored as a **height** and **ticks to apex**: gravity and launch speed follow from them (`g = 2h/t²`, `v₀ = 2h/t`, integrated with the trapezoidal rule so the apex lands on the height exactly). Letting go of jump early cuts the rise (`release_cut`), gravity eases near the apex while jump is held (`apex_hang_*`), and is `fall_multiplier` times stronger on the way down. Rolling or sliding down a slope (`slope.window_ticks` of history) gains speed; `snap_down` keeps the player glued to stairs going down.

**Grace.** Coyote time, a jump/action input buffer counted in milliseconds from the frame the key went down (not the tick), the window to chain a jump into the next, ledge magnetism, head-bonk corner correction, and wall jump leniency.

**Effects and vanilla attributes.** The physics read vanilla's effects and attributes through vanilla's own getters (`PlatformerTuning`), so that what any mod does with them bends the platformer moves as it bends vanilla movement. The profile has no numbers of its own for them:

- Take-off speeds scale with `minecraft:jump_strength` plus Jump Boost (`getJumpBoostPower`), over the default jump strength, and heights with the square of that: Jump Boost I jumps 53% higher, as in vanilla. The jump factor of blocks (honey) applies on top, from the block underfoot.
- Every gravity of the profile, and `terminal_velocity`, is written against the default `minecraft:gravity` (0.08) and scales with the gravity the player has, as `LivingEntity.getEffectiveGravity` has it: Slow Falling brings it down to 0.01 at most on the way down, an eighth, which lands the fall on vanilla's 0.49 b/t. Levitation lifts at vanilla's 0.05 b/t per level, reached at vanilla's pace.
- Speed and Slowness, and any other modifier of `minecraft:movement_speed` but sprinting's, scale the walk and run speeds. Blindness rules out the `#mubble:speed` moves, as it rules out sprinting.
- `minecraft:air_drag_modifier` bends `air.drag` and the vertical drag of climbing as it bends vanilla's drags; `minecraft:friction_modifier` bends the friction of blocks.
- Friction, speed and jump factors come from the block the feet rest on, found as vanilla finds it: the edge of a block of ice still slides with the center over air. `minecraft:movement_efficiency` (Soul Speed) brings the speed factor back towards 1.
- Swimming and climbing run on vanilla's constants (`LivingEntity.WATER_DRAG` and the others); `minecraft:water_movement_efficiency` (Depth Strider) and Dolphin's Grace work as in `travelInWater`. A player who can walk on powder snow climbs out of it, as in vanilla.

**Fall damage.** While the profile is active, suspended or not, `fall_damage.safe_distance_bonus` is added to `minecraft:safe_fall_distance` and `fall_damage.multiplier` scales `minecraft:fall_damage_multiplier`, through the same transient modifier as the [attributes](#attributes) of the layer. Vanilla hurts a falling player as usual, reading them, so that the fall distance, the statistics and what the landing does to the block underneath stay vanilla's. A ground pound landing, a dive and a roll out of a landing negate the fall whatever these say (`PlatformerState.negateFallDamage`): the step resets the fall distance, as vanilla does on a ladder or in water, right before the move that lands. On the server, that is the validated step, ahead of the vanilla move packet that follows it.

**Cues** (sound, particles and rumble) are data: per move, `start`, `tick`, `land` and `boost` cues with `sound`, `volume`, `pitch`, `particle`, `surface` (particles of the block underfoot), `shape` (`burst`, `ring`, `trail`), `count`, `count_per_speed`, `spread`, `speed`, `interval` (ticks, for `tick` cues), and `rumble`: `{"strong": 0–1, "weak": 0–1, "ticks": n, "scale_with_speed": bool}`, the two motors of the controller, felt only by the player making the move, only on a controller (through Controlify). Other players' clients play the sounds and particles too. The shipped moves rumble lightly: a tap for jumps, a thud for impacts. Their sounds are the `mubble:platformer.*` sound events, which have no files yet: until they do, they stand for vanilla's `intentionally_empty`, and a resource pack can give them some.

## Moves

All are in the `mubble` namespace, registered by code (`mubble:platformer_move` registry), and tuned by profiles.

How each move is performed is on the wiki's *Moves* page. **Action** is attack and use: a press goes to the moves while crouch is held and while the move keeps the hands busy, to the hands otherwise, and a press given to the moves is kept from the hands until the button is let go (`PlatformerHands`).

### Swimming, climbing and blocks

`mubble:swim` and `mubble:climb` are not moves of their own, like walking and falling: deep enough water and `#minecraft:climbable` take the player over, and their numbers are tuned like any other move's. `mubble:swim_dash` comes with `mubble:dive`. Lava stays vanilla's.

A ground pound landing calls `PoundableBlock.onPounded` (core) on every block under the player, on the server; the hittable blocks of Super Mario implement it as a hit from above, so that what they hold comes out of their top. Jumping into a block from below is vanilla's: the server moves the player up into it as the client did.

### Tags

| Tag | Moves |
|---|---|
| `#mubble:all` | every move |
| `#mubble:aerial` | jump, double/triple jump, ground pound, ground pound jump, wall jump, roll jump, long jump, backflip, side somersault, dive, spin |
| `#mubble:wall` | wall slide, wall jump |
| `#mubble:ledge` | ledge grab, vault |
| `#mubble:speed` | run, roll, roll jump, long jump, dive, slide |
| `#mubble:ground` | run, skid, crouch, roll, slide, vault |

Parts of a move are not tagged: ground pound landing, ledge climb, rollout and swim dash follow the move they belong to.

### Parameters

| Move | Tags | Parameters (trial / overworld) |
|---|---|---|
| `mubble:backflip` | `#mubble:all` `#mubble:aerial` | `air_control` 0.5, `back_speed` 0.08, `cancel_window_ticks` 3, `height` 5.2, `max_speed` 0.3, `ticks_to_apex` 12, `variable` 0 |
| `mubble:climb` | — | `climb_speed` 0.2, `side_accel` 0.05, `speed_cap` 0.15, `turn_speed` 20 |
| `mubble:crouch` | `#mubble:all` `#mubble:ground` | `slide_ticks` 12 |
| `mubble:dive` | `#mubble:all` `#mubble:aerial` `#mubble:speed` | `air_control` 0.3, `lift` 0.25, `speed` 0.5 |
| `mubble:double_jump` | `#mubble:all` `#mubble:aerial` | `air_control` 1, `cancel_window_ticks` 3, `height` 3.2, `min_speed` 0.2, `ticks_to_apex` 8, `variable` 1 |
| `mubble:fall` | — | — |
| `mubble:ground_pound` | `#mubble:all` `#mubble:aerial` | `drop_speed` 1.2, `hang_ticks` 6, `min_height` 1, `water_drop` 0.35 |
| `mubble:ground_pound_jump` | `#mubble:all` `#mubble:aerial` | `air_control` 1, `cancel_window_ticks` 3, `height` 5, `ticks_to_apex` 11, `variable` 0 |
| `mubble:ground_pound_land` | — | `jump_window_ticks` 5, `roll_speed` 0.8, `roll_window_ticks` 6, `ticks` 8 |
| `mubble:jump` | `#mubble:all` `#mubble:aerial` | `air_control` 1, `cancel_window_ticks` 3, `height` 2.2, `ticks_to_apex` 7, `variable` 1 |
| `mubble:land` | — | — |
| `mubble:ledge_climb` | — | `forward` 0.7, `ticks` 8 |
| `mubble:ledge_grab` | `#mubble:all` `#mubble:ledge` | `grab_band` 0.6, `hang_depth` 0.3, `min_height` 1, `shimmy_speed` 0.1 |
| `mubble:long_jump` | `#mubble:all` `#mubble:aerial` `#mubble:speed` | `air_control` 0.6, `cancel_window_ticks` 3, `height` 1.6, `min_speed` 0.5, `speed` 0.55, `ticks_to_apex` 7, `variable` 0 |
| `mubble:roll` | `#mubble:all` `#mubble:speed` `#mubble:ground` | `boost` 0.1, `boost_cooldown_ticks` 4, `climb_height` 1, `decel` 0.004, `max_boosts` 3, `min_speed` 0.15, `slope_gain` 0.12, `speed` 0.6, `turn_speed` 8 |
| `mubble:roll_jump` | `#mubble:all` `#mubble:aerial` `#mubble:speed` | `air_control` 0.6, `cancel_window_ticks` 3, `height` 1.4, `ticks_to_apex` 6, `variable` 1 |
| `mubble:rollout` | — | `decel` 0.03, `ticks` 10 |
| `mubble:run` | `#mubble:all` `#mubble:speed` `#mubble:ground` | `exhaustion_per_block` 0 / 0.08, `slope_gain` 0.02 |
| `mubble:side_somersault` | `#mubble:all` `#mubble:aerial` | `air_control` 0.6, `cancel_window_ticks` 3, `height` 4.6, `side_speed` 0.15, `ticks_to_apex` 11, `variable` 0 |
| `mubble:skid` | `#mubble:all` `#mubble:ground` | `brake` 0.3, `exit_speed` 0.1, `min_speed` 0.6, `reverse_dot` -0.5, `ticks` 6 |
| `mubble:slide` | `#mubble:all` `#mubble:speed` `#mubble:ground` | `exit_speed` 0.15, `flat_decel` 0.02, `gain` 0.08, `min_slope` 0.25, `min_speed` 0.6, `slope_gain` 0.12, `turn_speed` 6 |
| `mubble:spin` | `#mubble:all` `#mubble:aerial` | `air_control` 1, `cancel_window_ticks` 3, `fall_speed` 0.08, `jump_height` 3, `jump_ticks` 9, `lift_height` 0.6, `lift_ticks` 4, `ticks` 14 |
| `mubble:swim` | — | `accel` 0.02, `drag` 0.8, `rise` 0.04, `sink` 0.04, `sprint_drag` 0.9, `stroke` 0.2, `surface_depth` 1.4, `turn_speed` 15 |
| `mubble:swim_dash` | — | `drag` 0.92, `speed` 0.45, `ticks` 12, `turn_speed` 4 |
| `mubble:triple_jump` | `#mubble:all` `#mubble:aerial` | `air_control` 1, `cancel_window_ticks` 3, `height` 4.6, `min_speed` 0.7, `ticks_to_apex` 10, `variable` 0 |
| `mubble:vault` | `#mubble:all` `#mubble:ledge` `#mubble:ground` | `max_height` 1, `min_speed` 0.5, `reach` 0.1, `stick_dot` 0.5, `ticks` 4 |
| `mubble:walk` | — | — |
| `mubble:wall_jump` | `#mubble:all` `#mubble:aerial` `#mubble:wall` | `air_control` 1, `cancel_window_ticks` 3, `height` 2.2, `lock_ticks` 6, `push` 0.35, `ticks_to_apex` 7, `variable` 1 |
| `mubble:wall_slide` | `#mubble:all` `#mubble:wall` | `max_fall_speed` 0.15, `min_height` 1, `reach` 0.1, `stick_dot` 0.4 |

| Parameter | Meaning |
|---|---|
| `accel` | Speed the stick adds every tick, as vanilla's. |
| `air_control` | Scale of the air control during the dive. |
| `back_speed` | Speed of the backward drift. |
| `boost` | Speed a boost adds; the value the profile gives `mubble:platformer_roll_boost`, which is what the roll reads. |
| `boost_cooldown_ticks` | Ticks between two boosts. |
| `brake` | Share of its speed the skid loses every tick. |
| `cancel_window_ticks` | Ticks an airborne move lasts before the aerial follow-ups may cut it short. |
| `climb_height` | The highest step a roll gets onto without stopping, in blocks: a roll goes up a hill of full blocks. |
| `climb_speed` | Upward speed climbing gives, as vanilla's. |
| `decel` | Speed lost every tick on flat ground. |
| `drag` | Share of its speed the dash keeps every tick. |
| `drop_speed` | Speed of the drop; the value the profile gives `mubble:platformer_ground_pound_speed`, which is what the drop reads. |
| `exhaustion_per_block` | Food exhaustion per block travelled, when the profile charges for its moves. |
| `exit_speed` | Speed below which the slide stops. |
| `fall_speed` | The fastest fall while spinning. |
| `flat_decel` | Speed lost every tick on flat ground. |
| `forward` | How far past the edge the pull-up ends, in blocks. |
| `gain` | Speed gained every tick for every unit of slope. |
| `grab_band` | How far below the hanging height an edge still gets caught. |
| `hang_depth` | How far below the edge the top of the hitbox hangs. |
| `hang_ticks` | How long the player hangs before dropping. |
| `jump_height` | Height of the spinning jump. |
| `jump_ticks` | Ticks the spinning jump takes to reach that height. |
| `jump_window_ticks` | Ticks after the impact during which a jump is a ground pound jump. |
| `lift` | Upward speed the lunge starts with. |
| `lift_height` | Height of the lift of a spin started in the air. |
| `lift_ticks` | Ticks the lift takes to reach that height. |
| `lock_ticks` | Ticks during which the stick cannot steer back, so that the kick is not undone right away. |
| `max_boosts` | How many boosts a roll can take. |
| `max_fall_speed` | The fastest slide down the wall; the value the profile gives `mubble:platformer_wall_slide_speed`, which is what the slide reads. |
| `max_height` | The highest obstacle vaulted over, in blocks. |
| `max_speed` | Share of the run speed above which crouching and jumping is a long jump rather than a backflip. |
| `min_height` | How high above the ground the player has to be. |
| `min_slope` | The gentlest descent a slide starts on, as height lost per block travelled. |
| `min_speed` | Share of the run speed the player needs to move at. A vault also takes a stick pushed for that speed, from a player the obstacle has stopped. |
| `push` | Speed the kick pushes the player away from the wall at. |
| `reach` | How far the wall may be from the player. For a vault, how far the obstacle may be from a player pushing towards it without the speed to reach it this tick. |
| `reverse_dot` | How opposed the stick has to be to the velocity, as the cosine of the angle between them. |
| `rise` | Upward speed added every tick jump is held, as vanilla's. |
| `roll_speed` | Speed a roll out of the impact starts at. |
| `roll_window_ticks` | Ticks after the impact during which crouch and action roll out of it, faster than a roll from standing. |
| `shimmy_speed` | Speed of the shimmy along the edge. |
| `side_accel` | Speed the stick adds or takes away every tick, sideways. |
| `side_speed` | Speed the somersault carries the player towards the new direction. |
| `sink` | Downward speed added every tick crouch is held, as vanilla's. |
| `slide_ticks` | Ticks a crouch started at the run speed takes to slide to a stop. |
| `slope_gain` | Speed gained per block of step-down, see {@link MoveContext#hugGround}. |
| `speed` | Speed the long jump launches at, unless the player already goes faster. |
| `speed_cap` | The fastest the player goes sideways and slides down, on each axis, as vanilla's. |
| `sprint_drag` | The same with sprint held, as vanilla's sprint swimming. |
| `stick_dot` | How squarely the stick has to point at the wall, or at the obstacle of a vault, as the cosine of the largest angle allowed. A vault checks each axis on its own, so that a stick pointed into a corner of steps climbs the lower one. |
| `stroke` | Upward speed a press of jump strokes up to, under the surface. |
| `surface_depth` | The deepest the feet may be for jump to jump out of the water rather than stroke: the head is out of it. |
| `ticks` | How long the pull-up lasts. |
| `turn_speed` | How fast the body turns towards the stick, in degrees per tick. |
| `variable` | 1 when releasing jump early cuts the arc short, 0 when the arc always goes all the way. |
| `water_drop` | Share of the drop speed left in water, which slows the pound down. |

### Hands, attacks and the world

`interaction` decides what a player with the layer on can do: `full` (everything), `combat_only` (attack and use items, but not break, place or use blocks and entities), `none`. On top of that, moves with busy hands (triple jump, backflip, side somersault, ground pound and its landing, ledge grab and climb, wall slide, roll, dive, swim dash) block attacks and item use while they last.

With the orbit camera on, the hands pick with `PlatformerAim.pickAhead` rather than the crosshair: the nearest entity ahead of the body within the vanilla reach, never a block. The server enforces the same rules. Aiming over the shoulder, while the body faces the crosshair, is the exception, see [Camera](#camera): the input frames are coupled again, the hands pick with vanilla's raycast, and the server treats the player as it does in first person.

Using an item slows the player down as in vanilla: the client sets `PlatformerInputFrame.USING_ITEM` and scales its stick by the `use_effects` speed of the item, and the server applies `PlatformerInputFrame.slowedFor` to every frame before replaying it, so that a frame going faster than the item in use allows is slowed down.

## Block tags

| Tag | Effect | Default |
|---|---|---|
| `#mubble:no_wall_jump` | No wall slide or wall jump against these, on top of the slippery blocks | empty |
| `#mubble:no_ledge_grab` | Edges of these cannot be grabbed | `#minecraft:leaves` |
| `#mubble:keeps_momentum` | Ground speed is barely lost on these, on top of the slippery blocks | empty |
| `#mubble:not_slippery` | Never slippery, whatever their friction: they only keep momentum or refuse wall jumps when tagged for it | empty |

A block is slippery when its friction, with the player's `minecraft:friction_modifier` attribute applied as vanilla does, reaches 0.9: ice, packed ice and blue ice (0.98 and up) are, slime (0.8) is not, since vanilla makes it sticky to walk on. Slippery blocks keep momentum underfoot and refuse wall jumps, so a modded block with an icy friction, or a player whose friction modifier makes stone slippery, behaves like ice without a tag. The tags only force the behaviour either way: tag a block `#mubble:not_slippery` to cancel both, then `#mubble:keeps_momentum` or `#mubble:no_wall_jump` to bring back one.

Bounces come from vanilla's own: a landing bounces when the block has a bounce restitution (slime 1, beds 0.75) or the player has the `minecraft:bounciness` attribute, unless the block is tagged `#minecraft:suppresses_bounce`, the player holds crouch (the platformer's sneak) or falls slower than a tick of gravity, as in `Entity.restituteMovementAfterCollisions`. The highest of the two restitutions scales the heights of `physics.bounce`, which keeps its `min_fall_speed` on top. Vanilla still mirrors the velocity of the entity as it moves, but the step writes its own over it right after, so a landing never bounces twice.

## Item tags

| Tag | Effect | Default |
|---|---|---|
| `#mubble:aims_while_held` | Holding one of these aims over the shoulder, as bows, crossbows and tridents do | empty |

## Attributes

While a profile is active, it brings these attributes to its own values through a transient modifier, `mubble:platformer_profile`, which adds the gap between the value of the profile and the default (`PlatformerAttributes.PROFILE`). The modifier comes off when the layer turns off, and is never saved with the player: the base value is left to vanilla, and to commands. Equipment, effects and commands can add modifiers like for any attribute: added to the base before it is multiplied, the one of the profile is scaled by `add_multiplied_base` and `add_multiplied_total` modifiers alike, so they read relative to the profile in use.

Saves made before the modifier, when the profile wrote its values in the base, get their base values put back to the defaults the first time the player is loaded (`PlatformerAttributes.resetLegacyBases`, remembered in the `mubble:platformer_legacy_bases_reset` attachment).

| Attribute | Default | From the profile |
|---|---|---|
| `mubble:platformer_run_speed` | 0.4 | `physics.ground.run_speed` |
| `mubble:platformer_jump_height` | 1.0 | `physics.gravity.jump_height_multiplier` (scales every jump) |
| `mubble:platformer_roll_boost` | 0.1 | `moves."mubble:roll".params.boost` |
| `mubble:platformer_air_drag` | 0.99 | `physics.air.drag` |
| `mubble:platformer_air_control` | 1.0 | `physics.air.control` |
| `mubble:platformer_coyote_ticks` | 3 | `grace.coyote_ticks` |
| `mubble:platformer_wall_slide_speed` | 0.15 | `moves."mubble:wall_slide".params.max_fall_speed` |
| `mubble:platformer_ground_pound_speed` | 1.2 | `moves."mubble:ground_pound".params.drop_speed` |

## Controls

Every platformer action has a key of its own (`PlatformerKeyMappings`, category `mubble:platformer`); the defaults and the controller layout are listed on the wiki's *Controls* page. While the layer drives, the vanilla keys stand aside: `PlatformerMinecraftMixin` hands vanilla's attack and use the platformer keys, and `PlatformerLocalPlayerMixin` gives vanilla's `ClientInput` the state of the platformer keys, so that what vanilla does with them (such as the server hearing of sneaking) follows the platformer keys. The rest of the time, the platformer keys are drained and do nothing.

With [Controlify](https://modrinth.com/mod/controlify) installed, `PlatformerControlifyEntrypoint` registers a binding for every platformer action, through Controlify's API, in a bind context of its own (`mubble:platformer`, `PlatformerControllerLayout.CONTEXT`) which only applies while the layer drives and no screen is open. The buttons press the platformer keys (key emulation), so that the layer reads one set of keys whatever plays it; the stick is read analog. `platformer_power_up`, `platformer_inventory` and `platformer_auto_camera` act on their own, in a client tick listener. Controlify's own bindings and defaults are left as they are.

While the layer drives, a binding of Controlify's on a button a platformer binding uses reads as unbound: it neither acts, nor presses its key, nor shows in the button guide. Controlify has no API for a mod to take buttons over for a while, so this one hook (`InputBindingImplMixin`) reaches into it, only while the platformer layout is in use: any screen, its controls menu and radial menu among them, sees every binding as it is.

**The button guide** of Controlify follows the moves. Every tick, the client plans the next tick on a copy of the state as if each button were pressed, and names the move it would start next to the glyph of the platformer binding, translated: *Jump*, then *Double Jump* on landing, *Long Jump* or *Backflip* while crouching, *Roll* on attack and use with crouch held, *Dive* during a ground pound, *Ground Pound* in the air, *Hold On* on crouch while climbing… The rules are data, `assets/controlify/contextual/guide/in_game.json`, reading the facts `mubble:platformer`, `mubble:platformer_orbiting`, `mubble:platformer_climbing`, `mubble:platformer_power_up` and `mubble:platformer/<button>/<move>` the client contributes.

**Rumble**: see the `rumble` of the cues, under [Profiles](#profiles). It stays light, a hint more than a shake; Controlify's own rumble settings scale it further.

To try it in the dev client, run the sandbox with `./gradlew :mubble-testmod:runClient -Pcontrolify`, which loads Controlify and what it needs; `-Pmodmenu` adds Mod Menu, to open the settings.

Input is sampled every **frame**, not every tick: a press is remembered with the time it happened, so a jump pressed one frame before landing still jumps, however low the tick rate.

## Camera

How the camera behaves is on the wiki's *Camera* page. What it looks at is `PlatformerFraming`, common code so that unit tests hold it: a margin around the player sideways, a band above and below that only the ground moves, and a catch-up once the player keeps moving. How the camera swings round on its own is `PlatformerCameraFollow`, common code too: a rate that grows with the speed past the run speed and with the distance gone in one direction (walking, it hardly moves), held for 2.5 s after the player turns the camera and eased back in over 1.5 s, zero within 45° of running at the camera, and smoothed by a capped angular acceleration so that it never jolts. How far the camera sits is `minecraft:camera_distance`, the attribute vanilla's third person camera reads, times the `camera_distance_scale` setting and the `distance_scale` hint of the profile, at the scale of the player: whatever changes the vanilla distance changes the orbit's alike. The hint stays a scale the client applies rather than a modifier on the attribute, so that a player can turn it off, and that it leaves the vanilla camera alone. What stands between the camera and the player does not move it: `PlatformerAim.clearDistance` only brings it closer when its own spot, plus a margin, is inside blocks, and `PlatformerCamera` eases its distance in and out. The silhouette (`PlatformerSilhouette`) is the player's model drawn twice more with a `LESS_THAN` depth test and no depth writes: among the solid models, before any entity's, to mark in the frame's alpha where the world hides the player, then among the translucent ones to tint the marked pixels gray and put their alpha back. Translucent models are drawn after every solid one, so tinting in one go would test against the player's own skin layers, armor and held items too.

**Aiming over the shoulder.** `PlatformerShoulder.aims` decides it, in common code: an item in either hand whose use animation is `bow`, `crossbow` or `trident`, or of `#mubble:aims_while_held` (meant for other weapons, such as Splatoon's), or a power-up whose action `aims()` (`ShootProjectilePowerUpAction` does, so the fire, ice and other projectile flowers aim). Holding is enough, not only charging, so that shots in a row do not send the camera back and forth. `PlatformerCamera` then eases a second blend, `aim`, to 1 over 0.15 s: the camera leaves the framing for the player's own position, sits 1.6 blocks behind the eyes and 0.6 to their right (`PlatformerAim.clearDistance` sideways keeps it out of a wall on the right), turns at vanilla's sensitivity, opens the pitch to ±90°, and drops the speed field of view. Meanwhile the stick is turned by the yaw of the camera, and the body faces where it goes, as in the orbit, until the weapon is used: while the player uses the item, and for 0.5 s after the last use (`PlatformerCamera.facesCrosshair`), the input frames are coupled (`PlatformerCamera.coupled`) and carry `PlatformerInputFrame.AIMING`. A use turns the body to the crosshair at once: `PlatformerMinecraftMixin` calls `PlatformerCamera.onUse` at the head of `startUseItem` and picks again from there, so that a loaded crossbow, which shoots on the click, shoots where the crosshair points (vanilla's use packet carries the rotation). A power-up that aims does the same through the core's `PowerUpKeybindsHandler.BEFORE_TRIGGER`, then sends a rotation packet ahead of the trigger, which carries none: the server shoots along the rotation it knows. With that bit, a move that `facesItsOwnWay` (roll, roll jump, dive, rollout, long jump, side somersault, slide, skid, wall slide and jump, ledge grab and climb, swim dash) turns the body as with the orbit camera, so that a roll backwards faces backwards; every other move leaves it facing the view. Otherwise, every frame `aimBody` rotates the player so that their eyes look at `PlatformerAim.shoulderTarget`, the first block or entity along the view, cast from the depth of the eyes so that nothing between the camera and the player is aimed at: projectiles, which leave from the eyes, fly to what the crosshair shows. `PlatformerHudMixin` shows vanilla's crosshair once `aim` passes 0.5.

The client settings, as `config/mubble-platformer-client.json` names them (`PlatformerClientConfig`). The settings screen (`PlatformerSettings`, a section of the core's Mubble settings screen) shows all but the camera height, recenter speed and pitch limits:

| Setting | Default | |
|---|---|---|
| `orbit_camera` | true | Off: the vanilla third person camera |
| `auto_camera_keyboard` | false | The camera follows the player round, on the keyboard and mouse |
| `auto_camera_controller` | true | The same, on a controller |
| `auto_camera_speed` | 90 | Degrees per second at the quickest, rolling sideways (`PlatformerCameraFollow`) |
| `camera_distance_scale` | 1.25 | Scale of `minecraft:camera_distance`, the distance of the vanilla third person camera (4 blocks by default, so 5); a `camera_distance` in blocks from an older file is turned into the same scale on load |
| `camera_height` | 0.3 | Above the eyes |
| `camera_margin` | 1 | Scale of the margins of `PlatformerFraming`; 0 keeps the player in the middle |
| `recenter_speed` | 540 | Degrees per second |
| `orbit_sensitivity` | 1 | |
| `min_pitch` / `max_pitch` | -80 / 80 | |
| `fov_kick` | 0.08 | Extra field of view at run speed |
| `silhouette` | true | The player shows through what stands between them and the camera |
| `respect_profile_hints` | true | Let profiles scale the distance and the field of view kick |
| `debug_hud` | false | Show the debug HUD on start |

## Animations

Moves animate the player model with vanilla's keyframe animation system: the limbs through the model, the whole body through the pose stack (for flips, spins, and squash and stretch), for the local player and for everyone watching. Only moves play animations; walking, running and crouching stay vanilla.

Going from one animation to the next, or between an animation and the vanilla pose, the model never snaps: it is posed both ways and eased from one into the other (`in_out_sine`) over the `blend_in` of the animation it goes into, 0.15 s back to vanilla. Flips ease out the short way round. The debug HUD shows the blend as it happens.

Animations are JSON files in a resource pack, `assets/<namespace>/animations/platformer/<move>.json`, reloaded with F3+T. A move plays the animation with its own id unless its profile settings name another.

```json
{
  "length": 0.6,
  "loop": false,
  "linger": false,
  "blend_in": 0.06,
  "axes": "java",
  "face": "forward",
  "bones": {
    "right_arm": { "rotation": { "0.0": [-60, 0, 10], "0.35": { "post": [0, 0, 30], "easing": "out_back" } } },
    "left_leg":  { "rotation": [{ "time": 0.0, "value": [0, 0, 0] }, { "time": 0.3, "value": [-70, 0, 0] }] }
  },
  "body": {
    "pivot": [0, 0.9, 0],
    "rotation": { "0.0": [0, 0, 0], "0.3": { "post": [-360, 0, 0], "easing": "in_out_quad" } },
    "scale": { "0.0": [1, 1, 1], "0.38": { "post": [0.82, 1.28, 0.82], "easing": "out_cubic" } }
  }
}
```

- `length` in seconds; `loop` repeats it; `linger` lets it finish after the move ends; `blend_in` is how long the model takes to ease into it, in seconds (0.12 by default).
- `bones`: `head`, `hat`, `body`, `right_arm`, `left_arm`, `right_leg`, `left_leg`, each with `rotation` (degrees), `position` (pixels) and `scale` channels.
- `body`: the whole player, turned around `pivot` (blocks above the feet), and scaled from the feet: squash and stretch. A positive X rotation tips the head backwards, so `360` is a backflip and `-360` a front flip.
- A channel is a list of `{time, value}`, an object keyed by time, or one value held all along. A keyframe value is three numbers, or `{post, pre?, lerp_mode?, easing?}`: `lerp_mode` is `linear` or `catmullrom`, and `easing` shapes the way to that keyframe, with any of vanilla's easing types (`in_sine`, `out_quad`, `in_out_cubic`, `out_back`, `out_elastic`, `out_bounce`… all of `in_`, `out_` and `in_out_` with `sine`, `quad`, `cubic`, `quart`, `quint`, `expo`, `circ`, `back`, `elastic` and `bounce`), or `{"cubic_bezier": [x1, y1, x2, y2]}`.
- `axes: "bedrock"` takes numbers as Blockbench exports them for Bedrock models.
- `face: "side_to_camera"` plays the animation side on to the path, the body a quarter turn from the way the move faces it, so that a cartwheel turns in the plane of the jump; of the two sides, the one looking at the camera of whoever watches, chosen once when the animation starts and eased in and out with its blend. Crossing the screen, the player faces the camera; going straight towards it or away from it, it shows a side. The animation is authored for a path to the left of the player (a positive Z rotation tips the head that way) and plays mirrored, left for right, when the path is to its right. It only changes what is drawn, never where the player faces in the simulation. `forward` by default; the side somersault plays side on.

The shipped animations stretch the body on take-offs (jumps, wall jumps, the ground pound jump), squash it on landings, and drop a ground pound stretched along its fall, flattened on impact before it springs back past its shape.

A file naming a bone the player does not have, a keyframe past its length or an unknown easing is refused with an error in the log.

## Commands

All need permission level 2.

| Command | |
|---|---|
| `/platformer source add <players> <id> <definition>` | Adds or replaces a source, e.g. `{profile: "mubble:trial", moves: {"#mubble:all": "force"}, priority: 10, duration: 1200}` (`duration` in ticks, optional) |
| `/platformer source remove <players> <id>` | |
| `/platformer source list [<player>]` | |
| `/platformer unlock <players> <move or #tag>` / `lock` | |
| `/platformer profile <players> <profile> [deny\|force\|enable]` | A source `mubble:command/profile` with priority 1000, applying the mode to `#mubble:all` if given |
| `/platformer profile <players> clear` | Removes it |

## Development tools

None of these ship with the mod.

- **Recorder.** In the sandbox (`./gradlew :mubble-testmod:runClient`), `/mubble_client platformer record` starts recording the steps of your player, `stop <name>` saves them to `mubble/platformer_recordings/<name>.json` in the game directory, `replay <name>` plays the recorded inputs back from where you stand and reports the first step that left the recording, and `cancel` stops either. It plugs into the client through `LocalPlatformerDriver.INPUT_OVERRIDE` and `AFTER_STEP`.
- **Gym.** `PlatformerGymGameTest` builds nine 64 block lanes side by side, each with a sign: gaps of 2 to 8 blocks, walls and ledges of 2 to 6 blocks, a 10 block stair descent, a wall jump shaft, the same shaft in packed ice (slippery, no wall jump), slime (bounce), ice (slippery, keeps momentum) and 1 block steps (vault). Gold blocks mark take-off points.

## Debug HUD

Bound to the Platformer Debug HUD key, or on at start with `debug_hud`: profile, move with its sequence number and ticks, pose, the animation playing (or vanilla), speeds, slope, coyote and input buffers, jump chain, wall and ledge timers, sources, resolved modes, owned moves, where the hands pick, the camera (`vanilla`, `orbit`, `shoulder`, or `shoulder, facing the crosshair`) with its `aim` blend.

## Multiplayer

The client predicts its own movement with the same simulation the server runs, and sends each step with its input. The server replays the step from the reported start and checks it against what the input allows, axis by axis, within the collisions of its own world; a step it cannot explain sends the player back, a state that drifted is corrected, and the client replays its later steps on top. Vanilla's "moved too quickly" check and its floating kick are left to the validator for the moves it vouches for, and stay on for everything else. Pushes from the server (knockback, explosions) are taken in by both sides.

A step only climbs higher than planned by the step height of vanilla, and only where vanilla steps up: going sideways, from the ground or landing on it. A player in the air rises by what the simulation planned (a vault, a ledge climb, a corner correction), nothing more.

A change of velocity the simulation did not make is reported along with the step, and has to be explained. A bubble column explains a vertical change of up to `free_impulse` per cell of the column the player is in, honey and slime explain anything that only slows the player down, and a push the server sent in the last `impulse_window_ticks` explains one about that strong (`impulse_margin`). Anything else, such as entities shoving or a water current, is accepted up to `free_impulse` at a time, out of a budget of `free_impulse_budget` that fills back up by `free_impulse_recovery` a tick: under gravity, so that claiming one every tick does not lift a player.

### Limits

- **Latency.** A correction replays the steps the client still remembers, 64 at most (3.2 seconds): a client further behind takes the state of the server as it is, which shows as a snap.
- **Other movement mods.** A mod moving players in a way the simulation does not know (custom vehicles, grappling hooks, conveyor blocks) looks like an unexplained push, and gets steps rejected. The reason is logged at debug level; such a case needs a suspension rule, or a push the server records.
- **Other renderers.** Mods replacing or animating the player renderer (emote mods, Figura) may fight the layer over `setupAnim` and `setupRotations`.
