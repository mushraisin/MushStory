# MCE - Data Format (schemaVersion 1)

This document is the contract between the editor, the loader
and the runtime. Every type here gets a `Codec`, a golden file (the demo pack in `src/test/resources/packs/demo/`, D7)
and a round-trip test in M2.

---

## 1. Conventions

| Rule | Detail |
|---|---|
| Ids | `ResourceLocation` strings, `namespace:path`. Path may contain `/`. Local node/key ids are `[a-z0-9_]+`. |
| Version | Every top-level file has `"schemaVersion": <int>`. Missing → error. |
| Text | Never inline. Always a translation key. Pattern: `mce.story.<ns>.<path with dots>.<suffix>` |
| Time | Ticks (`int`, 20 per second). |
| Angles | Degrees. Rotation arrays are `[pitch, yaw, roll]`. |
| Vectors | `[x, y, z]` doubles. |
| Space | Positions are **relative to the scene anchor** (D1): local X forward, Y up, Z right, rotated by anchor yaw. No absolute coordinates in packs; `space` fields below accept only `"anchor"`. |
| Unknown fields | Load error with path (D7). |
| Defaults | Optional fields have documented defaults; the exporter omits fields equal to default. |

Field tables use: **R** = required, **O** = optional (default in brackets).

### 1.1 Notes on spelling

1. Track type and target are separate: `{"type": "actor", "target": "lyra"}` instead of
   `"type": "actor:lyra"`. Easier dispatch codec, no string parsing. Loader accepts the old
   string form and writes it back as `type` + `target` (D7).
2. Easing field is `ease` everywhere (spec used both `ease` and `easing`).
3. Variables are referenced by id (`"var": "mce:reputation/lyra"`); scope comes from the
   declaration, not from a `player.` prefix. The prefix form is accepted as sugar in the editor.

---

## 2. File layout

```
data/<ns>/mce/project.json
data/<ns>/mce/variables.json
data/<ns>/mce/scenes/<path>.json
data/<ns>/mce/dialogues/<path>.json
data/<ns>/mce/npcs/<path>.json
data/<ns>/mce/quests/<path>.json
data/<ns>/mce/notes/<path>.json
data/<ns>/mce/triggers/<path>.json
data/<ns>/mce/realms/<path>.json        (D233: worlds to choose at a gate)
data/<ns>/mce/roles/<path>.json         (D257: characters of the player)
data/<ns>/mce/folks/<path>.json         (D281: characters who belong together)
data/<ns>/mce/panels/<path>.json        (D236: what an author draws on the screen)
data/<ns>/mce/sounds/<name>.ogg|.wav    (D64: own sounds, id <ns>:mce/sounds/<name>.ogg)
data/<ns>/mce/lang/<locale>.json        (D2: source of truth for mce.story.*)
data/<ns>/structure/<name>.nbt          (D1: optional scene set)
assets/<ns>/mce/portraits/<name>.png
assets/<ns>/sounds.json + assets/<ns>/sounds/mce/<...>.ogg
assets/<ns>/lang/<locale>.json          (generated mirror on export, never hand-edited)
```

The id of a file is derived from its path: `data/demo/mce/scenes/prologue/crash.json` →
`demo:prologue/crash`. An `"id"` field inside the file is optional; if present it must match.

---

## 3. Project manifest - `project.json`

| Field | Type | R/O | Notes |
|---|---|---|---|
| `schemaVersion` | int | R | `1` |
| `id` | id | R | project id, usually `<ns>:main` |
| `title` | text key | R | |
| `author` | string | O [`""`] | plain string, not localised |
| `version` | semver string | R | pack version, shown in handshake |
| `mce` | version range | O [`"*"`] | e.g. `">=1.0 <2.0"` |
| `defaultLocale` | string | O [`"en_us"`] | |
| `start` | ref | O | `{ "dialogue": id }` or `{ "scene": id }` or `{ "quest": id }`; what `/mce start <story>` begins with |
| `autoStart` | bool | O [`false`] | begins by itself, once, for a player who joins |
| `pause` | `story\|world\|off` | O [`story`] | what waits while the player looks into a window of their own - the bag, the journal, the wounds (D256): talks, clocks, `later`, events, chases, hunts and fights of the story, bleeding and hunger; `world`: as soon as all players here do so, everything that lives stands still, too. Each player has their own pause; what several are in waits only when all of them look away |
| `tasks` | `short\|always\|never` | O [`short`] | when the box with the quest is on the screen (D261): `short` for some seconds after something in it changed and after a look into the journal |
| `style` | string | O | style of the windows while this story goes on: `moth paper oak deepslate forest machine nether` or one of your own (§9d) |
| `titles` | object | O | `look: TitleLook?` of names of chapters and endings (a wall), `previously: int` (0) memories are shown after so many minutes of absence, 0 never, `last: 1..12` (4) how many (D107) |
| `focus` | string | O | concentration: `off short usual long` (game rule `mceFocus`, D126) |
| `map` | string | O | the map of the player: `off mist table paper night` (game rule `mceMap`, D126) |
| `fine` | action[] | O | the same parts in every detail (D199): `wounds hunger bag focus map growth purse belt outdoors`, each as its action (§9); such an entry goes before the word above. `[{"type": "hunger", "days": 5}]` |
| `trade` | string | O [`fragments`] | how villagers and wandering traders trade (game rule `mceTrade`, D205): `fragments` in the window of the mod for fragments in place of emeralds, `emeralds` there for emeralds, `off` as in the game |
| `stall` | string | O | the place where they trade: `wagon hold jars`; without it one that suits their craft |
| `swaps` | `[{ "missing": id, "use": id }]` | O | what is used in all files of the story while the thing `missing` (item, block, being, effect, sound) is not there, as its mod is not installed (D202) |
| `sky` | string | O | sky and light of the world (game rule `mceSky`, D198): `off` as in the usual game, `sky` colours and clouds without shadows, `usual` also shadows of the sun and coloured light of lamps, `strong` the same, stronger |
| `belt` | string | O | what is at the bottom of the screen (game rule `mceBelt`, D101): `glass rail game none` |
| `growth` | string | O | skills (game rule `mceGrowth`, D130): `off`, `story` memories only from the story, `long usual short` how long they last: 180, 90, 45 minutes of play |
| `fragments` | string | O | the money of the mod (game rule `mceFragments`, D168): `off`, `story` only what the story gives and lays out, `rare usual often` some are found on the way every 25, 12, 5 minutes |
| `moves` | `{ "on": true, "idle"?, "walk"?, "run"?, "sneak"?, "air"?, "climb"?, "water"?, "lively": true }` | O | how the player moves, seen from outside (game rule `mceMoves`, D144): an animation for each; a left out one is as the mod has it, `mce:none` as the game has it; `on: false` everything as the game has it. `lively: false` stands without small movements. The keys of `air` go from flying up (0) over the top (10) to falling (20), not with the time |
| `face` | `{ "eyes": true, "brows": true, "mouth": true }` | O | what moves in the face of the player, each for itself (D156); without this field nothing does (D187); a character the player plays has the `face` of its own model. Every player may switch off more for themselves in the settings of the mod |
| `chapters` | list of Chapter | O [`[]`] | ordered |
| `endings` | list of Ending | O [`[]`] | shown in the journal, unknown ones as "???" |

Chapter: `{ "id": "ch1", "title": key, "entry": ref, "unlock": Expr?, "music": sound id? }`; `music` plays over and
over from the beginning of the chapter (§9.1, `music`).
Ending: `{ "id": "good", "title": key, "text": key? }`. Chapters and endings of a story share their ids;
elsewhere they are called `<story>:<id>`.

```json
{ "schemaVersion": 1, "id": "demo:main", "title": "mce.story.demo.title",
  "author": "Lyra Studio", "version": "1.0.0", "mce": ">=1.0",
  "start": { "scene": "demo:prologue/crash" },
  "chapters": [ { "id": "ch1", "title": "mce.story.demo.ch1", "entry": { "scene": "demo:prologue/crash" } } ] }
```

---

## 4. Variables - `variables.json`

| Field | Type | R/O | Notes |
|---|---|---|---|
| `schemaVersion` | int | R | |
| `variables` | list of VarDecl | R | |

VarDecl:

| Field | Type | R/O | Notes |
|---|---|---|---|
| `id` | id | R | unique across all packs |
| `type` | `bool\|int\|float\|string\|enum` | R | |
| `scope` | `global\|world\|player\|quest` | R | `global` = server-wide, survives world switch in SP; `world` = per save; `quest` = reset when its quest restarts |
| `quest` | id | R if scope=quest | owning quest |
| `default` | matches type | R | |
| `values` | list of string | R if type=enum | |
| `min` / `max` | number | O | int/float only, clamped on set |
| `flag` | bool | O [`false`] | bool shown as "flag" in editor and `flag()` function |

```json
{ "schemaVersion": 1, "variables": [
  { "id": "demo:reputation/lyra", "type": "int", "scope": "player", "default": 0, "min": -10, "max": 10 },
  { "id": "demo:met_lyra", "type": "bool", "scope": "player", "default": false, "flag": true },
  { "id": "demo:weather_mood", "type": "enum", "scope": "world", "values": ["calm", "storm"], "default": "calm" } ] }
```

---

## 5. Expressions (`Expr`)

A typed tree. Evaluated by our interpreter, pure, no side effects. Type-checked at load against
variable declarations.

### 5.1 Node forms

| Form | Meaning |
|---|---|
| `true`, `3`, `1.5`, `"calm"` | literal |
| `{ "var": id }` | variable value |
| `{ "op": "<op>", "args": [Expr, ...] }` | operator; arity checked |
| `{ "all": [Expr...] }` / `{ "any": [Expr...] }` | n-ary and / or (empty `all` = true, empty `any` = false) |
| `{ "not": Expr }` | negation |
| `{ "var": id, "op": ">=", "value": 2 }` | shorthand for `{op, args:[{var}, value]}` |
| `{ "fn": "<name>", ...named args }` | whitelisted function |

Operators: `== != > >= < <=` (any comparable, same type), `and or not` (bool),
`+ - * / %` (int/float; int division truncates; division by zero → `0` + runtime warning once).

### 5.2 Functions (whitelist; unknown name = load error)

| fn | Args | Returns |
|---|---|---|
| `has_item` | `item: id`, `count: int [1]`, `tag: bool [false]` (item is a tag) | bool |
| `flag` | `id: id` | bool (shortcut for a bool var) |
| `var` | `id: id` | value (same as `{ "var": id }`) |
| `quest_state` | `id: id` | enum `not_started\|active\|completed\|failed` |
| `hour` | `from: 0..24`, `to: 0..24`; over midnight too (D88) | bool |
| `looped` | `times: 1`, how often the day has begun again (D88) | bool |
| `hidden` | 1 while the player hides (D110) | int |
| `lens` | 1 while the player looks through something that shows more (D115) | int |
| `lit` | 1 while something in the hands of the player gives light (D111) | int |
| `hunted` | 0 nobody looks for the player, 1 somebody does, 2 somebody sees them (D110) | int |
| `fear` | how afraid the player is, 0 to 100 (D94) | int |
| `wounds` | `part?`; how bad the wound is, 0 to 3; without a part the worst one (D96) | int |
| `bond` | `npc: id`; how close the character is, 0 to 100 (D104) | int |
| `far_from` | `npc: id`; blocks to the nearest such character, 9999 when none is within 128 blocks (D150) | int |
| `talked` | `npc: id`; how many talks with it have been heard to the end (D178) | int |
| `away` | `npc: id`; days of the game since the last talk with it, very many when there was none | int |
| `score` | `board`: a list of points of the game (`/scoreboard objectives`); how many the player has in it (D202) | int |
| `since` | `event: id`; minutes of play since the event happened, very many when it has not | int |
| `hunger` `health` `armor` `light` `height` `xp` `luck` `purse` | the player: 0 to 100; armour 0 to 20; light at the eyes 0 to 15; y; level; 1 to 100, thrown once a day; fragments with them | int |
| `still` `awake` `day` `deaths` `mobs` | seconds without a step; hours of the game without sleep; day of the world; deaths; monsters within 16 blocks | int |
| `weather` | `is: clear\|rain\|snow\|thunder` where the player is | bool |
| `moon` | `is: full\|waning\|new\|growing` | bool |
| `spot` | `is: outside\|roof\|underground\|dark\|bright\|water\|deep` | bool |
| `doing` | `is: sneaks\|runs\|swims\|climbs\|glides\|rides\|sleeps\|burns\|shield` | bool |
| `biome`, `dimension` | `is: id` or `#tag` | bool |
| `holds`, `wears` | `item: id` or `#tag` | bool |
| `mod` | `is: id` of a mod that is installed (D202) | bool |
| `advancement` | `is: id` of an advancement the player has, also one of a mod or a data pack (D202) | bool |
| `stands_on`, `looks_at` | `block: id` or `#tag` | bool |
| `happened`, `heard`, `chose` | `event: id`; `dialogue: id`; `answer` of a talk | bool |
| `dead` | `npc: id` has died and no other one of its kind is in the world (D182). It lives again when it is put somewhere or the story begins anew | bool |
| `block_at` | `pos`, `anchor?`, `block: id` or `#tag` stands there | bool |
| `powered`, `open_at`, `lit_at` | `pos`, `anchor?`: has power, is open, burns | bool |
| `chest_has`, `lies` | `pos`, `anchor?`, `item`, `count`: in a chest; on the ground within `range` | bool |
| `npc_does` | `npc`, `is: walks\|stuck\|stands\|talks\|errand\|fights\|follows\|leads`: what the nearest such character does now; `stuck`: no way leads there (D245) | bool |
| `npc_holds` | `npc`, `item: id` or `#tag` in one of its hands (D245) | bool |
| `npc_at`, `player_at`, `all_at` | `pos`, `anchor?`, `range`; `npc` for the first; `all_at`: every player of the world | bool |
| `growth` | `id: skill`, `kind?`; how many memories are in the skill (D109) | int |
| `role_open` | `role: id`: the player may look at and play this character (D257) | bool |
| `role_points` | `role: id`: points the character has to learn with | int |
| `role_step` | `role: id`, `step: string`: how often this was learned | int |
| `objective_done` | `quest: id`, `objective: string` | bool |
| `distance_to` | `target: "anchor:<id>"\|"actor:<id>"\|[x,y,z]` | float (blocks) |
| `player_count` | `range: float [-1]` (`-1` = whole server) | int |
| `knows` | `npc: id` | bool - player was introduced to the NPC |
| `together` | `npc: id?`, `how: string?` | bool - the player holds, carries or hugs somebody now (§8.2); without `how` also when they are a companion |
| `reached` | `id: <story>:<chapter or ending>` | bool - the player reached the chapter or found the ending |
| `has_note` | `note: id` | bool - the player has found the note (§9a) |
| `standing` | `folk: id` | float - 0 to 100, what the group thinks of the player (§9i) |
| `folk_news` | `folk: id` | bool - one of them is on the way to tell about the player |
| `seen` | `npc: id?` | bool - a character that keeps watch has spotted the player (§8.3) |

Evaluation context: the evaluating player (may be absent for global triggers → player-scoped
vars and `has_item` evaluate to their default/false and a validator warning is raised for that
usage).

```json
{ "all": [
  { "var": "demo:reputation/lyra", "op": ">=", "value": 2 },
  { "not": { "fn": "has_item", "item": "minecraft:iron_sword" } },
  { "op": "==", "args": [ { "fn": "quest_state", "id": "demo:find_lyra" }, "active" ] } ] }
```

---

## 6. Dialogue graph - `dialogues/<path>.json`

