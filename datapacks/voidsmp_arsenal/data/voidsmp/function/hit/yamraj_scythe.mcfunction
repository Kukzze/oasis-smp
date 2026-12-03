tag @s remove v_hit_yamraj_scythe
tag @s add v_owner
execute as @e[distance=..8,nbt={HurtTime:10s},tag=!v_owner,type=!#voidsmp:non_living] at @s run function voidsmp:hit/scythe_reap
tag @s remove v_owner
execute unless score @s v_ls matches 1.. run effect give @s minecraft:instant_health 1 0 true
scoreboard players set @s v_ls 20
particle minecraft:soul ~ ~1 ~ 0.3 0.5 0.3 0.02 8
