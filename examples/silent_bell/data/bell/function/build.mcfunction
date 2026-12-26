# The village. Runs at the feet of the player, facing south.
kill @e[tag=bell_story]
fill ~-24 ~ ~-12 ~24 ~11 ~36 minecraft:air
fill ~-24 ~-1 ~-12 ~24 ~-1 ~36 minecraft:grass_block
# the road
fill ~-1 ~-1 ~-4 ~1 ~-1 ~22 minecraft:dirt_path
fill ~2 ~-1 ~11 ~12 ~-1 ~12 minecraft:dirt_path
fill ~-3 ~-1 ~3 ~5 ~-1 ~8 minecraft:cobblestone
# the bell tower
fill ~8 ~ ~10 ~8 ~5 ~10 minecraft:spruce_log
fill ~12 ~ ~10 ~12 ~5 ~10 minecraft:spruce_log
fill ~8 ~ ~14 ~8 ~5 ~14 minecraft:spruce_log
fill ~12 ~ ~14 ~12 ~5 ~14 minecraft:spruce_log
fill ~7 ~6 ~9 ~13 ~6 ~15 minecraft:spruce_slab
fill ~8 ~6 ~10 ~12 ~6 ~14 minecraft:spruce_planks
fill ~9 ~7 ~11 ~11 ~7 ~13 minecraft:spruce_slab
setblock ~10 ~5 ~12 minecraft:bell[attachment=ceiling]
# two houses
fill ~-12 ~ ~2 ~-6 ~3 ~8 minecraft:oak_planks hollow
fill ~-12 ~3 ~2 ~-6 ~3 ~8 minecraft:oak_planks
fill ~-13 ~4 ~1 ~-5 ~4 ~9 minecraft:spruce_slab
fill ~-12 ~5 ~3 ~-6 ~5 ~7 minecraft:spruce_slab
setblock ~-6 ~1 ~3 minecraft:glass
setblock ~-6 ~1 ~7 minecraft:glass
setblock ~-9 ~2 ~5 minecraft:lantern[hanging=true]
setblock ~-6 ~ ~5 minecraft:spruce_door[facing=west,half=lower]
setblock ~-6 ~1 ~5 minecraft:spruce_door[facing=west,half=upper]
fill ~-12 ~ ~12 ~-6 ~3 ~18 minecraft:oak_planks hollow
fill ~-12 ~3 ~12 ~-6 ~3 ~18 minecraft:oak_planks
fill ~-13 ~4 ~11 ~-5 ~4 ~19 minecraft:spruce_slab
fill ~-12 ~5 ~13 ~-6 ~5 ~17 minecraft:spruce_slab
setblock ~-6 ~1 ~13 minecraft:glass
setblock ~-6 ~1 ~17 minecraft:glass
setblock ~-9 ~2 ~15 minecraft:lantern[hanging=true]
# this one is locked: the code is the year on the stone by the bell
setblock ~-6 ~ ~15 minecraft:iron_door[facing=west,half=lower]
setblock ~-6 ~1 ~15 minecraft:iron_door[facing=west,half=upper]
setblock ~-10 ~ ~15 minecraft:lectern[facing=east]
setblock ~7 ~ ~12 minecraft:chiseled_stone_bricks
# lanterns along the road
setblock ~-3 ~ ~3 minecraft:spruce_fence
setblock ~-3 ~1 ~3 minecraft:lantern
setblock ~5 ~ ~3 minecraft:spruce_fence
setblock ~5 ~1 ~3 minecraft:lantern
setblock ~-3 ~ ~18 minecraft:spruce_fence
setblock ~-3 ~1 ~18 minecraft:lantern
setblock ~3 ~ ~18 minecraft:spruce_fence
setblock ~3 ~1 ~18 minecraft:lantern
# the trees and the camp
fill ~-12 ~3 ~22 ~-8 ~4 ~26 minecraft:spruce_leaves[persistent=true]
fill ~-11 ~5 ~23 ~-9 ~6 ~25 minecraft:spruce_leaves[persistent=true]
setblock ~-10 ~7 ~24 minecraft:spruce_leaves[persistent=true]
fill ~-10 ~ ~24 ~-10 ~5 ~24 minecraft:spruce_log
fill ~-8 ~3 ~32 ~-4 ~4 ~36 minecraft:spruce_leaves[persistent=true]
fill ~-7 ~5 ~33 ~-5 ~6 ~35 minecraft:spruce_leaves[persistent=true]
setblock ~-6 ~7 ~34 minecraft:spruce_leaves[persistent=true]
fill ~-6 ~ ~34 ~-6 ~5 ~34 minecraft:spruce_log
fill ~2 ~3 ~31 ~6 ~4 ~35 minecraft:spruce_leaves[persistent=true]
fill ~3 ~5 ~32 ~5 ~6 ~34 minecraft:spruce_leaves[persistent=true]
setblock ~4 ~7 ~33 minecraft:spruce_leaves[persistent=true]
fill ~4 ~ ~33 ~4 ~5 ~33 minecraft:spruce_log
fill ~6 ~3 ~24 ~10 ~4 ~28 minecraft:spruce_leaves[persistent=true]
fill ~7 ~5 ~25 ~9 ~6 ~27 minecraft:spruce_leaves[persistent=true]
setblock ~8 ~7 ~26 minecraft:spruce_leaves[persistent=true]
fill ~8 ~ ~26 ~8 ~5 ~26 minecraft:spruce_log
fill ~10 ~3 ~29 ~14 ~4 ~33 minecraft:spruce_leaves[persistent=true]
fill ~11 ~5 ~30 ~13 ~6 ~32 minecraft:spruce_leaves[persistent=true]
setblock ~12 ~7 ~31 minecraft:spruce_leaves[persistent=true]
fill ~12 ~ ~31 ~12 ~5 ~31 minecraft:spruce_log
fill ~-16 ~3 ~28 ~-12 ~4 ~32 minecraft:spruce_leaves[persistent=true]
fill ~-15 ~5 ~29 ~-13 ~6 ~31 minecraft:spruce_leaves[persistent=true]
setblock ~-14 ~7 ~30 minecraft:spruce_leaves[persistent=true]
fill ~-14 ~ ~30 ~-14 ~5 ~30 minecraft:spruce_log
fill ~-10 ~3 ~27 ~-6 ~4 ~31 minecraft:spruce_leaves[persistent=true]
fill ~-9 ~5 ~28 ~-7 ~6 ~30 minecraft:spruce_leaves[persistent=true]
setblock ~-8 ~7 ~29 minecraft:spruce_leaves[persistent=true]
fill ~-8 ~ ~29 ~-8 ~5 ~29 minecraft:spruce_log
fill ~5 ~3 ~19 ~9 ~4 ~23 minecraft:spruce_leaves[persistent=true]
fill ~6 ~5 ~20 ~8 ~6 ~22 minecraft:spruce_leaves[persistent=true]
setblock ~7 ~7 ~21 minecraft:spruce_leaves[persistent=true]
fill ~7 ~ ~21 ~7 ~5 ~21 minecraft:spruce_log
fill ~-7 ~3 ~19 ~-3 ~4 ~23 minecraft:spruce_leaves[persistent=true]
fill ~-6 ~5 ~20 ~-4 ~6 ~22 minecraft:spruce_leaves[persistent=true]
setblock ~-5 ~7 ~21 minecraft:spruce_leaves[persistent=true]
fill ~-5 ~ ~21 ~-5 ~5 ~21 minecraft:spruce_log
setblock ~-1 ~ ~28 minecraft:campfire
setblock ~2 ~ ~29 minecraft:spruce_log[axis=z]
setblock ~-4 ~ ~28 minecraft:spruce_log[axis=z]
# places the story uses
execute positioned ~0 ~0 ~4 run mce anchor set bell_square 0
execute positioned ~3 ~0 ~6 run mce anchor set bell_orest 0
execute positioned ~1 ~0 ~17 run mce anchor set bell_wait 0
execute positioned ~10 ~0 ~12 run mce anchor set bell_tower 0
execute positioned ~10 ~4 ~12 run mce anchor set bell_top 0
execute positioned ~-6 ~0 ~15 run mce anchor set bell_house 0
execute positioned ~-1 ~0 ~30 run mce anchor set bell_camp 0
# characters
execute positioned ~3 ~ ~6 run mce npc spawn bell:orest
execute positioned ~3 ~ ~6 run tag @e[type=mce:npc,distance=..1.5] add bell_story
execute positioned ~-1 ~ ~30 run mce npc spawn bell:danko
execute positioned ~-1 ~ ~30 run tag @e[type=mce:npc,distance=..1.5] add bell_story
