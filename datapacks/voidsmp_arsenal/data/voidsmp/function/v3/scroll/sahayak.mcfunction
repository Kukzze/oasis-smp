summon minecraft:iron_golem ^ ^ ^2 {Tags:["v3_ally","v3_anew"],PlayerCreated:1b,DeathLootTable:"minecraft:empty",CustomName:{"text":"Sahayak","color":"gray","bold":true},CustomNameVisible:1b}
scoreboard players set @e[tag=v3_anew] v3_life 90
tag @e[tag=v3_anew] remove v3_anew
particle minecraft:cloud ^ ^1 ^2 0.6 1 0.6 0.02 30
playsound minecraft:entity.iron_golem.repair player @a ~ ~ ~ 1 1
