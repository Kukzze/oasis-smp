tag @s add v5_zapped
execute if entity @a[tag=v5_src,limit=1] run damage @s 4 minecraft:lightning_bolt by @a[tag=v5_src,limit=1]
particle minecraft:electric_spark ~ ~1 ~ 0.3 0.8 0.3 0.4 30 force
particle minecraft:end_rod ~ ~1.5 ~ 0.05 1 0.05 0 12 force
