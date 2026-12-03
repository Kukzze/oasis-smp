particle minecraft:explosion ~ ~ ~ 1.5 0.2 1.5 0 6 force
playsound minecraft:entity.generic.explode player @a ~ ~ ~ 1 1.3
execute as @e[distance=..3.5,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src] run damage @s 4 minecraft:player_attack by @a[tag=v5_src,limit=1]
execute as @e[distance=..3.5,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src] run effect give @s minecraft:slowness 2 2
