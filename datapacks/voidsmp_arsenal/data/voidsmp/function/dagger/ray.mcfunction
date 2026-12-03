scoreboard players add @s v_ray 1
particle minecraft:smoke ~ ~ ~ 0.1 0.1 0.1 0 2
execute if score @s v_ray matches 20.. run return run function voidsmp:dagger/land
execute positioned ^ ^ ^0.5 unless block ~ ~ ~ #voidsmp:passable run return run function voidsmp:dagger/land
execute positioned ^ ^ ^0.5 positioned ~ ~-1.5 ~ unless block ~ ~ ~ #voidsmp:passable run return run function voidsmp:dagger/land
execute positioned ^ ^ ^0.5 run function voidsmp:dagger/ray
