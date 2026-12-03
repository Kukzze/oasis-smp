execute as @a unless score @s v_pid matches 1.. run function voidsmp:util/pid
scoreboard players remove @a[scores={v_cd=1..}] v_cd 1
scoreboard players remove @a[scores={v_ls=1..}] v_ls 1
execute as @a[scores={v_use=1..}] at @s run function voidsmp:use/dispatch
scoreboard players reset @a[scores={v_use=1..}] v_use
execute as @a[scores={v_bow=1..}] at @s run function voidsmp:brahmastra/fired
scoreboard players reset @a[scores={v_bow=1..}] v_bow
execute as @a[tag=v_hit_hanuman_gada] at @s run function voidsmp:hit/hanuman_gada
execute as @a[tag=v_hit_agni_talwar] at @s run function voidsmp:hit/agni_talwar
execute as @a[tag=v_hit_yamraj_scythe] at @s run function voidsmp:hit/yamraj_scythe
execute as @a[tag=v_hit_kaal_bhairav] at @s run function voidsmp:hit/kaal_bhairav
execute as @e[type=minecraft:item_display,tag=v_chakra] at @s run function voidsmp:chakra/tick
execute as @e[type=minecraft:arrow,tag=v_brahma] at @s run function voidsmp:brahmastra/arrow_tick
execute as @e[type=minecraft:item_display,tag=v_bmark] at @s run function voidsmp:brahmastra/mark_tick
execute as @e[type=minecraft:trident,tag=!v_tchecked] run function voidsmp:trishul/check
execute as @e[type=minecraft:trident,tag=v_trishul,tag=!v_struck] at @s run function voidsmp:trishul/tick
execute as @e[type=minecraft:marker,tag=v_ext] at @s run function voidsmp:util/extinguish
