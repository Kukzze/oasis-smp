$data modify storage voidsmp:v5 shot set value {dmg:$(dmg),trail:"$(trail)",fx:"$(fx)",imp:"$(imp)",aoe:$(aoe),r:$(r)}
$scoreboard players set #steps v5 $(steps)
$scoreboard players set #pierce v5 $(pierce)
tag @s add v5_src
$playsound $(sound) player @a ~ ~ ~ 1 $(pitch)
$function voidsmp:v5/shot/pat/$(pat)
execute as @e[tag=v5_hit] at @s run function voidsmp:v5/shot/apply with storage voidsmp:v5 shot
tag @e[tag=v5_pierced] remove v5_pierced
tag @e[tag=v5_zapped] remove v5_zapped
tag @s remove v5_src
