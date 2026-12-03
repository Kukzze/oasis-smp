scoreboard players add @s v_ray 1
particle minecraft:electric_spark ~ ~ ~ 0 0 0 0 1
execute unless block ~ ~ ~ #voidsmp:passable run return run function voidsmp:util/strike
execute positioned ~-0.5 ~-0.5 ~-0.5 if entity @e[dx=0,dy=0,dz=0,tag=!v_caster,type=!#voidsmp:non_living] positioned ~0.5 ~0.5 ~0.5 run return run function voidsmp:util/strike
execute if score @s v_ray matches 128.. run return run function voidsmp:util/strike
execute positioned ^ ^ ^0.5 run function voidsmp:vajra/ray
