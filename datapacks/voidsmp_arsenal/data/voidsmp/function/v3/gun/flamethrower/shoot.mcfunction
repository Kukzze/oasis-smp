tag @s add v3_shooter
playsound minecraft:item.firecharge.use player @a ~ ~ ~ 1 1.3
scoreboard players set #r v3_ray 0
execute anchored eyes positioned ^ ^ ^ rotated ~0 ~0 positioned ^ ^ ^0.6 run function voidsmp:v3/gun/flamethrower/ray
scoreboard players set #r v3_ray 0
execute anchored eyes positioned ^ ^ ^ rotated ~7 ~0 positioned ^ ^ ^0.6 run function voidsmp:v3/gun/flamethrower/ray
scoreboard players set #r v3_ray 0
execute anchored eyes positioned ^ ^ ^ rotated ~-7 ~0 positioned ^ ^ ^0.6 run function voidsmp:v3/gun/flamethrower/ray
scoreboard players set #r v3_ray 0
execute anchored eyes positioned ^ ^ ^ rotated ~0 ~6 positioned ^ ^ ^0.6 run function voidsmp:v3/gun/flamethrower/ray
scoreboard players set #r v3_ray 0
execute anchored eyes positioned ^ ^ ^ rotated ~0 ~-6 positioned ^ ^ ^0.6 run function voidsmp:v3/gun/flamethrower/ray
execute as @e[tag=v3_hit] at @s run function voidsmp:v3/gun/flamethrower/apply_hits
tag @s remove v3_shooter
