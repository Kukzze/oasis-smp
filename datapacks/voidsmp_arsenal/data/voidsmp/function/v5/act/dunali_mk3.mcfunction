execute unless items entity @s container.* *[minecraft:custom_data~{voidsmp:"shell"}] run return run title @s actionbar {"text":"No Shotgun Shells! Craft some first.","color":"red"}
clear @s *[minecraft:custom_data~{voidsmp:"shell"}] 1
function voidsmp:v5/shot/go {dmg:5,steps:28,pat:"p9",trail:"minecraft:smoke",fx:"none",imp:"none",aoe:0,r:3,pierce:0,sound:"minecraft:entity.generic.explode",pitch:1.4}
