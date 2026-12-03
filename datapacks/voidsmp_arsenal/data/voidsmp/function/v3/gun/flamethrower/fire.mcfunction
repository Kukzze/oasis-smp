execute unless score @s v3_fl matches 1.. unless items entity @s container.* *[minecraft:custom_data~{voidsmp:"fuel"}] run return run title @s actionbar {"text":"No Fuel Canister!","color":"red"}
execute unless score @s v3_fl matches 1.. run clear @s *[minecraft:custom_data~{voidsmp:"fuel"}] 1
execute unless score @s v3_fl matches 1.. run scoreboard players set @s v3_fl 6
scoreboard players remove @s v3_fl 1
function voidsmp:v3/gun/flamethrower/shoot
