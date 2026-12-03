scoreboard players set @s v_mcd 9
tag @s add v_cur
execute as @a[distance=..16,gamemode=!creative,gamemode=!spectator,sort=nearest,limit=1] at @s rotated ~ 0 positioned ^ ^ ^-2.5 if block ~ ~ ~ #voidsmp:passable if block ~ ~1 ~ #voidsmp:passable run function voidsmp:mob/bhoot/haunt
tag @s remove v_cur
