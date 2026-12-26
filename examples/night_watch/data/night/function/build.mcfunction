# The camp. Runs at the feet of the player, facing south.
kill @e[tag=night_story]
fill ~-17 ~ ~-8 ~17 ~11 ~40 minecraft:air
fill ~-17 ~-1 ~-8 ~17 ~-1 ~40 minecraft:grass_block
# the fence, with a gate and a gap on the right
fill ~-14 ~ ~13 ~14 ~ ~36 minecraft:spruce_fence
fill ~-13 ~ ~14 ~13 ~ ~35 minecraft:air
fill ~-1 ~ ~13 ~1 ~ ~13 minecraft:air
fill ~-11 ~ ~13 ~-10 ~ ~13 minecraft:air
fill ~-2 ~-1 ~12 ~2 ~-1 ~25 minecraft:dirt_path
setblock ~-2 ~1 ~13 minecraft:soul_lantern
setblock ~2 ~1 ~13 minecraft:soul_lantern
# the fire and what to hide behind
setblock ~3 ~ ~25 minecraft:campfire
setblock ~5 ~ ~26 minecraft:spruce_log[axis=z]
setblock ~1 ~ ~24 minecraft:spruce_log[axis=x]
fill ~-9 ~ ~17 ~-7 ~1 ~17 minecraft:barrel
fill ~-12 ~ ~20 ~-11 ~1 ~20 minecraft:hay_block
fill ~-9 ~ ~21 ~-8 ~1 ~22 minecraft:barrel
fill ~-4 ~ ~20 ~-3 ~1 ~20 minecraft:hay_block
fill ~-12 ~ ~25 ~-10 ~1 ~25 minecraft:barrel
fill ~5 ~ ~19 ~6 ~1 ~20 minecraft:barrel
fill ~8 ~ ~23 ~8 ~1 ~24 minecraft:hay_block
# the tents
fill ~-9 ~ ~28 ~-9 ~1 ~32 minecraft:brown_wool
fill ~-5 ~ ~28 ~-5 ~1 ~32 minecraft:brown_wool
fill ~-9 ~ ~32 ~-5 ~1 ~32 minecraft:brown_wool
fill ~-9 ~2 ~28 ~-5 ~2 ~32 minecraft:brown_wool
fill ~-8 ~3 ~28 ~-6 ~3 ~32 minecraft:brown_wool
fill ~-8 ~2 ~28 ~-6 ~2 ~31 minecraft:air
fill ~6 ~ ~29 ~6 ~1 ~33 minecraft:green_wool
fill ~10 ~ ~29 ~10 ~1 ~33 minecraft:green_wool
fill ~6 ~ ~33 ~10 ~1 ~33 minecraft:green_wool
fill ~6 ~2 ~29 ~10 ~2 ~33 minecraft:green_wool
fill ~7 ~3 ~29 ~9 ~3 ~33 minecraft:green_wool
fill ~7 ~2 ~29 ~9 ~2 ~32 minecraft:air
# the hiding place
setblock ~-1 ~ ~3 minecraft:lantern
setblock ~3 ~ ~1 minecraft:spruce_log[axis=z]
fill ~-8 ~3 ~-1 ~-4 ~4 ~3 minecraft:spruce_leaves[persistent=true]
fill ~-7 ~5 ~ ~-5 ~6 ~2 minecraft:spruce_leaves[persistent=true]
setblock ~-6 ~7 ~1 minecraft:spruce_leaves[persistent=true]
fill ~-6 ~ ~1 ~-6 ~5 ~1 minecraft:spruce_log
fill ~4 ~3 ~-5 ~8 ~4 ~-1 minecraft:spruce_leaves[persistent=true]
fill ~5 ~5 ~-4 ~7 ~6 ~-2 minecraft:spruce_leaves[persistent=true]
setblock ~6 ~7 ~-3 minecraft:spruce_leaves[persistent=true]
fill ~6 ~ ~-3 ~6 ~5 ~-3 minecraft:spruce_log
fill ~6 ~3 ~4 ~10 ~4 ~8 minecraft:spruce_leaves[persistent=true]
fill ~7 ~5 ~5 ~9 ~6 ~7 minecraft:spruce_leaves[persistent=true]
setblock ~8 ~7 ~6 minecraft:spruce_leaves[persistent=true]
fill ~8 ~ ~6 ~8 ~5 ~6 minecraft:spruce_log
fill ~-10 ~3 ~6 ~-6 ~4 ~10 minecraft:spruce_leaves[persistent=true]
fill ~-9 ~5 ~7 ~-7 ~6 ~9 minecraft:spruce_leaves[persistent=true]
setblock ~-8 ~7 ~8 minecraft:spruce_leaves[persistent=true]
fill ~-8 ~ ~8 ~-8 ~5 ~8 minecraft:spruce_log
fill ~-5 ~3 ~-8 ~-1 ~4 ~-4 minecraft:spruce_leaves[persistent=true]
fill ~-4 ~5 ~-7 ~-2 ~6 ~-5 minecraft:spruce_leaves[persistent=true]
setblock ~-3 ~7 ~-6 minecraft:spruce_leaves[persistent=true]
fill ~-3 ~ ~-6 ~-3 ~5 ~-6 minecraft:spruce_log
fill ~3 ~3 ~7 ~7 ~4 ~11 minecraft:spruce_leaves[persistent=true]
fill ~4 ~5 ~8 ~6 ~6 ~10 minecraft:spruce_leaves[persistent=true]
setblock ~5 ~7 ~9 minecraft:spruce_leaves[persistent=true]
fill ~5 ~ ~9 ~5 ~5 ~9 minecraft:spruce_log
fill ~-16 ~3 ~2 ~-12 ~4 ~6 minecraft:spruce_leaves[persistent=true]
fill ~-15 ~5 ~3 ~-13 ~6 ~5 minecraft:spruce_leaves[persistent=true]
setblock ~-14 ~7 ~4 minecraft:spruce_leaves[persistent=true]
fill ~-14 ~ ~4 ~-14 ~5 ~4 minecraft:spruce_log
# places the story uses
execute positioned ~ ~ ~ run mce anchor set night_start 0
execute positioned ~1 ~ ~4 run mce anchor set night_lesia 0
execute positioned ~-7 ~ ~30 run mce anchor set night_tent 0
# characters
execute positioned ~1 ~ ~4 run mce npc spawn night:lesia
execute positioned ~1 ~ ~4 run tag @e[type=mce:npc,distance=..1.5] add night_story
execute positioned ~-7 ~ ~30 run mce npc spawn night:taras
execute positioned ~-7 ~ ~30 run tag @e[type=mce:npc,distance=..1.5] add night_story
execute positioned ~8 ~ ~16 run mce npc spawn night:guard_gate
execute positioned ~8 ~ ~16 run tag @e[type=mce:npc,distance=..1.5] add night_story
execute positioned ~2 ~ ~22 run mce npc spawn night:guard_fire
execute positioned ~2 ~ ~22 run tag @e[type=mce:npc,distance=..1.5] add night_story
