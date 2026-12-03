particle minecraft:end_rod ~ ~ ~ 0.5 0.5 0.5 0.4 80 force
playsound minecraft:entity.firework_rocket.twinkle player @a ~ ~ ~ 2 1.6
execute as @e[distance=..6,type=!#voidsmp:non_living] run effect give @s minecraft:blindness 3 0
execute as @e[distance=..6,type=!#voidsmp:non_living] run effect give @s minecraft:nausea 5 0
