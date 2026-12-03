tag @s add v_mob
tag @s add v_chudail
tag @s add v_seen
data merge entity @s {CustomName:{"text":"Chudail","color":"dark_purple","italic":false,"bold":true},DeathLootTable:"voidsmp:entities/chudail",drop_chances:{head:0f,chest:0f,legs:0f,feet:0f,mainhand:0f,offhand:0f},CanPickUpLoot:0b,IsBaby:0b}
attribute @s minecraft:max_health base set 50
data modify entity @s Health set value 50f
attribute @s minecraft:attack_damage base set 6
attribute @s minecraft:movement_speed base set 0.3
attribute @s minecraft:scale base set 1.05
attribute @s minecraft:armor base set 2
attribute @s minecraft:knockback_resistance base set 0
attribute @s minecraft:follow_range base set 40
item replace entity @s armor.head with minecraft:paper[minecraft:item_model="voidsmp:head_chudail"]
item replace entity @s armor.chest with minecraft:leather_chestplate[minecraft:dyed_color=1118481]
item replace entity @s armor.legs with minecraft:leather_leggings[minecraft:dyed_color=1118481]
item replace entity @s armor.feet with minecraft:leather_boots[minecraft:dyed_color=1118481]
item replace entity @s weapon.mainhand with minecraft:air
execute store result score @s v_mcd run random value 2..5
