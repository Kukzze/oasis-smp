scoreboard players set #per v3_tmp 2
scoreboard players operation @s v3_hits *= #per v3_tmp
execute store result storage voidsmp:v3 d int 1 run scoreboard players get @s v3_hits
function voidsmp:v3/gun/flamethrower/deal with storage voidsmp:v3
scoreboard players reset @s v3_hits
tag @s remove v3_hit
