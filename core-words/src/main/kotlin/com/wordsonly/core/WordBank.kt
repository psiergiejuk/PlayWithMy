package com.wordsonly.core

object WordBank {

    private val polishWords: Map<WordCategory, List<String>> = mapOf(
        WordCategory.ANIMALS to listOf(
            "KOT", "PIES", "LIS", "WILK", "SOWA", "ŻABA", "JEŻ", "BÓBR",
            "ORZEŁ", "TIGER", "TYGRYS", "SŁOŃ", "ŻYRAFA", "ZEBRA", "KOALA", "PANDA",
            "DELFIN", "WIELORYB", "PINGWIN", "BOCIAN", "JASKÓŁKA", "WIEWIÓRKA",
            "NIEDŹWIEDŹ", "KANGUR", "CHOMIK", "KRÓLIK", "PAPUGA", "REKIN",
            "KROKODYL", "PANTERA", "LAMPART", "ŁABĘDŹ"
        ).filter { it != "TIGER" },
        WordCategory.FOOD to listOf(
            "SER", "SOS", "RYŻ", "MIÓD", "CHLEB", "MASŁO", "ZUPA", "KAWA",
            "JABŁKO", "GRUSZKA", "ŚLIWKA", "BANAN", "CYTRYNA", "MALINA", "WIŚNIA",
            "TRUSKAWKA", "POMIDOR", "OGÓREK", "MARCHEW", "CEBULA", "CZOSNEK",
            "PIEROGI", "BIGOS", "MAKARON", "SAŁATKA", "KOTLET", "KANAPKA",
            "SERNIK", "SZARLOTKA", "CZEKOLADA", "LODY", "PĄCZEK"
        ),
        WordCategory.NATURE to listOf(
            "LAS", "ŁĄKA", "RZEKA", "GÓRA", "MORZE", "WIATR", "DESZCZ", "ŚNIEG",
            "CHMURA", "SŁOŃCE", "KSIĘŻYC", "GWIAZDA", "BURZA", "TĘCZA", "MGŁA",
            "JEZIORO", "POTOK", "WODOSPAD", "DOLINA", "POLANA", "PUSTYNIA",
            "DRZEWO", "BRZOZA", "DĄB", "SOSNA", "KWIAT", "RÓŻA", "TULIPAN",
            "PAPROĆ", "KAMIEŃ", "SKAŁA", "WULKAN"
        ),
        WordCategory.GEOGRAPHY to listOf(
            "KRAJ", "MAPA", "PORT", "MOST", "WYSPA", "ZATOKA", "KANAŁ", "STOLICA",
            "POLSKA", "NIEMCY", "FRANCJA", "WŁOCHY", "HISZPANIA", "GRECJA",
            "NORWEGIA", "SZWECJA", "JAPONIA", "KANADA", "BRAZYLIA", "EGIPT",
            "WARSZAWA", "KRAKÓW", "GDAŃSK", "POZNAŃ", "WROCŁAW", "TATRY",
            "BAŁTYK", "WISŁA", "ODRA", "AFRYKA", "EUROPA", "AZJA"
        ),
        WordCategory.SCIENCE to listOf(
            "ATOM", "GEN", "JON", "LASER", "RADAR", "ROBOT", "SILNIK", "MAGNES",
            "CHEMIA", "FIZYKA", "BIOLOGIA", "ALGEBRA", "LOGIKA", "KOSMOS",
            "PLANETA", "GALAKTYKA", "ORBITA", "SATELITA", "RAKIETA", "TELESKOP",
            "MIKROSKOP", "KOMPUTER", "PROGRAM", "ALGORYTM", "PROCESOR", "SERWER",
            "BATERIA", "ENERGIA", "GRAWITACJA", "ELEKTRON", "PROTON", "NEUTRON"
        ),
        WordCategory.SPORTS to listOf(
            "BIEG", "GOL", "MAT", "SKOK", "RZUT", "TENIS", "BOKS", "JUDO",
            "HOKEJ", "RUGBY", "GOLF", "SZACHY", "BRYDŻ", "PIŁKA", "SIATKÓWKA",
            "KOSZYKÓWKA", "PŁYWANIE", "KOLARSTWO", "NARCIARSTWO", "ŁYŻWIARSTWO",
            "WIOŚLARSTWO", "KAJAKARSTWO", "SZERMIERKA", "ŁUCZNICTWO", "MARATON",
            "SPRINT", "STADION", "BOISKO", "MEDAL", "PUCHAR", "TRENER", "BRAMKARZ"
        ),
        WordCategory.HOME to listOf(
            "DOM", "STÓŁ", "ŁÓŻKO", "OKNO", "DRZWI", "DACH", "KLUCZ", "LAMPA",
            "FOTEL", "KANAPA", "KRZESŁO", "SZAFA", "KOMODA", "PÓŁKA", "DYWAN",
            "ZASŁONA", "PODUSZKA", "KOŁDRA", "LUSTRO", "ZEGAR", "KUCHNIA",
            "ŁAZIENKA", "SALON", "SYPIALNIA", "BALKON", "OGRÓD", "GARAŻ",
            "LODÓWKA", "PIEKARNIK", "PRALKA", "ODKURZACZ", "CZAJNIK"
        )
    )

