execute unless score @s v5_fl matches 1.. unless items entity @s container.* *[minecraft:custom_data~{voidsmp:"fuel"}] run return run title @s actionbar {"text":"No Fuel Canisters!","color":"red"}
execute unless score @s v5_fl matches 1.. run clear @s *[minecraft:custom_data~{voidsmp:"fuel"}] 1
execute unless score @s v5_fl matches 1.. run scoreboard players set @s v5_fl 8
scoreboard players remove @s v5_fl 1
function voidsmp:v5/shot/go {dmg:3,steps:22,pat:"cone",trail:"minecraft:flame",fx:"fire",imp:"flame",aoe:0,r:3,pierce:0,sound:"minecraft:item.firecharge.use",pitch:1.1}
