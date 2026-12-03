particle minecraft:explosion ~ ~ ~ 1 0.2 1 0 4 force
playsound minecraft:entity.generic.explode player @a ~ ~ ~ 0.8 1.4
execute as @e[distance=..3.5,type=!#voidsmp:non_living,tag=!v_owner] run function voidsmp:util/hit {amount:4}
effect give @e[distance=..3.5,type=!#voidsmp:non_living,tag=!v_owner] minecraft:slowness 3 2
