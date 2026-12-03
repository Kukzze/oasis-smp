execute unless items entity @s container.* *[minecraft:custom_data~{voidsmp:"energy_cell"}] run return run title @s actionbar {"text":"No Energy Cells! Craft some first.","color":"red"}
clear @s *[minecraft:custom_data~{voidsmp:"energy_cell"}] 1
function voidsmp:v5/shot/go {dmg:3,steps:66,pat:"p1",trail:"minecraft:reverse_portal",fx:"pull",imp:"gravity",aoe:0,r:3,pierce:0,sound:"minecraft:block.respawn_anchor.deplete",pitch:1.4}
