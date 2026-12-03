execute positioned ~-0.4 ~-0.4 ~-0.4 as @e[dx=0,dy=0,dz=0,tag=!v3_shooter,type=!#voidsmp:non_living,limit=1,sort=nearest] at @s run function voidsmp:v3/gun/flamethrower/hit_entity
playsound minecraft:entity.arrow.hit_player player @a[tag=v3_shooter] ~ ~ ~ 0.6 1.4
