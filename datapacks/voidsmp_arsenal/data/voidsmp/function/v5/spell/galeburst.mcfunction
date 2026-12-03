tag @s add v5_src
particle minecraft:gust ~ ~1 ~ 2.5 0.5 2.5 0 8
playsound minecraft:entity.breeze.wind_burst player @a ~ ~ ~ 1.2 1
execute as @e[distance=..6,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src] run damage @s 2 minecraft:player_attack by @a[tag=v5_src,limit=1]
execute as @e[distance=..6,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src] run effect give @s minecraft:levitation 1 5
effect give @s minecraft:slow_falling 4 0 true
tag @s remove v5_src
