scoreboard players add #ray v_tmp 1
execute unless block ~ ~ ~ #voidsmp:passable align xyz positioned ~0.5 ~0.5 ~0.5 run return run tp @e[type=minecraft:marker,tag=v_mine,limit=1] ~ ~ ~
execute if score #ray v_tmp matches 55.. run return run scoreboard players set @e[type=minecraft:marker,tag=v_mine] v_axis -1
execute positioned ^ ^ ^0.1 run function voidsmp:tools/ray
