package io.github.danix29.irontier.domain.nutrition

/** Quick dishes with ingredients of any Spanish supermarket. One serving; the recommender changes the amounts. */
object RecipeCatalog {
    // # id | name | meals: B L S P D | minutes
    // food grams role(P C F X) [whole piece in grams], separated by commas
    // > step
    private const val TABLE = """
#oat_porridge|Gachas de avena con plátano y suero|BP|8
oats 60 C,milk_semi 250 X,whey 25 P,banana 120 C,peanut_butter 10 F
>Cuece la avena con la leche 5 minutos a fuego medio, sin dejar de remover.
>Aparta del fuego, espera un minuto y mezcla la proteína para que no se corte.
>Sirve con el plátano en rodajas y la crema de cacahuete.
#skyr_bowl|Bol de skyr con frutos rojos y muesli|BS|3
skyr 250 P,red_berries 100 X,muesli 40 C,walnuts 10 F
>Descongela los frutos rojos 40 segundos en el microondas.
>Ponlos sobre el skyr y termina con el muesli y las nueces.
#eggs_toast|Tostadas con huevos revueltos y pavo|BD|10
egg 120 P 60,turkey_deli 60 P,bread_whole 80 C,tomato 100 X,olive_oil 5 F
>Tuesta el pan y ralla el tomate por encima.
>Cuaja los huevos batidos con el aceite a fuego suave, removiendo.
>Sirve con el pavo.
#tomato_ham_toast|Tostada con tomate, aceite y jamón serrano|B|5
baguette 80 C,tomato 100 X,serrano_ham 45 P,olive_oil 10 F
>Tuesta el pan abierto por la mitad.
>Ralla el tomate, añade el aceite y termina con el jamón.
#oat_pancakes|Tortitas de avena y claras|BP|12
oats 60 C,egg_white 165 P 33,banana 100 C,cocoa 5 X,olive_oil 5 F
>Tritura la avena, las claras, medio plátano y el cacao.
>Cuaja la masa en tandas en una sartén engrasada, 2 minutos por lado.
>Sirve con el resto del plátano.
#overnight_oats|Avena reposada con yogur y chía|BS|5
oats 50 C,yogurt_protein 160 P,milk_semi 120 X,chia 10 F,blueberry 80 X
>Mezcla todo menos los arándanos en un bote.
>Déjalo en la nevera al menos 4 horas.
>Añade los arándanos al servir.
#cheese_toast_avocado|Tostada de aguacate, huevo y queso fresco|BD|10
bread_whole 80 C,avocado 60 F,egg 60 P 60,fresh_cheese 60 P,tomato 80 X
>Cuece el huevo 9 minutos y tuesta el pan.
>Aplasta el aguacate sobre el pan.
>Reparte el huevo, el queso y el tomate en dados.
#chicken_rice|Arroz con pollo y brócoli|LDP|20
rice 80 C,chicken_breast 160 P,broccoli 200 X,olive_oil 10 F
>Cuece el arroz el tiempo que diga el paquete. Los últimos 4 minutos, añade el brócoli.
>Dora el pollo en tiras con el aceite, 6 minutos.
>Mezcla y ajusta de sal, ajo y limón.
#tuna_pasta|Pasta con atún y tomate|LD|15
pasta 80 C,tuna_canned 112 P,tomato_crushed 150 X,onion 50 X,olive_oil 10 F
>Pocha la cebolla con el aceite 5 minutos y añade el tomate. Cocina otros 8.
>Mientras, cuece la pasta.
>Mezcla la pasta, la salsa y el atún escurrido.
#lentil_salad|Ensalada de lentejas con huevo y atún|LD|12
lentils_cooked 220 C,tuna_canned 56 P,egg 60 P 60,tomato 100 X,pepper 60 X,olive_oil 10 F
>Cuece el huevo 10 minutos y enfríalo.
>Aclara las lentejas y mézclalas con el tomate y el pimiento en dados.
>Añade el atún, el huevo, el aceite y vinagre.
#lentil_stew|Lentejas guisadas con verduras y pollo|L|35
lentils 70 C,chicken_thigh 100 P,carrot 80 X,onion 60 X,pepper 60 X,olive_oil 8 F
>Sofríe las verduras picadas con el aceite 6 minutos y dora el pollo en dados.
>Añade las lentejas, pimentón y agua hasta cubrirlas dos dedos.
>Cuece 25 minutos a fuego medio y rectifica de sal.
#chickpea_spinach|Garbanzos con espinacas y huevo|LD|15
chickpeas_cooked 200 C,spinach 150 X,egg 120 P 60,tomato_crushed 80 X,olive_oil 8 F
>Sofríe ajo con el aceite, añade el tomate y cocina 4 minutos.
>Incorpora las espinacas y los garbanzos, con comino y pimentón. Cocina 5 minutos.
>Casca los huevos encima, tapa y espera 4 minutos.
#salmon_potato|Salmón al horno con patata y espárragos|LD|30
salmon 150 P,potato 250 C,asparagus 120 X,olive_oil 5 F
>Corta la patata en rodajas finas y ásala con el aceite 18 minutos a 200 °C.
>Pon encima el salmón y los espárragos.
>Hornea otros 10 minutos.
#hake_potato|Merluza en salsa verde con patata|LD|25
hake 220 P,potato 250 C,peas 80 X,olive_oil 10 F
>Dora ajo con el aceite, añade la patata en rodajas finas y agua hasta cubrir. Cuece 12 minutos.
>Añade los guisantes y la merluza, y mueve la cazuela para ligar la salsa.
>Cocina 6 minutos y termina con perejil.
#beef_rice_bowl|Bol de ternera con arroz y pimientos|LD|20
rice 80 C,beef_lean 150 P,pepper 120 X,onion 60 X,olive_oil 8 F
>Cuece el arroz.
>Saltea el pimiento y la cebolla en tiras con el aceite 6 minutos a fuego fuerte.
>Añade la ternera en tiras 3 minutos y sirve sobre el arroz.
#turkey_wrap|Wrap de pavo, queso y verduras|LDS|10
wheat_tortilla 62 C 62,turkey_breast 120 P,cheese_slices 20 P 20,lettuce 40 X,tomato 60 X,avocado 40 F
>Dora el pavo en tiras 5 minutos.
>Calienta la tortilla y extiende el aguacate.
>Rellena, enrolla y dora el cierre un minuto.
#omelette_potato|Tortilla francesa con patata cocida y ensalada|D|15
egg 120 P 60,egg_white 66 P 33,potato 200 C,lettuce 60 X,tomato 80 X,olive_oil 8 F
>Cuece la patata en dados en el microondas, tapada, 7 minutos.
>Cuaja los huevos y las claras con la mitad del aceite.
>Aliña la patata y la ensalada con el resto.
#tuna_salad|Ensalada completa de atún, maíz y arroz|LD|8
rice_cup 125 C 125,tuna_canned 112 P,corn 60 C,tomato 120 X,lettuce 60 X,olive_oil 10 F
>Calienta el arroz un minuto y deja que se temple.
>Mezcla con la lechuga, el tomate y el maíz.
>Añade el atún, el aceite y vinagre.
#chicken_couscous|Cuscús con pollo y calabacín|LD|15
couscous 70 C,chicken_breast 150 P,zucchini 200 X,raisins 10 X,olive_oil 10 F
>Hidrata el cuscús con la misma cantidad de agua hirviendo, tapado 5 minutos.
>Saltea el calabacín en dados y el pollo con el aceite 8 minutos, con comino.
>Mezcla todo con las pasas.
#pork_sweet_potato|Solomillo de cerdo con boniato|LD|25
pork_tenderloin 170 P,sweet_potato 250 C,green_beans 150 X,olive_oil 8 F
>Ásalo todo a 200 °C: el boniato en dados 22 minutos.
>Dora el solomillo entero y hornéalo los últimos 12 minutos.
>Cuece las judías verdes 8 minutos y sirve.
#tofu_noodles|Salteado de tofu con pasta y verduras|LD|18
tofu 180 P,pasta_whole 70 C,vegetable_mix 200 X,peanuts 10 F,olive_oil 5 F
>Cuece la pasta.
>Dora el tofu en dados bien secos 6 minutos.
>Añade las verduras 5 minutos, la pasta, salsa de soja y los cacahuetes picados.
#soy_bolognese|Boloñesa de soja texturizada|LD|20
textured_soy 45 P,pasta 80 C,tomato_crushed 200 X,onion 60 X,carrot 50 X,olive_oil 10 F
>Hidrata la soja con agua caliente 10 minutos y escúrrela.
>Sofríe la cebolla y la zanahoria, añade la soja y el tomate, y cocina 10 minutos.
>Sirve sobre la pasta cocida.
#prawn_rice|Arroz salteado con gambas y huevo|LD|15
rice_cooked 220 C,prawns 150 P,egg 60 P 60,peas 60 X,olive_oil 10 F
>Saltea las gambas 2 minutos y resérvalas.
>Revuelve el huevo, añade el arroz y los guisantes, y saltea 4 minutos a fuego fuerte.
>Devuelve las gambas y añade salsa de soja.
#beans_turkey|Alubias con pavo y verduras|LD|15
beans_white 220 C,turkey_breast 130 P,pepper 80 X,tomato_crushed 100 X,olive_oil 8 F
>Dora el pavo en dados con el aceite.
>Añade el pimiento y el tomate, y cocina 6 minutos.
>Incorpora las alubias y calienta 3 minutos.
#zucchini_cream_eggs|Crema de calabacín con huevo y jamón|D|20
zucchini 300 X,potato 150 C,egg 120 P 60,serrano_ham 30 P,olive_oil 8 F
>Cuece el calabacín y la patata troceados con poca agua 14 minutos.
>Tritura con el aceite.
>Sirve con huevo duro picado y el jamón en tiras.
#seabass_veg|Lubina a la plancha con verduras y arroz|D|15
sea_bass 200 P,rice_cup 125 C 125,vegetable_mix 200 X,olive_oil 10 F
>Saltea las verduras con la mitad del aceite 6 minutos.
>Haz la lubina a la plancha, 4 minutos por la piel y 1 por el otro lado.
>Sirve con el arroz caliente.
#yogurt_nuts|Yogur griego con nueces y miel|S|2
yogurt_greek 125 F,yogurt_protein 160 P,walnuts 10 F,honey 10 C
>Mezcla los yogures.
>Añade las nueces y la miel.
#cheese_fruit|Requesón con fruta y canela|S|3
cottage_cheese 150 P,pear 170 C,almonds 10 F
>Corta la pera en dados.
>Mézclala con el requesón, la canela y las almendras.
#hummus_sticks|Hummus con zanahoria y pavo|S|5
hummus 50 F,carrot 120 X,turkey_deli 80 P,rusks 20 C 10
>Corta la zanahoria en bastones.
>Moja en el hummus y acompaña con el pavo y los biscotes.
#rice_cakes_tuna|Tortitas de arroz con atún y aguacate|SP|5
rice_cakes 32 C 8,tuna_canned 56 P,avocado 35 F,tomato 60 X
>Aplasta el aguacate con limón.
>Reparte sobre las tortitas con el atún y el tomate.
#recovery_shake|Batido de plátano y proteína|PS|3
whey 30 P,banana 120 C,milk_semi 250 X,oats 20 C
>Tritura la avena sola hasta hacerla harina.
>Añade el resto y bate 30 segundos.
#dates_whey|Proteína con dátiles y leche|P|2
whey 30 P,dates 40 C 10,milk_skim 250 X
>Agita la proteína con la leche.
>Acompaña con los dátiles.
#whipped_cheese_cereal|Queso batido con cereales y plátano|PBS|3
fresh_cheese_whipped 250 P,cornflakes 40 C,banana 100 C,dark_chocolate 5 F
>Pon el queso batido en un bol.
>Añade el plátano, los cereales y el chocolate rallado.
#rice_cream|Crema de arroz con proteína y frutos rojos|P|8
rice 50 C,whey 30 P,red_berries 80 X,honey 10 C
>Muele el arroz y cuécelo con 300 ml de agua 6 minutos, sin dejar de remover.
>Espera un minuto y mezcla la proteína.
>Sirve con los frutos rojos y la miel.
#tuna_potato|Patata asada rellena de atún y queso batido|LDP|12
potato 300 C,tuna_canned 112 P,fresh_cheese_whipped 80 P,corn 40 C,olive_oil 5 F
>Pincha la patata y cocínala en el microondas 9 minutos, dándole la vuelta a la mitad.
>Mezcla el atún, el queso y el maíz.
>Abre la patata, rellénala y añade el aceite.
"""

    private val SLOTS = mapOf(
        'B' to MealSlot.BREAKFAST,
        'L' to MealSlot.LUNCH,
        'S' to MealSlot.SNACK,
        'P' to MealSlot.POST_WORKOUT,
        'D' to MealSlot.DINNER,
    )
    private val ROLES = mapOf(
        "P" to IngredientRole.PROTEIN,
        "C" to IngredientRole.CARBS,
        "F" to IngredientRole.FAT,
        "X" to IngredientRole.FIXED,
    )

    val recipes: List<Recipe> = TABLE.trim().removePrefix("#").split("\n#").map(::parse)

    private fun parse(block: String): Recipe {
        val lines = block.trim().lines()
        val (id, name, slots, minutes) = lines[0].split('|')
        val ingredients = lines[1].split(',').map { text ->
            val field = text.split(' ')
            Ingredient(field[0], field[1].toDouble(), ROLES.getValue(field[2]), field.getOrNull(3)?.toDouble())
        }
        return Recipe(id, name, slots.map(SLOTS::getValue).toSet(), minutes.toInt(), ingredients, lines.drop(2).map { it.removePrefix(">") })
    }
}
