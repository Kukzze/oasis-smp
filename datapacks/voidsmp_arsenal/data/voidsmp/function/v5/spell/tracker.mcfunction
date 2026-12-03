playsound minecraft:block.beacon.activate player @s ~ ~ ~ 1 2
execute as @e[distance=..32,type=!#voidsmp:non_living,type=!minecraft:player] run effect give @s minecraft:glowing 10 0
