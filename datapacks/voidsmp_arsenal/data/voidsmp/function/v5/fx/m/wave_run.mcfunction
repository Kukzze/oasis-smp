particle minecraft:splash ~ ~ ~ 2 0.5 2 0 80
particle minecraft:bubble_pop ~ ~1 ~ 2 0.5 2 0.05 40
playsound minecraft:entity.player.splash.high_speed player @a ~ ~ ~ 1 0.8
execute as @e[distance=0.1..4,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src] run damage @s 3 minecraft:player_attack by @a[tag=v5_src,limit=1]
execute as @e[distance=..4,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src] run effect give @s minecraft:levitation 1 1
