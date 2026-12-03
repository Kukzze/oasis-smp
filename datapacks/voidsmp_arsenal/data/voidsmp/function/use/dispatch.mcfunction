execute if score @s v_cd matches 1.. run return 0
execute if items entity @s weapon.mainhand *[minecraft:custom_data~{voidsmp:"vajra"}] run return run function voidsmp:vajra/use
execute if items entity @s weapon.mainhand *[minecraft:custom_data~{voidsmp:"sudarshan_chakra"}] run return run function voidsmp:chakra/use
execute if items entity @s weapon.mainhand *[minecraft:custom_data~{voidsmp:"kaal_bhairav"}] run return run function voidsmp:dagger/use
