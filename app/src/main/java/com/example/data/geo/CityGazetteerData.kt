package com.example.data.geo

import kotlin.math.abs

/**
 * Primary gazetteer combining major cities with realistic administrative boundaries
 * and 700+ district towns & villages mapped to both Oblast and Raion boundaries.
 */
object CityGazetteerData {

    private fun city(
        id: String,
        nameRu: String,
        nameUk: String,
        oblastId: String,
        raionId: String,
        lat: Double,
        lon: Double,
        radiusKm: Double,
        tier: CityTier,
        aliases: List<String>,
        customPoly: List<LatLon>? = null
    ): CityBoundary {
        val center = LatLon(lat, lon)
        val polygon = customPoly ?: GeoMath.generateUrbanPerimeter(
            center = center,
            radiusKm = radiusKm,
            seedHash = abs(id.hashCode())
        )
        return CityBoundary(
            id = id,
            nameRu = nameRu,
            nameUk = nameUk,
            oblastId = oblastId,
            raionId = raionId,
            center = center,
            radiusKm = radiusKm,
            tier = tier,
            boundaryPolygon = polygon,
            aliases = aliases
        )
    }

    private fun p(lat: Double, lon: Double) = LatLon(lat, lon)

    private val majorCities: List<CityBoundary> = listOf(
        // === KYIV & KYIV OBLAST ===
        city(
            "kyiv", "Киев", "Київ", "kyiv_city", "r_kyiv_shevchenkivskyi", 50.4501, 30.5234, 18.0, CityTier.CAPITAL,
            listOf("киев", "київ", "киева", "києва", "киеву", "києву", "киевом", "києвом", "м. київ", "г. киев"),
            customPoly = listOf(
                p(50.568, 30.462), p(50.565, 30.548), p(50.556, 30.635), p(50.532, 30.715),
                p(50.488, 30.768), p(50.432, 30.772), p(50.378, 30.735), p(50.332, 30.672),
                p(50.295, 30.585), p(50.308, 30.485), p(50.345, 30.402), p(50.392, 30.322),
                p(50.448, 30.278), p(50.502, 30.295), p(50.546, 30.355), p(50.562, 30.412)
            )
        ),
        city(
            "bila_tserkva", "Белая Церковь", "Біла Церква", "kyiv_oblast", "r_kyiv_bila_tserkva", 49.7968, 30.1180, 7.5, CityTier.REGIONAL_HUB,
            listOf("белая церковь", "біла церква", "білої церкви", "белой церкви"),
            customPoly = listOf(
                p(49.845, 30.085), p(49.842, 30.165), p(49.812, 30.205), p(49.768, 30.195),
                p(49.748, 30.135), p(49.758, 30.065), p(49.795, 30.035), p(49.828, 30.052)
            )
        ),
        city(
            "boryspil", "Борисполь", "Бориспіль", "kyiv_oblast", "r_kyiv_boryspil", 50.3510, 30.9553, 6.5, CityTier.DISTRICT_TOWN,
            listOf("борисполь", "бориспіль", "борисполя"),
            customPoly = listOf(
                p(50.388, 30.925), p(50.382, 30.992), p(50.348, 31.018), p(50.312, 30.985),
                p(50.315, 30.915), p(50.348, 30.885)
            )
        ),
        city(
            "brovary", "Бровары", "Бровари", "kyiv_oblast", "r_kyiv_brovary", 50.5110, 30.7900, 6.5, CityTier.DISTRICT_TOWN,
            listOf("бровары", "бровари", "броварів"),
            customPoly = listOf(
                p(50.552, 30.768), p(50.548, 30.842), p(50.508, 30.865), p(50.472, 30.822),
                p(50.478, 30.745), p(50.518, 30.735)
            )
        ),
        city(
            "irpin", "Ирпень", "Ірпінь", "kyiv_oblast", "r_kyiv_bucha", 50.5218, 30.2506, 5.5, CityTier.DISTRICT_TOWN,
            listOf("ирпень", "ірпінь", "буча", "ворзель"),
            customPoly = listOf(
                p(50.562, 30.205), p(50.555, 30.285), p(50.512, 30.295), p(50.482, 30.252),
                p(50.495, 30.185), p(50.535, 30.175)
            )
        ),
        city("vasylkiv", "Васильков", "Васильків", "kyiv_oblast", "r_kyiv_obukhiv", 50.1773, 30.3210, 5.5, CityTier.DISTRICT_TOWN, listOf("васильков", "васильків", "василькова")),
        city("vyshhorod", "Вышгород", "Вишгород", "kyiv_oblast", "r_kyiv_vyshhorod", 50.5833, 30.4833, 5.0, CityTier.DISTRICT_TOWN, listOf("вышгород", "вишгород", "кгэс")),
        city("fastiv", "Фастов", "Фастів", "kyiv_oblast", "r_kyiv_fastiv", 50.0747, 29.9181, 5.5, CityTier.DISTRICT_TOWN, listOf("фастов", "фастів", "фастова")),
        city("obukhiv", "Обухов", "Обухів", "kyiv_oblast", "r_kyiv_obukhiv", 50.1097, 30.6258, 5.0, CityTier.DISTRICT_TOWN, listOf("обухов", "обухів", "триполье", "украинка")),
        city("pereiaslav", "Переяслав", "Переяслав", "kyiv_oblast", "r_kyiv_boryspil", 50.0650, 31.4450, 5.0, CityTier.DISTRICT_TOWN, listOf("переяслав")),
        city("yahotyn", "Яготин", "Яготин", "kyiv_oblast", "r_kyiv_boryspil", 50.2564, 31.7819, 4.5, CityTier.DISTRICT_TOWN, listOf("яготин")),
        city("slavutych", "Славутич", "Славутич", "kyiv_oblast", "r_kyiv_vyshhorod", 51.5222, 30.7181, 4.5, CityTier.DISTRICT_TOWN, listOf("славутич", "чернобыль", "чорнобиль")),

        // === KHARKIV OBLAST ===
        city(
            "kharkiv", "Харьков", "Харків", "kharkiv", "r_kha_kharkiv", 49.9935, 36.2304, 15.0, CityTier.METROPOLIS,
            listOf("харьков", "харків", "харькова", "харкова", "харькову", "салтовка", "алексеевка", "холодная гора", "хтз"),
            customPoly = listOf(
                p(50.095, 36.235), p(50.088, 36.325), p(50.055, 36.395), p(49.995, 36.430),
                p(49.935, 36.415), p(49.895, 36.335), p(49.890, 36.225), p(49.915, 36.135),
                p(49.965, 36.085), p(50.035, 36.095), p(50.082, 36.155)
            )
        ),
        city("chuhuiv", "Чугуев", "Чугуїв", "kharkiv", "r_kha_chuhuiv", 49.8358, 36.6869, 5.5, CityTier.DISTRICT_TOWN, listOf("чугуев", "чугуїв", "чугуева")),
        city("izium", "Изюм", "Ізюм", "kharkiv", "r_kha_izium", 49.2128, 37.2569, 6.0, CityTier.DISTRICT_TOWN, listOf("изюм", "ізюм", "изюма")),
        city("kupiansk", "Купянск", "Куп'янськ", "kharkiv", "r_kha_kupiansk", 49.7069, 37.6164, 5.5, CityTier.DISTRICT_TOWN, listOf("купянск", "куп'янськ", "купянськ")),
        city("lozova", "Лозовая", "Лозова", "kharkiv", "r_kha_lozova", 48.8886, 36.3161, 6.0, CityTier.DISTRICT_TOWN, listOf("лозовая", "лозова", "лозової")),
        city("balakliia", "Балаклея", "Балаклія", "kharkiv", "r_kha_izium", 49.4647, 36.8672, 5.0, CityTier.DISTRICT_TOWN, listOf("балаклея", "балаклія")),
        city("bohodukhiv", "Богодухов", "Богодухів", "kharkiv", "r_kha_bohodukhiv", 50.1614, 35.5247, 5.0, CityTier.DISTRICT_TOWN, listOf("богодухов", "богодухів")),
        city("zmiiv", "Змиёв", "Зміїв", "kharkiv", "r_kha_chuhuiv", 49.6875, 36.3561, 4.5, CityTier.DISTRICT_TOWN, listOf("змиев", "зміїв", "змиёв")),
        city("vovchansk", "Волчанск", "Вовчанськ", "kharkiv", "r_kha_chuhuiv", 50.2881, 36.9464, 5.0, CityTier.DISTRICT_TOWN, listOf("волчанск", "вовчанськ")),
        city("liubotyn", "Люботин", "Люботин", "kharkiv", "r_kha_kharkiv", 49.9481, 35.9297, 4.5, CityTier.DISTRICT_TOWN, listOf("люботин")),

        // === DNIPROPETROVSK OBLAST ===
        city(
            "dnipro", "Днепр", "Дніпро", "dnipro", "r_dni_dnipro", 48.4647, 35.0462, 14.5, CityTier.METROPOLIS,
            listOf("днепр", "дніпро", "днепра", "дніпра", "днепру", "дніпру", "днепропетровск", "дніпропетровськ"),
            customPoly = listOf(
                p(48.572, 35.035), p(48.560, 35.155), p(48.515, 35.228), p(48.445, 35.242),
                p(48.382, 35.165), p(48.365, 35.055), p(48.388, 34.935), p(48.442, 34.855),
                p(48.508, 34.872), p(48.555, 34.945)
            )
        ),
        city(
            "kryvyi_rih", "Кривой Рог", "Кривий Ріг", "dnipro", "r_dni_kryvyi_rih", 47.9105, 33.3918, 13.0, CityTier.METROPOLIS,
            listOf("кривой рог", "кривий ріг", "кривого рога", "кривого рогу", "кривбасс"),
            customPoly = listOf(
                p(48.115, 33.505), p(48.075, 33.565), p(47.985, 33.525), p(47.895, 33.465),
                p(47.805, 33.405), p(47.765, 33.325), p(47.815, 33.275), p(47.915, 33.295),
                p(48.015, 33.345), p(48.095, 33.425)
            )
        ),
        city(
            "kamianske", "Каменское", "Кам'янське", "dnipro", "r_dni_kamianske", 48.5167, 34.6167, 7.5, CityTier.REGIONAL_HUB,
            listOf("каменское", "кам'янське", "днепродзержинск"),
            customPoly = listOf(
                p(48.568, 34.595), p(48.562, 34.685), p(48.505, 34.715), p(48.462, 34.645),
                p(48.472, 34.545), p(48.525, 34.525)
            )
        ),
        city("pavlohrad", "Павлоград", "Павлоград", "dnipro", "r_dni_pavlohrad", 48.5342, 35.8708, 7.0, CityTier.REGIONAL_HUB, listOf("павлоград", "павлограда")),
        city("nikopol", "Никополь", "Нікополь", "dnipro", "r_dni_nikopol", 47.5714, 34.3964, 6.5, CityTier.REGIONAL_HUB, listOf("никополь", "нікополь")),
        city("novomoskovsk", "Самар (Новомосковск)", "Самар", "dnipro", "r_dni_samar", 48.6378, 35.2286, 5.5, CityTier.DISTRICT_TOWN, listOf("новомосковск", "новомосковськ", "самар")),
        city("synelnykove", "Синельниково", "Синельникове", "dnipro", "r_dni_synelnykove", 48.3181, 35.5122, 5.0, CityTier.DISTRICT_TOWN, listOf("синельниково", "синельникове")),
        city("zhovti_vody", "Жёлтые Воды", "Жовті Води", "dnipro", "r_dni_kamianske", 48.3478, 33.5050, 5.0, CityTier.DISTRICT_TOWN, listOf("желтые воды", "жовті води")),

        // === ODESA OBLAST ===
        city(
            "odesa", "Одесса", "Одеса", "odesa", "r_ode_odesa", 46.4825, 30.7233, 13.5, CityTier.METROPOLIS,
            listOf("одесса", "одеса", "одессы", "одеси", "одессе", "одесі", "таирово", "поскот", "фонтан", "аркадия"),
            customPoly = listOf(
                p(46.605, 30.795), p(46.565, 30.835), p(46.505, 30.775), p(46.445, 30.768),
                p(46.375, 30.755), p(46.358, 30.695), p(46.395, 30.635), p(46.465, 30.615),
                p(46.535, 30.648), p(46.585, 30.715)
            )
        ),
        city("chornomorsk", "Черноморск", "Чорноморськ", "odesa", "r_ode_odesa", 46.3017, 30.6569, 5.5, CityTier.DISTRICT_TOWN, listOf("черноморск", "чорноморськ", "ильичевск")),
        city("izmail", "Измаил", "Ізмаїл", "odesa", "r_ode_izmail", 45.3517, 28.8364, 6.5, CityTier.REGIONAL_HUB, listOf("измаил", "ізмаїл", "дунай")),
        city("yuzhne", "Пивденное (Южное)", "Південне", "odesa", "r_ode_odesa", 46.6231, 31.1011, 5.0, CityTier.DISTRICT_TOWN, listOf("южное", "південне", "южный")),
        city("bilhorod", "Белгород-Днестровский", "Білгород-Дністровський", "odesa", "r_ode_bilhorod", 46.1972, 30.3489, 5.5, CityTier.DISTRICT_TOWN, listOf("белгород-днестровский", "білгород-дністровський")),
        city("podilsk", "Подольск", "Подільськ", "odesa", "r_ode_podilsk", 47.7419, 29.5350, 5.0, CityTier.DISTRICT_TOWN, listOf("подольск", "подільськ")),
        city("rozdelna", "Раздельная", "Роздільна", "odesa", "r_ode_rozdelna", 46.8475, 30.0750, 4.5, CityTier.DISTRICT_TOWN, listOf("раздельная", "роздільна")),
        city("tatarbunary", "Татарбунары", "Татарбунари", "odesa", "r_ode_bilhorod", 45.8453, 29.6156, 4.5, CityTier.DISTRICT_TOWN, listOf("татарбунары", "татарбунари")),

        // === ZAPORIZHZHIA OBLAST ===
        city(
            "zaporizhzhia", "Запорожье", "Запоріжжя", "zaporizhzhia", "r_zap_zaporizhzhia", 47.8388, 35.1396, 13.0, CityTier.METROPOLIS,
            listOf("запорожье", "запоріжжя", "запорожья", "хортица", "шевки", "космос"),
            customPoly = listOf(
                p(47.935, 35.105), p(47.915, 35.225), p(47.855, 35.285), p(47.775, 35.255),
                p(47.735, 35.175), p(47.755, 35.065), p(47.815, 34.995), p(47.885, 35.025)
            )
        ),
        city("melitopol", "Мелитополь", "Мелітополь", "zaporizhzhia", "r_zap_melitopol", 46.8489, 35.3653, 7.0, CityTier.REGIONAL_HUB, listOf("мелитополь", "мелітополь")),
        city("berdiansk", "Бердянск", "Бердянськ", "zaporizhzhia", "r_zap_berdiansk", 46.7556, 36.7989, 6.5, CityTier.REGIONAL_HUB, listOf("бердянск", "бердянськ")),
        city("enerhodar", "Энергодар", "Енергодар", "zaporizhzhia", "r_zap_vasylivka", 47.4989, 34.6558, 5.0, CityTier.DISTRICT_TOWN, listOf("энергодар", "енергодар", "заэс")),
        city("tokmak", "Токмак", "Токмак", "zaporizhzhia", "r_zap_polohy", 47.2536, 35.7058, 5.0, CityTier.DISTRICT_TOWN, listOf("токмак")),

        // === LVIV & WESTERN ===
        city(
            "lviv", "Львов", "Львів", "lviv", "r_lviv_lviv", 49.8397, 24.0297, 12.0, CityTier.METROPOLIS,
            listOf("львов", "львів", "львова", "сихов", "левандовка"),
            customPoly = listOf(
                p(49.918, 24.015), p(49.905, 24.115), p(49.845, 24.155), p(49.775, 24.115),
                p(49.758, 24.025), p(49.785, 23.925), p(49.848, 23.905), p(49.895, 23.945)
            )
        ),
        city("stryi", "Стрый", "Стрий", "lviv", "r_lviv_stryi", 49.2622, 23.8511, 5.5, CityTier.DISTRICT_TOWN, listOf("стрий", "стрый")),
        city("drohobych", "Дрогобыч", "Дрогобич", "lviv", "r_lviv_drohobych", 49.3500, 23.5000, 5.5, CityTier.DISTRICT_TOWN, listOf("дрогобыч", "дрогобич")),
        city("chervonohrad", "Шептицкий (Червоноград)", "Шептицький", "lviv", "r_lviv_sheptytskyi", 50.3867, 24.2289, 5.0, CityTier.DISTRICT_TOWN, listOf("червоноград", "шептицкий", "шептицький")),
        city("sambir", "Самбор", "Самбір", "lviv", "r_lviv_sambir", 49.5172, 23.1975, 4.5, CityTier.DISTRICT_TOWN, listOf("самбор", "самбір")),
        city("brody", "Броды", "Броди", "lviv", "r_lviv_zolochiv", 50.0833, 25.1500, 4.5, CityTier.DISTRICT_TOWN, listOf("броды", "броди")),

        city(
            "lutsk", "Луцк", "Луцьк", "volyn", "r_volyn_lutsk", 50.7472, 25.3254, 8.0, CityTier.REGIONAL_HUB,
            listOf("луцк", "луцьк", "луцка"),
            customPoly = listOf(
                p(50.798, 25.315), p(50.785, 25.388), p(50.735, 25.405), p(50.695, 25.355),
                p(50.705, 25.275), p(50.755, 25.265)
            )
        ),
        city("kovel", "Ковель", "Ковель", "volyn", "r_volyn_kovel", 51.2158, 24.7089, 5.5, CityTier.DISTRICT_TOWN, listOf("ковель")),
        city(
            "rivne", "Ровно", "Рівне", "rivne", "r_rivne_rivne", 50.6199, 26.2516, 8.0, CityTier.REGIONAL_HUB,
            listOf("ровно", "рівне", "ровного"),
            customPoly = listOf(
                p(50.668, 26.235), p(50.655, 26.318), p(50.605, 26.332), p(50.568, 26.275),
                p(50.582, 26.188), p(50.632, 26.178)
            )
        ),
        city("dubno", "Дубно", "Дубно", "rivne", "r_rivne_dubno", 50.4167, 25.7333, 5.0, CityTier.DISTRICT_TOWN, listOf("дубно")),

        city(
            "uzhhorod", "Ужгород", "Ужгород", "zakarpattia", "r_zak_uzhhorod", 48.6208, 22.2879, 7.0, CityTier.REGIONAL_HUB,
            listOf("ужгород"),
            customPoly = listOf(
                p(48.658, 22.275), p(48.645, 22.342), p(48.598, 22.338), p(48.582, 22.265),
                p(48.608, 22.228), p(48.642, 22.238)
            )
        ),
        city("mukachevo", "Мукачево", "Мукачево", "zakarpattia", "r_zak_mukachevo", 48.4414, 22.7178, 5.5, CityTier.DISTRICT_TOWN, listOf("мукачево")),

        city(
            "ivano_frankivsk", "Ивано-Франковск", "Івано-Франківськ", "ivano_frankivsk", "r_ifr_ivano", 48.9226, 24.7111, 8.0, CityTier.REGIONAL_HUB,
            listOf("ивано-франковск", "івано-франківськ", "франковск", "франківськ"),
            customPoly = listOf(
                p(48.968, 24.695), p(48.952, 24.768), p(48.898, 24.775), p(48.875, 24.715),
                p(48.895, 24.652), p(48.942, 24.648)
            )
        ),
        city("kalush", "Калуш", "Калуш", "ivano_frankivsk", "r_ifr_kalush", 49.0442, 24.3597, 5.0, CityTier.DISTRICT_TOWN, listOf("калуш")),
        city("kolomyia", "Коломыя", "Коломия", "ivano_frankivsk", "r_ifr_kolomyia", 48.5306, 25.0403, 5.0, CityTier.DISTRICT_TOWN, listOf("коломыя", "коломия")),

        city(
            "ternopil", "Тернополь", "Тернопіль", "ternopil", "r_ter_ternopil", 49.5535, 25.5948, 8.0, CityTier.REGIONAL_HUB,
            listOf("тернополь", "тернопіль", "тернополя"),
            customPoly = listOf(
                p(49.598, 25.585), p(49.585, 25.658), p(49.532, 25.668), p(49.505, 25.605),
                p(49.522, 25.535), p(49.568, 25.532)
            )
        ),
        city("chortkiv", "Чортков", "Чортків", "ternopil", "r_ter_chortkiv", 49.0175, 25.7981, 4.5, CityTier.DISTRICT_TOWN, listOf("чортков", "чортків")),

        city(
            "khmelnytskyi", "Хмельницкий", "Хмельницький", "khmelnytskyi", "r_khm_khmelnytskyi", 49.4230, 26.9871, 8.5, CityTier.REGIONAL_HUB,
            listOf("хмельницкий", "хмельницький", "хмельницкого"),
            customPoly = listOf(
                p(49.472, 26.975), p(49.458, 27.058), p(49.398, 27.068), p(49.372, 26.995),
                p(49.388, 26.915), p(49.442, 26.912)
            )
        ),
        city("starokostiantyniv", "Староконстантинов", "Старокостянтинів", "khmelnytskyi", "r_khm_khmelnytskyi", 49.7556, 27.2208, 6.0, CityTier.DISTRICT_TOWN, listOf("староконстантинов", "старокостянтинів", "старокост", "старкон")),
        city("kamianets", "Каменец-Подольский", "Кам'янець-Подільський", "khmelnytskyi", "r_khm_kamianets", 48.6833, 26.5833, 6.0, CityTier.DISTRICT_TOWN, listOf("каменец-подольский", "кам'янець-подільський")),

        city(
            "chernivtsi", "Черновцы", "Чернівці", "chernivtsi", "r_chv_chernivtsi", 48.2921, 25.9358, 8.0, CityTier.REGIONAL_HUB,
            listOf("черновцы", "чернівці", "черновцов"),
            customPoly = listOf(
                p(48.342, 25.925), p(48.328, 26.008), p(48.268, 26.012), p(48.242, 25.945),
                p(48.258, 25.868), p(48.308, 25.865)
            )
        ),

        // === CENTRAL & NORTHERN ===
        city(
            "zhytomyr", "Житомир", "Житомир", "zhytomyr", "r_zhy_zhytomyr", 50.2547, 28.6587, 9.0, CityTier.REGIONAL_HUB,
            listOf("житомир", "житомира", "озерное"),
            customPoly = listOf(
                p(50.305, 28.645), p(50.292, 28.738), p(50.232, 28.748), p(50.205, 28.665),
                p(50.218, 28.582), p(50.272, 28.578)
            )
        ),
        city("berdychiv", "Бердичев", "Бердичів", "zhytomyr", "r_zhy_berdychiv", 49.8992, 28.5989, 5.5, CityTier.DISTRICT_TOWN, listOf("бердичев", "бердичів")),
        city("korosten", "Коростень", "Коростень", "zhytomyr", "r_zhy_korosten", 50.9500, 28.6500, 5.5, CityTier.DISTRICT_TOWN, listOf("коростень")),

        city(
            "vinnytsia", "Винница", "Вінниця", "vinnytsia", "r_vin_vinnytsia", 49.2331, 28.4682, 9.5, CityTier.REGIONAL_HUB,
            listOf("винница", "вінниця", "винницы", "вінниці"),
            customPoly = listOf(
                p(49.282, 28.465), p(49.268, 28.555), p(49.205, 28.562), p(49.182, 28.475),
                p(49.198, 28.385), p(49.252, 28.382)
            )
        ),
        city("zhmerynka", "Жмеринка", "Жмеринка", "vinnytsia", "r_vin_zhmerynka", 49.0375, 28.1119, 5.0, CityTier.DISTRICT_TOWN, listOf("жмеринка")),
        city("ladyzhyn", "Ладыжин", "Ладижин", "vinnytsia", "r_vin_haisyn", 48.6833, 29.2417, 4.5, CityTier.DISTRICT_TOWN, listOf("ладыжин", "ладижин")),

        city(
            "cherkasy", "Черкассы", "Черкаси", "cherkasy", "r_chk_cherkasy", 49.4444, 32.0598, 9.0, CityTier.REGIONAL_HUB,
            listOf("черкассы", "черкаси", "черкасс"),
            customPoly = listOf(
                p(49.488, 32.015), p(49.462, 32.115), p(49.398, 32.125), p(49.375, 32.035),
                p(49.412, 31.965), p(49.462, 31.968)
            )
        ),
        city("uman", "Умань", "Умань", "cherkasy", "r_chk_uman", 48.7487, 30.2218, 6.5, CityTier.DISTRICT_TOWN, listOf("умань", "умани")),
        city("smila", "Смела", "Сміла", "cherkasy", "r_chk_cherkasy", 49.2222, 31.8722, 5.0, CityTier.DISTRICT_TOWN, listOf("смела", "сміла")),

        city(
            "kropyvnytskyi", "Кропивницкий", "Кропивницький", "kirovohrad", "r_kir_kropyvnytskyi", 48.5079, 32.2623, 8.5, CityTier.REGIONAL_HUB,
            listOf("кропивницкий", "кропивницький", "кировоград", "канатово"),
            customPoly = listOf(
                p(48.555, 32.245), p(48.542, 32.332), p(48.478, 32.338), p(48.458, 32.255),
                p(48.475, 32.185), p(48.528, 32.182)
            )
        ),
        city("oleksandriia", "Александрия", "Олександрія", "kirovohrad", "r_kir_oleksandriia", 48.6694, 33.1156, 5.5, CityTier.DISTRICT_TOWN, listOf("александрия", "олександрія")),

        city(
            "poltava", "Полтава", "Полтава", "poltava", "r_pol_poltava", 49.5883, 34.5514, 9.5, CityTier.REGIONAL_HUB,
            listOf("полтава", "полтавы", "полтаві"),
            customPoly = listOf(
                p(49.642, 34.545), p(49.622, 34.628), p(49.555, 34.632), p(49.532, 34.552),
                p(49.552, 34.475), p(49.608, 34.478)
            )
        ),
        city(
            "kremenchuk", "Кременчуг", "Кременчук", "poltava", "r_pol_kremenchuk", 49.0680, 33.4204, 8.5, CityTier.REGIONAL_HUB,
            listOf("кременчуг", "кременчук", "кременчуга"),
            customPoly = listOf(
                p(49.128, 33.415), p(49.108, 33.495), p(49.035, 33.488), p(49.012, 33.405),
                p(49.045, 33.345), p(49.098, 33.352)
            )
        ),
        city("myrhorod", "Миргород", "Миргород", "poltava", "r_pol_myrhorod", 49.9667, 33.6000, 5.5, CityTier.DISTRICT_TOWN, listOf("миргород", "миргорода")),
        city("lubny", "Лубны", "Лубни", "poltava", "r_pol_lubny", 50.0167, 33.0000, 5.0, CityTier.DISTRICT_TOWN, listOf("лубны", "лубни")),

        city(
            "chernihiv", "Чернигов", "Чернігів", "chernihiv", "r_chn_chernihiv", 51.4982, 31.2893, 9.0, CityTier.REGIONAL_HUB,
            listOf("чернигов", "чернігів", "чернигова"),
            customPoly = listOf(
                p(51.552, 31.275), p(51.538, 31.368), p(51.472, 31.372), p(51.448, 31.288),
                p(51.468, 31.205), p(51.518, 31.208)
            )
        ),
        city("nizhyn", "Нежин", "Ніжин", "chernihiv", "r_chn_nizhyn", 51.0486, 31.8861, 5.5, CityTier.DISTRICT_TOWN, listOf("нежин", "ніжин", "нежина")),
        city("pryluky", "Прилуки", "Прилуки", "chernihiv", "r_chn_pryluky", 50.5889, 32.3875, 5.5, CityTier.DISTRICT_TOWN, listOf("прилуки", "прилук")),

        city(
            "sumy", "Сумы", "Суми", "sumy", "r_sum_sumy", 50.9077, 34.7981, 8.5, CityTier.REGIONAL_HUB,
            listOf("сумы", "суми", "сумах"),
            customPoly = listOf(
                p(50.958, 34.785), p(50.942, 34.872), p(50.875, 34.878), p(50.855, 34.795),
                p(50.878, 34.722), p(50.928, 34.725)
            )
        ),
        city("konotop", "Конотоп", "Конотоп", "sumy", "r_sum_konotop", 51.2369, 33.2028, 5.5, CityTier.DISTRICT_TOWN, listOf("конотоп", "конотопа")),
        city("shostka", "Шостка", "Шостка", "sumy", "r_sum_shostka", 51.8639, 33.4750, 5.5, CityTier.DISTRICT_TOWN, listOf("шостка")),
        city("okhtyrka", "Ахтырка", "Охтирка", "sumy", "r_sum_okhtyrka", 50.3114, 34.8992, 5.0, CityTier.DISTRICT_TOWN, listOf("ахтырка", "охтирка")),

        // === SOUTHERN ===
        city(
            "mykolaiv", "Николаев", "Миколаїв", "mykolaiv", "r_myk_mykolaiv", 46.9750, 31.9946, 11.5, CityTier.METROPOLIS,
            listOf("николаев", "миколаїв", "николаева", "корабельный"),
            customPoly = listOf(
                p(47.055, 31.965), p(47.035, 32.095), p(46.945, 32.125),
                p(46.868, 32.045), p(46.895, 31.915), p(46.985, 31.885)
            )
        ),
        city("ochakiv", "Очаков", "Очаків", "mykolaiv", "r_myk_mykolaiv", 46.6186, 31.5392, 5.0, CityTier.DISTRICT_TOWN, listOf("очаков", "очаків", "кинбурн")),
        city("voznesensk", "Вознесенск", "Вознесенськ", "mykolaiv", "r_myk_voznesensk", 47.5717, 31.3350, 5.0, CityTier.DISTRICT_TOWN, listOf("вознесенск", "вознесенськ")),
        city("pervomaisk_mk", "Первомайск", "Первомайськ", "mykolaiv", "r_myk_pervomaisk", 48.0439, 30.8500, 5.5, CityTier.DISTRICT_TOWN, listOf("первомайск", "первомайськ", "южноукраинск", "південноукраїнськ")),
        city("bashtanka", "Баштанка", "Баштанка", "mykolaiv", "r_myk_bashtanka", 47.4050, 32.4383, 4.5, CityTier.DISTRICT_TOWN, listOf("баштанка")),

        city(
            "kherson", "Херсон", "Херсон", "kherson", "r_khe_kherson", 46.6354, 32.6169, 9.5, CityTier.REGIONAL_HUB,
            listOf("херсон", "херсона", "антоновка"),
            customPoly = listOf(
                p(46.695, 32.605), p(46.678, 32.695), p(46.612, 32.698), p(46.588, 32.605),
                p(46.605, 32.532), p(46.665, 32.535)
            )
        ),
        city("nova_kakhovka", "Новая Каховка", "Нова Каховка", "kherson", "r_khe_kakhovka", 46.7511, 33.3606, 6.0, CityTier.DISTRICT_TOWN, listOf("новая каховка", "нова каховка", "каховка", "берислав")),
        city("henichesk", "Геническ", "Генічеськ", "kherson", "r_khe_henichesk", 46.1769, 34.8058, 5.0, CityTier.DISTRICT_TOWN, listOf("геническ", "генічеськ")),

        // === EASTERN & CRIMEA ===
        city(
            "donetsk", "Донецк", "Донецьк", "donetsk", "r_don_donetsk", 48.0159, 37.8029, 13.0, CityTier.METROPOLIS,
            listOf("донецк", "донецьк"),
            customPoly = listOf(
                p(48.088, 37.785), p(48.068, 37.905), p(47.988, 37.925), p(47.942, 37.815),
                p(47.958, 37.695), p(48.032, 37.685)
            )
        ),
        city("kramatorsk", "Краматорск", "Краматорськ", "donetsk", "r_don_kramatorsk", 48.7392, 37.5844, 7.5, CityTier.REGIONAL_HUB, listOf("краматорск", "краматорськ")),
        city("sloviansk", "Славянск", "Слов'янськ", "donetsk", "r_don_kramatorsk", 48.8533, 37.6167, 6.5, CityTier.DISTRICT_TOWN, listOf("славянск", "слов'янськ")),
        city("pokrovsk", "Покровск", "Покровськ", "donetsk", "r_don_pokrovsk", 48.2828, 37.1758, 6.0, CityTier.DISTRICT_TOWN, listOf("покровск", "покровськ", "мирноград")),
        city(
            "mariupol", "Мариуполь", "Маріуполь", "donetsk", "r_don_mariupol", 47.0971, 37.5434, 10.5, CityTier.METROPOLIS,
            listOf("мариуполь", "маріуполь"),
            customPoly = listOf(
                p(47.168, 37.545), p(47.145, 37.665), p(47.082, 37.655), p(47.055, 37.535),
                p(47.085, 37.445), p(47.138, 37.465)
            )
        ),

        city(
            "luhansk", "Луганск", "Луганськ", "luhansk", "r_luh_luhansk", 48.5740, 39.3078, 10.0, CityTier.REGIONAL_HUB,
            listOf("луганск", "луганськ"),
            customPoly = listOf(
                p(48.632, 39.295), p(48.612, 39.395), p(48.538, 39.405), p(48.515, 39.305),
                p(48.535, 39.215), p(48.598, 39.218)
            )
        ),
        city("sievierodonetsk", "Северодонецк", "Сєвєродонецьк", "luhansk", "r_luh_sievier", 48.9481, 38.4933, 6.5, CityTier.DISTRICT_TOWN, listOf("северодонецк", "сєвєродонецьк")),

        city(
            "simferopol", "Симферополь", "Сімферополь", "crimea", "r_crm_simferopol", 44.9521, 34.1024, 9.0, CityTier.REGIONAL_HUB,
            listOf("симферополь", "сімферополь"),
            customPoly = listOf(
                p(45.008, 34.095), p(44.988, 34.178), p(44.918, 34.182), p(44.895, 34.098),
                p(44.918, 34.022), p(44.978, 34.025)
            )
        ),
        city(
            "sevastopol", "Севастополь", "Севастополь", "crimea", "r_crm_bakhchysarai", 44.6166, 33.5254, 10.0, CityTier.METROPOLIS,
            listOf("севастополь", "бельбек", "балаклава"),
            customPoly = listOf(
                p(44.668, 33.525), p(44.645, 33.615), p(44.545, 33.618), p(44.525, 33.485),
                p(44.568, 33.415), p(44.635, 33.455)
            )
        ),
        city("dzhankoi", "Джанкой", "Джанкой", "crimea", "r_crm_dzhankoi", 45.7092, 34.3933, 5.5, CityTier.DISTRICT_TOWN, listOf("джанкой")),
        city("kerch", "Керчь", "Керч", "crimea", "r_crm_kerch", 45.3573, 36.4683, 6.5, CityTier.DISTRICT_TOWN, listOf("керчь", "керч", "крымский мост")),
        city("yevpatoria", "Евпатория", "Євпаторія", "crimea", "r_crm_yevpatoria", 45.1904, 33.3669, 5.5, CityTier.DISTRICT_TOWN, listOf("евпатория", "євпаторія", "тарханкут"))
    )

