execute positioned ^ ^ ^-0.7 run summon minecraft:marker ~ ~ ~ {Tags:["v3_grap","v3_gnew"]}
scoreboard players operation @e[type=minecraft:marker,tag=v3_gnew] v_pid = @s v_pid
tag @e[type=minecraft:marker,tag=v3_gnew] remove v3_gnew
scoreboard players set @s v3_gt 30
playsound minecraft:block.chain.place player @a ~ ~ ~ 1 1.2
