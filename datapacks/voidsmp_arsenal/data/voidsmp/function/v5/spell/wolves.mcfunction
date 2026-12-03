summon minecraft:wolf ~ ~ ~ {Tags:["v5_ally","v5_new"],DeathLootTable:"minecraft:empty",CustomName:{"text":"Spirit Wolf","color":"gray"}}
summon minecraft:wolf ~ ~ ~ {Tags:["v5_ally","v5_new"],DeathLootTable:"minecraft:empty",CustomName:{"text":"Spirit Wolf","color":"gray"}}
summon minecraft:wolf ~ ~ ~ {Tags:["v5_ally","v5_new"],DeathLootTable:"minecraft:empty",CustomName:{"text":"Spirit Wolf","color":"gray"}}
execute as @e[type=minecraft:wolf,tag=v5_new] run data modify entity @s Owner set from entity @p UUID
scoreboard players set @e[type=minecraft:wolf,tag=v5_new] v5_life 60
tag @e[type=minecraft:wolf,tag=v5_new] remove v5_new
particle minecraft:poof ~ ~1 ~ 1 0.5 1 0.02 30
playsound minecraft:entity.wolf.howl player @a ~ ~ ~ 1.5 1