| Field | Type | R/O | Notes |
|---|---|---|---|
| `schemaVersion` | int | R | |
| `entry` | node id | R | |
| `participants` | list of id | O | NPC ids; used for portraits and look-at |
| `settings` | object | O | `{ "typewriterCps": 40, "autoAdvance": false, "skippable": true, "presentation": "screen" }`; `presentation`: `screen` = dialogue box (player stops), `hud` = lines over the hotbar while the player keeps moving (lines advance by themselves, hotbar keys 1-9 pick options); `letters [soft]`: `soft none`, whether a sound is heard while the letters of a line without `voice` come (D216); `film [false]`: with `screen` the camera shows the talk by itself - both, over the shoulder, the face (D63); a living talk (`hud`, D148): `hands [calm]`: `quiet calm lively` how much who speaks moves without a remark, `meanwhile [own]`: `own stay follow` what they do while the player walks about, `away [wait]`: `wait go_on end` when the player is more than `far [14]` blocks away, `calls: key[]` what is called after them then; nothing is called while the player is so far that nobody could hear it (D183) |
| `nodes` | list of Node | R | unique `id` per graph |
| `editor` | object | O | `nodes`: where each node stands on the canvas, `{ "hello": [200, 0] }`; ignored by runtime |

Common node fields: `id` (R), `type` (R), `next` (node id, where the node has one output).

