tag @s add v3_shooter
playsound minecraft:entity.generic.explode player @a ~ ~ ~ 1 1.6
scoreboard players set #r v3_ray 0
execute anchored eyes positioned ^ ^ ^ rotated ~0 ~0 positioned ^ ^ ^0.6 run function voidsmp:v3/gun/shotgun/ray
scoreboard players set #r v3_ray 0
execute anchored eyes positioned ^ ^ ^ rotated ~3.5 ~0 positioned ^ ^ ^0.6 run function voidsmp:v3/gun/shotgun/ray
scoreboard players set #r v3_ray 0
execute anchored eyes positioned ^ ^ ^ rotated ~-3.5 ~0 positioned ^ ^ ^0.6 run function voidsmp:v3/gun/shotgun/ray
scoreboard players set #r v3_ray 0
execute anchored eyes positioned ^ ^ ^ rotated ~0 ~3 positioned ^ ^ ^0.6 run function voidsmp:v3/gun/shotgun/ray
scoreboard players set #r v3_ray 0
execute anchored eyes positioned ^ ^ ^ rotated ~0 ~-3 positioned ^ ^ ^0.6 run function voidsmp:v3/gun/shotgun/ray
execute as @e[tag=v3_hit] at @s run function voidsmp:v3/gun/shotgun/apply_hits
tag @s remove v3_shooter
