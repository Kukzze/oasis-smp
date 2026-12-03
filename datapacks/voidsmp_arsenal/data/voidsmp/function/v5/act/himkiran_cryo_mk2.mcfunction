execute unless items entity @s container.* *[minecraft:custom_data~{voidsmp:"energy_cell"}] run return run title @s actionbar {"text":"No Energy Cells! Craft some first.","color":"red"}
clear @s *[minecraft:custom_data~{voidsmp:"energy_cell"}] 1
function voidsmp:v5/shot/go {dmg:5,steps:78,pat:"p1",trail:"minecraft:snowflake",fx:"frost",imp:"frost",aoe:0,r:3,pierce:0,sound:"minecraft:block.glass.break",pitch:1.6}
