particle minecraft:soul ~ ~1 ~ 0.6 0.8 0.6 0.05 20
particle minecraft:sculk_soul ~ ~1 ~ 0.6 0.8 0.6 0.05 10
execute as @e[distance=0.1..3,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src] run effect give @s minecraft:wither 3 0
