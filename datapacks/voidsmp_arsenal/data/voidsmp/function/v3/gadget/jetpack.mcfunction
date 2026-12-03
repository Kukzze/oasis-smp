execute if score @s v3_jcd matches 1.. run return 0
execute unless items entity @s container.* *[minecraft:custom_data~{voidsmp:"fuel"}] run return run title @s actionbar {"text":"Jetpack needs a Fuel Canister!","color":"red"}
clear @s *[minecraft:custom_data~{voidsmp:"fuel"}] 1
effect give @s minecraft:levitation 1 9 true
effect give @s minecraft:slow_falling 7 0 true
particle minecraft:flame ~ ~ ~ 0.25 0.1 0.25 0.03 40
particle minecraft:large_smoke ~ ~ ~ 0.3 0.1 0.3 0.02 15
playsound minecraft:entity.firework_rocket.launch player @a ~ ~ ~ 1 0.7
scoreboard players set @s v3_jcd 15
