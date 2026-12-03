scoreboard players remove @s v3_gt 1
scoreboard players operation #cur v_pid = @s v_pid
execute as @e[type=minecraft:marker,tag=v3_grap] if score @s v_pid = #cur v_pid run tag @s add v3_gcur
execute unless entity @e[type=minecraft:marker,tag=v3_gcur] run scoreboard players set @s v3_gt 0
execute if entity @e[type=minecraft:marker,tag=v3_gcur,distance=..2.2] run scoreboard players set @s v3_gt 0
execute if score @s v3_gt matches 1.. facing entity @e[type=minecraft:marker,tag=v3_gcur,limit=1] feet run tp @s ^ ^ ^1.3
particle minecraft:crit ~ ~1 ~ 0.1 0.1 0.1 0 2
execute if score @s v3_gt matches ..0 run function voidsmp:v3/gadget/grapple_end
tag @e[type=minecraft:marker,tag=v3_gcur] remove v3_gcur
