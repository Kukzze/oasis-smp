tag @s add v3_p2
effect give @s minecraft:resistance infinite 0 true
tellraw @a[distance=..64] {"text":"Ravana unleashes his maya! Lightning falls from the sky!","color":"dark_purple","bold":true}
playsound minecraft:entity.evoker.prepare_wololo hostile @a[distance=..64] ~ ~ ~ 2 0.5
