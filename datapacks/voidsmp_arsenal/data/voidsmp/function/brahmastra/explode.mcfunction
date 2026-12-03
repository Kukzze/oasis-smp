scoreboard players operation #cur v_pid = @s v_pid
function voidsmp:util/owner
particle minecraft:explosion_emitter ~ ~ ~ 0 0 0 0 1 force
particle minecraft:flame ~ ~ ~ 1.5 1.5 1.5 0.15 60 force
playsound minecraft:entity.generic.explode player @a ~ ~ ~ 2 0.9
execute as @e[distance=..4.5,type=!#voidsmp:non_living,tag=!v_owner] run function voidsmp:util/hit {amount:12}