| type | Extra fields |
|---|---|
| `start` | - (optional explicit entry marker) |
| `line` | `speaker: id?` (`player` = the player's own words; without it nobody is named: a voice over the picture, D150), `to: id?` whom it is said to (without it the player), `acts: Cue[]` what happens at a word (below), `text: key`, `portrait: string?`, `voice: sound id?`, `ticks: int?` (auto-advance delay), `introduce: bool [false]` (the speaker tells their name: revealed from this line on), `anim: id?`, `mood: Mood?` (§8.1), `next` |
| `act` | `acts: Cue[]`, `next` - something is done without words, one after another (D147) |
| `until` | `when: Expr`, `npc: id?`, `says: key[]`, `every: 20` seconds, `timeout: int?`, `timeoutNext: node id?`, `next` - the talk goes on when it is so; `npc` reminds of it with the next of `says` (D148) |
| `reveal` | `npc: id`, `next` - introduces an NPC without a line |
| `choice` | `prompt: key?`, `timeout: int?` (ticks), `timeoutNext: node id?`, `options: Option[1..6]`, `signs: heads` (or `mirror`, `spark`) how the answers of the head are shown (D123), `vote: Vote?` what the majority says happens (D204) |
| `branch` | `cases: [{ "if": Expr, "next": id }]`, `else: id` |
| `set` | `var: id`, `op: "=\|+=\|-=\|toggle"`, `value: Expr`, `next` |
| `give` | `item: id`, `count: int [1]`, `take: bool [false]`, `next` |
| `quest` | `quest: id`, `action: "start\|advance\|complete\|fail"`, `objective: string?`, `next` |
| `scene` | `scene: id`, `wait: bool [true]`, `next` |
| `lead` | `npc: id`, `path: [vec]` (1-64), `anchor: name?`, `speed: float [1.0]`, `distance: float [6]`, `wait: bool [false]` (go on when the animation is over), `next` | NPC walks the path (offsets from the NPC, or anchor space), waits for the player (D12) |
| `do` | `do: Action[]` (§9.1), `wait: false`, `next`. With `wait` the script goes on when the player is through with it: a place is reached, a fight won, a riddle solved, a quest that is begun there completed; what was lost begins anew (D215) |
| `teleport` | `pos: vec`, `rot: [pitch,yaw,0]?`, `anchor: name?` (default: the scene/dialogue anchor), `next` |
| `wait` | `ticks: int`, `next` |
| `camera` | `view: face\|shoulder\|both\|wide\|me\|eyes`, `npc: id?` (without it the last speaker), `blend: ticks [0]`, `next` - what the camera shows from now on; `me` is the player, `eyes` gives the picture back to them. Nothing happens with `presentation: hud` |
| `sound` | `sound: id`, `category: "music\|ambient\|voice\|sfx"`, `volume: float [1]`, `next` |
| `animation` | `target: "actor:<id>\|player"`, `anim: id`, `wait: bool [false]`, `next` |
| `spawn` / `despawn` | `npc: id`, `actor: string`, `pos: vec` (spawn only), `next` |
| `checkpoint` | `name: string` (unique per project), `next` |
| `end` | `ending: id?` (project ending; absent = just close dialogue) |

Cue (D147), what happens before word `at [0]` of a line, or in turn in an `act`:

| act | Fields |
|---|---|
| `look` | `to`: `player`, a character, `away`, `down`, or `pos` + `anchor?`; `head: bool` only the head turns |
| `pose` | `anim: id?` stays in it until the next one; without it as usual again |
| `move` | `anim: id` once |
| `face` | `mood` or `anim` (an animation of the face alone); `seconds`: so long; `stays: true`: after the talk too, until something else is told; without both as long as the talk lasts (D253) |
| `hold` | `item: id?` in the hand; without it the hand is empty |
| `go` | to `pos` + `anchor?` or `to` somebody, `speed [0.8]`, `anim: id?` how they go; waits for somebody who is not there yet or is in another world (D228) |
| `use` | `pos` + `anchor?`, `how` as in `errand` (sit, open, work, out ...), `item?`, `anim?`, `seconds?` |
| `follow` | goes along with `to` |
| `give` | `item` to `to` (the player without it); without `item` what they hold. Who is too far goes there first (D242) |
| `take` | `item` from `to` (the player without it) into the own hand; from a character without `item`: what they hold (D220) |
| `come` / `leave` | is there from now on / goes to `pos` and is gone |
| `free` | does its own things again |
| `wait` | `seconds [0.7]` of silence; with `who`: until this character has done everything they were sent for (D243) |
| `view` | `view` of the camera, not with `hud` |
| `do` | `do: Action[]` |

`who` is who does it, without it who speaks. Inside a line, as between lines, everything after `go`, `use`, `leave`, `give` and `take`
waits until it is done: the words stop at that word, the next deeds come one after another. `meanwhile: true`: nothing waits for it, one
walks and talks; `wait` with `who` at a later word or line is the place from which it is waited for after all.

A `line` may have `instead: [{ "if": Expr, "text": key, "mood"?, "anim"?, "voice"?, "acts"? }]`, up to 12 other words: the first that fits is said (D176).

Option:

| Field | Type | R/O | Notes |
|---|---|---|---|
| `text` | key | R, O with `by` | without it the usual name of the gesture |
| `by` | `nod`, `shake`, `away`, `silent` | O | answered with the head, not with words (D123); `silent` is taken when the time is over, 120 ticks without `timeout` |
| `next` | node id | R | |
| `icon` | id | O | item id or `mce:icon/<name>` |
| `require` | Expr | O | false → hidden, unless `showDisabled` |
| `showDisabled` | bool | O [`false`] | show greyed with `disabledReason` |
| `disabledReason` | key | O | |
| `once` | bool | O [`false`] | hide after picked once (per player) |
| `consequences` | list of Action (§9.1) | O | applied before jumping |

**Vote** (D204): `{ "time": 400, "tie": "random", "reach": 48 }`, all of it optional. Everybody within `reach` blocks who is not in
another talk sees the question and has a voice; alone it is an ordinary choice. `time` is how many ticks there are after the
first voice; `timeout` of the choice, if there is one, is the time for all of it. `tie`, when two answers have as many voices:
`random`, `first` (what was said first), `asked` (what the one says who has the talk). A voice can be changed until it is decided.
`consequences` of the answer happen to everybody who was asked, the talk goes on for those who have it. `require` is looked at
for the one who has the talk. In a scene `reach` means nothing: whoever watches has a voice.

Validation (load): unreachable nodes, dangling `next`, cycles that contain no `choice`/`wait`/
`line` (infinite instant loop), choice with all options possibly false and no `timeoutNext`,
missing keys/assets, duplicate ids.

---

## 7. Scene (timeline) - `scenes/<path>.json`

| Field | Type | R/O | Notes |
|---|---|---|---|
| `schemaVersion` | int | R | |
| `duration` | int ticks | R | |
| `mode` | `global\|per_player\|live` | O [`global`] | `live`: it happens in the open world, everybody within `reach` sees the same moment and goes on as before (D200, §7.11); `global`: everyone free within 48 blocks of the anchor watches together, players who log in nearby join at the current tick; `per_player`: only the player who started it |
| `anchor` | name `[a-z0-9_]+` | O | anchor name; binding sceneId → anchor pos + dimension lives in world SavedData. In another world (a location, D214) or farther than 128 blocks: the players are taken there and brought back afterwards |
| `stays` | bool | O [`false`] | they are not brought back (D214) |
| `skippable` | bool | O [`true`] | skip requires confirm |
| `restoreWorld` | bool | O [`true`] | WorldStateService restores on finish |
| `letterbox` | float 0..0.25 | O [`0`] | fraction of screen height per bar |
| `perspective` | `first\|third` | O [`third`] | default for camera keys |
| `others` | `ghost\|show\|hide\|nobody` | O [`ghost`] | players who take no part in the scene: blue glass, as they are, not seen (D151); `nobody`: not even the one who watches, when they have no part. In a location `ghost` means `nobody` (D214) |
| `ownHands` | bool | O [false] | the hero keeps in the hands what the player really holds. Else the hands are empty until a `hold` key gives something; while the player takes part (§7.6) and in a live scene it is always their own (D239) |
| `actors` | list of ActorBinding | O | `{ "id": "lyra", "npc": "demo:lyra", "spawn": vec?, "despawnAtEnd": true }` |
| `props` | list of Prop | O | things the scene moves, see §7.8 |
| `next` | id | O | queued scene (no nesting) |
| `always` | bool | O [`false`] | it goes on by itself at its `anchor`, over and over, see §7.9 (D76) |
| `when` | condition | O | only with `always` or `live`: while it holds for the player |
| `reach` | 16..2000 blocks | O [`160`] | how far around the anchor a `live` scene is seen; height does not count |
| `editor` | object | O | `steps`: what steps the scene was made of and which keys they made (D121); ignored by runtime |
| `tracks` | list of Track | R | |

Track: `{ "type": "<type>", "target": "<actor id>"?, "muted": false, "keys": [Key...] }`.
Every key has `t` (int, R). Keys sorted by `t`; equal `t` keeps file order.

### 7.1 Easing
`linear | step | easeIn | easeOut | easeInOut | smooth | custom:<id>` (custom curves = cubic bezier
`[x1,y1,x2,y2]` declared in `project.json` → `curves` map). Ease applies to the segment **from
this key to the next**.

### 7.2 Track types

| type | target | Key fields | Kind |
|---|---|---|---|
| `camera` | - | see §7.3 | state |
| `actor` | actor id or `player` | `pos: vec`, `rot: [pitch,yaw,roll]?`, `ease`, `lookAt: target?`, `smooth: bool [false]`, `gait: animation id?`, `with: actor id\|player\|prop id?` | state |
| `prop` | prop id | see §7.8 | state |
| `anim` | actor id or `player` | `anim: id`, `loop: bool [false]`, `speed: float [1]`, `part: all\|upper\|lower\|face [all]`, `mirror: bool [false]`, `from: int [0]`, `blend: int?` | state (current clip) |
| `audio` | - | `sound: id`, `category`, `volume [1]`, `pitch [1]`, `fadeIn [0]`, `fadeOut [0]`, `pos: vec?` (3D if set), `duck: 0..1?` (how loud music, records and ambience stay while it sounds), `from: ticks [0]` (left out at the beginning of the file), `ticks: int?` (how long it is heard; without it to its end or the end of the scene) (D186), `levels: [{t, volume}]` (points of loudness, `t` in ticks from its beginning, `volume` 0..1; between two of them it goes over evenly, `fadeIn` and `fadeOut` lie over them) (D188) | one-shot |
| `sky` | - | see §7.10 | state |
| `planet` | any name | see §7.10 | state |
| `subtitle` | - | `text: key`, `speaker: id?`, `ticks: int`, `mood: Mood?` | state (visible window) |
| `text` | - | `text: key`, `ticks: int`, look of §7.12 | state (visible window), several at once |
| `event` | - | `action: shake\|fade\|flash\|particle\|effect\|hold\|touch\|do\|set\|dialogue\|checkpoint\|control\|look\|jump\|speed\|filter\|blur`, action params | one-shot (`hold`, `touch`, `set`, `checkpoint` are state) |
| `world` | - | `action: time\|weather\|block`, params (`time: int`, `weather: clear\|rain\|thunder`, `pos`, `block: state string`) | state |

Event params: `shake {power: 0..1, ticks}`, `fade {color: "#000000", in, hold, out}`,
`flash {color, ticks}`, `particle {particle: id, pos, count, spread}`,
`set {var, op, value}`, `do {do: Action[]}` (§9.1, for every player of the scene; a `pos` without `anchor` is counted from the scene, D77), `dialogue {dialogue: id, wait: bool}` (pauses timeline while open),
`checkpoint {name}`, `effect {effect: id, ticks?, on: target?, at: spot?, pos [0,0,0], scale [1], turn [0]}` (`turn`: degrees) - see §9b,
`hold {actor, item: id, off: bool [false]}` (an item in the right or the other hand until the next
such key; `minecraft:air` empties it), `touch` - see §7.5.

### 7.4 Bodies in a scene (D25)

- **Layers.** Several `anim` tracks may have the same target. A later track lies over the earlier
  ones, bone by bone: walking, `mce:talk` with `"part": "upper"` and a face can go on at once.
- **Walking.** A moving actor walks by itself: steps follow the distance, so feet do not slide. Faster
  than 0.17 blocks per tick it runs. `gait` names one cycle of another walk (`mce:walk_sad`,
  `mce:sneak` or your own). Without `rot` an actor faces where it goes.
- **Poses.** A track `pose` (target: actor id or `player`) poses the body in the scene itself (D43). Key:
  `rot`, `pos`, `face`, `facePos`, `faceSize` as in an animation (§8a), `ease?`, `free: bool [false]` - from here on the body moves by itself.
- `smooth` goes through the keys without a stop at each.
- `with` counts `pos` and `rot` from another actor: forward, up, right. Two people side by side are
  one path and one key.

### 7.5 Touch

`{ "t": 0, "action": "touch", "actor": "marko", "to": "lyra", "at": "left_shoulder", "ticks": 40 }`

| Field | Type | R/O | Notes |
|---|---|---|---|
| `actor` | actor id or `player` | R | who reaches out |
| `hand` | `right\|left\|both` | O [`right`] | |
| `to` | actor id, `player` or prop id | one of `to`, `pos` | whom or what they touch |
| `at` | `right_hand left_hand right_shoulder left_shoulder right_cheek left_cheek head chest back waist` | O [`right_shoulder`] | where |
| `pos` | vec | one of `to`, `pos` | a place instead: a door handle, a rope |
| `offset` | vec | O [`[0,0,0]`] | forward, up, right of the one who touches |
| `mutual` | bool | O [`false`] | both do it; hands meet half way |
| `ticks` | int | R | how long, `blend` included |
| `blend` | int | O [`8`] | ticks to reach out and to let go |

An arm is about 0.55 blocks long. For a handshake stand 0.8-0.9 apart, for a hug about 0.5; farther
away the hand only reaches towards the spot.

### 7.6 The player takes part (D27)

`{ "t": 40, "action": "control", "mode": "hold", "ticks": 120, "keys": [ { "key": "forward", "text": key } ] }`

The scene stops at `t`, shows the keys and goes on the way the player says.

| Field | Type | R/O | Notes |
|---|---|---|---|
| `mode` | `choose\|hold\|mash` | O [`choose`] | pick a key; hold a key to go on; press many times |
| `keys` | list of Input | R | `key`: `forward back left right jump sneak sprint use attack drop inventory swap 1 2 3 4` (what the player has bound to it); `text`; `back`: holding it goes backwards; `then`: Outcome |
| `ticks` | int | O [`0`] | the length of the piece that is controlled |
| `text` | key | O | a title over the keys |
| `time` | int | O [`0`] | ticks to react in, `0` = no limit. One key with a limit is a quick time event |
| `speed` | float 0..4 | O | how fast the piece runs while choosing or holding |
| `presses`, `slip` | int, float | O [`8`, `0`] | for `mash`: presses for the whole piece, ticks it slides back meanwhile |
| `cursor` | bool | O [`false`] | for `choose`: the answers stand on the screen and are picked with the mouse (the keys work too) |
| `vote` | Vote | O | for `choose`: everybody who watches has a voice, the majority decides (D204) |
| `then` / `else` | Outcome | O | when the piece is done / when the time ran out |

Outcome: `{ "go": "<checkpoint>", "scene": id, "do": [Action] }`, all optional.

**A choice with a cursor (D36).** With `"cursor": true` an Input has two more fields:

- `spot`: a target or a place the answer stands over. Without it the answers stand in a row below.
- `hover`: a list of what happens while the cursor is near this answer. The nearer, the more of it is
  seen; right over the answer it is all there. Moving the cursor away takes it back.

| Hover field | Type | R/O | Notes |
|---|---|---|---|
| `who` | actor id, `player` or prop id | O [`player`] | who does it |
| `to`, `at` / `pos` | as in touch | O | where the hand goes |
| `hand`, `offset` | as in touch | O | |
| `power` | float -1..1 | O [`1`] | how much of the way; below zero the hand goes away from there |
| `anim`, `part`, `mirror` | as in `anim` keys | O | an animation, always in a loop |
| `move`, `rot` | vec | for a prop | how far the thing shifts and turns |

```json
{ "t": 120, "action": "control", "cursor": true, "keys": [
  { "key": "1", "text": key, "then": { "go": "take" }, "hover": [ { "to": "sword" } ] },
  { "key": "2", "text": key, "then": { "go": "leave" }, "hover": [ { "to": "sword", "power": -0.5 } ] } ] }
```

- `look {ticks, yaw [60], pitch [35]}`: the player turns their head in a first person shot.
- `jump {to: "<checkpoint>", when: Expr?}`: goes to a checkpoint, to leave a branch.
- After a branch begins, give every track it uses a key at its start. Otherwise bodies and the camera
  come from the key of the branch before it in time.

### 7.7 Time and picture (D27)

- `speed {speed: 0.05..4, ticks, blend [4]}`: slow or fast motion. `ticks` count in scene time.
- `filter {look, ticks, power [1], to: 0..1?, color: "#rrggbb"?, blend [10]}`: `look` is one of `grey`, `sepia`, `cold`, `warm`, `noir`, `dream`, `danger`, `faded`, `vivid`, `night`, `horror`, `tint`, `negative`, `night_vision`, `old_film`, `vhs`, `pixels`, `drunk`, `underwater`, `sketch`, `comic`, `tunnel`, `heat`.
  With `to` the strength goes evenly from `power` to it. `color` is for looks that have a colour. Up to four at once.
- `blur {ticks, on: target?, power [0.6], blend [10]}`: what is nearer or farther than `on` is blurred;
  without `on` the whole picture is.

Players can turn filters and blur off in the settings of the mod.

### 7.8 Things (D35)

A scene can move things with people or without anybody. Say what there is in `props`, and move it with a
track of type `prop` whose `target` is the id.

Prop: `{ "id": "sword", "item": "minecraft:iron_sword", "pivot": vec? }` with exactly one of these, or with
`light` alone or next to one of them (§7.9)

| Field | What it is | Where its `pos` is |
|---|---|---|
| `item` | an item | its middle; unturned the picture faces forward, `rot: [-90, 0, 0]` lays it flat |
| `block` | a block state string | the middle of its floor |
| `entity` | an entity without a mind: a cart, a boat, a mob that stands still | its feet |
| `blocks` | `{from, to}`: a piece of the world, a box of up to 64000 blocks, 24000 of them not air | `[0,0,0]` is where it stands |

Ids may be from any mod. `data` (O, D48) is what makes this one special, as the game writes it (SNBT, up to
16000 letters): components of an item (`"{\"minecraft:enchantment_glint_override\":1b}"`), data of a block
entity or of an entity. Not for `blocks`. A thing whose mod is missing or fails to draw is left out.

`pivot` is the point it turns around, from that place: the hinge of a door, the hook of a lamp. Blocks
turn around their middle when there is none.

Key of a `prop` track:

| Field | Type | R/O | Notes |
|---|---|---|---|
| `t` | int | R | |
| `pos` | vec | O [`[0,0,0]`] | forward, up, right of what it is tied to; of the scene when it is tied to nothing |
| `rot` | `[pitch,yaw,roll]` | O [`[0,0,0]`] | from 0 to 720 is two full turns |
| `scale` | number or vec | O [`1`] | |
| `on` | actor id, `player` or prop id | O | tied to somebody or something |
| `at` | spot of a body, see §7.5 | O | in a hand an item sits the way held items do; without `at` it goes along with the feet |
| `block` | vec | O | tied to the top of this block |
| `ease`, `smooth` | | O [`easeInOut`, `false`] | as for actors |
| `hidden` | bool | O [`false`] | not seen until the next key |
| `power`, `color` | 0..10, `#rrggbb` | O | only for a thing with `light`: how it shines from here, until another key says otherwise (D76) |

| `apart` | 0..1 | O [`0`] | only for `blocks`: how far it has gone to pieces (D186) |

- `breaks` of a prop with `blocks`: `up` (usual: it comes loose from the top and rises in lumps), `fall` (it sinks where it stood),
  `blast` (to all sides). The pieces turn and go on slowly by themselves.
- Between two keys with different ties the thing goes from one to the other, wherever both are at that
  moment: from a table into a hand that moves, from a hand into another one.
- A prop can be named wherever the scene points at somebody: `"target": "actor:sword"`, `lookAt`, `with`
  (an actor rides on a cart), `touch.to` (a hand takes it), `blur.on`.
- `blocks` are taken away only from what the viewers see. The world itself stays whole, so people still
  bump into them, and everything is back when the scene ends. Not so with `solid: true` in a scene with `mode: live` (D276): the
  piece really leaves its place, players stand and walk on it wherever it is, and `after` says where its blocks are when the scene
  is over: `back` (usual), `lands` (where it was brought, turned by whole quarters; known to the story, so a new beginning undoes
  it), `gone`. 24000 blocks at most that are not air.
- `target: {hits: 3, wide: 0.8}` of a prop in a live scene (D278): players strike it by hand and with anything that flies, until it
  has had `hits` blows of all together and breaks. What can be struck is a ball around the point it turns around, `wide` blocks to
  each side, as large as the thing at that moment. A broken one is the deed `target` with the `id` of the prop.

### 7.9 Light, and scenes that stand in the world (D76)

`light` of a prop or of a character (§8). A prop with nothing but `light` is a lamp that cannot be seen itself.

| Field | Type | R/O | Notes |
|---|---|---|---|
| `color` | `#rrggbb` | O [`#ffd9a0`] | |
| `power` | 0..10 | O [`1`] | |
| `range` | 1..48 blocks | O [`8`] | |
| `cone` | 5..170 degrees | O | a beam that wide along the way it is turned; without it, light to all sides |
| `edge` | 0..1 | O [`0.35`] | how soft the edge of the beam is |
| `haze` | 0..4 | O [`1`] | how much the beam is seen in the air |
| `shadow` | bool | O [`true`] | blocks and bodies stop it |
| `flicker` | 0..1 | O [`0`] | like a flame |

A lamp can be tied to a hand or to another thing with `on` and `at`, like any prop. At most 24 lamps are drawn at once,
the 12 nearest of them with shadows.

A scene with `always` is not watched, it is simply there: everyone within 112 blocks of the anchor whose story lets `when`
hold sees it, and nobody loses the camera or the keys. It runs by the time of the world, so all players see the same
moment. Only `prop`, `audio`, `sky`, `planet` and `event` tracks (effects) are shown; it must have an `anchor`. Its sky comes in
three seconds when somebody comes near.

### 7.10 The sky, and another land in it (D186)

A track `sky` has the place of the sky of the game while the scene is on. Between two keys everything goes over evenly.

| Field | Type | R/O | Notes |
|---|---|---|---|
| `look` | `usual ash dusk blood midnight storm dawn empty` | O [`usual`] | ready colours; `usual` is the sky of the world |
| `low`, `middle`, `high`, `glow`, `light` | `#rrggbb` | O | own colours: at the horizon, above it, overhead, of the bright place at the horizon, of the light on the ground |
| `turn` | degrees | O [`0`] | where the bright place is, to the right of straight ahead |
| `clouds` | 0..1 | O [`0.4`] | heaps of blocks; a land that is near pushes them apart |
| `haze` | 4..2000 blocks | O | how far one sees |
| `stars` | 0..1 | O | |

A track `planet` is a land in the sky, made of blocks; `target` is its name, there may be several.

| Field | Type | R/O | Notes |
|---|---|---|---|
| `near` | 0..1 | O [`0.3`] | every step nearer looks as much larger as the one before; at 1 its houses hang overhead |
| `turn`, `up` | degrees | O [`0`, `30`] | to the right of straight ahead, over the horizon |
| `spin`, `tilt` | degrees | O [`0`] | which side of it is seen |
| `sun` | degrees | O [`60`] | light from the side; the dark side has lit windows |
| `lights` | 0..3 | O [`1`] | those windows |
| `crack` | 0..1 | O [`0`] | its plates part and sink; between them it goes down to the fire |
| `mist` | 0..1 | O [`0.3`] | how much the air hides it, more at the horizon |
| `tone` | 0..1 | O [`0.75`] | how much it stands in the air of this sky: it takes its colours, its lower part melts into the haze (D195) |
| `air` | `#rrggbb` | O [`#bcd8ff`] | the glow around it |
| `land` | name | O [`earth`] | `earth burnt frozen dead`, or an own one, see below; holds until another key names one |
| `size` | 48..1200 blocks | O [`160`] | across; a large one has more small things on it, on a small one every block is seen |
| `hidden` | bool | O [`false`] | not seen until the next key |
| `ease` | easing | O | how it goes to the next key; left out, it goes evenly through all of them and never faster than the keys want (D188) |

An own land is `assets/<ns>/sky/<name>.json`: `{ "map": "<ns>:textures/sky/<name>.png", "blocks": [40 pictures of blocks] }`,
beginning with one of the ready ones is the shortest way. The blocks by their number: 0-12 kinds of ground, 13 yards of houses,
14 streets, 15 ground beside a crack, 16-18 leaves, 19-20 trunks, 21-23 walls of houses, 24 stone walls, 25 walls of tall houses, 26 what lies under
the ground, 27-29 roofs, 30 beams, 31 the fire in a crack, 32 plants of dry places, 33-36 coloured layers of ground 8,
37 deep stone, 38 spikes of ice, 39 sails. The last eight may be left out. `map` may also be any picture of a world, twice as wide as high (a
painted map): then each dot takes the block whose colour is nearest.

### 7.3 Camera key

| Field | Type | R/O | Notes |
|---|---|---|---|
| `t` | int | R | |
| `shot` | string | O | any name: a new shot begins here without a cut, the camera comes to it smoothly; the editor writes `pass` (D184) |
| `cut` | bool | O [`false`] | no interpolation from previous key |
| `pos` | vec | R unless `target` | |
| `rot` | `[pitch,yaw,roll]` | R unless `target` | |
| `target` | `actor:<id>\|player\|anchor:<id>` | O | look-at / follow target |
| `offset` | vec | O [`[0,0,0]`] | relative to target in target's local space |
| `follow` | bool | O [`false`] | true = position follows target; false = only look at |
| `fov` | float 10..140 | O [`70`] | |
| `perspective` | `first\|third` | O [scene default] | `first` with `target: player` or `actor:<id>` and no `pos` looks through their eyes and moves with their head; with `pos` the player's body hangs under the camera |
| `smooth` | bool | O [`false`] | goes through the keys without a stop at each |
| `sway` | float 0..3 | O [`0`] | a camera held by hand; 0.5 is calm |
| `ease` | easing | O [`easeInOut`] | |
| `hold` | int | O [`0`] | ticks to stay before next segment starts |

```json
{ "schemaVersion": 1, "duration": 260, "anchor": "crash_site", "letterbox": 0.12,
  "actors": [ { "id": "lyra", "npc": "demo:lyra", "spawn": [0.5, 0, 2.5] } ],
  "tracks": [
    { "type": "camera", "keys": [
      { "t": 0, "shot": "wide_crash", "pos": [12.5, 4.0, -10.2], "rot": [18, -140, 0], "fov": 70, "ease": "easeOut" },
      { "t": 120, "shot": "close_face", "target": "actor:lyra", "offset": [0, 1.6, -2.2], "fov": 55, "cut": true } ] },
    { "type": "actor", "target": "lyra", "keys": [ { "t": 40, "pos": [2.0, 0, 1.0], "rot": [0, 90, 0] } ] },
    { "type": "event", "keys": [ { "t": 118, "action": "shake", "power": 0.4, "ticks": 12 } ] },
    { "type": "subtitle", "keys": [ { "t": 130, "text": "mce.story.demo.prologue.crash.1", "speaker": "demo:lyra", "ticks": 60 } ] } ] }
```

---

### 7.11 Live events (D200)

A scene with `mode: live` takes nobody's camera or keys. Things, bodies, sky, lands, light, words, sounds, filters, flashes and
shakes are shown around the players; `do` in the track `event` happens to every one of them. Who comes later sees it from where
it is now; who watches a scene of their own or talks comes back into it. It has no camera and no controls. A second start while
it goes on does nothing, so any player may set it off. `next` begins another one after it: that is how an event gets stages.

### 7.12 Free words on the screen (D238)

Words anywhere on the screen, also over a black one: names, dates, titles, the last word of a trailer. Track `text`, key:

| Field | Type | | |
|---|---|---|---|
| `text` | key | R | `\n` begins a new line |
| `ticks` | int 1..72000 | R | how long they are there, with coming and going |
| `at` | [x, y], 0..1, or a name | O [0.5, 0.5] | place on the screen, from the left and from the top; the middle of the height of the words. Names: `middle higher lower top bottom top_left top_right bottom_left bottom_right` |
| `size` | 0.5..16 | O [2] | 1 is a letter of the game on a screen 270 points high; the same share of every screen, always whole points |
| `color` | #RRGGBB | O [#FFFFFF] | |
| `align` | `left\|middle\|right` | O [`middle`] | which part of the words stands at `at` |
| `comes` | `fade\|letters\|rise\|grow` | O [`fade`] | |
| `fadeIn`, `fadeOut` | int | O [10] | ticks |
| `gap` | 0..20 | O [0] | more space between letters |
| `wide` | 0.1..1 | O [0.9] | longest line, a share of the screen |
| `bold`, `shade` | bool | O [false], O [true] | |

## 8. NPC - `npcs/<path>.json`

| Field | Type | R/O | Notes |
|---|---|---|---|
| `schemaVersion` | int | R | `2` |
| `name` | key | R | |
| `nameColor` | `#rrggbb` | O [`#ffffff`] | also subtitle speaker colour |
| `unknownName` | key | O | shown instead of `name` until the player is introduced (`introduce` line, `reveal` node/action) |
| `model` | Model | R | see below |
| `portraits` | map string → asset path | O | `{ "neutral": "demo:mce/portraits/lyra_neutral.png" }` |
| `nameplate` | `always\|near\|never` | O [`near`] | name over the head; players can also turn all names off |
| `bubbles` | bool | O [`true`] | barks over the head; `false` shows them above the hotbar |
| `lookAt` | `{ "range": 6.0, "headOnly": true }` | O | |
| `dialogue` | id | O | started on interact |
| `talks` | `[{ "dialogue": id, "require": Expr?, "often": "always\|once\|day", "mark": false }]` | O | talks that go before `dialogue`: the first that can begin now. `mark`: a sign over the head (D179) |
| `looks` | `[{ "require": Expr, "model": Model, "name": key? }]` | O | another look while it is so, the first that fits, for each player (D179) |
| `bond` | `{ "start": 0, "names": [{ "from": 0..100, "name": key }] }` | O | how close it is at the beginning, own names of the steps (D176) |
| `interaction` | `{ "prompt": key, "range": 3.0, "require": Expr? }` | O | |
| `barks` | list `{ "text": key, "voice": id?, "cooldown": int, "require": Expr?, "range": 8.0 }` | O | |
| `patrol` | `{ "points": [vec], "loop": true, "speed": 0.6, "wait": 40 }` | O | points are offsets from the NPC home |
| `speed` | number 0.25 to 3 | O [`1`] | how fast the character walks, a multiplier of every way it goes: patrol, day, routine, leading, chasing and holding a hand (D224). Less is slower, more is faster |
| `day` | `[{ "at": 7.5, "pos": vec, "anchor"?, "turn"?, "anim"?, "dialogue"?, "speed"?, "how"? }]` | O | where the NPC is and what it does from this hour on; goes before `patrol` (D88). `how`: what is done with the block at `pos`, as in `errand` (D118) |
| `routine` | `{ "steps": Step[], "anchor"?, "speed": 0.6, "begins"?, "ends"? }` | O | done over and over (D221), steps as in `errand`; between the hours `begins` and `ends`, else always; goes before `day` and `patrol` |
| `mainhand`, `offhand` | id | O | what it holds from the beginning (D220) |
| `wears` | id[] | O | what it has on: armour goes where it belongs, any other item or block on the head (D249) |
| `mood` | Mood | O | what is on the face while nothing else is (D253) |
| `reacts` | `[{ "to", "item"?, "near"?, "seconds"?, "says": key[], "mood"?, "anim"?, "moves"?, "again": 6, "require"?, "do": Action[], "last": Action[] }]` | O | what the NPC does about the player (D119). `to`: `weapon aim holds wears wound stare light sneak near` (while it lasts), `bump hit steals breaks kills` (once). `item` (or `#tag`): what counts as a weapon, is held or worn. `seconds`: how long it has to last first. `says`: each time the next words, `again` seconds apart. `moves`: `stay back flee come`. `last`: once, with the last words. What is left out is the usual for `to` |
| `invulnerable` | bool | O [`true`] | takes no harm from attacks, except those that bypass invulnerability; a fight or companion keeps its own health instead (D227) |
| `persistent` | bool | O [`true`] | not despawned by vanilla |
| `idle` | animation id | O | how it stands when nothing else happens; without it, it breathes |
| `walk`, `run` | animation id | O | how it goes and runs (D144), usual: `mce:walk` and `mce:walk_brisk` by the speed, `mce:run` |
| `lively` | bool | O [`true`] | shifts the weight, looks about and moves a little while it only stands without an `idle` (D164) |
| `senses` | object | O | keeps watch, see §8.3 |
| `flies` | `{ "height": 1.2, "sway": 0.25 }` | O | keeps so many blocks over its place, goes through the air; patrol points are lifted by `height` (D74) |
| `light` | light, see §7.9 | O | light around it; with `cone` it shines where the character looks (D74, D76) |
| `sign` | text | O | the constellation at a camp: `wolf moth sword stag ship crown owl key flower fish tower hand`, or an own one `"x,y x,y x,y\|0-1 1-2"`: up to 16 stars on a grid of 17, then the lines between them. Left out: one of the ready ones (D104) |
| `aura` | effect id | O | an effect that never leaves it (D74) |
| `seenIf` | condition | O | only players for whom it is true see, hear and meet the character; checked twice a second. Scene actors are always seen |

Model (dispatch on `kind`):
- `{ "kind": "player", "skin": "<asset path>", "slim": false }` - built-in humanoid, always works.
  `bust`: `none` (usual body), `small`, `medium`, `large` - the body of a woman, any skin fits it (D217). `height`: blocks, 1.1 to 2.5, usually 1.8; legs, body and arms get longer or shorter, the head hardly (D218).
- `gender` of the NPC itself, beside `model`: `male` or `female`; a woman's lines without a voice sound higher.
  The skin may be a client resource (`assets/<ns>/...`) or a PNG of 64x64 up to 512x512 in the story pack at
  `data/<ns>/mce/...` (for `demo:mce/skins/lyra.png`: `data/demo/mce/skins/lyra.png`); the
  server sends pack skins to players (D17). The editor puts files there by itself (D56).
  `"face": { "eyes": true, "brows": true, "mouth": true, "marks": {...}, "colors": {...} }`: what moves in the
  face. `marks` (`eyes`, `pupils`, `brows`, `mouth`) are lists of boxes `[x, y, width, height]` on the 8x8 face,
  fractions for finer skins; a part that is not named is looked for in the skin, an empty list means there is
  none. `colors` has the same names and `#rrggbb`; darker pixels stay darker. The editor writes both ("Face...").
  Version 1 had `animate`, `mouth`, `eyes` (one box) and `lips` (a row); it is migrated.
- `{ "kind": "geckolib", "model": id, "texture": id, "animations": id, "scale": 1 }` - a 3D model, drawn with
  GeckoLib (D5, D59). Only `model` is needed: a full asset path ending in `.geo.json`. `texture` and `animations`
  default to the files beside it with `.png` and `.animation.json`. `scale`: 0.05 to 20.
  Files are looked for in the story pack at `data/<ns>/mce/models/` (id `demo:mce/models/fox.geo.json`), which the
  server sends to players, then in resource packs. The editor puts them there from a `.bbmodel`.
  `"glass": true`: seen through where the picture is, and shines by itself (D74).
  Ready one: `mce:moth`, animations `idle walk glide sit touch dance burst`.
  Animations named `idle` and `walk` play by default. The others are used anywhere an animation is named, as
  `<ns>:<name>`; only the name matters. Bones called `head`, `right_arm`, `left_leg` and so on also take
  the animations of the story.

### 8.1 Mood

`neutral happy sad angry afraid surprised sly tired asking lively`, and with something on the face (D264) `tearful crying touched
embarrassed nervous horrified exhausted`. Sets the face while a line is spoken;
the lips follow the letters. Without `mood` the portrait name counts if it is one of these, then "?"
and "!" at the end of the line.

### 8.2 Together - action `together` (D30)

`{ "type": "together", "npc": id, "how": "support", "item": id?, "count": 1, "free": true }`

| `how` | What happens |
|---|---|
| `hand` | walks hand in hand with the player, or leads them if the dialogue has `lead` |
| `support` | leans on the player's shoulder, both are slower |
| `carry`, `back` | is carried on the arms, on the back |
| `hug`, `shake` | a short moment |
| `give`, `take` | hands `item` over to the player, takes it from them |
| `apart` | ends what lasts (needs no `npc`) |

With `free` the player lets go by crouching for a second. The character stays where it was put down.

### 8.3 Senses (D31)

| Field | Type | R/O | Notes |
|---|---|---|---|
| `sight`, `angle` | blocks, degrees | O [`14`, `110`] | light, crouching and standing still make a player harder to see |
| `hearing` | blocks | O [`7`] | steps; running is louder, crouching is silent. Who stands right behind is felt |
| `notice` | ticks | O [`30`] | how long it takes to be sure |
| `forget` | ticks | O [`120`] | how long it takes to calm down |
| `chase` | speed | O | runs after the player; without it only looks |
| `marks` | bool | O [`true`] | "?" and "!" over the head, arcs around the crosshair |
| `require` | Expr | O | keeps watch only while this is true |
| `suspect`, `spot`, `lose`, `caught` | `{ "text": key?, "do": [Action] }` | O | says and does it at that moment |

### 8a. Body animation - `animations/<path>.json` (D23, D24)

`{ "length": 40, "loop": false, "hold": false, "blend": 5, "keys": [Key], "events": [Event], "binds": [Bind], "stride": 2.0, "rest": { "side": "back" } }`

- `stride`: for a walk or a run, how many blocks one loop goes (0.2 to 20). The loop goes on with the ground that is covered, so
  the feet do not slide at any speed (D144).
- `into`: ticks at the beginning that are the way into a pose that lives on: shown once, what comes after them is the loop;
  backwards when the pose is left (D149).
- `rest`: the body leans on a block, and a character goes exactly to that block before it begins (D164). `side`: where the block
  is - `back`, `right`, `left`, `front` (hands on a wall), `table` (in front, the hands on top of it). `gap` from the feet to
  the block and `high`, how high it is touched, in pixels; without them they are measured from the pose. Without a block within
  2 blocks the movement is shown where they stand.
- `hold` keeps the last key. `blend` is how many ticks it takes over from what was before.
- Key: `t`, `ease`, `rot`, `pos`, `face`, `facePos`, `faceSize`. A bone moves between the keys that mention it; a bone nobody
  mentions moves like always.
- Bones: `root body chest head right_arm right_forearm left_arm left_forearm right_leg right_shin
  left_leg left_shin`. `rot` in degrees: an arm or a leg with minus x goes forward, the body with
  plus x bends forward, elbows bend with minus x, knees with plus x. `pos` in pixels: right, up,
  forward; not for elbows, knees and the chest.
- Face, -1..1: `look [right, up, 0]`, `lids [right, left, 0]`, `brows [right, left, angry]`,
  `mouth [open, smile, width]`. The mouth has few shapes (D153): closed below 0.2, a little open, wide open from 0.65;
  a smile above 0.3, sad below -0.3.
  What is on the face (D264), 0..1, never to be seen on a face that is switched off: `tears [wet eyes, runs from the right,
  runs from the left]`, `skin [-1 pale .. 1 blush, shadow over the eyes, rings under them]`, `drops [sweat, blood from the
  nose, blood from the mouth]`. The tears need `eyes`, the blood from the mouth needs `mouth` of the character's face.
- Event: `t` and any of `sound`, `volume`, `shake`, `particle`, `count`, `effect` (§9b), `at` (the spot of the body the
  effect is at, see §7.5; without it the feet).
- Bind (D47): `part` (`right_hand left_hand right_foot left_foot`) stays at a spot whatever the body
  does. `to` is `ground` or a bone, `at` in pixels from it: right, up, forward. `from [0]`,
  `until` [the end], `blend [4]` ticks to take hold and let go.
- Ready ones are in the namespace `mce` (`mce:wave`, `mce:hug`, ...): 347 of them, written by `python -m tools.moves`, their names
  and groups by `python -m tools.moves.names`. The editor shows all of them moving.

---

## 9. Quest - `quests/<path>.json`

| Field | Type | R/O | Notes |
|---|---|---|---|
| `schemaVersion` | int | R | |
| `title` / `description` | key | R / O | |
| `scope` | `player\|world` | O [`player`] | shared quest = `world` |
| `giver` | npc id | O | |
| `sequential` | bool | O [`true`] | objectives unlock in order |
| `objectives` | list of Objective | R | |
| `rewards` | list of Reward | O | |
| `onComplete` / `onFail` | list of Action | O | see §9.1 |
| `next` | quest id | O | chain: auto-start on complete |
| `failIf` | Expr | O | checked on relevant var changes |

Objective (common: `id`, `text: key`, `optional [false]`, `hidden [false]`, `marker?`):

| kind | Fields |
|---|---|
| `talk` | `npc: id`, `dialogue: id?` (completes when that dialogue reaches `end`) |
| `kill` | `entity: id` (type or `#tag`), `count` |
| `collect` | `item: id` (or `#tag`), `count`, `consume: bool [false]`: done as soon as so many are in the bag, wherever the player is |
| `give` | `npc: id`, `item: id` (or `#tag`), `count`: the player gives them to the character by hand (D211) |
| `reach` | `pos: vec`, `radius: float [3]`, `anchor?` (without it: offset from where the quest started) |
| `flag` | `when: Expr` |
| `custom` | `event: id` - completed by an `event` key / API call with that id |
| `think` | `when: Expr?`, `until: Expr?`, `answer: key?` - what the hero thinks or asks themselves (D255): there at once or as soon as `when` is so; nothing is to be done, it is closed by `until` or by the action `quest` (`advance` with this `objective`, or `complete` for all), then `answer` is written under it. Beside other goals it holds nothing up. A quest of thoughts only has its own part of the journal, is not shown in the corner and gives no news when it is over |

Marker: `{ "target": "actor:<id>|anchor:<id>|[x,y,z]", "icon": id? }`.
Reward: `{ "item": id, "count": 1 }`, `{ "xp": 50 }`, `{ "set": var, "value": Expr }`.

### 9.1 Action

Used by quests, triggers, dialogue options, senses and scene controls.

| type | Fields |
|---|---|
| `set` | `var`, `op`, `value` |
| `give` | `item`, `count`, `take` |
| `quest` | `quest`, `action`, `objective?` |
| `scene`, `dialogue`, `reveal` | `scene` / `dialogue` / `npc`: id |
| `message` | `text: key` - one line as a banner |
| `note` | `note: id`, `open: bool [true]` - gives a note (§9a); `false` only tells that it was found |
| `screen_text` | `text: key`, `ticks: int [80]`, look of §7.12 - words anywhere on the screen while the game goes on; new words at the same place take the place of the old ones |
| `title` | `text: key`, `sub: key?`, `ticks: int [90]`, `look: TitleLook?` - large words in the middle of the screen. TitleLook: `as: light\|wall\|carved\|world\|band` (light: a light in the dark, D134; the others D107), `wall: block?`, `letters: block?` (D107) |
| `chapter` | `chapter: <story>:<id>` - shows its title, then begins its `entry` |
| `ending` | `ending: <story>:<id>` - shows its title and marks it as found |
| `code` | `text: key`, `answer: string`, `tries: int [0]` (0 = no limit), `look: rings/typewriter/abacus [rings]` (D158), `right: Action[]`, `wrong: Action[]` |
| `door` | `pos: vec`, `anchor?`, `open: bool [true]` - doors, trapdoors, gates |
| `block` | `pos: vec`, `anchor?`, `block: block state string`; with an anchor it turns with the place, as written it is for one that looks east (D150) |
| `sound` | `sound: id`, `volume [1]`, `pitch [1]` - only this player hears it |
| `music` | `sound: id?`, `volume 0..1 [1]`, `fade: ticks [40]` - music of the story for this player, over and over and also after they come back; without `sound` the game has its own again (D64) |
| `examine` | `item: id`, `text: key?`, `side: front/back/left/right/top/bottom?`, `secret: key?`, `found: Action[]`, `details: [{side, text, do}]` - the player turns the thing on a table; when `side` faces them, they rub charcoal over paper until `secret` is seen, and `found` runs once (D66, D157) |
| `boss` | `npc: id`, `name: key?`, `look: blade/horns/banner/line` (what shows the strength, usual `blade`; D160), `health`, `damage`, `speed`, `room` (blocks), `item: id?`, `phases: [{below: % of health, title: key?, pause: ticks, moves: [{kind: strike/spin/leap/charge/wave/rain/call, power, ready, count, entity, anim?, effect?}], do}]`, `won: Action[]`, `lost: Action[]` - a fight (D79) |
| `chase` | `path: vec3[]` (2 or more), `anchor: local?`, `kind: collapse/fire/dark/nothing` (collapse), `speed: 4.4` blocks a second (a player runs 5.6), `grace: 40` ticks before it starts, `width: 3` to each side, `npc: id?` who chases, `then: Action[]`, `caught: Action[]` - run along the way; `kind` also says what takes the edges of the picture and what is seen when the player looks back with C (D80, D162) |
| `skills` | `dodge: bool` (true), `block: bool` (true), `power: 2` times stronger after a block in time - what the player can do in a fight from now on; both false takes it away (D81) |
| `companion` | `npc: id`, `health: 30`, `damage: 4` (0 does not fight), `item: id?`, `orders: bool` (true), `lost: Action[]` - goes with the player (D82) |
| `companion_stop` | `npc: id?` - stays where they are; without it all of them (D82) |
| `duel` | `npc: id`, `lives: 3`, `foe: 3`, `time: 26` ticks to answer in the first round, `item: id?`, `look: moon/plain` (night around the two or the world as it is, usual `moon`; D161), `won: Action[]`, `lost: Action[]` (D83) |
| `climb` | `on: bool` (true), `seconds: 8` the hands hold, `only: block or #tag?` - climbs walls by hand (D84) |
| `hook` | `on: bool` (true), `length: 20`, `pull: bool` (true; false swings), `only: block or #tag?`, `item: id?` the player must have (D84) |
| `ride` | `path: vec3[]` (2 or more), `anchor: local?`, `carrier: entity or "rope"` (minecraft:minecart), `speed: 7` blocks a second, `width: 0` how far one can steer aside, `npc: id?` who goes along, `then: Action[]` (D84) |
| `clue` | `on: bool` (true), `id: local`, `text: key`, `item: id?` on its card (D85). The condition `{"fn": "has_clue", "clue": id}` asks for it |
| `board` | `on: bool` (true), `title: key`, `clues: local[]`, `links: [{a, b}]` the right threads, `look: rain\|cabin\|candles` where it is (rain), `anchor: id?` before a wall of the world that is shown instead (D172), `solved: Action[]` (D85, D171). The place is `assets/mce/stands/board_<look>.json`, that a resource pack may replace: `palette`, `layers` as for `shop`, where the first block of them is (`left`, `floor`, `back`), `color` and `power` of the lamp, the part of the wall for clues (`from`, `to`, `low`, `top`), the height of the `shelf`, the middle of the `candles` and of the `label`, `window: [x0, y0, x1, y1]` with rain behind it, if there is one |
| `inquiry` | `npc: id`, `intro: key?`, `claims: [{text, lie: bool, proof: clue?, truth: key?}]`, `patience: 3` mistakes, `won: Action[]`, `lost: Action[]` (D85) |
| `photo` | `on: bool` (true), `subjects: [{id, text, npc? or pos? + anchor?, far: 14, do: Action[]}]`; a taken one becomes the clue `id` (D85); the item `mce:camera` or the key B raises it (D173) |
| `vision` | `on: bool` (true), `traces: [{path: vec3[], anchor?, text?, color?, do: Action[]}]`; one point is a mark (D85) |
| `beams` | `on: bool` (true), `name: string`, `anchor: local?`, `from: {pos, turn}`, `mirrors: [{pos, turn}]`, `crystals: [{pos}]`, `color: #ffe08a`, `solved: Action[]`; `pos` is what it stands on, `turn` in degrees (D86) |
| `lock` | `level: 1..5` (2), `picks: 3`, `item: id?` one is gone with each broken pick, `solved: Action[]`, `lost: Action[]` (D86) |
| `melody` | `notes: 1..8[]`, `sound: id` (harp), `pace: 9` ticks, `tries: 0` (0 any), `solved: Action[]`, `lost: Action[]` (D86) |
| `shadow` | `pictures: string[1..2]` from the front and from the side: `key moth skull heart tree house cat sword ship bird rabbit star moon hand crown man`, or an own one: 64 hexadecimal digits, 16 rows from the top of 16 points, `block: id` (`minecraft:oak_planks`), `hint: bool` (true) a line of chalk on the wall, `solved: Action[]` (D272) |
| `unearth` | a find is cleaned with a brush on a bench: `item: id`, `cover: id` (`minecraft:dirt`) the block it lies under, `tags: Tag[0..6]`, `solved: Action[]` when it is clean and taken. A Tag: `at: [x, y]` its place on the picture of the item, 0 to 1 from the left and from the top, `text?` the words on it, `do: Action[]` at once when it comes to light (D273) |
| `defend` | `on: bool` (true), `name`, `title: key`, what is guarded: `npc` or `at: V3` with `anchor`, without both the player; `health: 100`, `mends: 0` percent after a wave, `grows: bool` (true) more enemies for several players, `from: V3[]` where they come from, `waves: [{foes: [{entity, count: 3, item}], wait: 160, do: Action[]}]`, `then: Action[]`, `lost: Action[]` (D270) |
| `standing` | the opinion of a group of characters changes (D281), see §9i |
| `mover` | a building that goes between places with all who stand on it (D279): `name`, `anchor`, `from` and `to: V3` its corners (at most 64 blocks along a side), `hinge: V3` the block it turns around (the middle of its floor), `stops: [{move: V3, turn: -3..3 quarters to the right, tilt: -1..1 its far side goes down or up from the hinge}]` counted from its first place, `go: called\|now\|always`, `calls: V3[]` blocks that move it when a player presses them or they get a redstone signal; those inside of it go with it, `rests: 4` seconds at each stop with `always`, `speed: 3` blocks a second, `round: bool` from the last stop to the first place and not the way back, `sound: stone\|wood\|iron\|water\|none`, `then: Action[]` at a stop and `back: Action[]` at the first place again. Without `from` and `to` it is for one that is there already: `name`, `stop: 0..30` where to (0 is the first place, without it the next one), `then` runs when it has come there, and a script waits for that. `on: false` with or without `name` stops them. What it leaves behind is as it was there before; water closes again. A new beginning of the story brings it home. Nobody within 96 blocks: it waits |
| `happening` | a large event for all who are within `reach: 80` of `at: V3`, `anchor` (D277): `on: bool` (true), `name`, `title: key`, `joins: bool` (true) whoever comes later is in it too, `start: 0` seconds until it begins, `clock: {block: minecraft:shroomlight, high: 5, up: 6}` digits of blocks over the place until then, `stages: Stage[1..]`, `then: Action[]` and `lost: Action[]` for each player. A Stage: `text: key`, `goal: {does: kill, of, count: 10, grows: true}` a deed as in `growth`, counted for all together and more for several players, also `target` with the id of a prop (`eye` counts `eye_2` too, without `of` every target) and `signal` with its name; `seconds: 0` its time, `late: on\|again\|lost` when the goal was not reached in it, `scene: id` a live scene that goes on with it, `loops: bool` (true), `once: Action[]` at its beginning, one time, `do: Action[]` for each player. Without a goal it lasts as long as its time or its scene. Nobody near: it waits |
| `rune` | `shape: circle triangle square star spiral bolt wave infinity`, `drawing: number[]` an own sign, x and y by turns, `hint: bool` (true), `tries: 0`, `solved: Action[]`, `lost: Action[]` (D86) |
| `focus` | the player can concentrate: `on: bool` (true), `seconds: 8` (0 for ever), `refill: 16`, `beings: bool` (true) hearts behind walls, `slow: bool` (true) slow motion while the player is alone in the world, `look: sepia` any look of `filter` (D89) |
| `time` | the hours fly: `to: 0..24`, `seconds: 0`, `stay: bool?` stops or starts the clock, `then: Action[]` (D88) |
| `loop` | the same hours again: `on: bool` (true), `name`, `from?: hour`, `to: hour`, `pos?`, `anchor?`, `death`, `items`, `world: bool` (true), `forget: id[]` variables and quests, `again: Action[]` (D88) |
| `twin` | two places built alike: `on: bool` (true), `name`, `anchor`, `other`, `radius: 32`, `key: bool` (true) the player goes over with a key, `look?` picture of the second, `swap: bool` go over now (D90) |
| `build` | a saved place comes: `build: <ns>:mce/builds/<name>.nbt`, `anchor?` else where it was saved, `pos: vec3` offset, `seconds: 3`, `how: rise fall spread sweep random once unseen` (sweep: from the player), `gone: bool` (false) it goes away instead, only blocks that belong to it (D280), `air: bool` (true) empty space removes blocks, `then: Action[]` (D90) |
| `land_wave` | a wave through the ground (D280): `at: V3`, `anchor?` its middle, `radius: 32` (4..64), `speed: 12` blocks a second, `height: 1.2` (0..4; 0 only changes the ground), `times: 1`, `gap` seconds between them, `inward: bool` it comes in from the edge, `block?` what natural ground becomes, `plants: block[]` what grows on it, `thick: 0.3` on how much of it, `throws: bool` whoever stands there is thrown up, `harm: 0` half hearts, `then: Action[]` when it is through. Buildings stay |
| `rift` | the ground opens along a line (D280): `name?`, `points: V3[]` (2..24), `anchor?`, `width: 4`, `depth: 14`, `seconds: 5` it takes to open, `inside?` block on its floor, `fill: 2` blocks of that, `open: 0` seconds until it closes by itself (0 stays), `fell: Action[]` for whoever falls in, `then: Action[]` when it is open. `close: true` with or without `name` closes it in `seconds`; `then` runs when it is closed. What was there comes back with what was in it. Nobody within 128 blocks: it waits |
| `weightless` | nothing weighs (D282): `name?`, `at: V3`, `anchor?`, `self: bool` goes along with the player instead of a place, `radius: 12` (2..96), `high: 14` (2..128), `rise: 0.8` blocks a second upward, `crumbs: bool` (true) bits of the ground float, `seconds: 2` until it is there, `lasts: 0` seconds it stays (0 until ended), `entered: Action[]` for whoever comes in, `then: Action[]` when it is over (or there, when it stays), `off: bool` ends the one of this name, without a name all |
| `ray` | a ray of light (D282): `name?`, `at: V3` its foot, `from: V3` (0 60 0), `anchor?`, `width: 2` (0.2..24), `color: "#7FB8FF"`, `seconds: 1`, `lasts: 0`, `harm: 0` half hearts a second, `lifts: bool` bears up whoever is in it, `wander: 0` blocks its foot goes round its place, `pace: 3` blocks a second, `seeks: bool` after the nearest player not farther than `wander`, `hit: Action[]` for whom it meets, `then`, `off` |
| `dome` | a shield of light (D282): `name?`, `at: V3`, `anchor?`, `radius: 10` (2..64), `color: "#7FB8FF"`, `seconds: 2`, `lasts: 0`, `strength: 0` until it breaks (0 never), `heals: 0` a second when left alone, `players: bool` (false), `monsters: bool` (true), `shots: bool` (true) what does not get in, `inward: bool` they do not get out instead, `broken: Action[]`, `then`, `off` |
| `gun` | a large weapon a player stands at (D283): `name?`, `at: V3`, `anchor?`, `turn: 0` degrees it looks to, `look: "ballista"` (`ballista`, `cannon`, `ray` or a file `assets/mce/machines/<name>.json` of a resource pack), `sweep: 70` degrees to each side, `reload: 1.6` seconds, `speed: 55` blocks a second (0 a ray that strikes at once), `harm: 20` (five of it are one blow to a thing of a scene), `burst: 0` blocks around that are struck too, `item?` an item or tag each shot takes, `seconds: 0` until it is there, `lasts: 0`, `used: Action[]` for whoever takes it, `then`, `off` |
| `effort` | something heavy that is moved together (D283): `name?`, `points: V3[]` (up to 16) the handles, `anchor?`, `turn: 0`, `look: "wheel"` (`wheel`, `lever`, `winch`, `none` for blocks that are there, or an own one), `text?` over the bar, `need: 1` players at once, `strict: bool` so many also when fewer are there, `holds: 8` seconds, `falls: bool` (true) goes back when let go, `npc?` a character who takes a free handle and helps, `mover?` the name of a `mover` that goes to its next stop along with it, `lasts: 0` seconds there are, `lost: Action[]` when they are over, `then`, `off` |
| `haunt` | a place that is not at rest (D284): `name?`, `at: V3`, `anchor?`, `radius: 10`, `does: string[]` of `doors chests pictures things lamps knocks steps whispers` (empty: all), `every: 12` seconds about (0: each once in this order, then it is over), `grows: bool` more and more often, `things: item[]` what flies about (empty: books and bottles), `harm: 0` half hearts of a thing that strikes, `lasts: 0`, `then: Action[]` when it is over, `off` |
| `tape` | a screen with what a camera sees (D285): `name?`, `at: V3`, `anchor?`, `turn: 0`, `look: "television"` (`television`, `monitor`, `none` only the picture, or a file `assets/mce/machines/<name>.json`), `eye: V3`, `aim: V3` the camera, `live: bool` (true; false: the last time a player was there), `length: 20` seconds kept, `tone: grey green color`, `npc?` seen only on the screen, `way: V3[]` where, one place after another while nobody looks, `anim?`, `looks: 0` seconds of looking until `then` (0: at once, of a recording its end), `then`, `off` |
| `dolls` | many figures (D286): `name?`, `points: V3[]` (up to 32), `anchor?`, `turn: 0`, `npc` what they look like, `material?` a block they are made of, `poses: anim[]` held one after another, `turns: head body not` what turns while the player does not look, `shifts: bool` they take another pose, `near: 0` blocks they may come nearer, `count: 0` so often the player has to notice it until `then` (0 never), `lasts: 0`, `then`, `off` |
| `loose` | blocks that come loose and are one heavy thing (D289), only with the mod Sable; without it they stay and `then` comes at once: `name?`, `from: V3`, `to: V3?` the corners (at most 24 along a side), `anchor?`, `block: id?` built of it where nothing stands, `holds [falls]`: `falls rope door wheel floats`, `hook: V3?` where its chain or hinge is (a door that fills its frame comes out of it to the side of its hinge before it turns), `push: V3?` with `speed: 5` blocks a second, `drag: true` players drag it with an empty hand, `harm: 0`, `goal: V3?` when it is there `then` comes, else when it lies still, `back: true` in the end its blocks stand where they stood, `lasts: 0` seconds, `then: Action[]`, `off: true` ends it |
| `shove` | a push for all that is loose (D289): `name?` only this one, `at: V3`, `anchor?`, `radius: 8`, `speed: 10`, `pull: false`, `lift: 0.3`, `puff: true` |
| `disaster` | `on: bool` (true), `kind: storm quake meteors fog ash blizzard sand eclipse`, `power: 0.7`, `seconds: 0` until ended, `harm: bool`, `covers: 0` to 7 layers of snow, sand or ash on the ground, with `meteors` how much is burnt, `stays: bool` (false) the ground does not become as it was afterwards, `then: Action[]` (D90, D135) |
| `heroes` | the player goes on as somebody else: `on: bool` (true), `cast: Hero[]` up to 8, `as: hero?` at once and without asking, `offer: hero[]?` who can be chosen (empty: all of the cast; left out: nobody is offered), `open: once always never` (once) how often they may choose: `always` until the story ends it, `never` takes the choice away (D170), `must: bool` the choice opens by itself and cannot be left, else key Z, `seconds: 0` to choose in, `fly: bool` (true) the moth leads over, `then: Action[]` (D91). A Hero: `hero: me or npc`, `about: key?` words under the name, `doing: anim?` while somebody else is played, `near: anim?` when the moth is beside, `taken: anim?` when chosen, `pos?`, `anchor?`, `items: {item, count}[]`, `health: 20`, `speed: 1`, `power: 1`, `can: Action[]` only while they are played |
| `fear` | fear 0 to 100: `on: bool` (true), `add: 0` only so much more or less at once, `rise: 60` seconds in full dark until it is complete (0: the dark does not frighten), `calm: 25` seconds in the light until it is gone (0: stays), `npc?` frightens when near, `monsters: bool` (true), `visions: Vision[]` (empty: the usual five), `meter: bool`, `full: Action[]` each time it is complete. A Vision: `kind: whisper eyes steps knock figure behind shadow hands flicker name breath own`, `from: 40` percent, `every: 15` seconds, `text?`, `npc?` who stands there (else a dark double of the player), `sound?`, `do: Action[]` (D94) |
| `lights` | lamps give no light: `on: bool` (true; false: they are lit again), `name: ""`, `how: flicker once towards random` (flicker; `towards`: the farthest first), `anchor?`, `pos?` the middle (without both: the player), `radius: 16`, `seconds: 2` until all are out, `stay: 0` seconds of darkness (0: until the story lights them), `then: Action[]` when it is dark. For everybody in that place; the blocks stay as they are (D95) |
| `hunt` | a character looks for the player (D110): `npc`, `on: bool` (true), `path: Vec3[]` their way while there is nobody to follow (empty: anywhere around), `anchor?`, `sees: 14`, `hears: 8` blocks (running twice as far, sneaking not at all), `speed: 1`, `looks: bool` (true) into places to hide, `seconds: 0` (0: until `on: false`), `caught: Action[]`, `then: Action[]` when the time is over |
| `hide` | where the player can hide besides wardrobes and beds (D110): `on: bool` (true), `blocks: string[]` ids or `#tags`, `breath: 8` seconds |
| `unseen` | something changes while nobody looks (D112): `name`, `on: bool` (true), `does: nothing/shut/open/move/turn/swap`, `anchor?`, `pos?` the block (neither: the nearest door behind the player), `to?: vec3` where a block goes from where it is (default one block towards the player), `block?` what it becomes, `near: 16` blocks to the player, `delay: 0` seconds before each time, `times: 1` (0: again and again), `sound?`, `then: Action[]` |
| `statue` | a character stands while somebody looks and comes nearer while nobody does (D112): `npc`, `on: bool` (true), `anchor?`, `pos?`, `material?` block it is made of, `poses: id[]` animations from far to near (default `mce:statue_stand`, `_cover`, `_point`, `_reach`), `speed: 1`, `blinks: 0` seconds between blinks of the player (0: none), `dark: bool` (true) not seen in the dark, `seconds: 0`, `caught: Action[]`, `then: Action[]` |
| `corridor` | a corridor longer than it is (D114): `name`, `on: bool` (true), `anchor?` the middle of the floor where it begins, looking along it (without it: the player), `pos`, `turn: 0` degrees aside, `long: 6..32`, `wide: 1..9`, `tall: 2..6` inside (what is left out is measured, else 16, 3, 3), `walls?` block: it is built of it (also when there is no corridor), `rounds: [{build?, unlit: bool, from?, to?, do: Action[]}]` what the next ones are like (default: the same, without lamps, the same): `build` a place saved from the same corridor, `unlit` no lamps, block `from` is `to`, `do` when the player comes into it; `endless: false` they come again and again, `dark: true` the far end is lost in the dark, `then: Action[]` at the exit |
| `glass` | a mirror or a window on a wall (D113): `name`, `on: bool` (true), `kind: mirror/window`, `anchor?`, `pos?` from where one looks at the wall (neither: the player; without a wall it stands 3 blocks ahead), `turn: 0` degrees aside from there, `wide: 2`, `tall: 3` blocks, `glass: clean/old/cracked` (old), `does: nothing/writes/reaches/breaks` by itself after `looks` seconds, `words?: key` what it writes (D287), `border: carved/plain/none`, `frame?` block, `shows: same/nobody/other/late/still/back` the reflection of the player, `npc?` for `other`, `late: 1.5` seconds, `guest?` a character seen behind the player only in the mirror, nearer after each look away, `room?` anchor of the place it shows (a window needs one; for a mirror the anchor looks at the wall of that room), `looks: 2` seconds of looking until `then: Action[]` |
| `handlight` | an item gives light in the hand and runs down (D111): `item`, `on: bool` (true; false: it does not work), `shape: beam/round`, `minutes` (0: for ever), `fuel?` item id (without it the thing itself is used up), `reach` blocks, `color`, `weak: nothing/contact/wind`, `empty: Action[]` each time it has run down. What is left out is as usual for `mce:flashlight`, `mce:oil_lamp`, `mce:candle`; other items: round, 5 minutes, 11 blocks |
| `offer` | a character gives a thing (D117): `npc`, `item`, `count: 1`, `title?` own name, `text?` words about it, `must: bool` cannot be refused, `looks: bool` (true) the player looks at it before it goes into the bag, `seconds` how long they wait (0: for ever), `taken: Action[]`, `refused: Action[]`, `on: bool` (true) |
| `ask` | a character asks for a thing (D117): `npc`, `wants: [{item, count: 1, keep: bool, mood, do: Action[]}]` (`item` or `#tag`; `keep`: only shown), `all: bool` asks until all of it is given, `takes: bool` takes other things too, `roll: night/leather/cloth`, `seconds`, `other: Action[]` when it is something else, `refused: Action[]`, `then: Action[]` at the end, `on: bool` (true) |
| `chat` | characters talk among themselves (D122): `id?` name, `speech: [{npc, say?, mood?, anim?, item?, quiet?, seconds?, do: Action[]}]` (`item` goes to the hand of the other, `quiet` a whisper, `do` when the line was understood), `moves`: `come` together, `walk` along `path` (from `anchor?`), `stay`; `speed: 0.6`, `hear: 14` blocks (2-64), `notice: 0` blocks, `trace`: `dust`, `bars`, `wave`, `pause: 0.6` seconds, `again: bool`, `heard`, `noticed`, `joined: Action[]` when the player speaks to one of them: they fall silent, turn to the player and stay until a talk begun here is over, `then` is left out (D274), `then: Action[]`, `on: bool` (true) |
| `errand` | a character does things in the world (D118): `npc`, `anchor?`, `steps: [{how, pos?, item?, anim?, turn?, seconds?, say?, do: Action[]}]`, `speed: 0.8`, `again: bool` over and over, `then: Action[]` at the end, `on: bool` (true). `how`: `auto` what the block is for, `go`, `player` up to the player, `sit`, `lie`, `open`, `light`, `out`, `use`, `work`, `take`, `put` (needs `item`), `look`, `lean` on it, `give` up to the player with `item` or with what they hold (D242). `take` with an `item` that stands there as a block takes that very block; what was taken stays in the hand after the errand. `pos` is the block; `seconds` how long; the last `sit`, `lie`, `work`, `lean` without it goes on |
| `lens` | a thing to look through (D115); those of the mod work without it too: `item` any item (`mce:camcorder`, `mce:spirit_glass`, `mce:scanner`), `on: bool` (true; false: it does not work), `shows: night/spirits/living`, `body: camcorder/spirit/scanner/none` the frame around the picture, `color`, `minutes` (0: for ever), `fuel?` item id, `reach` blocks, `hidden: Hidden[]` seen only through it, `empty: Action[]` each time it has run down. A Hidden: `npc?` or `text?` on the wall ahead, `anchor?`, `pos` (a character with a place comes there by itself), `size: 0.5` how high a letter is, `color?`, `do: Action[]` when first seen. What is left out is as usual for the thing |
| `noise` | whoever looks for the player goes there (D110): `anchor?`, `pos?` (neither: at the player), `loud: 12` blocks, `sound?` |
| `scare` | somebody rushes at the player and is gone: `npc?` (else a dark double), `anim?` (`mce:scare`), `sound?`, `power: 0.8`, `then: Action[]` (D95) |
| `hunger` | food and how the body recovers: `on: bool` (true), `add: 0` so much more or less full at once (-100 to 100), `days: 3` from full to empty (0: never hungry), `heal: 20` seconds for half a heart (0: not by itself), `varied: bool` (true) the same food fills less, `warm: bool` (true) hot meals help, `gives: bool` (true) meals give something for a while (D133), `harm: bool` (true) hunger takes health, `hungry: Action[]` when the player begins to feel it, `empty: Action[]` when the stomach is empty (D100) |
| `belt` | the lower panel: `look: glass\|rail\|game\|none` (glass: a case with niches; rail: pockets on a rail), `health` / `food` / `items` / `level: bool` (true) its parts, `quiet: false` it hides while nothing happens (D101) |
| `bag` | the inventory with cells: `on: bool` (true), `width: 5` / `height: 3` of the pockets, at most 27 cells, `sizes: Sized[]` (`item` an item or a `#tag`, `width: 1`, `height: 1`), `packs: Pack[]` things that are backpacks (`item`, `width`, `height`, `look: cloth\|leather\|hunter\|traveller`) (D102), `slots: 3` small slots at hand (0-7), `belts: Belt[]` things that are belts (`item`, and how many it adds, 0-4 each: `weapons: 0` holsters, `lights: 0` rings for a light, `hidden: 0` pockets kept at death, `slots: 1` usual ones), `lamp: dark\|always` (dark) when a light on the belt burns: at night and where there is no light, or always (D175). What fits a loop besides weapons and shining blocks: the item tags `mce:hangs/weapon`, `mce:hangs/light` (D154) |
| `wounds` | parts of the body are hurt: `on: bool` (true), `hurt?` / `heal?` a part now (`head body arm_right arm_left leg_right leg_left limbs all`), `power: 2` how badly, 1 to 3, `kind: cut\|broken\|burn` (cut), `hits: false` blows leave cuts, `falls: false` falls break legs, `burns: false` fire leaves burns, `harms: Harm[]` what leaves which wound (`by` a creature, a character or a kind of damage, `kind: cut`, `part?`, `power: 2`, `chance: 0.5` from 0 to 1), `chance: 1` how easily all other harm wounds, `mend: 0` seconds for one step lighter by itself, `cures: Cure[]` own medicines, `kit: true` those of the mod help, `meter: true`, `healed: Action[]` when the last wound is treated. With `hurt` or `heal` the rules that are on stay. A Cure: `item`, `way: hold\|wind\|turn\|rub\|stitch\|drink` (hold), `kind?`, `part?`, `seconds: 3`, `power: 3` steps, 0 to 3, `lasts: 0` seconds until the wound opens again, `clean: false` the next medicine helps better, `numb: false` wounds do not hinder, `calm: 0` less fear, `hearts: 0` in halves, `potion?` an effect of the game, `time: 60` seconds of pain relief and potion, `then: Action[]` (D96, D98, D99) |
| `camp` | a rest by the fire: `on: bool` (true), `anchor?` / `pos?` of the fire, neither: before the player, `people: Guest[]` (`npc`, `talk?` a dialogue, `doing: mce:sit`, `require?` a condition), `hour: 22` in the picture, `sleep: true` it is possible, `until: 7`, `night: Night[]` what may happen in the sleep (`hour: 3`, `chance: 100` percent, `require?`, `wakes: false`, `do: Action[]`; D132), `slept: Action[]` after a whole night, `then: Action[]` after the rest (D104) |
| `bond` | how close a character is, 0 to 100: `npc`, `add: 0` (-100 to 100) or `set?`, `quiet: false` without the panel (D104), `often: once\|day\|always` (once): how often the same line of a talk or scene changes it; elsewhere it always does (D176) |
| `once` | `do: Action[]` only the first time for each player, `often: once\|day\|always` (once), `else: Action[]` the other times (D176) |
| `zone` | rules of a place (D181): `on: bool` (true; false without `name` ends all), `name?`, `shape` as in §10, `anchor?`, `break build use fight harm monsters enter leave: bool` (true: allowed), `text?` said instead of the usual words, `require?` only while it is so. Not in creative mode |
| `revive` | the player comes back here after a death: `on: bool` (true), `anchor?`, `pos?` (neither: where they are), `then: Action[]` each time (D181) |
| `face` | `npc`, `mood?` or `anim?`, `seconds?` - what is on the face from now on, or for so long; without `mood` and `anim` the usual look again (D253) |
| `wear` | `npc`, `wears: id[]` ([]) - the character has these things on from now on and nothing else, until the story begins anew (D249) |
| `dress` | `npc` (without it the player, or the character they play), `model` (as in a character; without it: as usual again) - somebody looks another way from now on: other clothes, a disguise, a 3D model. Kept for each player until the story begins anew; what a player wears is seen by everybody (D268) |
| `signal` | `name` - events with `when: signal` happen, `all: false` for every player (D178) |
| `word` | the player writes something: `text: key` the question, `into: id` a text variable, `longest: 1..32` (16), `then: Action[]` (D179) |
| `map` | the player has a map (key M, item `mce:map`): `on: bool` (true), `map: id` ("map"; several maps have several names), `look: mist\|table\|paper\|night` (mist: the land in mist; table: a small copy on a table), `places: Place[]` (up to 64: `id`, `name` text, `about?` text, `anchor?`, `pos?` from it, `icon?` a block or an item, `known: bool` (false) seen at once, `travel: bool` (true), `near: 24` found on foot within so many blocks, `require?` condition, `found: Action[]`, `then: Action[]` after coming by the map), `from: anywhere\|places\|never` (anywhere) from where one can go, `size: 0` width in blocks (0: opens as wide as its places need, and all land the player has seen can be looked at), `open: bool` (false) all the land is seen, `time: bool` (true) time passes on the way when the player is alone in the world, `show: bool` (false) opens at once (D106) |
| `map_place` | a place gets on a map or is taken off: `map` ("map"), `place`, `known: bool` (true), `show: bool` (false) the map opens at it (D106) |
| `moment` | a memory: `text: key` under it, `after: ticks` (10) the picture of what the player sees is taken so much later, `picture: id?` shown instead, `kind: id?` what it is about: such a memory can be put into a skill, `lasts: int?` minutes of play until it fades there (0: never; else three times `fades` of `growth`) (D107, D109, D130) |
| `previously` | the memories pass by on a wall: `title: key?` ("Previously"), `last: 1..12` (4) of the newest, `look: TitleLook?`, `then: Action[]` (D107) |
| `credits` | the credits: `lines: Credit[]` (up to 60: `npc?` stands there, `name?` text (else as the character is called), `role?` text, `text?` text, `move?` animation), `speed: 0.3..4` (1), `look: TitleLook?`, `then: Action[]` (D107) |
| `comic` | pages with pictures: `panels: Panel[]` (`picture?` an id like `story:mce/pictures/shot.png`, `size: small\|wide\|row\|page` (small: a third of a row, wide: two thirds), `zoom: 1..4` (1), `shift: [x, y]?` from -1 to 1, which part is seen, `words: Words[]`, `sound?`, `shake: 0..1` (0), `turn: bool` (false) begins a new page), `style?: night\|ink\|noir\|paper\|plain` (suits the style of the windows), `then: Action[]` after the last page. Words: `text`, `kind: say\|think\|shout\|box\|boom` (say), `at: [x, y]?`, `to: [x, y]?` the end of the tail; both are parts of the panel from 0 to 1 (D108) |
| `growth` | skills of the player that grow from memories: `on: bool` (true), `look: wing\|window\|jug\|own` (wing; `own` stands over the picture `mce:textures/gui/grow/own/back.png`, a skill may have `item` as its sign and `at: [x, y]`, 0 to 1, its place there; D197), `figure: facing\|away` (facing) with the wing: the player looks at the moth or is turned away, `where: place\|fire\|story` (place) where they are changed: at the still bowl (`mce:still_bowl`), also at a lit campfire and in a camp, only by `growth_open` (D177), `keep: bool` (false) a memory cannot be taken out, `fades: 90` minutes of play a memory for a deed lasts, 0: for ever; one of the story three times longer; it gives less from the half on and is gone at the end, `others: bool` (false) they also work while the player plays another character; else they cannot be opened then, give nothing, and no memory comes or fades (D259), `earn: bool` (true) deeds in the game give memories, `deeds: Deed[]` (the usual 25), `kinds: Kind[]` (up to 5; courage, kindness, loss, wonder, work), `skills: Skill[]` (up to 8; heart, blade, legs, hands, eyes, will, care, pack). Kind: `id`, `name: key`, `color: "#rrggbb"`, `item: id`. Skill: `id`, `name: key`, `about: key?`, `holds: 1..3` (2), `gives: Gift[]`, `then: Action[]` after the first memory. Gift, for every memory in the skill: `kind: id?` only for this kind, `with: id?` only together with a memory of this kind (once; the same kind: two of it), `what: health\|armor\|speed\|jump\|power\|mining\|reach\|fall\|breath\|quiet\|focus\|fear\|hunger\|mend\|climb\|recover\|care\|dressing\|bag\|light\|trade\|strike\|knock\|push\|far\|sneak\|swim\|step\|burn\|luck\|crit\|rage\|back\|arrow\|leech\|second\|ward\|yield\|learn\|slot` (`slot`: small slots at hand, D154) or the id of an attribute, `much: 10`. Deed: `id`, `name: key` of the memory, `kind: id`, `does: kill\|edge\|giant\|breed\|tame\|trade\|treat\|die\|lose\|break\|hurt\|place\|chest\|walk\|world\|mine\|harvest\|craft\|build\|fish\|sleep\|eat\|get\|use\|drop\|smelt\|hit\|ride\|wander`, `of: id?` or `#tag` only this, `count` how many (`wander`: minutes on the way until a moth comes). A repeated deed takes half as much more each time, up to three times; this is forgotten in 40 minutes of play (D109, D130) |
| `memory_moth` | a moth with a memory: `text: key`, `kind: id` (wonder), `anchor: id?` it waits there (else it comes somewhere ahead and leaves after 100 seconds), `hops: 0..8` (0) flies away so many times when somebody comes near, `lasts: int?` as of `moment`, `then: Action[]` when it is touched (D130) |
| `skip` | it gets dark and everybody is somewhere else (D169): `text?`, `sub?` words in the dark, `anchor?`, `pos?` where the player is then (without both they stay), `turn?` degrees, `with: Stand[]` who is there too, without a place of their own beside the player, `hour?: 0..24`, `weather?`, `all: bool` (true) players within 24 blocks come along, `look: dark`, `dark?` seconds (4.5 with words, else 2), `fade: 1.2` seconds, `do: Action[]` in the dark, `then: Action[]` when it is light. A talk waits for it |
| `scatter` | fragments lie about, every player finds their own: `count: 1..6400` (5) in all, in at most nine heaps, `anchor: id?` the middle (else where the player stands), `radius: 0..32` (2.5), `id: id` (fragments) several go on side by side, `then: Action[]` when the last one is taken (D168) |
| `purse` | how fragments go for this player, instead of `fragments` in `project.json`: `on` (true), `every: int` minutes of walking between two finds, 0 never (12), `least` (3) and `most` (7) in a find, `loses: 0..100` percent that stay where the player dies until they are fetched (25) (D168) |
| `growth_open` | shows the skills at once: `then: Action[]` when the window is closed (D109) |
| `push` | throws the player: `up` (8) and `forward` (0) in blocks a second, forward is where they look, with `anchor` away from it, below zero towards it (D201) |
| `potion` | an effect as a potion gives it, also of another mod: `potion: id`, `seconds: 30` (0: until taken away), `power: 1..100` (1), `quiet: false` without bubbles and icon; `on: false` takes it away, without `potion` all of them (D201) |
| `summon` | beings of the game or a mod: `entity: id`, `count: 1..32` (1), `anchor?` (else the player), `radius: 0..48` (6), `angry: true` they attack at once, `then: Action[]` when all are beaten, `name?`; `on: false` takes them away. A being of a mod that is gone counts as beaten (D201) |
| `command` | `run: string` any command of the game or a mod where the player stands, with the rights of a function (D201) |
| `outdoors` | sky, clouds and light of the world for this player, instead of `sky` in `project.json` (D198): `on` (true), `sky: bool` (true) its colours by the hour and the weather, and from 0 to 1 `clouds` (0.42), `shadows` of the sun (0, off; 0.65 is a good one), `glare` (0.6), `lamps` (1) the coloured light of torches, lanterns, lava and all blocks of other mods that shine, with shadows; `soft` (1) how far the flat light the game gives around such blocks goes away, so that theirs stands in for it (D235); both 0: as in the game. `water` (0, off; 0.7 is a good one): waves and reflections. `tone` (`film`; or `warm cold rich soft dark old game`): the colours of the picture, and from -1 to 1 how far from it: `bright`, `contrast`, `colour`, `warm` (D213). A scene with a sky of its own and a shader pack go before it |
| `realm` | a world of the story becomes another one for the player: `realm: id`, `be: open\|lock\|hide\|usual\|go` (open; `usual`: as its document says, `go`: the player goes there, open or not), `all: bool` (false) for all who play now (D233, §9f) |
| `role` | a character of the player (§9g): `role: id`, `be: open\|lock\|hide\|usual\|points\|learn\|forget\|play` [`open`], `much: int` [1] points, `step` that is learned, `all: bool`: for everybody who plays now. `forget` gives back what was paid |
| `roles` | the window of characters: `only: id[]` (empty: all), `at: id?` whom it shows first (D257) |
| `realms` | the window where a world is chosen: `only: id[]` (empty: all), `title?` (D233) |
| `panel` | shows a panel of the author or takes it away: `panel: id`, `on: bool` (true) (D236, §9e) |
| `device` | a radio, a phone or a mirror the player has: `on: bool` (true), `by: radio\|phone\|mirror` (radio), `look?` radio `field handset cabinet`, phone `slate glass flip`, mirror `moth hand shard` or a file `assets/mce/far/<look>.json` of a resource pack, `contacts: Contact[]` (up to 12: `npc?` or `name?`, `talk?` a dialogue, `at?` frequency 88-108 of a radio, `anchor?` / `pos?` where the signal comes from, `far: 60` blocks it is heard, `require?` a condition). `gives: bool` (true) the player gets the item. One of each kind; a new one takes the place of the old one. Used with `mce:radio`, `mce:phone` or `mce:mirror` in the hand and the right button (D105, D126) |
| `call` | somebody calls: `by` (phone), `look?`, `npc?` or `name?`, `talk` a dialogue, `at?` frequency, `seconds: 20` it rings (0: until it is answered), `missed: Action[]`, `then: Action[]` after the talk. The player needs no `device` for it: the item is given, and answered with it in the hand (D105, D126) |
| `dream` | the player falls asleep and is elsewhere: `on: bool` (true; false wakes them), `kind: dream\|memory\|nightmare` (dream), `anchor?` / `pos?` the place, neither: where they are, `far: 30` blocks one sees, `gravity?`, `speed?` parts of the usual ones, `look?` a filter, `floating?: bool` blocks drift around, `seconds: 0` until they wake, 0: by an action, `back: true` they wake where they fell asleep, `then: Action[]` (D97) |
| `style` | `on: bool` (true), `style: string` - the windows of the game part look like this until another `style` (D92, §9d) |
| `air` | `on: bool` (true), `seconds: 30` under water (the game gives 15) (D84) |
| `current` | `on: bool` (true), `name: string` (several at once), `path: vec3[]`, `anchor: local?`, `width: 3`, `power: 3` blocks a second, `water: bool` (true; false is a wind) (D84) |
| `later` | `ticks`, `do: Action[]` - after a while; the time goes on only while the player is here, also over a restart (D65). `until: Expr` waits for that instead, `ticks` is then the least (D178) |
| `random` | `chances: {chance [1], do: Action[]}[]` - one of them happens, the larger `chance` the more often (D67) |
| `timer` | `name [timer]`, `ticks 20..72000`, `text: key?`, `do: Action[]` - a clock on the screen; `do` runs when the time is up. It stands still while the player is away, dead or in a scene (D67) |
| `timer_stop` | `name [timer]` - takes the clock away, nothing happens (D67) |
| `shop` | `text: key`, `look: wagon\|hold\|jars` where it is (wagon), `anchor: id?` before a counter of the world that is shown instead (D172), `npc: id?` who trades (else who talks with the player, or who stands within five blocks), `goods: {item, count [1], pay [mce:fragment], price [1], limit?, do}[]` - every thing lies on the counter, a click buys it once; `limit` is how many times one player may (D67, D166). The place is a file of blocks, `assets/mce/stands/<look>.json`, that a resource pack may replace: `lantern` (block), `color`, `palette` (letter to block), `layers` from the floor up, each with seven rows from the back to the front and eleven letters in a row |
| `move` | `gait: id?`, `idle: id?`, `speed 0.05..3 [1]`, `perspective: first/third [third]`, `blend: ticks [40]`, `run [false]`, `jump [false]`, `pos?`, `anchor?`, `radius 0.5..64 [2]`, `text: key?`, `then: Action[]` - the player goes in another way until they come to `pos` (or `move_free`), then `then` runs. In a scene it begins when the scene is over: the camera flies from its last picture to behind the player. Without `anchor`, `pos` is counted from where the player stands then (D69) |
| `move_free` | `blend: ticks [30]` - the player goes as usual again (D69) |
| `heart` | `rate 30..200 [80]` (beats a minute), `power 0..1 [0.6]`, `ticks [0 = until heart_stop]`, `sound [true]`, `faint [false]` - the player hears and sees their heart beat: the view beats with it, the edges redden, the sounds of the world are dulled; with `faint` the eyelids close now and then. Goes on through scenes and after them (D72) |
| `heart_stop` | `blend: ticks [60]` - the heart calms down (D72) |
| `check` | `if: Expr`, `then: Action[]`, `else: Action[]` |
| `act` | `npc: id?`, `anim: id?`, `loop [false]` - a character standing in the world, or the player without `npc`, shows an animation; without `anim` it stops |
| `stand` | a character is put somewhere at once, at any distance (D169, D170): `npc: id`, `how: here more away` (here: the one there is comes, or one appears; more: one more; away: leaves the world), `anchor?`, `pos?` (without both: before the player), `turn?` degrees from the direction of the place (else looks at the player), `anim?` what they do there |
| `walk` | `npc: id`, `pos: vec`, `anchor?`, `speed [1]`, `then: Action[]` - a character standing in the world goes there and stays; `then` runs when they come |
| `function` | `function: id` - a datapack function, run as the player with permission level 2 |
| `effect` | `effect: id`, `npc: id?`, `at: spot?`, `pos: vec?`, `anchor?`, `ticks?`, `scale [1]` - §9b. With `npc` on that character; with `anchor` at that place; with only `pos` forward, up, right of the player; else on the player |
| `filter` | `look`, `ticks`, `power`, `to`, `color`, `blend` as in §7.7, for this player |
| `together` | §8.2 |
| `teleport` | `pos: vec`, `rot?`, `anchor?` (without it: an offset from the player) |

A `code` is entered with a padlock, a typewriter or an abacus (`look`). An abacus takes at most six digits, a padlock twelve
signs; what does not fit is asked for with another one. Case and
spaces around do not matter. The answer never leaves the server. `wrong` runs after every wrong try.

A sound may be of the game, of a mod, of a resource pack, or a file of the story itself (`<story>:mce/sounds/<name>.ogg`
or `.wav`, at most 8 MB, OGG Vorbis or WAV): then no resource pack is needed, clients get it from the server.

`/mce reset` and `/mce start` put back what `door`, `block`, `walk` and a leading character changed in the world, unless
somebody has built something else there since (D65).

### 9a. Note - `notes/<path>.json` (D42)

| Field | Type | R/O | Notes |
|---|---|---|---|
| `schemaVersion` | int | R | |
| `title` | key | R | |
| `pages` | list of keys, 1-64 | R | a page longer than the sheet goes on over the next one |
| `from` | key | O | signature under the last page |
| `look` | `paper\|stone\|screen` | O [`paper`] | what it is written on |

Found notes stay in the journal (J) and in the save. `/mce note give|take <id> [players]`.

---

### 9b. Effect - `effects/<path>.json` (D61)

`{ "ticks": 40, "layers": [Layer, ...] }`: for `ticks` new particles come, then the last ones live on. 1 to 12 layers.

| Field of a layer | Type | R/O | Notes |
|---|---|---|---|
| `shape` | `soft dot star ring smoke flame leaf flake heart drop note streak bubble square cross petal` | O [`soft`] | |
| `picture` | id | O | a PNG of the story, `mce/effects/<name>.png`, up to 256x256; instead of `shape` |
| `frames` | 1..16 | O [`1`] | so many pictures stand under each other in the PNG and are shown one after another: wings of a bird |
| `color`, `colorEnd` | `"#rrggbb"` | O [white, the same] | |
| `alpha` | 0..1 | O [`1`] | |
| `size`, `sizeEnd` | blocks | O | |
| `spin` | degrees in a second | O [`0`] | |
| `glow` | bool | O [`false`] | bright in the dark, brighter where many meet |
| `flat` | bool | O [`false`] | lies on the ground |
| `count` | int | O | in a second, or at once with `burst` |
| `burst` | bool | O [`false`] | all at once; `every`: again after so many ticks |
| `delay`, `life` | ticks | O | |
| `from`, `area` | `ball box ring`, vec | O | where they come from and how large that place is |
| `way` | vec | O | forward, up, right; blocks in a second |
| `wild`, `out`, `fall`, `slow`, `swirl`, `sway` | number | O [`0`] | to all sides; from the middle; down faster and faster; slows down; turns in a second; to the sides |
| `follow` | bool | O [`false`] | does not stay behind when the one it is on goes |

Ready ones are `mce:<name>`: ash aura birds bubbles dust embers explosion fire fireflies fog healing hearts leaves magic notes petals portal
rain smoke snow sparks splash stardust. `/mce effect <id> at <pos>`, `/mce effect <id> on <who> [spot]`.

---

### 9c. Look and main menu - `assets/mce/look/` (D70, D71)

Not a part of a story but of a modpack. The editor writes the same files to `config/mce/look`, which come before those
of resource packs and mods.

- `look.json`: `style: string [moth]` (§9d), `colors: {<tone>: "#rrggbb" or "#aarrggbb"}`, `ornaments: bool [true]`,
  `corners: {<piece>: {picture: px, screen: units}}`. Tones: `gold text soft muted off panel panel_low inset button
  button_low line rim band picked green red blue`.
- `<piece>.png`: a picture instead of what is drawn in code; its corners keep their size, the middle stretches.
  Pieces: `window panel inset button button_hover button_picked button_off`.
- The icons are `assets/mce/textures/gui/icons_1..6.png`, replaced as any texture.
- `menu.json`: `on: bool`, `back: world/picture/film/color`, `file?`, `color?`, `dim 0..1 [0.25]`, `music?` (ogg, wav),
  `parts: []`. A part: `kind: button/text/picture`, `text` (words or a translation key), `sideX`, `sideY` (-1, 0, 1: from
  which side `x` and `y` are counted), `x`, `y`, `w`, `h`, `color?`, `file?`, `frame [true]`, `do`, `arg?`.
- A picture may have `intro` and `outro`: `soft`, or the name of `<name>.png` with frames beside each other and
  `<name>.json`: `{ "frames": 46, "columns": 8, "fps": 17, "box": [x, y, w, h] }`, where `box` is where the still picture
  is in a frame. The intro is played when the game has started, the outro before a game begins (a click skips it).
- `do`: `new_game` (`arg`: a world in `config/mce/worlds` or `saves` that is copied), `continue`, `worlds`, `servers`,
  `server` (`arg`: address), `options`, `language`, `mods`, `credits`, `link` (`arg`: https only), `quit`, `nothing`.
- `scenes.json` of the look: `shop`, `board` - `{eye?, aim?, <thing>?: [x, y, z], picture?: file}`, moved by so many blocks from the
  usual place (-12..12). Things: `trader`, `goods`, `lamp` of the shop, `candles` of the board.
- The mod brings a `menu.json` of its own with the film `book.avi` and the logo of MushStory; a file in `config/mce/look` or a resource pack comes
  before it, `"on": false` gives back the menu of the game.
- A film is an AVI with JPEG frames. The editor makes it from any video with ffmpeg; players do not need that.

### 9c1. The whole game as a file (D208)

"Pack the game" in the editor writes `config/mce/exported/<name>-<version>.mrpack`, which launchers open as a game of its own:

- `modrinth.index.json`: the name, the versions of Minecraft and NeoForge. `overrides/mods/`: all mods that are on.
- `overrides/config/mce/look/`: the main menu and the look. `overrides/resourcepacks/` and `options.txt`: the packs that are on.
- The world without progress and things of players: in `overrides/config/mce/worlds/` when the menu has a button with
  `new_game` (every such button then begins it), else in `overrides/saves/`.
- Settings of other mods and shader packs are left out.

### 9c2. Own look of everything - `config/mce/look/assets/` (D197)

A resource pack without a zip, above all others: a file at `config/mce/look/assets/mce/textures/gui/...` takes the place of the
picture of the mod; `lang/<language>.json` of its words; `sounds/...ogg` of its sounds. The editor writes them ("Look of the
mechanics"). Colours that are no pictures are in `mce/look/tints.json`: `{"sky.day_high": "#3f7acf"}`; the names are in the editor.

### 9d. Styles of the game part - `assets/mce/look/styles/<id>.json` (D92)
Everything a player sees (dialogues, tasks, the journal, shops, marks) is put together from the parts of one style. The
editor is not touched by it. A file in `config/mce/look/styles/` goes before one of a resource pack. Which one is on:
the `style` of a story or of an action, else `"style"` in `look.json`, else `moth`. Colours and pictures of `look.json`
go before those of the style.

| Field | |
|---|---|
| `shadow` | words have a shadow; `false` on light panels |
| `colors` | words and lines on a panel, names as in `look.json` |
| `world` | the same for words right over the world |
| `parts` | `{name: [layer, ...]}`, drawn one over another |
| `signs` | whose set of small pictures it takes (`textures/gui/signs/<signs>`), left out: the usual one |
| `letter` | colour of the words on the part `letter` |
| `edge` | colour of the dark line around pictures over the world |
| `crest` | how wide the ornament over a window is, so words keep away from it |

Parts: `window panel panel_lit inset button button_lit button_picked button_off plate medal medal_small bar letter stone
screen key key_down ribbon`, eight pointers `pointer_0` (up) to `pointer_7` clockwise, and `book page tab tab_lit tab_open` for a journal that is a book (without them it is a `window`).

A layer is one of these; each may have `in` (that far inside the part) or `out`:

| Layer | |
|---|---|
| `{"fill": [upper, lower]}` | `#aarrggbb` or the name of a colour; `low`: only so high, at the bottom |
| `{"tile": "minecraft:textures/block/oak_planks.png"}` | the texture again and again from the middle; `size`, `tint`, `alpha`, `frames`, `ticks` |
| `{"strip": texture}` | along the four sides, the outer edge outside; `from`, `thick` |
| `{"shade": 7}` | darker towards the edges, so many steps |
| `{"frame": colour}` | a line of one dot |
| `{"nine": sprite, "border": 8}` | corners stay, sides and middle repeat; `hollow`: no middle |
| `{"row": sprite, "step": 12}` | pictures along the sides; `at`, `keep`, `top` |
| `{"pic": sprite or .png}` | one picture; `x: left middle right`, `y: top middle bottom`, `dx`, `dy`, `least`: only on parts this wide |

A sprite without a namespace is `assets/mce/textures/gui/sprites/game/<name>.png`. The ready styles are made by
`tools/make_frames.py` from `tools/styles/*.py`; a copy of one of their files under a new name is the shortest way to a new
style.

### 9e. Panel - `panels/<path>.json` (D236)

What an author draws on the screen: an own hotbar, inventory, bars, a window with buttons. In the editor: "Panel on the screen".

| Field | Type | R/O | Notes |
|---|---|---|---|
| `name` | key | O | |
| `window` | bool | O [`false`] | takes the mouse and is closed with Esc; else it is there while one plays |
| `always` | bool | O [`false`] | there by itself, without an action |
| `key` | name of a key | O | opens and closes it; `inventory`: in place of the inventory of the game |
| `require` | Expr | O | seen only while this is so |
| `hides` | list of `hotbar health food armor air xp crosshair effects` | O | what of the game, or of the ready mechanics, is not drawn meanwhile |
| `dim` | 0-1 | O [0.5] | how dark the world behind a window is |
| `parts` | list | R | up to 128, drawn in this order |

A part has `kind` (`text bar row picture item slot button box`), `side` of the screen it keeps to (`middle`, `top_left`, ...),
`at: [x, y]` from there and `size: [w, h]` in points of the interface, `look` (`none window panel inset button plate`, from the
style of the pack), `color`, `back`, `require?`, and as its kind needs: `text`; `of` whose number it shows (`health food armor air
xp level items chosen purse fear hour day` or a variable) and `most`; `way` a bar fills; `picture`; `item`; `slot` of the
inventory (0-8 at hand, 9-35 bag, 36-39 armour from the boots, 40 other hand, -1 what is in the hand); `actions` of a click
in a window. Things are moved between slots as in the game, and the server decides.

### 9f. World to choose - `realms/<path>.json` (D233)

| Field | Type | R/O | Notes |
|---|---|---|---|
| `name` | key | R | |
| `about` | key | O | |
| `anchor` | id | O | where one arrives; without it nobody can go there yet |
| `item` | id | O | stands for it where there is no picture |
| `color` | `#rrggbb` | O | |
| `state` | `open\|locked\|hidden` | O [`open`] | until the story says otherwise (action `realm`) |
| `require` | Expr | O | locked while this is not so |
| `shut` | key | O | what is read when it is locked |
| `changes` | list | O | `require` and any of the fields above that become other then; the last one that fits counts |
| `first`, `enter` | Action[] | O | at the first arrival, at every arrival |

**Rules of a world** (D254): the same fields stand in a realm, for that world, and in `project.json`, for all others. What is not
said in the realm is asked in the project, then it is as in the game. Of several realms in one dimension the one whose place is
nearest counts; each location is a world of its own.

| Field | Values | Without it |
|---|---|---|
| `comes` | `spawn`, `last`: where the player left it | `spawn` |
| `death` | `here`: one comes back in this world, `game`: bed or first spawn | `here`; in the usual world `game` while neither `death` nor `spawn` is there |
| `spawn` | place one comes back to | the `anchor` of the realm, or where the location begins |
| `beds` | bool: a bed or the action `revive` in the same world goes before (`revive` always) | true |
| `keeps` | `drop all worn lose`; `worn` is the hotbar, armour, belt and backpack | `drop` |
| `xp` | bool | as `keeps: all` |
| `revived` | Action[]: when the player is back | |
| `abyss` | `death`, `spawn`, `back`: to the ground they fell from | `death` |
| `below` | height under which the void begins | where there is no ground down to the end of the world |
| `hurt` | half hearts the way back costs | 0 |
| `builds monsters pvp fall starve` | bool | true |
| `mode` | `survival adventure`; whoever is in creative mode is left alone | |

The block `mce:gate` opens the window; the action `realms` does it anywhere.

### 9g. Character of the player - `roles/<path>.json` (D257)

| Field | Type | R/O | Notes |
|---|---|---|---|
| `hero` | `me` or npc id | O [`me`] | who it is |
| `name`, `about` | key | O | without a name the one of the character |
| `color` | `#rrggbb` | O | the lamp of their room |
| `room` | `study workshop garden cabin camp cellar kitchen lab` | O [`study`] | the look of their room |
| `state` | `open\|locked\|hidden` | O [`open`] | until the story says otherwise (action `role`) |
| `require` | Expr | O | locked while this is not so |
| `shut` | key | O | what is read when they are locked |
| `changes` | list | O | `require` and any of `name about state shut room` that become other then; the last one that fits counts |
| `plays` | bool | O [true] | the player can go on as them from the window |
| `price` | `points\|fragments\|levels` | O [`points`] | what learning costs. Points belong to this character alone. Without the mod of ready mechanics `fragments` are points |
| `steps` | list, 24 at most | O | `id`, `name`, `about?`, `item`, `cost` [1], `more` [0]: dearer each time, `times` [1], `needs: id[]`, `require?`, `gives: {what, much}[]` as in a skill (§9.1 `growth`), `then: Action[]`. It counts while this character is played |
| `tasks` | list | O | `quest`, `require?`: it is not seen before, `points` [1] for doing it |
| `talks` | list | O | `dialogue`, `name`, `with?`: who sits there too, `require?`, `points` [0], `again` [true] |
| `anchor items health speed power doing can` | | O | as of a character in the action `heroes` |

A quest or a talk begun in the window makes the player this character first, unless `plays` is false.

### 9i. Group of characters - `folks/<path>.json` (D281)

| Field | Type | R/O | Notes |
|---|---|---|---|
| `name` | key | R | |
| `about` | key | O | in the journal |
| `item`, `color` | id, `#rrggbb` | O | their flag |
| `members` | npc id[] | O | 64 at most; one character may be in several groups |
| `start` | 0..100 | O [50] | what they think of a player before anything has happened |
| `steps` | list, 12 at most | O | `from` [0], `name`, `talks` [true], `says`: instead of a talk, `prices` [100]: what they sell costs so much of the usual, 10..1000, `then: Action[]`: when the opinion comes to this step from either side. Without the list: from 0, 20, 40, 65, 85 with usual names |
| `deeds` | list | O | what they mind: `to` = `hit steals breaks kills helps gift`, `item`: what is given or in the hand, `much` -100..100 [-10], `says`: what the witness tells, `often` (as in `react`; a present once a day, others each time), `require` |
| `news` | `at_once\|by_word` | O [`at_once`] | `by_word`: who has seen it goes to the nearest of their own and tells; only then the opinion changes |
| `late` | 1..3600 s | O [60] | so much later all know, whether it was told or not |
| `caught` | Action[] | O | the player speaks to the witness on the way. Once for each news |
| `others` | list | O | `folk`, `share` -1..1 [0.5]: this part of each change is theirs, too. Below 0: enemies |
| `lines` | list | O | `text`, `from` [0], `to` [100], `require`: said to a player who passes by while the opinion is between the two |
| `chats` | list | O | `says`: keys by turns, `from`, `to`, `require`: two of them who stand together and have nothing to do |
| `common` | bool | O [false] | one opinion for all players |
| `shown` | bool | O [true] | the plate, the journal and the sign over the witness |

Action `standing`: `folk`, `add`, `set`, `quiet`: no plate, `hush`: whoever is on the way to tell about this player keeps silent, `often`.
Functions `standing(folk)` and `folk_news(folk)`: somebody is on the way to tell.

In a talk the speaker `mce:them` is the character the player talks to, so a group shares one talk. Only in `dialogues`, not in a chat
among characters.

An `idle` whose name begins with `work_` rests while the character is spoken to or goes somewhere for the story.

### 9h. What waits for a player (D148, D183, D256, D258)

| The player | What waits |
|---|---|
| looks into a window of their own | as `pause` of the project says (§3) |
| is dead | talks, timers, `later`, events, disasters, failing lamps, frights |
| watches a scene | the same; what a scene itself has put off goes on in it |
| is far from who speaks | a talk on the way (`presentation: hud`), as its `away` says. Also one whose speaker was never near: they have to be found. `go_on`: it is heard from anywhere. A call with a device always is |
| talks with somebody else | the talk on the way is put aside. While one waits for somebody far away, others can begin |
| has left, or the world was closed | everything. A scene goes on at its moment, a talk at its line, talks that waited for their turn come after |
| is in a scene, a talk or a window at the hour of an event | the event comes right after |

## 10. Trigger - `triggers/<path>.json`

Something happens and the story goes on. The editor calls them events.

| Field | Type | R/O | Notes |
|---|---|---|---|
| `schemaVersion` | int | R | |
| `when` | see below | O [`enter`] | |
| `shape` | `{ "box": { "min": vec, "max": vec } }` or `{ "sphere": { "center": vec, "radius": f } }` | R for `enter exit inside use look` | for the others: only there |
| `anchor` | id | R with `shape` | |
| `does` | a deed as in `growth` (`kill`, `sleep`, `eat`, `get`, `mine`, ...), or `target`: a thing of a live scene was broken, `of` is its id | R for `does` | |
| `of` | id or #tag | R for `has`, O for `does` | what it is done to, what is carried |
| `count` | int | O [1] | how many times, how many of it; counted over saves |
| `hour` | 0-24 | O [8] | for `hour` |
| `require` | Expr | O | for `fact`: what must become true |
| `repeat` | `once\|once_per_player\|cooldown\|always` | O [`once_per_player`] | |
| `cooldown` | int | R if repeat=cooldown | |
| `prompt` | key | O | with `use`: what the hint under the crosshair says |
| `actions` | list of inline actions | R | same set as quest `onComplete` |

| `when` | |
|---|---|
| `enter`, `exit`, `inside` | the player and the place |
| `use` | a right click on a block whose middle is in the shape; what the block does by itself is left out while the trigger can fire |
| `look` | the look falls on the place from at most 48 blocks |
| `join` | the player comes into the world; with `once_per_player` the first time |
| `does` | a deed, `count` times |
| `has` | carries `count` of `of` |
| `hour` | that hour of the day comes, also in a night that is slept through |
| `fact` | `require` becomes true |
| `says` | the player writes one of the words `of` in the chat (D178) |
| `key` | the player presses the key `of` while no window is open: `r`, `f6`, `left.alt` (D236) |
| `signal` | the action `signal` with the name `of` (D178), or the command `/mce signal <of> [players]` of a data pack, a command block or another mod (D202) |

While a scene is on, all of them wait; those that start a talk also wait for the end of another one.

---

## 11. Localisation

`lang/<locale>.json` is a flat `{ key: string }` map. Keys must start with `mce.story.<ns>.`.

In a text `{player}`, `{time}`, `{day}`, `{fragments}` and `{name}` of a variable are filled in, `{other:name}` for one of another
story (D179). After it may stand words to choose from: `{coins|coin|coins}` by the number (with three: 1, 2-4, 5 and more as in
Ukrainian), `{met|again|for the first time}` by yes and no. An unknown name stays as it is written.

Names the author gave in the editor are texts too and change nothing in the game (D137): `mce.story.<ns>.called.<kind>.<path>` for
triggers, dialogues, scenes and other documents without a title, `mce.story.<ns>.called.story` for the story itself.
Validator: missing key in `defaultLocale` = error; missing in other locales = warning
("untranslated"). Formatting codes in text: `§` codes are rejected; style comes from the
dialogue UI (speaker colour, emphasis markup `*word*` as v1.x idea).

---

## 12. Versioning and migration policy

- `schemaVersion` is per **file type**. Current versions live in `JsonMigrator.CURRENT`. Lang files have no `schemaVersion`.
- Migration = ordered chain of pure functions `JsonObject vN → JsonObject vN+1`, one class per
  step, per file type. No step may read other files or the world.
- Loader: `version < current` → run chain, log "migrated demo:x from v1 to v3" once;
  `version == current` → decode; `version > current` → error "needs newer MCE", file skipped.
- Every step has golden tests: `golden/<type>/v<N>.json` → expected `v<N+1>.json`.
- The editor always writes the current version. Export never writes old versions.
- Saved data (`SavedData`, attachments) follows the same rule with its own version numbers.

### The beginning of a world (D290)

- `data/mce_played.dat`: what was there before somebody has played - blocks with what is in them, beings, things set up since. Changes of
  players in creative mode are building and are not kept there; changes of a story are, whoever is there
- `data/mce_begin.dat`: the hour a new game begins at, whether blocks touched by hand come back, which characters still have to go back
- `mce/begin.json`: an empty mark; when the world is opened with it, everything goes back and the mark is gone. A game file (`.mrpack`) and
  "new game" from the menu put it there. `/mce anew` does the same at once
- `mce/trial.json`: `{"of": "<folder>"}`, this world is a copy for a trial; documents and places are those of the other one
- A schema change that cannot be expressed as a pure step (needs world data) is not allowed in a
  minor release.

---

## 13. Validation report

Every issue: `{ severity: error|warning|info, file: id, path: "nodes[3].options[1].next",
code: "dangling_ref", message: key, args: [...] }`. The same structure feeds `/mce validate`,
the editor console (clickable path) and the log.
