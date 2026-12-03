particle minecraft:explosion_emitter ~ ~ ~ 0 0 0 0 1 force
particle minecraft:flame ~ ~ ~ 1.2 1.2 1.2 0.08 30 force
playsound minecraft:entity.generic.explode player @a ~ ~ ~ 2 0.9
$execute as @e[distance=..$(r),type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src] run damage @s $(aoe) minecraft:player_explosion by @a[tag=v5_src,limit=1]
