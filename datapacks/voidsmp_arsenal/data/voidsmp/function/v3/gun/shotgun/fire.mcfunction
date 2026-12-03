execute unless items entity @s container.* *[minecraft:custom_data~{voidsmp:"shell"}] run return run title @s actionbar {"text":"No Shotgun Shells! Craft some first.","color":"red"}
clear @s *[minecraft:custom_data~{voidsmp:"shell"}] 1
function voidsmp:v3/gun/shotgun/shoot
