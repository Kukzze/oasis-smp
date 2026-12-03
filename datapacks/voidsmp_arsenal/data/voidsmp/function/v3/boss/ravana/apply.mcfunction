attribute @s minecraft:scale base set 1.8
attribute @s minecraft:armor base set 10
attribute @s minecraft:knockback_resistance base set 0.8
attribute @s minecraft:follow_range base set 48
attribute @s minecraft:movement_speed base set 0.42
attribute @s minecraft:max_health base set 500
data modify entity @s Health set value 500f
scoreboard players set @s v3_idle 0
scoreboard players set @s v3_acd 0
item replace entity @s armor.head with minecraft:paper[minecraft:item_model="voidsmp:lanka_mukut"]
summon minecraft:item_display ~ ~ ~ {Tags:["v3_ravana_head","v3_hnew"],item:{id:"minecraft:paper",count:1,components:{"minecraft:item_model":"voidsmp:head_rakshas"}},item_display:"head",transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[-0.55f,0.05f,0f],scale:[0.75f,0.75f,0.75f]}}
summon minecraft:item_display ~ ~ ~ {Tags:["v3_ravana_head","v3_hnew"],item:{id:"minecraft:paper",count:1,components:{"minecraft:item_model":"voidsmp:head_daanav"}},item_display:"head",transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0.55f,0.05f,0f],scale:[0.75f,0.75f,0.75f]}}
summon minecraft:item_display ~ ~ ~ {Tags:["v3_ravana_head","v3_hnew"],item:{id:"minecraft:paper",count:1,components:{"minecraft:item_model":"voidsmp:head_pishach"}},item_display:"head",transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[-1f,-0.15f,0f],scale:[0.75f,0.75f,0.75f]}}
summon minecraft:item_display ~ ~ ~ {Tags:["v3_ravana_head","v3_hnew"],item:{id:"minecraft:paper",count:1,components:{"minecraft:item_model":"voidsmp:head_chudail"}},item_display:"head",transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[1f,-0.15f,0f],scale:[0.75f,0.75f,0.75f]}}
execute as @e[type=minecraft:item_display,tag=v3_hnew] run ride @s mount @e[tag=v3_new,limit=1]
tag @e[tag=v3_hnew] remove v3_hnew
