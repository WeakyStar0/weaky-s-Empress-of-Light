execute if entity @e[tag=et] run say TEST alive ok
execute if entity @e[tag=et,x=-5,y=9,z=-5,dx=10,dy=2,dz=10] run say TEST floating ok
execute if entity @e[tag=et,nbt={Health:500.0f}] run say TEST health 500 ok
kill @e[tag=et]
execute if entity @e[tag=et_egg] run say TEST spawn egg item ok
kill @e[tag=et_egg]
say TEST DONE
