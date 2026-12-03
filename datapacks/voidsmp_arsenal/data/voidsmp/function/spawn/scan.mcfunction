execute store result score #count v_tmp if entity @e[tag=v_mob]
execute if score #count v_tmp matches 30.. run return 0
execute in minecraft:overworld positioned 0 0 0 as @e[type=#voidsmp:convert_zombie,tag=!v_seen,distance=0..] run function voidsmp:spawn/zombie
execute in minecraft:overworld positioned 0 0 0 as @e[type=#voidsmp:convert_skeleton,tag=!v_seen,distance=0..] run function voidsmp:spawn/skeleton
