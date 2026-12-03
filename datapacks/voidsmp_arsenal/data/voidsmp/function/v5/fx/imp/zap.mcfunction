particle minecraft:end_rod ~ ~3 ~ 0.05 3 0.05 0 40 force
particle minecraft:electric_spark ~ ~ ~ 1.5 1 1.5 0.3 60 force
playsound minecraft:entity.lightning_bolt.impact player @a ~ ~ ~ 1.2 1.2
execute as @e[distance=..3,type=!#voidsmp:non_living,type=!#voidsmp:v5_friendly,tag=!v5_src,tag=!v5_zapped,limit=4,sort=nearest] at @s run function voidsmp:v5/fx/zap_arc
