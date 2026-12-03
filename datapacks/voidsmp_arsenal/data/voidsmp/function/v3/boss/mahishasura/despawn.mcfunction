data modify entity @s DeathLootTable set value "minecraft:empty"
particle minecraft:large_smoke ~ ~1 ~ 1 1 1 0.05 60
tp @s ~ -400 ~
kill @s
bossbar remove voidsmp:mahishasura
