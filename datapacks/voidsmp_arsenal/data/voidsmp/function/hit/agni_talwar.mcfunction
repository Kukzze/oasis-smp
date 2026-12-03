tag @s remove v_hit_agni_talwar
tag @s add v_owner
execute as @e[distance=..8,nbt={HurtTime:10s},tag=!v_owner,type=!#voidsmp:non_living] at @s run function voidsmp:hit/agni_burst
tag @s remove v_owner
