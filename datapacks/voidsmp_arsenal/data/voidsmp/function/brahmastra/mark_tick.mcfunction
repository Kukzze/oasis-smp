scoreboard players add @s v_age 1
execute unless predicate voidsmp:riding run function voidsmp:brahmastra/explode
execute unless predicate voidsmp:riding run return run kill @s
execute if score @s v_age matches 200.. on vehicle run kill @s
execute if score @s v_age matches 200.. run kill @s
