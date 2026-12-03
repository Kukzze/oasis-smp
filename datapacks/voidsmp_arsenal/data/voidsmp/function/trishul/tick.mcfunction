particle minecraft:electric_spark ~ ~ ~ 0.1 0.1 0.1 0 2
execute if entity @s[nbt={inGround:1b}] run return run function voidsmp:trishul/strike
execute if entity @s[nbt={DealtDamage:1b}] run return run function voidsmp:trishul/strike
