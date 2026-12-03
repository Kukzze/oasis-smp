particle minecraft:flame ~ ~ ~ 0.6 0.6 0.6 0.04 25
execute as @e[distance=..2.5,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src,type=!minecraft:player] run data modify entity @s Fire set value 80s
