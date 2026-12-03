particle minecraft:gust ~ ~ ~ 1 0.5 1 0 4
playsound minecraft:entity.breeze.wind_burst player @a ~ ~ ~ 1 1
execute as @e[distance=..4.5,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src] run effect give @s minecraft:levitation 1 4
