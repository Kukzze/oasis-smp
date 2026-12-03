$execute if entity @a[tag=v_owner] run return run damage @s $(amount) minecraft:player_attack by @a[tag=v_owner,limit=1]
$damage @s $(amount) minecraft:magic
