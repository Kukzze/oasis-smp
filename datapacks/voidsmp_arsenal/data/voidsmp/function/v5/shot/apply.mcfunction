$scoreboard players set #d v5 $(dmg)
scoreboard players operation #d v5 *= @s v5_hits
execute if score #d v5 matches 1.. store result storage voidsmp:v5 dd.v int 1 run scoreboard players get #d v5
execute if score #d v5 matches 1.. run function voidsmp:v5/shot/deal with storage voidsmp:v5 dd
$function voidsmp:v5/fx/hit/$(fx)
scoreboard players reset @s v5_hits
tag @s remove v5_hit
