tag @s add v5_zapped
particle minecraft:end_rod ~ ~2.5 ~ 0.05 1.6 0.05 0 25 force
particle minecraft:electric_spark ~ ~1 ~ 0.4 0.8 0.4 0.3 40 force
playsound minecraft:entity.lightning_bolt.impact player @a ~ ~ ~ 1 1.4
execute as @e[distance=0.1..6,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src,tag=!v5_zapped,limit=3,sort=nearest] at @s run function voidsmp:v5/fx/zap_arc
