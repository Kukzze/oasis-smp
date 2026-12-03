particle minecraft:flame ~ ~1 ~ 1 1 1 0.05 40 force
playsound minecraft:item.firecharge.use player @a ~ ~ ~ 1 1
execute as @e[distance=..3.5,type=!#voidsmp:non_living,tag=!v_owner,type=!minecraft:player] run data merge entity @s {Fire:120s}
execute as @e[distance=..3.5,type=!#voidsmp:non_living,tag=!v_owner] run function voidsmp:util/hit {amount:3}
