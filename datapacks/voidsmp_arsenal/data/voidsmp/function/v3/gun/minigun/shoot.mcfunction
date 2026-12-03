tag @s add v3_shooter
playsound minecraft:entity.firework_rocket.blast player @a ~ ~ ~ 1 1.2
scoreboard players set #r v3_ray 0
execute anchored eyes positioned ^ ^ ^ rotated ~1.2 ~0.6 positioned ^ ^ ^0.6 run function voidsmp:v3/gun/minigun/ray
scoreboard players set #r v3_ray 0
execute anchored eyes positioned ^ ^ ^ rotated ~-1.2 ~-0.6 positioned ^ ^ ^0.6 run function voidsmp:v3/gun/minigun/ray
execute as @e[tag=v3_hit] at @s run function voidsmp:v3/gun/minigun/apply_hits
tag @s remove v3_shooter
