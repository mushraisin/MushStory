# Changelog

## [Unreleased]

## [1.1.7]

New:
- 550 ready characters instead of 85: young, old and children, for towns, villages, seas, deserts, war, magic, horror, the future
  and our days. The window of skins finds them by theme, age and word;
- wardrobe: a skin put together from hair, clothes, headgear and small things in any colours, on a ready skin or on the author's own;
- 112 more movements: magic, sport and games, work, dances, sitting and lying, two together;
- faces: tears, almost crying, a blush, paleness, cold sweat, shadows, blood from the nose. 28 ready faces, and all of it can be set
  by hand in the editor of movements;
- clothes change in the middle of a story: a character or the player puts on another skin, or turns into a 3D model, at a word of a talk,
  in a scene, a quest or an event, and looks as usual again when the author wants it;
- seven more moods for lines of a talk: tearful, crying, touched, embarrassed, nervous, horrified, exhausted.

Changed:
- the mouth moves in whole pixels of the skin, in its own colours;
- the Russian translation was read through and about 1200 lines of it are put right;
- the window of skins says when nothing was found, and where else there is something;
- "Play" in the editor begins with everybody in their usual clothes.

Fixed:
- a skin of a child never gets the body of a woman;
- a character of the player without a name was called by its id in the title of the window.

## [1.1.6]

New:
- characters of the player: a window with a house where each has a room. Each has own upgrades, quests, talks and things.
  The story opens, locks and hides them; the author makes it all in one document "Character of the player";
- the journal and the characters have buttons in the inventory. The key of the characters is not set, it can be chosen in the controls;
- rules of a world: where one appears and comes back to after death, what is kept, falling into the void, building, monsters, game mode.
  In the document of a world, and for all worlds in the settings of the story;
- skills with the moth belong to the player's own character: whoever is played instead cannot open them and has nothing of them.
  The author can allow it;
- thoughts of the hero in a quest: notes to themselves that appear and close as the story goes on;
- the story waits while the player looks at wounds, the bag or the journal. The author chooses: the story, the whole world, or nothing;
- a character keeps an emotion for so many seconds, until another one, or for good.

Changed:
- the box with the quest no longer stays on the screen all the time: it comes when something changed or the journal was closed, and goes again.
  The author can choose: always or never;
- a scene or a talk broken off by leaving the world goes on at the same place;
- a character who is far away waits with their words until the player comes, also at the beginning of a talk. Others can speak meanwhile;
- an event at an hour does not get lost when the player is busy at that time; a scene begun during another one comes after it;
- disasters, failing lamps and frights wait for a player who has died or has a window open.

Fixed:
- a change to another character that came while the player was still on the way to one was lost, and so was what should have happened after it;
- a character with an own way of standing stood up for a moment when the emotion changed;
- a talk that began in the moment the player came somewhere lost what a character was told there, because the land was still loading,
  or the character gave up its way before the first step.

## [1.1.5]

New:
- two files: the engine alone and the ready mechanics (wounds, hunger, bag, hotbar, map, skills, fragments) as a second mod.
  Without it the game keeps its own inventory and hotbar, and authors make theirs;
- panels: an author puts together an own hotbar, inventory, bars and windows with buttons with the mouse. Ready sets to begin with;
- event "key": a key of the author starts anything;
- cutscenes: text anywhere on the screen. Write it, pull it to its place in the picture, choose size, colour and how it appears.
  Events, talks and quests can show the same text;
- a gate block and worlds to choose there: they can be added, locked, hidden and changed by the story;
- notes have a window of their own: the sheet as the player holds it, a click on the title, the text or the signature writes there.
  "Where it is" makes the place in the world where it is read;
- effects and movements can be made right from the first window of the editor;
- a character takes a thing that stands in the world, a lamp for example, keeps it in the hand as long as needed and gives it to
  the player later: in the same event, in another talk or after a new login. "Take a thing" in the window of events, "Take a thing
  that stands in the world" and "Give what they hold" in talks. The place is shown with the mouse, a new beginning puts it back;
- talks: "wait until somebody is done". A character walks and talks on the way, and what comes after this mark waits until they
  have come;
- "State of the story" shows all characters of the story: what each does right now, at which step of an errand, whether it cannot
  get through, is hidden by a condition or not placed at all, and how far it is. "Go to" and "Here" bring you together;
- characters wear armour or a thing on the head, from the beginning or from a moment of the story on. The window that picks
  clothes shows only what can be worn, and the figure in the editor wears it at once. In a talk it is one of the deeds at a word: put clothes on or take them off;
