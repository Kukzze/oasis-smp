scoreboard players add #r v3_ray 1
particle minecraft:large_smoke ~ ~ ~ 0 0 0 0 1 force @a[distance=..96]
execute unless block ~ ~ ~ #voidsmp:passable run return run function voidsmp:v3/gun/rocket_launcher/impact
execute positioned ~-0.4 ~-0.4 ~-0.4 if entity @e[dx=0,dy=0,dz=0,tag=!v3_shooter,type=!#voidsmp:non_living] positioned ~0.4 ~0.4 ~0.4 run return run function voidsmp:v3/gun/rocket_launcher/hit
execute if score #r v3_ray matches 160.. run return run function voidsmp:v3/gun/rocket_launcher/impact
execute positioned ^ ^ ^0.5 run function voidsmp:v3/gun/rocket_launcher/ray
