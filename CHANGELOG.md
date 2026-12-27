# Changelog

## [Unreleased]

## [1.1.3]

Fixed:
- the game did not start together with Blueprint, which Atmospheric, Autumnity and Clayworks need.

## [1.1.2]

New:
- lines without a voice are heard as their letters come. The button "Text" in the editor of talks turns it off for a talk. How loud:
  "Sound of Text" among the sounds of the game. Women sound higher
- a window before a character is made: gender, model (for women three bust sizes or the usual one, or an own model), height and skin. Later it opens
  from the character by "Gender and model..."
- 85 ready skins for characters, 44 women and 41 men: farmers, knights, mages, pirates, doctors, city people and others, with their own
  hair, faces and clothes. Found by name or by picture in "Ready skins"; a new character gets one of them
- talks: "goes", "look" and "thing" ask where, to whom and what. A place is shown in the world with the mouse, several places are a way;
- things in talks: into the hand, out of the hand, give to somebody, take from somebody, pick up from a block, put down on a block;
- "thing in the hand" of a character: always there, for both hands;
- "endless routine" of a character: steps shown in the world are done over and over, all day or between two hours. Where nobody is, only
  time goes by: when the land is loaded again, the character is where it would have come to

Changed:
- running with jumps: leaps from one leg to the other, without crouching after each jump

Fixed:
- characters that talk with each other could stop a server when somebody without the mod stood near them.

## [1.1.1]

New:
- "What next" in the editor of cutscenes, talks, quests, events and characters: shows what follows and makes the next part;
- "Gameplay": an own empty document with steps of the game one after another. A step waits until the player has done it: reached a place,
  won a fight, solved a riddle, completed a quest;
- a step "move the player": the screen goes dark and they are at another place, also in a location or back in the usual world;
- "New event" on the map of the story: makes the event that begins a part which is there already.

Changed:
- shadows of the sun and waves of the water are off by default. To switch them on: "sky, clouds and light of the world" in the rules of
  the story;
- the sample with the wounded hero keeps its gameplay in a separate part after the cutscene.

Fixed:
- a talk that follows a cutscene did not begin when the cutscene was skipped;
- who skipped a shared cutscene alone missed what it does for the story.

## [1.1.0]

New:
- light of the sun through the real form of blocks: soft shadows, light between leaves and through coloured glass, shadows of players
  and mobs, rays in the morning and the evening;
- water with waves, reflections of the sky and the shores, sparks of the sun;
- tones of the picture: film, warm, cold, rich, soft, dark, faded or as in the usual game, with sliders for brightness, contrast,
  colour and warmth. In the editor: "sky, clouds and light of the world";
- locations: separate worlds to build sets for cutscenes in - a copy of a place, a void, flat grass or natural land. A cutscene can play
  there: players are taken to it and brought back afterwards;
- cutscenes without players in the picture: only characters, or only the place;
- scenes, talks, characters, quests and whole stories can be deleted for good, and brought back;
- a goal "give things to a character by hand".

Better:
- a quest from the recipes ends when the things are given, not when they are in the bag;
- the talk that gives a quest no longer finishes its goal "talk to";
- a goal "come to a place" does not count during a cutscene;
- what a cutscene does at a place is counted from the cutscene, not from the player;
- goals of several players no longer change each other's count.

In stories made before: change the goal "collect" to "give" where the things have to be brought to somebody.

## [1.0.0] - first release

In short, what can be made with the mouse inside the game:
- characters with own skins and models, talks with choices, living talks while the player walks, a daily life, relations;
- cutscenes with a timeline, camera, own movements, things, sound, sky, and live events that all players see together;
- quests, triggers and conditions, notes, maps, a journal, saved places of a story;
- mechanics with a switch and settings of their own: wounds, hunger, bag, concentration, skills, map, locks, inquiry, boss, duel,
  chase, trade, horror and more;
- own pictures, colours, words and sounds for every window, own main menu;
- sky, clouds, shadows and light of the lamps for the whole world; all of it steps aside for shader packs of Iris;
- a story as one file, things of other mods, several players.

Needs NeoForge 21.1.268+, GeckoLib 4.7.7 and playerAnimator 2.0.4. The mod speaks English, Ukrainian and Russian.

