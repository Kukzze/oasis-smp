scoreboard objectives add v_pid dummy
scoreboard objectives add v_cd dummy
scoreboard objectives add v_ls dummy
scoreboard objectives add v_ray dummy
scoreboard objectives add v_life dummy
scoreboard objectives add v_mcd dummy
scoreboard objectives add v_tmp dummy
scoreboard objectives add v_age dummy
scoreboard objectives add v_use minecraft.used:minecraft.carrot_on_a_stick
scoreboard objectives add v_bow minecraft.used:minecraft.bow
scoreboard players set #3 v_tmp 3
schedule function voidsmp:mob/second 20t replace
