execute as @a[scores={v_hmu=1..}] if items entity @s weapon.mainhand *[minecraft:custom_data~{voidsmp:"vishwakarma_hammer"}] run function voidsmp:tools/hammer_mined
execute as @a[scores={v_kpu=1..}] if items entity @s weapon.mainhand *[minecraft:custom_data~{voidsmp:"kuber_pickaxe"}] run function voidsmp:tools/kuber_mined
scoreboard players reset @a[scores={v_hmu=1..}] v_hmu
scoreboard players reset @a[scores={v_kpu=1..}] v_kpu
execute as @a if items entity @s weapon.mainhand *[minecraft:custom_data~{voidsmp:"vishwakarma_hammer"}] at @s run function voidsmp:tools/aim
execute as @a if items entity @s weapon.mainhand *[minecraft:custom_data~{voidsmp:"kuber_pickaxe"}] at @s run function voidsmp:tools/aim
execute as @e[type=minecraft:marker,tag=v_tgt] run function voidsmp:tools/marker_check
scoreboard players add #clock v_clock 1
execute if score #clock v_clock matches 10.. as @a[predicate=voidsmp:sneaking] if items entity @s weapon.mainhand *[minecraft:custom_data~{voidsmp:"krishi_hoe"}] at @s run function voidsmp:tools/harvest
execute if score #clock v_clock matches 10.. run scoreboard players set #clock v_clock 0
