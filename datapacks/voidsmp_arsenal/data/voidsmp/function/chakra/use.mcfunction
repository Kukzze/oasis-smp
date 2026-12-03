scoreboard players set @s v_cd 30
execute anchored eyes positioned ^ ^-0.3 ^1 run summon minecraft:item_display ~ ~ ~ {Tags:["v_chakra","v_new"],teleport_duration:1,item_display:"fixed",brightness:{sky:15,block:15},item:{id:"minecraft:carrot_on_a_stick",count:1,components:{"minecraft:item_model":"voidsmp:sudarshan_chakra"}},transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:{angle:1.5708f,axis:[1f,0f,0f]},translation:[0f,0f,0f],scale:[1.3f,1.3f,1.3f]}}
execute anchored eyes positioned ^ ^-0.3 ^1 run tp @e[type=minecraft:item_display,tag=v_new,limit=1] ~ ~ ~ ~ ~
scoreboard players operation @e[type=minecraft:item_display,tag=v_new] v_pid = @s v_pid
scoreboard players set @e[type=minecraft:item_display,tag=v_new] v_life 40
tag @e[type=minecraft:item_display,tag=v_new] remove v_new
playsound minecraft:item.trident.throw player @a ~ ~ ~ 1 1.4
