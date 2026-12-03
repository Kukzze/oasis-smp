execute unless items entity @s container.* *[minecraft:custom_data~{voidsmp:"rocket"}] run return run title @s actionbar {"text":"No Rockets! Craft some first.","color":"red"}
clear @s *[minecraft:custom_data~{voidsmp:"rocket"}] 1
function voidsmp:v5/shot/go {dmg:0,steps:216,pat:"p1",trail:"minecraft:large_smoke",fx:"none",imp:"boom",aoe:24,r:4.5,pierce:0,sound:"minecraft:entity.firework_rocket.launch",pitch:0.6}
