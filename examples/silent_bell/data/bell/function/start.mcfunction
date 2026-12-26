# Run this standing on flat ground in a new world: /function bell:start
# It clears a 49 x 49 square around you, builds the village and starts the story. Run it again to start over.
execute align xyz positioned ~0.5 ~ ~0.5 rotated 0 0 run function bell:build
gamerule doMobSpawning false
time set 12300
weather clear
clear @s minecraft:iron_ingot
mce reset bell @s
mce quest start bell:silence @s
mce scene play bell:intro @s
