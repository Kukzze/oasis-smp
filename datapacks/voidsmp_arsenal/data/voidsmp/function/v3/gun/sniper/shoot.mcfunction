tag @s add v3_shooter
playsound minecraft:entity.generic.explode player @a ~ ~ ~ 1 1.9
scoreboard players set #r v3_ray 0
execute anchored eyes positioned ^ ^ ^ rotated ~0 ~0 positioned ^ ^ ^0.6 run function voidsmp:v3/gun/sniper/ray
tag @s remove v3_shooter
