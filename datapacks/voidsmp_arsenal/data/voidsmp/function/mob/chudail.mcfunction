summon minecraft:zombie ~ ~ ~ {Tags:["v_new"]}
execute as @e[type=minecraft:zombie,tag=v_new,limit=1] run function voidsmp:mob/chudail/apply
tag @e[tag=v_new] remove v_new
