summon the_empress:empress_of_light 0 10 0 {Tags:["et"]}
etest spawn
summon the_empress:empress_of_light 4 10 0 {Tags:["dup"]}
execute if entity @e[tag=dup] run say TEST single empress FAILED
execute unless entity @e[tag=dup] run say TEST single empress ok
schedule function empress_test:b 1300t
