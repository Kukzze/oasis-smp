particle minecraft:note ~ ~2 ~ 2 0.5 2 1 20
playsound minecraft:block.note_block.basedrum player @a ~ ~ ~ 2 0.6
execute as @a[distance=..10] run effect give @s minecraft:strength 20 0
execute as @a[distance=..10] run effect give @s minecraft:speed 20 0
