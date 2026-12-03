summon minecraft:marker ~ ~ ~ {Tags:["v5_well"]}
particle minecraft:reverse_portal ~ ~ ~ 2 2 2 0.2 120
playsound minecraft:block.respawn_anchor.deplete player @a ~ ~ ~ 1 0.6
execute as @e[distance=..7,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src] at @s facing entity @n[type=minecraft:marker,tag=v5_well] feet run tp @s ^ ^ ^2
execute as @e[distance=..7,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src] run effect give @s minecraft:slowness 2 2
kill @e[type=minecraft:marker,tag=v5_well]
