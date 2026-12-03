execute rotated ~ 0 positioned ^ ^ ^6 run summon minecraft:evoker ~ ~ ~ {Tags:["v3_boss","v3_ravana","v3_new"],PersistenceRequired:1b,DeathLootTable:"voidsmp:entities/ravana",CustomName:{"text":"Ravana","color":"dark_purple","bold":true},CustomNameVisible:1b}
execute as @e[tag=v3_new] at @s run function voidsmp:v3/boss/ravana/apply
tag @e[tag=v3_new] remove v3_new
bossbar add voidsmp:ravana {"text":"Ravana","color":"dark_purple","bold":true}
bossbar set voidsmp:ravana color purple
bossbar set voidsmp:ravana style notched_10
bossbar set voidsmp:ravana max 500
bossbar set voidsmp:ravana value 500
bossbar set voidsmp:ravana players @a[distance=..64]
tellraw @a[distance=..64] {"text":"Ravana has been summoned!","color":"dark_purple","bold":true}
playsound minecraft:entity.wither.spawn hostile @a[distance=..64] ~ ~ ~ 1 0.6
