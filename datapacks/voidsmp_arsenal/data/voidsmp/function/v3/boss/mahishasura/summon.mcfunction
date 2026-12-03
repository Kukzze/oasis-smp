execute rotated ~ 0 positioned ^ ^ ^6 run summon minecraft:ravager ~ ~ ~ {Tags:["v3_boss","v3_mahisha","v3_new"],PersistenceRequired:1b,DeathLootTable:"voidsmp:entities/mahishasura",CustomName:{"text":"Mahishasura","color":"dark_red","bold":true},CustomNameVisible:1b}
execute as @e[tag=v3_new] at @s run function voidsmp:v3/boss/mahishasura/apply
tag @e[tag=v3_new] remove v3_new
bossbar add voidsmp:mahishasura {"text":"Mahishasura","color":"dark_red","bold":true}
bossbar set voidsmp:mahishasura color red
bossbar set voidsmp:mahishasura style notched_10
bossbar set voidsmp:mahishasura max 600
bossbar set voidsmp:mahishasura value 600
bossbar set voidsmp:mahishasura players @a[distance=..64]
tellraw @a[distance=..64] {"text":"Mahishasura has been summoned!","color":"dark_red","bold":true}
playsound minecraft:entity.wither.spawn hostile @a[distance=..64] ~ ~ ~ 1 0.6
