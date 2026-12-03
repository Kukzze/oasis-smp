execute unless items entity @s container.* *[minecraft:custom_data~{voidsmp:"rocket"}] run return run title @s actionbar {"text":"No Rocket! Craft some first.","color":"red"}
clear @s *[minecraft:custom_data~{voidsmp:"rocket"}] 1
function voidsmp:v3/gun/rocket_launcher/shoot
