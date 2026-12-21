package com.example.data.geo

data class HighwayRoute(
    val code: String,
    val nameUk: String,
    val aliases: List<String>,
    val points: List<LatLon>
)

/**
 * Major Ukrainian arterial highways (М- / Н- corridors) used for map layer rendering,
 * corridor recognition (e.g. "траса М-06", "Житомирська траса"), and border clamping.
 */
object UkrainianHighwaysData {

    private fun p(lat: Double, lon: Double) = LatLon(lat, lon)

    val routes: List<HighwayRoute> = listOf(
        HighwayRoute(
            code = "М-01",
            nameUk = "Київ — Чернігів — Нові Яриловичі",
            aliases = listOf("м-01", "м01", "чернігівська траса", "черниговская трасса", "київ - чернігів", "київ — чернігів"),
            points = listOf(
                p(50.450, 30.523), // Київ
                p(50.511, 30.790), // Бровари
                p(50.742, 30.985), // Козелець
                p(51.498, 31.289), // Чернігів
                p(51.965, 30.970)  // Нові Яриловичі
            )
        ),
        HighwayRoute(
            code = "М-03",
            nameUk = "Київ — Полтава — Харків — Довжанський",
            aliases = listOf("м-03", "м03", "харківська траса", "харьковская трасса", "бориспільська траса", "бориспольская трасса", "полтавська траса"),
            points = listOf(
                p(50.450, 30.523), // Київ
                p(50.351, 30.955), // Бориспіль
                p(50.256, 31.782), // Яготин
                p(50.233, 32.516), // Пирятин
                p(50.016, 33.001), // Лубни
                p(49.588, 34.551), // Полтава
                p(49.840, 35.610), // Валки
                p(49.993, 36.230), // Харків
                p(49.836, 36.687), // Чугуїв
                p(49.213, 37.257), // Ізюм
                p(48.852, 37.600)  // Слов'янськ
            )
        ),
        HighwayRoute(
            code = "М-05",
            nameUk = "Київ — Біла Церква — Умань — Одеса",
            aliases = listOf("м-05", "м05", "одеська траса", "одесская трасса", "траса на одесу", "київ - одеса"),
            points = listOf(
                p(50.450, 30.523), // Київ
                p(50.177, 30.321), // Васильків
                p(49.797, 30.118), // Біла Церква
                p(49.180, 30.105), // Жашків
                p(48.748, 30.221), // Умань
                p(47.920, 30.335), // Любашівка
                p(46.482, 30.723)  // Одеса
            )
        ),
        HighwayRoute(
            code = "М-06",
            nameUk = "Київ — Житомир — Рівне — Львів — Чоп",
            aliases = listOf("м-06", "м06", "житомирська траса", "житомирская трасса", "київ - житомир", "львівська траса"),
            points = listOf(
                p(50.450, 30.523), // Київ
                p(50.464, 29.811), // Макарів
                p(50.254, 28.658), // Житомир
                p(50.594, 27.620), // Звягель
                p(50.619, 26.251), // Рівне
                p(50.417, 25.733), // Дубно
                p(50.083, 25.150), // Броди
                p(49.839, 24.030), // Львів
                p(49.262, 23.851), // Стрий
                p(48.441, 22.718), // Мукачево
                p(48.431, 22.203)  // Чоп
            )
        ),
        HighwayRoute(
            code = "М-07",
            nameUk = "Київ — Коростень — Ковель — Ягодин",
            aliases = listOf("м-07", "м07", "варшавська траса", "варшавская трасса", "варшавка", "гостомельська траса"),
            points = listOf(
                p(50.450, 30.523), // Київ
                p(50.569, 30.258), // Гостомель
                p(50.644, 29.934), // Бородянка
                p(50.952, 28.636), // Коростень
                p(51.280, 27.650), // Олевськ
                p(51.336, 26.602), // Сарни
                p(51.216, 24.709), // Ковель
                p(51.185, 23.850)  // Ягодин
            )
        ),
        HighwayRoute(
            code = "М-14",
            nameUk = "Одеса — Миколаїв — Херсон — Мелітополь",
            aliases = listOf("м-14", "м14", "миколаївська траса", "николаевская трасса"),
            points = listOf(
                p(46.482, 30.723), // Одеса
                p(46.623, 31.101), // Південне
                p(46.975, 31.995), // Миколаїв
                p(46.635, 32.617), // Херсон
                p(46.849, 35.365), // Мелітополь
                p(46.756, 36.799)  // Бердянськ
            )
        ),
        HighwayRoute(
            code = "М-30",
            nameUk = "Тернопіль — Хмельницький — Вінниця — Кропивницький — Дніпро",
            aliases = listOf("м-30", "м30", "траса єдності", "вінницька траса"),
            points = listOf(
                p(49.262, 23.851), // Стрий
                p(49.553, 25.595), // Тернопіль
                p(49.423, 26.987), // Хмельницький
                p(49.233, 28.468), // Вінниця
                p(48.748, 30.221), // Умань
                p(48.508, 32.262), // Кропивницький
                p(48.668, 33.116), // Олександрія
                p(48.465, 35.046), // Дніпро
                p(48.534, 35.871)  // Павлоград
            )
        ),
        HighwayRoute(
            code = "Н-01",
            nameUk = "Київ — Обухів — Сміла — Знам'янка",
            aliases = listOf("н-01", "н01", "обухівська траса", "обуховская трасса", "новообухівська", "старообухівська"),
            points = listOf(
                p(50.450, 30.523), // Київ
                p(50.110, 30.626), // Обухів
                p(49.845, 30.820), // Кагарлик
                p(49.440, 31.300), // Корсунь-Шевченківський
                p(49.222, 31.874), // Сміла
                p(48.713, 32.673)  // Знам'янка
            )
        ),
        HighwayRoute(
            code = "Н-07",
            nameUk = "Київ — Прилуки — Ромни — Суми",
            aliases = listOf("н-07", "н07", "сумська траса", "прилуцька траса"),
            points = listOf(
                p(50.450, 30.523), // Київ
                p(50.511, 30.790), // Бровари
                p(50.594, 32.388), // Прилуки
                p(50.742, 33.488), // Ромни
                p(50.908, 34.798)  // Суми
            )
        ),
        HighwayRoute(
            code = "Н-08",
            nameUk = "Бориспіль — Кременчук — Дніпро — Запоріжжя",
            aliases = listOf("н-08", "н08", "кременчуцька траса", "дніпровська траса"),
            points = listOf(
                p(50.351, 30.955), // Бориспіль
                p(50.065, 31.445), // Переяслав
                p(49.669, 32.049), // Золотоноша
                p(49.066, 33.414), // Кременчук
                p(48.517, 34.617), // Кам'янське
                p(48.465, 35.046), // Дніпро
                p(47.839, 35.140)  // Запоріжжя
            )
        )
    )

    fun findHighwayInText(lower: String): Pair<HighwayRoute, LatLon>? {
        val norm = lower.replace('m', 'м').replace('h', 'н')
        for (route in routes) {
            if (route.aliases.any { alias -> norm.contains(alias) }) {
                val anchor = route.points[route.points.size / 2]
                return route to anchor
            }
        }
        return null
    }

    /**
     * Checks if coordinate remains within Ukraine's national border (with small ~12 km tactical buffer).
     * Used to halt continuous dead-reckoning once a track exits Ukraine airspace.
     */
    fun isInsideUkraineBounds(coord: LatLon): Boolean {
        if (coord.lat < 44.15 || coord.lat > 52.50 || coord.lon < 21.95 || coord.lon > 40.40) {
            return false
        }
        if (GeoMath.containsPoint(OblastPolygonsData.nationalBorder, coord)) return true
        // Allow small ~12 km coastal/border buffer before declaring border exit
        return OblastPolygonsData.oblasts.any { ob ->
            GeoMath.distanceKm(coord, ob.center) <= 75.0 && GeoMath.containsPoint(ob.polygon, coord)
        }
    }
}
