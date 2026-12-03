scoreboard players set @s v_cd 80
scoreboard players set @s v_ray 0
particle minecraft:large_smoke ~ ~1 ~ 0.3 0.6 0.3 0.02 25
playsound minecraft:entity.enderman.teleport player @a ~ ~ ~ 1 0.6
execute anchored eyes positioned ^ ^ ^0.5 run function voidsmp:dagger/ray
effect give @s minecraft:invisibility 2 0 true
effect give @s minecraft:speed 2 1 true
