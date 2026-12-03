scoreboard players operation #cur v_pid = @s v_pid
execute as @e[type=minecraft:marker,tag=v_tgt] if score @s v_pid = #cur v_pid unless score @s v_axis matches ..0 at @s if block ~ ~ ~ #voidsmp:passable run function voidsmp:tools/hammer_plane
