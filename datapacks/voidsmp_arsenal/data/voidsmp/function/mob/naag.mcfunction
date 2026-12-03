summon minecraft:skeleton ~ ~ ~ {Tags:["v_new"]}
execute as @e[type=minecraft:skeleton,tag=v_new,limit=1] run function voidsmp:mob/naag/apply
tag @e[tag=v_new] remove v_new
