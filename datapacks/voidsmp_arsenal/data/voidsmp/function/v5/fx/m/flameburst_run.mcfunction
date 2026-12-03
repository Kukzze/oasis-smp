particle minecraft:flame ~ ~1 ~ 1.5 0.8 1.5 0.05 40
execute as @e[distance=0.1..4,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src,type=!minecraft:player] run data modify entity @s Fire set value 80s
