execute positioned ~-0.4 ~-0.4 ~-0.4 as @e[dx=0,dy=0,dz=0,tag=!v5_src,tag=!v5_pierced,type=!#voidsmp:non_living,limit=1,sort=nearest] run function voidsmp:v5/shot/mark
playsound minecraft:entity.arrow.hit_player player @a[tag=v5_src] ~ ~ ~ 0.5 1.4
execute if score #pierce v5 matches 1.. if score #r v5 < #steps v5 positioned ^ ^ ^0.5 run return run function voidsmp:v5/shot/ray
function voidsmp:v5/shot/impact with storage voidsmp:v5 shot
