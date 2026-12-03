tag @s add v3_shooter
playsound minecraft:entity.firework_rocket.launch player @a ~ ~ ~ 1 0.6
scoreboard players set #r v3_ray 0
execute anchored eyes positioned ^ ^ ^ rotated ~0 ~0 positioned ^ ^ ^0.6 run function voidsmp:v3/gun/rocket_launcher/ray
tag @s remove v3_shooter
