scoreboard players add #r v5 1
function voidsmp:v5/shot/trail with storage voidsmp:v5 shot
execute unless block ~ ~ ~ #voidsmp:passable run return run function voidsmp:v5/shot/impact with storage voidsmp:v5 shot
execute positioned ~-0.4 ~-0.4 ~-0.4 if entity @e[dx=0,dy=0,dz=0,tag=!v5_src,tag=!v5_pierced,type=!#voidsmp:non_living] positioned ~0.4 ~0.4 ~0.4 run return run function voidsmp:v5/shot/hit
execute if score #r v5 >= #steps v5 run return run function voidsmp:v5/shot/impact with storage voidsmp:v5 shot
execute positioned ^ ^ ^0.5 run function voidsmp:v5/shot/ray
