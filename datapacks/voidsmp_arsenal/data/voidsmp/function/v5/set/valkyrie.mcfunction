effect give @s minecraft:speed 3 1 true
effect give @s minecraft:jump_boost 3 1 true
execute if predicate voidsmp:sneaking if predicate voidsmp:v3/airborne run effect give @s minecraft:slow_falling 2 0 true
