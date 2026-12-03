scoreboard players add #r v3_ray 1
particle minecraft:crit ~ ~ ~ 0 0 0 0 1
execute unless block ~ ~ ~ #voidsmp:passable run return run function voidsmp:v3/gadget/grapple_hit
execute if score #r v3_ray matches 64.. run return 0
execute positioned ^ ^ ^0.5 run function voidsmp:v3/gadget/grapple_ray
