particle minecraft:explosion_emitter ~ ~ ~ 1 1 1 0 3 force
particle minecraft:lava ~ ~ ~ 2 1 2 0 40 force
particle minecraft:soul_fire_flame ~ ~ ~ 2 2 2 0.1 80 force
playsound minecraft:entity.generic.explode player @a ~ ~ ~ 3 0.6
$execute as @e[distance=..$(r),type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src] run damage @s $(aoe) minecraft:player_explosion by @a[tag=v5_src,limit=1]
