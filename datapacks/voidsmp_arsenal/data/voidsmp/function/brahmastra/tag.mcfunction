tag @s add v_aseen
tag @s add v_brahma
scoreboard players operation @s v_pid = #cur v_pid
summon minecraft:item_display ~ ~ ~ {Tags:["v_bmark","v_new"]}
scoreboard players operation @e[type=minecraft:item_display,tag=v_new] v_pid = #cur v_pid
ride @e[type=minecraft:item_display,tag=v_new,limit=1] mount @s
tag @e[type=minecraft:item_display,tag=v_new] remove v_new
