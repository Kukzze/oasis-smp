execute if score #lock v5 matches 1 run return 0
scoreboard players set #lock v5 1
execute on attacker run tag @s add v5_src
function voidsmp:v5/fx/m/flameburst_run
tag @a[tag=v5_src] remove v5_src
tag @e[tag=v5_zapped] remove v5_zapped
scoreboard players set #lock v5 0
