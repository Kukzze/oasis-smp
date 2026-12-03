damage @s 1 minecraft:player_attack by @e[tag=v3_shooter,limit=1]
effect give @s minecraft:slowness 3 5
effect give @s minecraft:weakness 3 1
particle minecraft:electric_spark ~ ~1 ~ 0.4 0.6 0.4 0.2 40
playsound minecraft:block.beacon.deactivate hostile @a ~ ~ ~ 1 2
