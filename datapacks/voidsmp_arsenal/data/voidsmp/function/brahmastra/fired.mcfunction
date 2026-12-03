execute unless items entity @s weapon.mainhand minecraft:bow[minecraft:custom_data~{voidsmp:"brahmastra"}] unless items entity @s weapon.offhand minecraft:bow[minecraft:custom_data~{voidsmp:"brahmastra"}] run return 0
scoreboard players operation #cur v_pid = @s v_pid
execute as @e[type=minecraft:arrow,distance=..5,tag=!v_aseen,sort=nearest,limit=1] at @s run function voidsmp:brahmastra/tag
