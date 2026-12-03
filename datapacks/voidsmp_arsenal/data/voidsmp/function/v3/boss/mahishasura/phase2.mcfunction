tag @s add v3_p2
effect give @s minecraft:strength infinite 1 true
effect give @s minecraft:speed infinite 0 true
execute positioned ~3 ~ ~ run function voidsmp:mob/rakshas
execute positioned ~-3 ~ ~ run function voidsmp:mob/rakshas
execute positioned ~ ~ ~3 run function voidsmp:mob/rakshas
tellraw @a[distance=..64] {"text":"Mahishasura is enraged! His demons join the fight!","color":"dark_red","bold":true}
playsound minecraft:entity.ravager.roar hostile @a[distance=..64] ~ ~ ~ 2 0.5
