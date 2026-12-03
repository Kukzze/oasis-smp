tag @s add v_mob
tag @s add v_bhoot
tag @s add v_seen
data merge entity @s {CustomName:{"text":"Bhoot","color":"aqua","italic":false,"bold":true},DeathLootTable:"voidsmp:entities/bhoot",drop_chances:{head:0f,chest:0f,legs:0f,feet:0f,mainhand:0f,offhand:0f},CanPickUpLoot:0b,IsBaby:0b}
attribute @s minecraft:max_health base set 34
data modify entity @s Health set value 34f
attribute @s minecraft:attack_damage base set 7
attribute @s minecraft:movement_speed base set 0.3
attribute @s minecraft:scale base set 1
attribute @s minecraft:armor base set 0
attribute @s minecraft:knockback_resistance base set 0
attribute @s minecraft:follow_range base set 40
item replace entity @s armor.head with minecraft:paper[minecraft:item_model="voidsmp:head_bhoot"]
item replace entity @s weapon.mainhand with minecraft:air
effect give @s minecraft:invisibility infinite 0 true
data merge entity @s {Silent:1b}
execute store result score @s v_mcd run random value 2..5
