scoreboard players add @s v_age 1
execute if score @s v_age matches 5.. run fill ~-3 ~-2 ~-3 ~3 ~3 ~3 minecraft:air replace #minecraft:fire
execute if score @s v_age matches 5.. run kill @s
