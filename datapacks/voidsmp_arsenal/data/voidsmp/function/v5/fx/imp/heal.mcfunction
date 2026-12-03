particle minecraft:heart ~ ~ ~ 2 1 2 0 25
playsound minecraft:block.amethyst_block.chime player @a ~ ~ ~ 1 1.4
execute as @a[distance=..4.5] run effect give @s minecraft:instant_health 1 1
execute as @a[distance=..4.5] run effect give @s minecraft:regeneration 6 1
