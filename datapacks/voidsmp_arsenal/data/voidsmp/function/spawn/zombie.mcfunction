tag @s add v_seen
execute if entity @s[nbt={IsBaby:1b}] run return 0
execute if data entity @s CustomName run return 0
execute unless predicate voidsmp:convert_chance run return 0
execute store result score #r v_tmp run random value 1..9
execute if score #r v_tmp matches 1..3 run return run function voidsmp:mob/rakshas/apply
execute if score #r v_tmp matches 4..5 run return run function voidsmp:mob/pishach/apply
execute if score #r v_tmp matches 6..7 run return run function voidsmp:mob/bhoot/apply
execute if score #r v_tmp matches 8 run return run function voidsmp:mob/chudail/apply
execute if score #r v_tmp matches 9 run return run function voidsmp:mob/daanav/apply
