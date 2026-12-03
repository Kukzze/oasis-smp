schedule function voidsmp:mob/second 20t replace
scoreboard players remove @e[tag=v_mob,scores={v_mcd=1..}] v_mcd 1
execute as @e[tag=v_rakshas,scores={v_mcd=..0}] at @s if entity @a[distance=..8,gamemode=!creative,gamemode=!spectator] run function voidsmp:mob/rakshas/ability
execute as @e[tag=v_pishach,scores={v_mcd=..0}] at @s if entity @a[distance=..8,gamemode=!creative,gamemode=!spectator] run function voidsmp:mob/pishach/ability
execute as @e[tag=v_bhoot,scores={v_mcd=..0}] at @s if entity @a[distance=..16,gamemode=!creative,gamemode=!spectator] run function voidsmp:mob/bhoot/ability
execute as @e[tag=v_chudail,scores={v_mcd=..0}] at @s if entity @a[distance=..10,gamemode=!creative,gamemode=!spectator] run function voidsmp:mob/chudail/ability
execute as @e[tag=v_daanav,scores={v_mcd=..0}] at @s if entity @a[distance=..8,gamemode=!creative,gamemode=!spectator] run function voidsmp:mob/daanav/ability
execute as @e[tag=v_naag,scores={v_mcd=..0}] at @s if entity @a[distance=..8,gamemode=!creative,gamemode=!spectator] run function voidsmp:mob/naag/ability
execute as @e[tag=v_bhoot] at @s run particle minecraft:soul ~ ~1.6 ~ 0.25 0.3 0.25 0.01 2
execute as @e[tag=v_daanav] at @s run particle minecraft:dust_plume ~ ~0.2 ~ 0.6 0 0.6 0 3
execute as @e[tag=v_rakshas] at @s run particle minecraft:small_flame ~ ~2.6 ~ 0.2 0.1 0.2 0 1
function voidsmp:spawn/scan
