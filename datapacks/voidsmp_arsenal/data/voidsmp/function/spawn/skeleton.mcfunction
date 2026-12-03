tag @s add v_seen
execute if data entity @s CustomName run return 0
execute unless predicate voidsmp:convert_chance run return 0
function voidsmp:mob/naag/apply
