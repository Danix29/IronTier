package io.github.danix29.irontier.domain.nutrition

/**
 * Usual foods in Spain. Values are rounded averages of what public composition tables give for generic products,
 * so a branded one may differ: the label always wins, and the user can create it.
 */
object FoodCatalog {
    // id | name | kcal | protein | carbohydrates without fibre | fat | fibre, per 100 g | portion in grams | portion
    private const val TABLE = """
chicken_breast|Pechuga de pollo|110|23.5|0|1.8|0|150|filete
chicken_thigh|Contramuslo de pollo sin piel|125|19.5|0|5|0|130|pieza
turkey_breast|Pechuga de pavo|107|24|0|1.2|0|150|filete
turkey_deli|Fiambre de pavo|100|18|2.5|2|0|20|loncha
beef_lean|Ternera magra|131|21|0|5.2|0|150|filete
beef_minced|Carne picada de ternera|200|19|0|13.7|0|150|ración
burger_mix|Hamburguesa mixta|230|17|2|17|0|120|unidad
pork_loin|Lomo de cerdo|143|21.5|0|6.3|0|120|dos filetes
pork_tenderloin|Solomillo de cerdo|112|21.5|0|2.9|0|150|ración
rabbit|Conejo|133|21|0|5.4|0|150|ración
serrano_ham|Jamón serrano|241|31|0|13|0|15|loncha
iberian_ham|Jamón ibérico|375|43|0|22.4|0|15|loncha
cooked_ham|Jamón cocido|110|19|1.5|3.1|0|20|loncha
cured_loin|Lomo embuchado|310|45|1|14|0|10|loncha
chorizo|Chorizo|455|24|2|39|0|15|rodaja gruesa
fuet|Fuet|450|27|2|37|0|10|rodaja gruesa
bacon|Beicon|300|15|0.5|26.5|0|20|loncha
hake|Merluza|78|16.5|0|1.3|0|180|lomo
cod|Bacalao fresco|80|18|0|0.7|0|180|lomo
salmon|Salmón|202|20|0|13.5|0|150|lomo
smoked_salmon|Salmón ahumado|175|22.5|0.5|9.2|0|20|loncha
tuna_fresh|Atún fresco|130|23.5|0|4|0|150|rodaja
tuna_canned|Atún al natural en lata|105|24.5|0|0.8|0|56|lata escurrida
tuna_oil|Atún en aceite escurrido|190|26.5|0|9.3|0|52|lata escurrida
sardines|Sardinas en lata|205|24|0|12|0|85|lata escurrida
mackerel|Caballa en lata|195|23|0|11.4|0|85|lata escurrida
sea_bream|Dorada|100|19.5|0|2.4|0|180|ración
sea_bass|Lubina|97|19|0|2.4|0|180|ración
prawns|Gambas peladas|85|19.5|0.3|0.7|0|120|ración
squid|Calamar|85|16|2|1.4|0|150|ración
mussels|Mejillones|86|12|3.7|2.4|0|100|ración sin concha
egg|Huevo|143|12.6|0.7|9.9|0|60|huevo L
egg_white|Clara de huevo|50|11|0.7|0.2|0|33|clara
tofu|Tofu firme|130|14|2|7.8|1|125|medio bloque
seitan|Seitán|125|24|4|1.4|0.6|100|ración
textured_soy|Soja texturizada|340|50|19|3|16|40|ración en seco
tempeh|Tempeh|190|19|8|10.5|4|100|ración
milk_whole|Leche entera|64|3.2|4.7|3.6|0|250|vaso
milk_semi|Leche semidesnatada|46|3.3|4.8|1.6|0|250|vaso
milk_skim|Leche desnatada|35|3.4|4.9|0.3|0|250|vaso
milk_lactose_free|Leche sin lactosa semidesnatada|46|3.3|4.8|1.55|0|250|vaso
soy_drink|Bebida de soja|42|3.3|2.5|1.8|0.5|250|vaso
oat_drink|Bebida de avena|45|0.9|7|1.3|0.8|250|vaso
almond_drink|Bebida de almendras sin azúcar|15|0.5|0.3|1.2|0.3|250|vaso
yogurt_plain|Yogur natural|61|3.6|4.7|3.1|0|125|unidad
yogurt_skim|Yogur desnatado|42|4.5|5.5|0.2|0|125|unidad
yogurt_greek|Yogur griego|120|4.8|4.5|9.2|0|125|unidad
yogurt_protein|Yogur alto en proteínas|60|10|4|0.3|0|160|unidad
skyr|Skyr|62|11|3.8|0.2|0|150|unidad
fresh_cheese_whipped|Queso fresco batido desnatado|46|8|3.4|0.1|0|250|bol
fresh_cheese|Queso fresco de Burgos|175|12|3.5|12.6|0|75|tarrina
cottage_cheese|Requesón|97|11|3.5|4.3|0|100|ración
mozzarella|Mozzarella fresca|245|18|1.5|18.5|0|125|bola
cheese_semi|Queso semicurado|385|24|1|32|0|30|cuña
cheese_cured|Queso curado|430|27|0.5|36|0|30|cuña
cheese_slices|Queso en lonchas light|230|28|2|12|0|20|loncha
feta|Queso feta|265|14.5|3|21.5|0|40|ración
parmesan|Parmesano|400|35|1|28.5|0|10|cucharada rallado
kefir|Kéfir|60|3.4|4.5|3.2|0|200|vaso
whey|Proteína de suero en polvo|390|78|8|5.5|0|30|cazo
casein|Caseína en polvo|370|80|6|2.5|0|30|cazo
vegan_protein|Proteína vegetal en polvo|385|75|6|6|4|30|cazo
rice|Arroz blanco en seco|355|7|78.5|0.8|1.2|80|ración en seco
rice_brown|Arroz integral en seco|355|7.7|73|2.7|3.4|80|ración en seco
rice_cooked|Arroz blanco cocido|129|2.7|28|0.3|0.4|200|plato
rice_cup|Vasito de arroz cocido|160|3.5|31|2.2|0.8|125|vasito
pasta|Pasta en seco|358|12.5|71|1.6|3.2|80|ración en seco
pasta_whole|Pasta integral en seco|348|13.5|62|2.5|8|80|ración en seco
pasta_cooked|Pasta cocida|155|5.6|30|0.9|1.8|200|plato
couscous|Cuscús en seco|360|12.5|71|1|5|70|ración en seco
quinoa|Quinoa en seco|368|14|57|6|7|70|ración en seco
oats|Copos de avena|375|13.5|59|7|10|50|ración
cornflakes|Copos de maíz|375|7.5|84|0.8|3|30|ración
muesli|Muesli sin azúcar|365|10.5|61|6.5|8.5|50|ración
bread_white|Pan blanco|265|8.8|53|1.3|3|50|dos rebanadas
bread_whole|Pan integral|245|9.5|43|2.6|7|50|dos rebanadas
bread_sliced|Pan de molde integral|250|10|42|3.6|6.5|30|rebanada
baguette|Barra de pan|270|9|55|1.2|2.8|60|cuarto de barra
wheat_tortilla|Tortilla de trigo|310|8.3|51|7.5|3|62|unidad
corn_tortilla|Tortilla de maíz|220|5.7|44|2.8|5|30|unidad
rice_cakes|Tortitas de arroz|385|8|81|2.8|3|8|unidad
rusks|Biscotes integrales|385|13|67|6|8|10|unidad
potato|Patata|77|2|16.5|0.1|2.2|200|mediana
sweet_potato|Boniato|86|1.6|17.5|0.1|3|200|mediano
gnocchi|Ñoquis de patata|165|4|34|0.8|2|200|ración
lentils|Lentejas en seco|330|24|49|1.4|15|70|ración en seco
lentils_cooked|Lentejas cocidas|95|7.5|12.5|0.5|5|200|medio bote
chickpeas_cooked|Garbanzos cocidos|130|7.5|16|2.5|6|200|medio bote
beans_white|Alubias blancas cocidas|100|7|13.5|0.6|6|200|medio bote
beans_red|Alubias rojas cocidas|105|7.5|14|0.6|6.5|200|medio bote
hummus|Hummus|270|7|11|21|5.5|40|dos cucharadas
peas|Guisantes|78|5.5|10|0.6|5.2|100|ración
edamame|Edamame|125|11.5|6|5.5|5|100|ración
corn|Maíz dulce|90|3|16|1.3|2.3|70|lata pequeña
banana|Plátano|94|1.2|20.5|0.3|2.3|120|unidad
apple|Manzana|53|0.3|11.8|0.2|2.2|180|unidad
orange|Naranja|45|0.9|9|0.2|2.2|200|unidad
mandarin|Mandarina|47|0.8|9.7|0.3|1.8|80|unidad
pear|Pera|53|0.4|11.5|0.1|3|170|unidad
kiwi|Kiwi|56|1.1|10.6|0.5|2.6|80|unidad
strawberry|Fresas|33|0.7|5.7|0.3|2|150|bol
blueberry|Arándanos|52|0.7|10.5|0.3|2.4|80|puñado
red_berries|Frutos rojos congelados|43|1|7.5|0.4|3.5|100|ración
grapes|Uvas|67|0.7|15.5|0.2|0.9|120|racimo
melon|Melón|31|0.8|6.5|0.1|0.8|250|rodaja
watermelon|Sandía|29|0.6|6.2|0.2|0.4|300|rodaja
peach|Melocotón|41|0.9|8.3|0.2|1.6|160|unidad
pineapple|Piña|49|0.5|10.8|0.1|1.4|120|dos rodajas
mango|Mango|61|0.8|13.4|0.4|1.6|150|medio
dates|Dátiles|285|2.5|65|0.4|8|10|unidad
raisins|Pasas|300|3|69|0.5|4.5|25|puñado
avocado|Aguacate|160|2|1.8|14.7|6.5|75|medio
tomato|Tomate|20|0.9|2.9|0.2|1.2|150|unidad
tomato_crushed|Tomate triturado|24|1.2|3.8|0.2|1.2|100|ración
tomato_sauce|Tomate frito|78|1.4|9|3.8|1.4|50|dos cucharadas
lettuce|Lechuga|15|1.3|1.4|0.2|1.3|80|ración
spinach|Espinacas|24|2.8|1.2|0.4|2.3|100|ración
broccoli|Brócoli|34|2.9|3|0.4|2.8|200|ración
green_beans|Judías verdes|32|1.9|4|0.2|2.9|200|ración
zucchini|Calabacín|18|1.3|2.1|0.3|1.1|200|medio
eggplant|Berenjena|25|1|3|0.2|3|200|media
pepper|Pimiento|27|1|4.2|0.3|1.9|120|unidad
piquillo|Pimientos del piquillo|32|1|5.5|0.3|1.5|60|tres unidades
onion|Cebolla|36|1.1|6.9|0.1|1.7|100|mediana
carrot|Zanahoria|39|0.9|7|0.2|2.8|80|unidad
mushrooms|Champiñones|25|3|2|0.3|1.3|150|ración
cucumber|Pepino|14|0.7|1.9|0.1|0.7|150|medio
cauliflower|Coliflor|27|1.9|3|0.3|2.1|200|ración
asparagus|Espárragos|22|2.2|1.9|0.2|2|100|ración
pumpkin|Calabaza|26|1|4.8|0.1|1.2|200|ración
vegetable_mix|Verduras salteadas congeladas|45|2.2|6|0.6|2.8|200|ración
gazpacho|Gazpacho|45|0.8|3.5|2.8|1|250|vaso
olive_oil|Aceite de oliva|899|0|0|99.9|0|10|cucharada
butter|Mantequilla|740|0.7|0.6|81.5|0|10|nuez
mayonnaise|Mayonesa|700|1|1.5|76.5|0|15|cucharada
almonds|Almendras|600|21|7|51.5|12|25|puñado
walnuts|Nueces|665|15|5|63|6.5|25|puñado
peanuts|Cacahuetes|590|26|9|48|8.5|25|puñado
cashews|Anacardos|570|18|25|44|4|25|puñado
pistachios|Pistachos|580|20.5|16|46|10|25|puñado
peanut_butter|Crema de cacahuete|610|26|12|50|7|15|cucharada
chia|Semillas de chía|440|17|3|31|34|10|cucharada
flax|Semillas de lino|500|18.5|2|41|27|10|cucharada
olives|Aceitunas|150|1.1|0.8|15|2.8|30|diez unidades
dark_chocolate|Chocolate negro 85 %|600|9.5|22|49|12|10|onza
cocoa|Cacao puro desgrasado|330|22|14|15|28|8|cucharada
honey|Miel|320|0.4|80|0|0|10|cucharadita
sugar|Azúcar|400|0|100|0|0|5|cucharadita
jam|Mermelada|245|0.5|60|0.1|1|20|cucharada
cookies|Galletas María|440|7|75|12.5|2.5|6|unidad
croissant|Cruasán|410|8|45|21.5|2.5|60|unidad
churros|Churros|360|5|42|19|2|30|unidad
spanish_omelette|Tortilla de patatas|190|6|12.5|12.5|1.5|150|pincho
croquettes|Croquetas|220|6.5|22|11.5|1.2|30|unidad
pizza|Pizza|250|11|30|9.3|2.2|125|un tercio
french_fries|Patatas fritas|290|3.5|35|14.5|3.5|120|ración
chips|Patatas fritas de bolsa|535|6|50|34|4.5|30|bolsa pequeña
paella|Paella mixta|155|8|19|5|1|300|plato
beer|Cerveza|43|0.5|3.6|0|0|330|tercio
wine|Vino tinto|85|0.1|2.6|0|0|125|copa
cola|Refresco de cola|42|0|10.6|0|0|330|lata
orange_juice|Zumo de naranja|44|0.7|9.7|0.1|0.3|200|vaso
coffee_milk|Café con leche|33|1.8|2.8|1.6|0|200|taza
protein_bar|Barrita de proteínas|360|33|34|11|7|50|unidad
"""

    val foods: List<Food> = TABLE.trim().lines().map { line ->
        val field = line.split('|')
        fun number(index: Int) = field[index].toDouble()
        Food(field[0], field[1], Nutrients(number(2), number(3), number(4), number(5), number(6)), number(7), field[8])
    }

    val byId: Map<String, Food> = foods.associateBy { it.id }
}
