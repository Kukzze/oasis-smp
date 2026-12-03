execute if predicate voidsmp:sneaking run return run function voidsmp:v3/gun/ak47/reload
execute unless score @s v3_mag matches 1.. run return run title @s actionbar {"text":"Magazine empty - sneak + right-click to reload","color":"red"}
scoreboard players remove @s v3_mag 1
function voidsmp:v3/gun/ak47/shoot
title @s actionbar [{"text":"AK-47  ","color":"gold","bold":true},{"score":{"name":"@s","objective":"v3_mag"},"color":"white"},{"text":"/30","color":"gray"}]
