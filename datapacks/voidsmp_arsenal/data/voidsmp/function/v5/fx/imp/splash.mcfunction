particle minecraft:splash ~ ~ ~ 2 0.5 2 0 80
particle minecraft:bubble_pop ~ ~ ~ 2 1 2 0.05 40
execute as @e[distance=..4,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src] run effect give @s minecraft:slowness 3 1
