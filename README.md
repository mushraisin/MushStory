# MushStory

Make your own story game in Minecraft.

A mod for Minecraft 1.21.1 (NeoForge). Characters, talks, cutscenes, quests, events and mechanics are made with the mouse, in an
editor inside the game. No code is needed.

[Українською](README.uk.md)

![Main menu](docs/pictures/menu.png)

## What can be made

- **Characters** with own skins and models, talks with choices, talks while the player walks, daily life, relations.
  550 ready people of all ages and times, and a wardrobe to put an own one together. They can change clothes in the middle of a story.
- **Cutscenes** on a timeline: camera, movements, things, sound, sky. About 500 movements are in the mod, own ones are made in the pose
  editor.
- **Quests, triggers and conditions**, notes, maps, a journal, saved places of a story.
- **Groups of characters**: a village or a guard has one opinion of each player. Who has seen a deed goes and tells the others; prices,
  lines and talks change with it.
- **Large events** of several stages for all players at once: lands and giants of the author's own blocks in the sky, waves through the
  ground, rifts, buildings that come together, rays, shields, places where nothing weighs, weapons to stand at, wheels that are turned together.
- **Buildings that move**: lifts, ferries, drawbridges, secret walls.
- **Physical objects** with the mod [Sable](https://modrinth.com/mod/sable), which is optional: blocks fall, swing on a chain, turn as a gate,
  and players drag them.
- **A clean beginning**: a finished game starts for others as it was made, however much the author has tried out in the same world.
- **Mechanics**, each with a switch and settings: wounds, hunger, bag, skills, map, locks, inquiry, boss, duel, chase, trade.
- **Horror**: a restless house, screens with a camera, figures that turn, mirrors that do something by themselves, somebody who looks for
  the player, hiding, fear, lamps that go out.
- **Panels**: an own hotbar, inventory, bars and windows with buttons, put together with the mouse.
- **Characters of the player**: a house where each has a room, own upgrades, quests and talks; the story opens, locks and hides them.
- **Worlds**: a gate where the player chooses where to go; the story opens, locks and hides worlds. Each can have own rules of death, coming
  back, the void, building and monsters.
- **Own look**: pictures, colours, words and sounds of every window, own main menu.
- **Locations**: separate worlds to build sets for cutscenes in.
- **Soft light** of torches, lamps and own lights with colour and shadows.
- **Sky, shadows, water and colours** for the whole world. Shadows and waves are off until switched on. They step aside when an Iris shader pack is on.
- Works with several players and with items, blocks and mobs of other mods.

| | |
|---|---|
| ![Script of a talk](docs/pictures/script.png) | ![Timeline](docs/pictures/timeline.png) |
| ![Pose editor](docs/pictures/poses.png) | ![Shop](docs/pictures/shop.png) |
| ![Board](docs/pictures/board.png) | ![Skills](docs/pictures/skills.png) |

## Install

1. NeoForge 21.1.268 or a later 21.1.x.
2. Put into `mods`: MushStory from [Releases](../../releases), [GeckoLib](https://modrinth.com/mod/geckolib) 4.7.7 and
   [playerAnimator](https://modrinth.com/mod/playeranimator) 2.0.4.

There are two files of MushStory:

- `mushstory` is the engine: the editor, characters, talks, cutscenes, quests, events, worlds, panels. It is enough to make a story
  with own mechanics; the game keeps its usual inventory and hotbar.
- `mushstory-mechanics` turns the ready mechanics on: wounds, hunger, bag, hotbar, map, skills, fragments. It needs the first one.

With several players the server and every player need the same files.

## First steps

1. Open a world with commands allowed and press `K`.
2. Pick a ready example or an empty document. An example is copied into your story and can be changed.
3. "Lessons" show step by step how to make a story, a talk and a cutscene.
4. "Story rules" switch the mechanics on and off, "Look of the mechanics" changes how they look.
5. To share the game: "Story as a file", "Pack the game". It makes one `.mrpack` file with the world, the menu and the mods, which
   opens in Modrinth App, Prism Launcher or ATLauncher.

## Build

Java 21, then `./gradlew build`. The file is in `build/libs`. The format of the stories is in [DATA_FORMAT.md](DATA_FORMAT.md),
the changes are in [CHANGELOG.md](CHANGELOG.md).

## License

All rights reserved. Authors: mushbarry, Claude.
