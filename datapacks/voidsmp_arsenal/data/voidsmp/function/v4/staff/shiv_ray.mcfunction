scoreboard players add #ray v4_tmp 1
execute unless block ~ ~ ~ #voidsmp:passable run return run function voidsmp:v4/staff/shiv_strike
execute positioned ~-0.5 ~-0.5 ~-0.5 if entity @e[dx=0,dy=0,dz=0,tag=!v_owner,type=!#voidsmp:non_living] positioned ~0.5 ~0.5 ~0.5 run return run function voidsmp:v4/staff/shiv_strike
execute if score #ray v4_tmp matches 96.. run return run function voidsmp:v4/staff/shiv_strike
execute positioned ^ ^ ^0.5 run function voidsmp:v4/staff/shiv_ray
