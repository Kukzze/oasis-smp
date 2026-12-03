particle minecraft:soul ~ ~ ~ 1.5 1 1.5 0.05 30
particle minecraft:sculk_soul ~ ~ ~ 1.5 1 1.5 0.05 20
execute as @e[distance=..3,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src] run effect give @s minecraft:wither 3 0
