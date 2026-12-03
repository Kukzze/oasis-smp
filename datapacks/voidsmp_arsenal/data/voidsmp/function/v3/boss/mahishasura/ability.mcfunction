scoreboard players set @s v3_acd 0
particle minecraft:explosion ~ ~ ~ 3 0.2 3 0 10 force
playsound minecraft:entity.ravager.stunned hostile @a ~ ~ ~ 2 0.5
execute as @a[distance=..7,gamemode=!creative,gamemode=!spectator] run damage @s 10 minecraft:mob_attack by @e[tag=v3_mahisha,limit=1]
effect give @a[distance=..7,gamemode=!creative,gamemode=!spectator] minecraft:levitation 1 3
