advancement revoke @s only voidsmp:v4/hit_pawan_kulhadi
tag @s add v_owner
execute as @e[distance=..8,nbt={HurtTime:10s},tag=!v_owner,type=!#voidsmp:non_living] at @s run function voidsmp:v4/hit/pawan_kulhadi_target
tag @s remove v_owner
