particle minecraft:flame ~ ~ ~ 0.05 0.05 0.05 0.01 2
execute if entity @s[nbt={inGround:1b}] run function voidsmp:brahmastra/explode
execute if entity @s[nbt={inGround:1b}] on passengers run kill @s
execute if entity @s[nbt={inGround:1b}] run kill @s
