execute unless items entity @s container.* *[minecraft:custom_data~{voidsmp:"energy_cell"}] run return run title @s actionbar {"text":"No Energy Cells! Craft some first.","color":"red"}
clear @s *[minecraft:custom_data~{voidsmp:"energy_cell"}] 1
function voidsmp:v5/shot/go {dmg:11,steps:48,pat:"p1",trail:"minecraft:sonic_boom",fx:"launch",imp:"none",aoe:0,r:3,pierce:1,sound:"minecraft:entity.warden.sonic_boom",pitch:1.5}
