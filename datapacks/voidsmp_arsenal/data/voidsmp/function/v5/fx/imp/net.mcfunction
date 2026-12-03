particle minecraft:cloud ~ ~ ~ 2.5 0.4 2.5 0 60
playsound minecraft:entity.breeze.shoot player @a ~ ~ ~ 1 0.8
execute as @e[distance=..4.5,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src] run effect give @s minecraft:slowness 5 5
execute as @e[distance=..4.5,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src] run effect give @s minecraft:glowing 5 0
