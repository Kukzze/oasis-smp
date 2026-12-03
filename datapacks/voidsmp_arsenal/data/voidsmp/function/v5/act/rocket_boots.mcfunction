execute unless items entity @s container.* *[minecraft:custom_data~{voidsmp:"fuel"}] run return run title @s actionbar {"text":"No Fuel Canisters! Craft some first.","color":"red"}
clear @s *[minecraft:custom_data~{voidsmp:"fuel"}] 1
function voidsmp:v5/spell/rocketjump
