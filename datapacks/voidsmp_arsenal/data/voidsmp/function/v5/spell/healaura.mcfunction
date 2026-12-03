tag @s add v5_src
particle minecraft:end_rod ~ ~1 ~ 3 1 3 0.05 80
particle minecraft:heart ~ ~1 ~ 3 1 3 0 20
playsound minecraft:block.beacon.power_select player @a ~ ~ ~ 1 1.5
execute as @a[distance=..8] run effect give @s minecraft:instant_health 1 1
execute as @a[distance=..8] run effect give @s minecraft:regeneration 6 1
execute as @e[distance=..8,type=#minecraft:undead] run damage @s 8 minecraft:magic by @a[tag=v5_src,limit=1]
tag @s remove v5_src
