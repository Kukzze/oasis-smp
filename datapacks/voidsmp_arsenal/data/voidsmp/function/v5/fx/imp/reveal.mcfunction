particle minecraft:firework ~ ~2 ~ 0.5 2 0.5 0.1 60 force
playsound minecraft:entity.firework_rocket.twinkle_far player @a ~ ~ ~ 3 1
execute as @e[distance=..16,type=!#voidsmp:non_living,tag=!v5_src] run effect give @s minecraft:glowing 12 0
