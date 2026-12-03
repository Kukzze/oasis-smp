execute unless items entity @s container.* *[minecraft:custom_data~{voidsmp:"bullet"}] run return run title @s actionbar {"text":"No Bullets! Craft some first.","color":"red"}
clear @s *[minecraft:custom_data~{voidsmp:"bullet"}] 1
function voidsmp:v5/shot/go {dmg:11,steps:108,pat:"p1",trail:"minecraft:crit",fx:"none",imp:"none",aoe:0,r:3,pierce:0,sound:"minecraft:entity.firework_rocket.blast",pitch:1.4}
