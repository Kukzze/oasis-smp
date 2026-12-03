execute as @a[scores={v3_use=1..}] at @s run function voidsmp:v3/use
scoreboard players reset @a[scores={v3_use=1..}] v3_use
execute as @a[scores={v3_jump=1..},predicate=voidsmp:sneaking] if items entity @s armor.chest *[minecraft:custom_data~{voidsmp:"jetpack"}] at @s run function voidsmp:v3/gadget/jetpack
scoreboard players reset @a[scores={v3_jump=1..}] v3_jump
scoreboard players remove @a[scores={v3_jcd=1..}] v3_jcd 1
execute as @a[scores={v3_gt=1..}] at @s run function voidsmp:v3/gadget/grapple_pull
execute as @a[predicate=voidsmp:sneaking,predicate=voidsmp:v3/airborne] if items entity @s armor.head *[minecraft:custom_data~{voidsmp_set:"garuda"}] if items entity @s armor.chest *[minecraft:custom_data~{voidsmp_set:"garuda"}] if items entity @s armor.legs *[minecraft:custom_data~{voidsmp_set:"garuda"}] if items entity @s armor.feet *[minecraft:custom_data~{voidsmp_set:"garuda"}] run effect give @s minecraft:slow_falling 1 0 true
execute as @a if items entity @s weapon.mainhand *[minecraft:custom_data~{voidsmp:"minigun"}] run effect give @s minecraft:slowness 1 2 true
execute as @a[predicate=voidsmp:sneaking] if items entity @s weapon.mainhand *[minecraft:custom_data~{voidsmp:"sniper"}] run effect give @s minecraft:slowness 1 5 true
scoreboard players add #t v3_tmp 1
execute if score #t v3_tmp matches 5.. as @a if items entity @s container.* *[minecraft:custom_data~{voidsmp:"magnet"}] at @s run function voidsmp:ench/magnet
execute if score #t v3_tmp matches 5.. run scoreboard players set #t v3_tmp 0
