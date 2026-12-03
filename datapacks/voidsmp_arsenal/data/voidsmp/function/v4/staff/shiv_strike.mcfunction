summon minecraft:lightning_bolt ~ ~ ~
particle minecraft:electric_spark ~ ~1 ~ 1 1 1 0.2 60 force
execute as @e[distance=..3,tag=!v_owner,type=!#voidsmp:non_living] run function voidsmp:util/hit {amount:6}
