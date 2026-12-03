tag @s add v_mob
tag @s add v_naag
tag @s add v_seen
data merge entity @s {CustomName:{"text":"Naag","color":"green","italic":false,"bold":true},DeathLootTable:"voidsmp:entities/naag",drop_chances:{head:0f,chest:0f,legs:0f,feet:0f,mainhand:0f,offhand:0f},CanPickUpLoot:0b,IsBaby:0b}
attribute @s minecraft:max_health base set 50
data modify entity @s Health set value 50f
attribute @s minecraft:attack_damage base set 5
attribute @s minecraft:movement_speed base set 0.27
attribute @s minecraft:scale base set 1.3
attribute @s minecraft:armor base set 4
attribute @s minecraft:knockback_resistance base set 0
attribute @s minecraft:follow_range base set 40
item replace entity @s armor.head with minecraft:paper[minecraft:item_model="voidsmp:head_naag"]
item replace entity @s armor.chest with minecraft:leather_chestplate[minecraft:dyed_color=1332013]
item replace entity @s armor.legs with minecraft:leather_leggings[minecraft:dyed_color=1332013]
item replace entity @s armor.feet with minecraft:leather_boots[minecraft:dyed_color=1332013]
item replace entity @s weapon.mainhand with minecraft:bow
item replace entity @s weapon.offhand with minecraft:tipped_arrow[minecraft:potion_contents={potion:"minecraft:strong_poison"}] 1
execute store result score @s v_mcd run random value 2..5
