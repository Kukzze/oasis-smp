particle minecraft:portal ~ ~1 ~ 0.5 1 0.5 0.5 80
execute in minecraft:overworld run spreadplayers -783.5 -431.5 0 1 false @s
execute at @s run particle minecraft:portal ~ ~1 ~ 0.5 1 0.5 0.5 80
execute at @s run playsound minecraft:entity.enderman.teleport player @a ~ ~ ~ 1 1
