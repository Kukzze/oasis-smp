scoreboard players set @s v3_acd 0
particle minecraft:witch ~ ~2 ~ 1 1 1 0.1 40 force
playsound minecraft:entity.evoker.prepare_summon hostile @a ~ ~ ~ 2 0.6
execute if entity @s[tag=v3_p2] at @a[distance=..14,gamemode=!creative,gamemode=!spectator,limit=2,sort=random] run summon minecraft:lightning_bolt ~ ~ ~
execute if entity @e[tag=v_mob,distance=..24] run return 0
execute positioned ~2 ~ ~2 run function voidsmp:mob/pishach
execute positioned ~-2 ~ ~-2 run function voidsmp:mob/naag
