scoreboard players operation #cur v_pid = @s v_pid
execute as @e[type=minecraft:marker,tag=v3_grap] if score @s v_pid = #cur v_pid run kill @s
scoreboard players set #r v3_ray 0
tag @s add v3_shooter
execute anchored eyes positioned ^ ^ ^0.5 run function voidsmp:v3/gadget/grapple_ray
tag @s remove v3_shooter
execute unless score @s v3_gt matches 1.. run title @s actionbar {"text":"Nothing to grab within 32 blocks","color":"gray"}
