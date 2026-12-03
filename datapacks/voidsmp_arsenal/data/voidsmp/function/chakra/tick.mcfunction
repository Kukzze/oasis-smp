scoreboard players remove @s v_life 1
scoreboard players operation #cur v_pid = @s v_pid
function voidsmp:util/owner
execute if score @s v_life matches ..0 run return run function voidsmp:chakra/vanish
execute if score @s v_life matches 20.. run tp @s ^ ^ ^1.1
execute if score @s v_life matches ..19 run function voidsmp:chakra/return
execute unless block ~ ~ ~ #voidsmp:passable run return run function voidsmp:chakra/vanish
execute as @e[distance=..1.7,type=!#voidsmp:non_living,tag=!v_owner] run function voidsmp:util/hit {amount:9}
particle minecraft:flame ~ ~ ~ 0.2 0.05 0.2 0.01 2
scoreboard players operation #m v_tmp = @s v_life
scoreboard players operation #m v_tmp %= #3 v_tmp
execute if score #m v_tmp matches 0 run data merge entity @s {start_interpolation:0,interpolation_duration:1,transformation:{left_rotation:{angle:0f,axis:[0f,1f,0f]}}}
execute if score #m v_tmp matches 1 run data merge entity @s {start_interpolation:0,interpolation_duration:1,transformation:{left_rotation:{angle:2.0944f,axis:[0f,1f,0f]}}}
execute if score #m v_tmp matches 2 run data merge entity @s {start_interpolation:0,interpolation_duration:1,transformation:{left_rotation:{angle:4.1888f,axis:[0f,1f,0f]}}}
execute if score #m v_tmp matches 0 run playsound minecraft:entity.breeze.idle_air player @a ~ ~ ~ 0.25 2
