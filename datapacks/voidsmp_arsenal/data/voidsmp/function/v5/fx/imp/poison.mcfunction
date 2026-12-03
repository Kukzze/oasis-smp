particle minecraft:item_slime ~ ~ ~ 2 1 2 0 50
particle minecraft:entity_effect{color:[0.3,0.8,0.1,1.0]} ~ ~ ~ 2 1 2 1 60
execute as @e[distance=..4,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src] run effect give @s minecraft:poison 5 1
