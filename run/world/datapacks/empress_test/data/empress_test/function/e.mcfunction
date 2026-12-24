execute unless entity @e[tag=et] run say TEST left ok
execute if entity @e[tag=et] run say TEST left FAILED
summon the_empress:empress_of_light 0 10 0 {Tags:["et2"]}
schedule function empress_test:f 40t
