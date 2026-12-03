tag @s add v3_caster
execute positioned ~ ~16 ~ rotated 0 0 run summon minecraft:arrow ^ ^ ^3.0 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 20 0 run summon minecraft:arrow ^ ^ ^5.2 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 40 0 run summon minecraft:arrow ^ ^ ^7.4 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 39 0 run summon minecraft:arrow ^ ^ ^9.6 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 58 0 run summon minecraft:arrow ^ ^ ^3.0 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 78 0 run summon minecraft:arrow ^ ^ ^5.2 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 77 0 run summon minecraft:arrow ^ ^ ^7.4 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 97 0 run summon minecraft:arrow ^ ^ ^9.6 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 117 0 run summon minecraft:arrow ^ ^ ^3.0 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 116 0 run summon minecraft:arrow ^ ^ ^5.2 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 136 0 run summon minecraft:arrow ^ ^ ^7.4 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 155 0 run summon minecraft:arrow ^ ^ ^9.6 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 154 0 run summon minecraft:arrow ^ ^ ^3.0 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 174 0 run summon minecraft:arrow ^ ^ ^5.2 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 194 0 run summon minecraft:arrow ^ ^ ^7.4 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 193 0 run summon minecraft:arrow ^ ^ ^9.6 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 213 0 run summon minecraft:arrow ^ ^ ^3.0 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 233 0 run summon minecraft:arrow ^ ^ ^5.2 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 231 0 run summon minecraft:arrow ^ ^ ^7.4 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 251 0 run summon minecraft:arrow ^ ^ ^9.6 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 271 0 run summon minecraft:arrow ^ ^ ^3.0 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 270 0 run summon minecraft:arrow ^ ^ ^5.2 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 290 0 run summon minecraft:arrow ^ ^ ^7.4 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 310 0 run summon minecraft:arrow ^ ^ ^9.6 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 309 0 run summon minecraft:arrow ^ ^ ^3.0 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 328 0 run summon minecraft:arrow ^ ^ ^5.2 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 348 0 run summon minecraft:arrow ^ ^ ^7.4 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute positioned ~ ~16 ~ rotated 347 0 run summon minecraft:arrow ^ ^ ^9.6 {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}
execute as @e[type=minecraft:arrow,tag=v3_rain] run data modify entity @s Owner set from entity @e[tag=v3_caster,limit=1] UUID
tag @s remove v3_caster
tag @e[type=minecraft:arrow,tag=v3_rain] remove v3_rain
playsound minecraft:entity.arrow.shoot player @a ~ ~ ~ 1 0.6