    private val englishWords: Map<WordCategory, List<String>> = mapOf(
        WordCategory.ANIMALS to listOf(
            "CAT", "DOG", "FOX", "OWL", "WOLF", "BEAR", "DEER", "FROG",
            "LION", "TIGER", "ZEBRA", "KOALA", "PANDA", "EAGLE", "SHARK", "WHALE",
            "DOLPHIN", "PENGUIN", "GIRAFFE", "ELEPHANT", "KANGAROO", "SQUIRREL",
            "RABBIT", "PARROT", "FALCON", "TURTLE", "MONKEY", "DONKEY",
            "CHEETAH", "LEOPARD", "PANTHER", "CROCODILE"
        ),
        WordCategory.FOOD to listOf(
            "PIE", "JAM", "TEA", "SOUP", "RICE", "CAKE", "BREAD", "PASTA",
            "PIZZA", "SALAD", "APPLE", "PEACH", "MANGO", "LEMON", "GRAPE", "BERRY",
            "BANANA", "ORANGE", "CHERRY", "TOMATO", "CARROT", "ONION", "GARLIC",
            "POTATO", "CHEESE", "BUTTER", "HONEY", "COOKIE", "MUFFIN", "WAFFLE",
            "PANCAKE", "SANDWICH"
        ),
        WordCategory.NATURE to listOf(
            "SUN", "SKY", "SEA", "FOG", "WIND", "RAIN", "SNOW", "TREE",
            "LEAF", "ROSE", "LAKE", "RIVER", "CLOUD", "STORM", "STONE", "BEACH",
            "FOREST", "MEADOW", "VALLEY", "ISLAND", "DESERT", "CANYON", "GLACIER",
            "VOLCANO", "RAINBOW", "THUNDER", "SUNRISE", "BLOSSOM", "MOUNTAIN",
            "WATERFALL", "HORIZON", "WILDLIFE"
        ),
        WordCategory.GEOGRAPHY to listOf(
            "MAP", "BAY", "PORT", "CITY", "TOWN", "ROAD", "NORTH", "SOUTH",
            "COAST", "DELTA", "RIDGE", "PLAIN", "POLAND", "FRANCE", "SPAIN",
            "ITALY", "GREECE", "NORWAY", "SWEDEN", "CANADA", "BRAZIL", "EGYPT",
            "JAPAN", "INDIA", "LONDON", "WARSAW", "PARIS", "BERLIN", "MADRID",
            "EUROPE", "AFRICA", "PACIFIC"
        ),
        WordCategory.SCIENCE to listOf(
            "ION", "RAY", "LAB", "ATOM", "CELL", "GENE", "DATA", "CODE",
            "LASER", "RADAR", "ROBOT", "ORBIT", "MAGNET", "ENERGY", "PHOTON",
            "PROTON", "NEUTRON", "ELECTRON", "PHYSICS", "BIOLOGY", "ALGEBRA",
            "GRAVITY", "QUANTUM", "CRYSTAL", "COMPASS", "BATTERY", "CIRCUIT",
            "ROCKET", "PLANET", "GALAXY", "TELESCOPE", "ALGORITHM"
        ),
        WordCategory.SPORTS to listOf(
            "RUN", "SKI", "GOLF", "JUDO", "RACE", "SWIM", "GOAL", "TEAM",
            "TENNIS", "SOCCER", "HOCKEY", "BOXING", "ROWING", "DIVING", "CYCLING",
            "SKATING", "ARCHERY", "FENCING", "SURFING", "SAILING", "CRICKET",
            "BOWLING", "RUNNING", "SPRINT", "MARATHON", "STADIUM", "TROPHY",
            "MEDAL", "COACH", "REFEREE", "BASEBALL", "FOOTBALL"
        ),
        WordCategory.HOME to listOf(
            "BED", "RUG", "CUP", "DOOR", "WALL", "ROOF", "LAMP", "SOFA",
            "DESK", "CHAIR", "TABLE", "SHELF", "CLOCK", "FLOOR", "BENCH", "STOVE",
            "WINDOW", "MIRROR", "PILLOW", "CARPET", "CLOSET", "DRAWER", "KITCHEN",
            "BEDROOM", "BALCONY", "GARDEN", "GARAGE", "CURTAIN", "BLANKET",
            "TOASTER", "KETTLE", "CABINET"
        )
    )

    fun getWords(language: Language, category: WordCategory): List<String> {
        val bank = when (language) {
            Language.PL -> polishWords
            Language.EN -> englishWords
        }
        return if (category == WordCategory.RANDOM) {
            themedCategories().flatMap { bank[it].orEmpty() }.distinct()
        } else {
            bank[category].orEmpty()
        }
    }

    fun themedCategories(): List<WordCategory> =
        WordCategory.entries.filter { it != WordCategory.RANDOM }
}
