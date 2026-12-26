# MCE examples

`mce_demo` is a datapack with the demo story used by the tests.

Try it:
1. Copy `mce_demo` into `saves/<world>/datapacks/`.
2. In the world run `/reload`, then `/mce validate` - it should say 0 errors.
3. Run `/mce dialogue start demo:lyra_intro` (dialogue box).
4. Run `/mce dialogue start demo:walk_talk` (over the hotbar, you can keep walking;
   R skips a line, 1-2 pick an answer).

5. Run `/mce scene play demo:tour` (a 12 s cutscene around you: camera moves, subtitles,
   sunset and rain, a lantern appears; all of it goes back when it ends). Press R twice to skip.
6. For the anchored scene: stand somewhere, run `/mce anchor set crash_site`, then
   `/mce scene play demo:prologue/crash`.

7. NPC: run `/mce npc spawn demo:lyra`. She is called "Stranger" until she says her name.
   Look at her and right click to talk. Walk past her later for a bark.
8. Lead: stand next to her and run `/mce dialogue start demo:walk_talk`. She walks off and
   talks on the way; fall behind and she waits for you.

9. Quest: talk to Lyra and answer kindly (she needs to trust you a little); she gives you the
   quest "Find Lyra". The tracker shows in the top right, J opens the journal. Collect 8 logs.
   Progress stays after you leave and load the world again.
10. Trigger: `/mce anchor set crash_site` somewhere, walk away and come back - the intro
   dialogue starts once.

11. The clip: stand on flat open ground and run `/mce scene play demo:film`. Two people come up to you, with
   a handshake, a hug and shots through your eyes and theirs. Open it with K, "Scenes", to see how it
   is made.

12. The escape: `/mce scene play demo:escape`. You take part in it: hold W to crawl, press Space, duck in
   time, take the hand or turn away. Each way goes on differently.

13. The sword: `/mce scene play demo:sword`. Move the mouse between the two answers and watch your hand.

14. Things: `/mce scene play demo:things`. A cart with a passenger, a drawbridge, a book and an apple that
   fly by themselves.

## Night Watch

A short stealth story (3-5 minutes). Copy `night_watch` to the `datapacks` folder of a **new** world,
stand on flat ground and run `/function night:start`. It clears a 35 x 49 area in front of you.

Talk to Lesia, get into the camp through the gap in the fence on the right and bring Taras out: he can
lean on you or ride on your back. Crouch, keep to the dark and behind the crates. If a guard catches
you, you start from the lantern. Crouch for a second to put Taras down.

## The Silent Bell

A whole small story (5-10 minutes) to play and to take apart. Copy `silent_bell` to the `datapacks`
folder of a **new** world, stand on flat ground and run `/function bell:start`.

It clears a 49 x 49 square around you and builds a village there, so do not run it next to
something you want to keep. Run it again to start over, for example to see the other ending.

There is more to find: read the stone by the bell and open the locked house.

Press K to see how it is made. `data/bell/function/build.mcfunction` shows how a story can bring its
own set: blocks, places (`/mce anchor set`) and characters (`/mce npc spawn`).

While you test your own story, `/mce reset <namespace>` takes it back to the beginning.

## The story editor

Press K (operators only).

**The quickest start:** press "New story", type a name like `lost_village`, Enter. A character
appears in front of you with a talk, a choice and a small quest. Close the editor, talk to them,
then look at them and press K to change anything.

1. Pick a tab: dialogues, characters, quests, scenes, triggers or variables. "From a pack" files
   can be edited too: saving writes a copy into this world, the pack itself stays as it was.
2. "New", type an id like `mystory:intro`, Enter. A small working example opens.
3. Click a line to edit it in the box at the bottom, Enter to apply. Where the value comes from a
   known set, a list opens: type to filter it (items can be found by their name in your
   language), pick with a click or with the arrows and Enter. Text lines show the text itself.
4. "+ field" adds a field to the document, `+f` to the group on that line, `+` a new item to a
   list. They show what can be added. Something that is not on the list can be typed as
   `name: value`.
5. `>` opens what the line points to, and creates it if it does not exist. `x` removes, `^` moves
   up.
6. Ctrl+S or "Save". If something is wrong nothing is written and the lines turn red; click one
   to read the problem.
7. "Test" runs it right away. In the list, "Test" works too.

### Dialogues on a canvas

1. A dialogue opens as boxes and arrows. Drag a box to move it, drag the background to look
   around, the wheel zooms.
2. Click a box and type its words in the line below. In a choice, click the answer you want to change;
   `+` at the bottom adds one more.
3. Pull the dot on the right side to another box to change where it leads. Let go over an empty
   place to make a new node there.
4. "Start here" makes the box the first one. "Line up" puts everything in order. Del removes,
   Ctrl+Z takes back. "All fields" shows everything else a node can have.

### Scenes on a time scale

1. Open the scenes tab, make a scene and press "Time scale".
2. Press "Camera here": the first shot is what you see now.
3. Press "Look around", go to the next good view and press K. Click a later moment on the scale,
   then "Camera here" again. The camera moves smoothly between the two.
4. "+ track" adds subtitles, sounds, fades, characters and more. Click a subtitle to write its text.
5. Space plays the draft. Drag a key to move it in time (Shift - one tick at a time), Del removes it,
   Ctrl+Z takes it back. Drag the red line to change the length. Double click opens all fields.
6. A thing that moves: "+ track", "a thing that moves". Click a moment on its track, "Look around", look at
   the place, press K and "Put here". `on` and `at` in its fields put it into a hand.
7. World changes are not in this preview: save and press "Test".

## Making a scene in game

1. `/mce create scene mystory:intro` - you switch to spectator mode. An anchor named `intro` is
   set where you stand (if it does not exist yet).
2. Fly to the first camera spot and look where the camera should look: `/mce create cam`.
3. Fly to the next spot: `/mce create cam 60` (60 ticks = 3 s after the last one). Add `true` to
   cut instead of moving: `/mce create cam 20 true`.
4. Subtitles: `/mce create say 60 as demo:lyra Look over there.`
5. Made a mistake? `/mce create undo` (and `redo`).
6. `/mce create play` saves, leaves the editor and plays the scene. `/mce create save` saves
   and stays.
7. Share it: `/mce pack export mystory 1.0.0` writes `config/mce/exported/mystory-1.0.0.mcepack`.
   It is also a normal datapack. Import it in another world with `/mce pack import mystory-1.0.0`
   (put it in `config/mce/library/` first).

