# Run this standing on flat ground in a new world: /function night:start
# It clears a 35 x 49 area in front of you, builds the camp and starts the story. Run it again to start over.
execute align xyz positioned ~0.5 ~ ~0.5 rotated 0 0 run function night:build
gamerule doMobSpawning false
gamerule doDaylightCycle false
time set 18000
weather clear
mce reset night @s
mce quest start night:friend @s
mce scene play night:intro @s
