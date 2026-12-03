execute unless entity @a[tag=v_owner] run return run tp @s ^ ^ ^1.1
execute if entity @a[tag=v_owner,distance=..1.6] run return run function voidsmp:chakra/vanish
execute facing entity @a[tag=v_owner,limit=1] eyes run tp @s ^ ^ ^1.25 ~ ~
