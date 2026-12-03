execute unless items entity @s container.* *[minecraft:custom_data~{voidsmp:"energy_cell"}] run return run title @s actionbar {"text":"No Energy Cells! Craft some first.","color":"red"}
clear @s *[minecraft:custom_data~{voidsmp:"energy_cell"}] 1
function voidsmp:v5/shot/go {dmg:4,steps:36,pat:"p6",trail:"minecraft:electric_spark",fx:"stun",imp:"none",aoe:0,r:3,pierce:0,sound:"minecraft:block.beacon.power_select",pitch:1.8}
