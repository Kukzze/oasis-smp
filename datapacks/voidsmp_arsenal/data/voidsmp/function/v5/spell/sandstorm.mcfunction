tag @s add v5_src
particle minecraft:white_ash ~ ~1 ~ 3 1.5 3 0.05 300
particle minecraft:cloud ~ ~1 ~ 3 1 3 0.05 60
playsound minecraft:entity.breeze.wind_burst player @a ~ ~ ~ 1 0.6
execute as @e[distance=..6,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src] run damage @s 4 minecraft:player_attack by @a[tag=v5_src,limit=1]
execute as @e[distance=..6,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src] run effect give @s minecraft:blindness 4 0
tag @s remove v5_src
