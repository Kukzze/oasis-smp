scoreboard players set #need v3_tmp 30
scoreboard players operation #need v3_tmp -= @s v3_mag
execute if score #need v3_tmp matches ..0 run return run title @s actionbar {"text":"Magazine already full","color":"gray"}
execute store result storage voidsmp:v3 need int 1 run scoreboard players get #need v3_tmp
function voidsmp:v3/gun/ak47/take with storage voidsmp:v3
