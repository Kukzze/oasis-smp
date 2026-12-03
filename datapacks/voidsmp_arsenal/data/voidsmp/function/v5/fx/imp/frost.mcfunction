particle minecraft:snowflake ~ ~ ~ 2 1 2 0.05 60
playsound minecraft:block.glass.break player @a ~ ~ ~ 1 1.2
execute as @e[distance=..4.5,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src] run effect give @s minecraft:slowness 4 2
execute as @e[distance=..4.5,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src,type=!minecraft:player] run data modify entity @s TicksFrozen set value 200
