advancement revoke @s only voidsmp:v4/hit_durga_khadga
tag @s add v_owner
execute as @e[distance=..8,nbt={HurtTime:10s},tag=!v_owner,type=!#voidsmp:non_living] at @s run function voidsmp:v4/hit/durga_khadga_target
tag @s remove v_owner
