tag @s remove v_hit_kaal_bhairav
tag @s add v_owner
execute as @e[distance=..8,nbt={HurtTime:10s},tag=!v_owner,type=!#voidsmp:non_living] at @s run function voidsmp:hit/dagger_poison
tag @s remove v_owner
