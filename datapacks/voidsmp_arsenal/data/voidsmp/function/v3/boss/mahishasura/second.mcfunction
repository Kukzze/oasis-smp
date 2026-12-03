attribute @s minecraft:max_health modifier remove minecraft:max_health
attribute @s minecraft:attack_damage modifier remove minecraft:attack_damage
attribute @s minecraft:armor modifier remove minecraft:armor
attribute @s minecraft:armor_toughness modifier remove minecraft:armor_toughness
attribute @s minecraft:knockback_resistance modifier remove minecraft:knockback_resistance
attribute @s minecraft:follow_range modifier remove minecraft:follow_range
attribute @s minecraft:movement_speed modifier remove minecraft:movement_speed
execute store result score @s v3_hp run data get entity @s Health
execute if score @s v3_hp matches 601.. run data modify entity @s Health set value 600f
execute store result bossbar voidsmp:mahishasura value run data get entity @s Health
bossbar set voidsmp:mahishasura players @a[distance=..64]
execute if entity @a[distance=..80] run scoreboard players set @s v3_idle 0
execute unless entity @a[distance=..80] run scoreboard players add @s v3_idle 1
execute if score @s v3_idle matches 180.. run return run function voidsmp:v3/boss/mahishasura/despawn
execute store result score @s v3_hp run data get entity @s Health
execute if score @s v3_hp matches ..300 unless entity @s[tag=v3_p2] run function voidsmp:v3/boss/mahishasura/phase2
scoreboard players add @s v3_acd 1
execute if entity @s[tag=!v3_p2] if score @s v3_acd matches 7.. if entity @a[distance=..16,gamemode=!creative,gamemode=!spectator] run function voidsmp:v3/boss/mahishasura/ability
execute if entity @s[tag=v3_p2] if score @s v3_acd matches 4.. if entity @a[distance=..16,gamemode=!creative,gamemode=!spectator] run function voidsmp:v3/boss/mahishasura/ability
