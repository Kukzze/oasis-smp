execute at @a[tag=v5_src,limit=1] run particle minecraft:reverse_portal ~ ~1 ~ 0.3 0.8 0.3 0.05 40
tp @a[tag=v5_src,limit=1] ~ ~ ~
particle minecraft:portal ~ ~1 ~ 0.3 0.8 0.3 0.5 40
effect give @a[tag=v5_src,limit=1] minecraft:slow_falling 1 0 true
