execute unless items entity @s container.* *[minecraft:custom_data~{voidsmp:"energy_cell"}] run return run title @s actionbar {"text":"No Energy Cells! Craft some first.","color":"red"}
clear @s *[minecraft:custom_data~{voidsmp:"energy_cell"}] 1
function voidsmp:v5/shot/go {dmg:10,steps:110,pat:"p1",trail:"minecraft:soul_fire_flame",fx:"fire",imp:"flame",aoe:0,r:3,pierce:0,sound:"minecraft:entity.blaze.shoot",pitch:1.6}
