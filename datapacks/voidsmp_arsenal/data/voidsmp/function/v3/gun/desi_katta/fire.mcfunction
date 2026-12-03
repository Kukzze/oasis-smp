execute unless items entity @s container.* *[minecraft:custom_data~{voidsmp:"bullet"}] run return run title @s actionbar {"text":"No Bullets! Craft some first.","color":"red"}
clear @s *[minecraft:custom_data~{voidsmp:"bullet"}] 1
function voidsmp:v3/gun/desi_katta/shoot