- "What next" in the editors of effects and animations: a cutscene or an event with what was just made;
- "State of the story" says for every event what it still waits for: how far its place is, which condition is not so yet;
- fixed: where the land was still loading, a second character of the same kind could come beside the first;
- lessons show the tiles and marks at the right of the talk, with their present names;
- conditions and events about what a character does now (walks, stands, talks, fights, cannot get through) and what it holds;
- lamps to place in the world with the mouse: colour, strength, distance, beam, shadows;
- one kind of window for characters, scenes, quests, events, worlds and panels: what can be added is always at the right, what is there at the bottom.

Changed:
- the first value of a new list in a form is asked for at once;
- effects and movements an author made are called by their own names everywhere, also in the editor of scenes;
- the light of torches, lanterns and all other shining blocks, also of other mods, is replaced by soft light with shadows.
  "Sky and light" of a story turns it down or off;
- characters open doors and gates, walk stairs and find a way round instead of jumping or teleporting; a talk waits for them;
- a new model of the quiet bowl.

Fixed:
- a character going through a gate no longer rubs against its post and then gives up for a while;
- a talk now really waits for a character who goes somewhere or works there, unless "do not wait for this" is set: the words stop at
  that place, and the next deeds come one after another. Lines where they were to speak on the way need that switch now;
- a new part of a story takes the character who stands beside the author, not the first one of the list;
- in a cutscene the hero no longer holds the block the player had in the hotbar ("the hero holds the player's items" brings it back);
- `hold` with air now really empties a hand;
- a character told to take a certain thing from a place took a copy of it, and the block stayed where it was;
- what a character took in an errand no longer disappears from the hand when the errand is over;
- a thing given to the player keeps its name and all that is set in it; whoever gives it comes near first;
- a click on the text of a page of a note broke the window of the editor;
- the map no longer jerks under the mouse: the place taken hold of stays exactly under the cursor, the camera does not jump over
  hills and trees, the next part of the land comes in unseen, names stay sharp and do not blink, and a map that is let go glides
  to a stop. The wheel is smooth too, and all of it works in the editor of the map;
- a click on a line of a plain list (who takes part, points of a patrol, what a panel hides) no longer breaks the editor;
- in the editor of movements the head no longer disappears when the figure is seen from below;
- a long text that grows while it is written no longer hides its first lines;
- a world whose place is only a platform in the air is shown as an island of its block; the name beside it no longer stands behind the lock;
- the camera of "What next" in the editor of scenes no longer jumps.

## [1.1.4]

New:
- characters have their own walking speed: `speed` from 0.25 to 3, usual 1. It speeds up or slows down every way they go: patrol,
  day, routine, leading, chasing, holding a hand and work done while nobody sees them. In the character window there is a speed
  slider beside height;
- Ctrl+F in a document or a part window finds a field or a part by name or value; the chosen line unfolds and comes into view;
- Shift+wheel over a number changes it without opening the field: whole numbers by 1, others by 0.1, seconds by half a second,
  hours by 15 minutes. Undo remembers every step;
- F1 in the character window tells its cards, turning, zoom and the two sliders;
- a part of a list in a document can be copied: the copy icon at the end of its line or Ctrl+D under the mouse. The copy stands
  right after it, gets its own id and text keys, and keeps its links to other parts;
- F1 in a part window tells its tabs, fields, copying and saving.

Changed:
- Shift+Tab goes to the field before the current one;
- PgUp, PgDn, Home and End scroll the list of a form; Del removes the line under the mouse when no field is being typed in;
- the buttons at the bottom of a document window stand in one row and no longer overlap; the message ends before them;
- undo keeps 100 steps.

Fixed:
- a copy of a list part no longer changes ids inside it that point to other parts;
- deleting or adding a list part keeps collapsed lines with their parts;
- repeated keys in the language files that hid Ctrl+F and a piece label in F1 help were removed;
- a character with "cannot be hurt" on is now protected in every case, including scene actors, and the option no longer
  disappears from the character form after saving;
- a character sent to the player or another character finds the target and waits while it is not there yet or is in
  another world; when the way is blocked it jumps, takes a fresh path and walks around the obstacle instead of stopping
  and marking the action done;
- walking to patrol points, lead points and far places no longer gets stuck when a path fails or the target is too far for
  one path: the path is retried and far targets are walked to in steps the pathfinder can reach;
- a character following somebody, a companion and a character coming to hand something over use the same pathing and go
  around obstacles on foot.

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

