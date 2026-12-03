execute unless items entity @s container.* *[minecraft:custom_data~{voidsmp:"bullet"}] run return run title @s actionbar {"text":"No Bullets! Craft some first.","color":"red"}
clear @s *[minecraft:custom_data~{voidsmp:"bullet"}] 1
function voidsmp:v5/shot/go {dmg:5,steps:88,pat:"p1",trail:"minecraft:flame",fx:"fire",imp:"flame",aoe:0,r:3,pierce:0,sound:"minecraft:item.firecharge.use",pitch:1.3}
