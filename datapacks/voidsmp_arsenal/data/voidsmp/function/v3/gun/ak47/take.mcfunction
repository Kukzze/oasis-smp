$execute store result score #got v3_tmp run clear @s *[minecraft:custom_data~{voidsmp:"bullet"}] $(need)
execute if score #got v3_tmp matches ..0 run return run title @s actionbar {"text":"No Bullets to reload!","color":"red"}
scoreboard players operation @s v3_mag += #got v3_tmp
playsound minecraft:item.crossbow.loading_end player @a ~ ~ ~ 1 0.8
title @s actionbar [{"text":"Reloaded  ","color":"green"},{"score":{"name":"@s","objective":"v3_mag"},"color":"white"},{"text":"/30","color":"gray"}]
