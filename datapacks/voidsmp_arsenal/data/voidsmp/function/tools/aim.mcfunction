scoreboard players operation #cur v_pid = @s v_pid
execute as @e[type=minecraft:marker,tag=v_tgt] if score @s v_pid = #cur v_pid run tag @s add v_mine
execute unless entity @e[type=minecraft:marker,tag=v_mine] run summon minecraft:marker ~ ~ ~ {Tags:["v_tgt","v_mine","v_fresh"]}
scoreboard players operation @e[type=minecraft:marker,tag=v_fresh] v_pid = #cur v_pid
tag @e[type=minecraft:marker,tag=v_fresh] remove v_fresh
scoreboard players set @e[type=minecraft:marker,tag=v_mine] v_axis 0
scoreboard players set #ray v_tmp 0
execute anchored eyes positioned ^ ^ ^ run function voidsmp:tools/ray
execute if entity @s[x_rotation=45..90] run scoreboard players set @e[type=minecraft:marker,tag=v_mine] v_axis 1
execute if entity @s[x_rotation=-90..-45] run scoreboard players set @e[type=minecraft:marker,tag=v_mine] v_axis 1
execute if entity @s[x_rotation=-45..45,y_rotation=-45..45] run scoreboard players set @e[type=minecraft:marker,tag=v_mine] v_axis 3
execute if entity @s[x_rotation=-45..45,y_rotation=135..180] run scoreboard players set @e[type=minecraft:marker,tag=v_mine] v_axis 3
execute if entity @s[x_rotation=-45..45,y_rotation=-180..-135] run scoreboard players set @e[type=minecraft:marker,tag=v_mine] v_axis 3
execute if entity @s[x_rotation=-45..45,y_rotation=45..135] run scoreboard players set @e[type=minecraft:marker,tag=v_mine] v_axis 2
execute if entity @s[x_rotation=-45..45,y_rotation=-135..-45] run scoreboard players set @e[type=minecraft:marker,tag=v_mine] v_axis 2
tag @e[type=minecraft:marker,tag=v_mine] add v_seen_tick
tag @e[type=minecraft:marker,tag=v_mine] remove v_mine
