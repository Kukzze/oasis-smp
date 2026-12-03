tag @s add v_mob
tag @s add v_daanav
tag @s add v_seen
data merge entity @s {CustomName:{"text":"Daanav Brute","color":"light_purple","italic":false,"bold":true},DeathLootTable:"voidsmp:entities/daanav",drop_chances:{head:0f,chest:0f,legs:0f,feet:0f,mainhand:0f,offhand:0f},CanPickUpLoot:0b,IsBaby:0b}
attribute @s minecraft:max_health base set 200
data modify entity @s Health set value 200f
attribute @s minecraft:attack_damage base set 16
attribute @s minecraft:movement_speed base set 0.22
attribute @s minecraft:scale base set 2.4
attribute @s minecraft:armor base set 12
attribute @s minecraft:knockback_resistance base set 1
attribute @s minecraft:follow_range base set 40
item replace entity @s armor.head with minecraft:paper[minecraft:item_model="voidsmp:head_daanav"]
item replace entity @s armor.chest with minecraft:leather_chestplate[minecraft:dyed_color=3018853]
item replace entity @s armor.legs with minecraft:leather_leggings[minecraft:dyed_color=3018853]
item replace entity @s armor.feet with minecraft:leather_boots[minecraft:dyed_color=3018853]
item replace entity @s weapon.mainhand with minecraft:netherite_axe
execute store result score @s v_mcd run random value 2..5
