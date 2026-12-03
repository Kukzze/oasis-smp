particle minecraft:explosion_emitter ~ ~ ~ 0 0 0 0 1 force
particle minecraft:flame ~ ~ ~ 1.2 1.2 1.2 0.08 40 force
playsound minecraft:entity.generic.explode player @a ~ ~ ~ 2 0.8
execute as @e[distance=..4.5,tag=!v3_shooter,type=!#voidsmp:non_living] run damage @s 14 minecraft:player_explosion by @e[tag=v3_shooter,limit=1]