    private fun loadFromTsv(): List<CityBoundary> {
        val stream = javaClass.getResourceAsStream("/ukraine_settlements.tsv")
            ?: javaClass.classLoader?.getResourceAsStream("ukraine_settlements.tsv")
            ?: return emptyList()

        val loaded = mutableListOf<CityBoundary>()
        stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.forEach { rawLine ->
                val line = rawLine.trim()
                if (line.isEmpty() || line.startsWith("#")) return@forEach
                val parts = line.split('\t')
                if (parts.size < 9) return@forEach

                val id = parts[0].trim()
                val nameRu = parts[1].trim()
                val nameUk = parts[2].trim()
                val oblastId = parts[3].trim()
                val rawRaionId = parts[4].trim()
                val lat = parts[5].trim().toDoubleOrNull() ?: return@forEach
                val lon = parts[6].trim().toDoubleOrNull() ?: return@forEach
                val tier = runCatching { CityTier.valueOf(parts[7].trim()) }.getOrDefault(CityTier.VILLAGE)
                val radiusKm = parts[8].trim().toDoubleOrNull()
                    ?: if (tier == CityTier.VILLAGE) 2.4 else 3.8
                val extraAliases = if (parts.size >= 10) {
                    parts[9].split(',').map { it.trim().lowercase() }.filter { it.length >= 2 }
                } else emptyList()

                val center = LatLon(lat, lon)
                val raionId = if (RaionBoundariesData.findRaionById(rawRaionId) != null) {
                    rawRaionId
                } else {
                    RaionBoundariesData.findNearestRaion(center, oblastId)?.id ?: rawRaionId
                }
                val aliases = (listOf(nameRu.lowercase(), nameUk.lowercase()) + extraAliases)
                    .map { it.trim() }
                    .filter { it.length >= 2 }
                    .distinct()
                val vertices = if (tier == CityTier.VILLAGE) 10 else 14

                loaded.add(
                    CityBoundary(
                        id = id,
                        nameRu = nameRu,
                        nameUk = nameUk,
                        oblastId = oblastId,
                        raionId = raionId,
                        center = center,
                        radiusKm = radiusKm,
                        tier = tier,
                        boundaryPolygon = GeoMath.generateUrbanPerimeter(
                            center = center,
                            radiusKm = radiusKm,
                            seedHash = abs(id.hashCode()),
                            vertices = vertices
                        ),
                        aliases = aliases
                    )
                )
            }
        }
        return loaded
    }

    val cities: List<CityBoundary> by lazy {
        val rawAll = majorCities + VillagesAndTownsData.settlements + loadFromTsv()
        val deduped = mutableListOf<CityBoundary>()
        val seenIds = mutableSetOf<String>()

        for (entry in rawAll) {
            if (!seenIds.add(entry.id)) continue
            val existingIdx = deduped.indexOfFirst { prev ->
                prev.oblastId == entry.oblastId &&
                    prev.nameUk.equals(entry.nameUk, ignoreCase = true) &&
                    GeoMath.distanceKm(prev.center, entry.center) < 8.0
            }
            if (existingIdx >= 0) {
                val prev = deduped[existingIdx]
                deduped[existingIdx] = prev.copy(
                    aliases = (prev.aliases + entry.aliases).distinct()
                )
            } else {
                deduped.add(entry)
            }
        }
        deduped
    }

    fun findCityById(id: String): CityBoundary? = cities.find { it.id == id }
}
