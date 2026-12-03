schedule function voidsmp:v3/second 20t replace
scoreboard players add #s30 v3_sec 1
execute if score #s30 v3_sec matches 30.. run scoreboard players set #s30 v3_sec 0
scoreboard players add #s10 v3_sec 1
execute if score #s10 v3_sec matches 10.. run scoreboard players set #s10 v3_sec 0
execute as @a if items entity @s armor.head *[minecraft:custom_data~{voidsmp_set:"indra"}] if items entity @s armor.chest *[minecraft:custom_data~{voidsmp_set:"indra"}] if items entity @s armor.legs *[minecraft:custom_data~{voidsmp_set:"indra"}] if items entity @s armor.feet *[minecraft:custom_data~{voidsmp_set:"indra"}] at @s run function voidsmp:v3/set/indra
execute as @a if items entity @s armor.head *[minecraft:custom_data~{voidsmp_set:"agni"}] if items entity @s armor.chest *[minecraft:custom_data~{voidsmp_set:"agni"}] if items entity @s armor.legs *[minecraft:custom_data~{voidsmp_set:"agni"}] if items entity @s armor.feet *[minecraft:custom_data~{voidsmp_set:"agni"}] at @s run function voidsmp:v3/set/agni
execute as @a if items entity @s armor.head *[minecraft:custom_data~{voidsmp_set:"naag"}] if items entity @s armor.chest *[minecraft:custom_data~{voidsmp_set:"naag"}] if items entity @s armor.legs *[minecraft:custom_data~{voidsmp_set:"naag"}] if items entity @s armor.feet *[minecraft:custom_data~{voidsmp_set:"naag"}] at @s run function voidsmp:v3/set/naag
execute as @a if items entity @s armor.head *[minecraft:custom_data~{voidsmp_set:"hanuman"}] if items entity @s armor.chest *[minecraft:custom_data~{voidsmp_set:"hanuman"}] if items entity @s armor.legs *[minecraft:custom_data~{voidsmp_set:"hanuman"}] if items entity @s armor.feet *[minecraft:custom_data~{voidsmp_set:"hanuman"}] at @s run function voidsmp:v3/set/hanuman
execute as @a if items entity @s armor.head *[minecraft:custom_data~{voidsmp_set:"garuda"}] if items entity @s armor.chest *[minecraft:custom_data~{voidsmp_set:"garuda"}] if items entity @s armor.legs *[minecraft:custom_data~{voidsmp_set:"garuda"}] if items entity @s armor.feet *[minecraft:custom_data~{voidsmp_set:"garuda"}] at @s run function voidsmp:v3/set/garuda
execute as @a if items entity @s armor.head *[minecraft:custom_data~{voidsmp_set:"vaikuntha"}] if items entity @s armor.chest *[minecraft:custom_data~{voidsmp_set:"vaikuntha"}] if items entity @s armor.legs *[minecraft:custom_data~{voidsmp_set:"vaikuntha"}] if items entity @s armor.feet *[minecraft:custom_data~{voidsmp_set:"vaikuntha"}] at @s run function voidsmp:v3/set/vaikuntha
execute as @a if items entity @s weapon.offhand *[minecraft:custom_data~{voidsmp:"rudraksha_mala"}] run effect give @s minecraft:regeneration 3 0 true
execute as @a if items entity @s weapon.offhand *[minecraft:custom_data~{voidsmp:"kaustubh_mani"}] run effect give @s minecraft:luck 3 1 true
execute if score #s10 v3_sec matches 0 as @a if items entity @s weapon.offhand *[minecraft:custom_data~{voidsmp:"kaustubh_mani"}] run xp add @s 3 points
execute as @a if items entity @s weapon.offhand *[minecraft:custom_data~{voidsmp:"naag_mani"}] run effect give @s minecraft:water_breathing 3 0 true
execute as @a if items entity @s weapon.offhand *[minecraft:custom_data~{voidsmp:"naag_mani"}] run effect give @s minecraft:night_vision 15 0 true
execute as @a if items entity @s weapon.offhand *[minecraft:custom_data~{voidsmp:"sudarshan_dhaal"}] run effect give @s minecraft:resistance 3 0 true
execute as @a if items entity @s weapon.offhand *[minecraft:custom_data~{voidsmp:"naag_dhaal"}] run effect clear @s minecraft:poison
scoreboard players remove @e[type=minecraft:iron_golem,tag=v3_ally] v3_life 1
execute as @e[type=minecraft:iron_golem,tag=v3_ally,scores={v3_life=..0}] at @s run function voidsmp:v3/scroll/sahayak_end
execute as @e[tag=v3_mahisha] at @s run function voidsmp:v3/boss/mahishasura/second
execute unless entity @e[tag=v3_mahisha] run bossbar remove voidsmp:mahishasura
execute as @e[tag=v3_ravana] at @s run function voidsmp:v3/boss/ravana/second
execute unless entity @e[tag=v3_ravana] run bossbar remove voidsmp:ravana
execute as @e[type=minecraft:item_display,tag=v3_ravana_head] at @s unless entity @e[tag=v3_ravana,distance=..8] run kill @s
