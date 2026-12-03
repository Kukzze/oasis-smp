tag @s add v5_src
particle minecraft:electric_spark ~ ~1 ~ 3 1 3 0.3 100 force
playsound minecraft:entity.lightning_bolt.thunder player @a ~ ~ ~ 0.6 1.6
execute as @e[distance=..6,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src,limit=8,sort=nearest] at @s run function voidsmp:v5/fx/zap_arc
tag @e[tag=v5_zapped] remove v5_zapped
tag @s remove v5_src
