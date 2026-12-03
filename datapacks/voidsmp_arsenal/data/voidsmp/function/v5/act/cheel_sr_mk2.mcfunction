execute unless items entity @s container.* *[minecraft:custom_data~{voidsmp:"heavy_round"}] run return run title @s actionbar {"text":"No Heavy Rounds! Craft some first.","color":"red"}
clear @s *[minecraft:custom_data~{voidsmp:"heavy_round"}] 1
function voidsmp:v5/shot/go {dmg:24,steps:308,pat:"p1",trail:"minecraft:end_rod",fx:"none",imp:"none",aoe:0,r:3,pierce:0,sound:"minecraft:entity.generic.explode",pitch:1.9}
