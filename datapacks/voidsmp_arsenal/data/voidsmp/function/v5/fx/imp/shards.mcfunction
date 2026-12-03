particle minecraft:wax_off ~ ~ ~ 1.5 1.5 1.5 0.5 40
playsound minecraft:block.amethyst_block.break player @a ~ ~ ~ 1 1.2
execute as @e[distance=..2.5,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src] run damage @s 3 minecraft:player_attack by @a[tag=v5_src,limit=1]
