execute unless items entity @s container.* *[minecraft:custom_data~{voidsmp:"grenade_shell"}] run return run title @s actionbar {"text":"No Launcher Grenades! Craft some first.","color":"red"}
clear @s *[minecraft:custom_data~{voidsmp:"grenade_shell"}] 1
function voidsmp:v5/shot/go {dmg:0,steps:96,pat:"p1",trail:"minecraft:smoke",fx:"none",imp:"boom",aoe:14,r:3,pierce:0,sound:"minecraft:entity.firework_rocket.launch",pitch:0.9}
