tag @s add v3_shooter
playsound minecraft:entity.firework_rocket.blast player @a ~ ~ ~ 1 1.7
scoreboard players set #r v3_ray 0
execute anchored eyes positioned ^ ^ ^ rotated ~0 ~0 positioned ^ ^ ^0.6 run function voidsmp:v3/gun/desi_katta/ray
tag @s remove v3_shooter
