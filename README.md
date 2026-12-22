# PZ-ALifeLivestockFearPatch

A ZombieBuddy bytecode patch that stops **domesticated (non-wild) animals** from fleeing
**A-Life NPCs**, without replacing any game files — so it survives game updates.

Project is laid out the same way as PZ-ZBLuaReflection: flat `src/` source root, `pzmod.*`
package, Java 17 target, Gradle wrapper (8.5), `PZ_HOME`/`ZB_JAR` build config, and a deployable
mod folder whose jar lands in `ALifeLivestockFearPatch/common/media/java/`.

## The problem

A-Life NPCs are, at their core, **`IsoZombie` instances** — they live in the cell's zombie list and
are tagged with a `ProjectALifeUID` entry in their mod data (A-Life's own marker for telling its
NPCs apart from real walkers). Because the game sees them as zombies, vanilla `BaseAnimalBehavior`
runs them through its **zombie-fear** logic, so your livestock panic and flee A-Life NPCs exactly as
they flee walkers.

## How it works

`zombie.characters.animals.behavior.BaseAnimalBehavior#spotted(IsoMovingObject, boolean, float)` is
the **only** method in that class that ever assigns the animal's `spottedChr` (its current fear
target). `fleeFromChr()` — the per-tick flee executor — only ever *reads* `spottedChr`. So if we stop
the A-Life NPC from ever being registered as `spottedChr`, the animal never builds fear-stress from
it, never gets alerted by it, and never flees it.

`Patch_AnimalSpottedALifeNPC` uses `@Patch.OnEnter(skipOn = true)`. On entry to `spotted()`:

- If the animal **is wild** (`isWild()`), or the spotted object **isn't** an `IsoZombie` carrying
  `ProjectALifeUID`, it returns `false` → the vanilla method runs unchanged.
- If the animal **is not wild** and the spotted object **is** an A-Life NPC, it clears `spottedChr`
  (mirroring vanilla's own reset at the top of the method) and returns `true` → the rest of
  `spotted()` is skipped for that call, so the NPC is treated as "nothing detected".

### What stays exactly as vanilla

- **Wild animals** (`isWild() == true`): the substitution is gated on `!isWild()`, so deer and other
  wild fauna still flee A-Life NPCs like any zombie.
- **Real zombies** (no `ProjectALifeUID`): never matched — normal zombie fear is untouched.
- **Combat**: `fleeFromAttacker()` and the attacked-by / `atkTarget` path are *not* patched, so a
  livestock animal that is actually shot or hit still reacts.

### Fail-safe

The whole body runs inside a `try/catch` that returns `false` ("run vanilla") on any unexpected
state. Worst case the patch simply does nothing and animals behave as in vanilla — it can never crash
the detection loop. Because it patches one small method rather than replacing a class, a game update
only breaks it if TPG renames/restructures `spotted` or the `parent`/`spottedChr` members.

## ZombieBuddy API used

Built against **ZombieBuddy 2.3.4**, where the patch annotation lives at
`me.zed_0xff.zombie_buddy.Patch` (same import PZ-ZBLuaReflection used). The patch uses only binders
present in 2.3.4:

| Binder | Purpose here |
| --- | --- |
| `@Patch.OnEnter(skipOn = true)` | advice returns a primitive `boolean`; `true` skips the original method |
| `@Patch.This` | binds the `BaseAnimalBehavior` receiver (instance method, so `This` is valid) |
| `@Patch.Argument(0)` | binds `spotted()`'s first argument (the detected object) |

The animal is `BaseAnimalBehavior`'s `protected IsoAnimal parent` field. 2.3.4 has **no**
`@Patch.Field` binder (that arrived in a later ZB version — it's what the 3.0 ModdingGuide
documents), and the field isn't accessible from this package, so `parent` is read reflectively from
the bound receiver. That reflective read happens only after the cheap argument checks have already
confirmed an A-Life NPC, so it runs rarely rather than on every detection tick.

> **If you're on ZombieBuddy 3.0+**, change the import to
> `me.zed_0xff.zombie_buddy.annotations.Patch`, raise `ZBVersionMin` in `mod.info` (same note as
> PZ-ZBLuaReflection), and — if you prefer — you can replace the `@Patch.This` + reflection with a
> single `@Patch.Field("parent") IsoAnimal parent` parameter.
>
> **If even `@Patch.This` won't resolve on your build**, send me `ZombieBuddy.jar` and I'll `javap`
> its `me.zed_0xff.zombie_buddy.Patch` class to pin the exact binder names for your version.

## Build

1. Set `PZ_HOME` (env var or edit `build.gradle`) to your Project Zomboid install.
2. Point `ZB_JAR` at your ZombieBuddy jar — either the installed copy (`${PZ_HOME}/ZombieBuddy.jar`,
   OPTION B, active by default) or one built from the `ZombieBuddy-master` source placed next to this
   project (OPTION A).
3. Build:

   ```bash
   ./gradlew build        # Windows: gradlew.bat build
   ```

   The jar is built as `ALifeLivestockFearPatch.jar` straight into
   `ALifeLivestockFearPatch/common/media/java/`, so the inner `ALifeLivestockFearPatch/` folder is a
   ready-to-use mod.

## Install

- ZombieBuddy must be installed in the game (javaagent) and this mod enabled in the mod manager.
- Copy the inner `ALifeLivestockFearPatch/` folder into your `Zomboid/mods/` directory (or publish to the
  Workshop like any other mod).
- Launch with `verbosity=2` in ZombieBuddy's options to watch the patch being applied in the console.
- `require=\ZombieBuddy` is written exactly as ZombieBuddy's guide specifies; if the dependency fails
  to resolve on your setup, try `require=ZombieBuddy`.

## Notes / possible extensions

- **Scope** is "not wild" (`isWild() == false`) — i.e. tamed/livestock animals. If you ever want it
  to cover *all* animals, drop the `isWild()` check; to cover only specific species, add an
  `adef`/animal-type test.
- A-Life also has a **`ZombieAlly`** concept (companion/ally zombies). This patch keys purely on the
  `ProjectALifeUID` marker, which covers A-Life's NPCs. If you find ally-zombies that lack that marker
  and you want livestock to ignore those too, add a `ProjectALife.ZombieAlly.is(...)`-style check.
