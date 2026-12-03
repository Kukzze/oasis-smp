scoreboard players set @s v_mcd 6
tag @s add v_cur
particle minecraft:explosion ~ ~ ~ 2 0.2 2 0 6 force
playsound minecraft:entity.generic.explode hostile @a ~ ~ ~ 1.2 0.6
execute as @a[distance=..5,gamemode=!creative,gamemode=!spectator] run damage @s 8 minecraft:mob_attack by @e[tag=v_cur,limit=1]
effect give @a[distance=..5,gamemode=!creative,gamemode=!spectator] minecraft:levitation 1 4
tag @s remove v_cur
