execute anchored eyes positioned ^ ^ ^ run summon minecraft:marker ~ ~ ~ {Tags:["v4_dir_a"]}
execute anchored eyes positioned ^ ^ ^1 run summon minecraft:marker ~ ~ ~ {Tags:["v4_dir_b"]}
execute store result score #a0 v4_tmp run data get entity @n[type=minecraft:marker,tag=v4_dir_a] Pos[0] 1000
execute store result score #b0 v4_tmp run data get entity @n[type=minecraft:marker,tag=v4_dir_b] Pos[0] 1000
scoreboard players operation #b0 v4_tmp -= #a0 v4_tmp
execute store result score #a1 v4_tmp run data get entity @n[type=minecraft:marker,tag=v4_dir_a] Pos[1] 1000
execute store result score #b1 v4_tmp run data get entity @n[type=minecraft:marker,tag=v4_dir_b] Pos[1] 1000
scoreboard players operation #b1 v4_tmp -= #a1 v4_tmp
execute store result score #a2 v4_tmp run data get entity @n[type=minecraft:marker,tag=v4_dir_a] Pos[2] 1000
execute store result score #b2 v4_tmp run data get entity @n[type=minecraft:marker,tag=v4_dir_b] Pos[2] 1000
scoreboard players operation #b2 v4_tmp -= #a2 v4_tmp
execute anchored eyes positioned ^ ^ ^1.5 run summon minecraft:fireball ~ ~ ~ {Tags:["v4_new"],ExplosionPower:1b}
execute store result entity @n[type=minecraft:fireball,tag=v4_new] Motion[0] double 0.0012 run scoreboard players get #b0 v4_tmp
execute store result entity @n[type=minecraft:fireball,tag=v4_new] Motion[1] double 0.0012 run scoreboard players get #b1 v4_tmp
execute store result entity @n[type=minecraft:fireball,tag=v4_new] Motion[2] double 0.0012 run scoreboard players get #b2 v4_tmp
data modify entity @n[type=minecraft:fireball,tag=v4_new] Owner set from entity @s UUID
tag @e[type=minecraft:fireball,tag=v4_new] remove v4_new
kill @e[type=minecraft:marker,tag=v4_dir_a]
kill @e[type=minecraft:marker,tag=v4_dir_b]
playsound minecraft:entity.blaze.shoot player @a ~ ~ ~ 1 0.8
