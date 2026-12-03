tag @a[tag=v5_src] remove v5_src
execute as @a[scores={v5_use=1..}] at @s run function voidsmp:v5/use
scoreboard players reset @a[scores={v5_use=1..}] v5_use
execute as @a[scores={v5_usew=1..}] at @s run function voidsmp:v5/usew
scoreboard players reset @a[scores={v5_usew=1..}] v5_usew
execute as @a[predicate=voidsmp:sneaking] if items entity @s weapon.mainhand *[minecraft:custom_data~{v5zoom:1b}] run effect give @s minecraft:slowness 1 5 true
execute as @a[predicate=voidsmp:sneaking] if items entity @s weapon.mainhand *[minecraft:custom_data~{v5zoom:1}] run effect give @s minecraft:slowness 1 5 true
execute as @a[predicate=voidsmp:sneaking] if items entity @s weapon.mainhand *[minecraft:custom_data~{v5zoom:1d}] run effect give @s minecraft:slowness 1 5 true
