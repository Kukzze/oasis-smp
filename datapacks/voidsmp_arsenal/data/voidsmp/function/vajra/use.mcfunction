scoreboard players set @s v_cd 40
scoreboard players set @s v_ray 0
tag @s add v_caster
playsound minecraft:item.trident.thunder player @a ~ ~ ~ 0.6 1.6
execute anchored eyes positioned ^ ^ ^1 run function voidsmp:vajra/ray
tag @s remove v_caster
