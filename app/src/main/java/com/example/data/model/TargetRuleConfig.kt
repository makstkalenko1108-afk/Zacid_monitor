package com.example.data.model

import kotlinx.serialization.Serializable

@Serializable
data class TargetTypePhysics(
    val speedKmh: Int,
    val turnRadiusKm: Float,
    val ttlMinutes: Int
)

@Serializable
data class AdminTargetConfig(
    val triggerDictionary: Map<String, List<String>> = DEFAULT_TRIGGER_DICTIONARY,
    val typePhysics: Map<String, TargetTypePhysics> = DEFAULT_TYPE_PHYSICS,
    val iconScale: Float = 1.25f,
    val lostTargetTtlMinutes: Int = 20,
    val eventMarkerTtlMinutes: Int = 6,
    val animationQualityName: String = AnimationQuality.FULL.name,
    val updatedAtMillis: Long = 0L,
    val updatedByName: String = "Система",
    val note: String = "Початкові налаштування"
)

@Serializable
data class AdminConfigHistoryEntry(
    val id: String,
    val timestampMillis: Long,
    val authorName: String,
    val summary: String,
    val snapshot: AdminTargetConfig
)

@Serializable
data class UnrecognizedWordItem(
    val word: String,
    val sampleText: String,
    val channelTitle: String,
    val timestampMillis: Long,
    val occurrences: Int = 1
)

val DEFAULT_TRIGGER_DICTIONARY: Map<String, List<String>> = linkedMapOf(
    ThreatType.UAV.name to listOf(
        "бпла", "бплa", "шахед", "шахід", "shahed", "герань", "герань-2",
        "мопед", "мопеди", "мотоцикл", "мотоцикли", "балалайка",
        "ударний дрон", "ударный дрон", "безпілот", "беспилот", "дрони", "дроны", "дрон"
    ),
    ThreatType.REACTIVE_UAV.name to listOf(
        "рбпла", "р-бпла", "реактивний бпла", "реактивні бпла", "реактивних бпла",
        "реактивный бпла", "реактивные бпла", "реактивний дрон", "реактивні дрони",
        "реактивних дронів", "реактивный дрон", "реактивний шахед", "реактивный шахед",
        "герань-3", "герань-4", "герань-5"
    ),
    ThreatType.CRUISE_MISSILE.name to listOf(
        "крилата ракета", "крылатая ракета", "крилаті ракети", "крылатые ракеты",
        "калібр", "калибр", "х-101", "х-59", "х-69", "х-22", "х-32", "х-555",
        "іскандер-к", "искандер-к", "онікс", "оникс", "ракета", "ракети", "ракеты",
        "ракетна небезпека", "ракетная опасность", "пуск ракет"
    ),
    ThreatType.BALLISTIC.name to listOf(
        "балістик", "баллистик", "іскандер", "искандер", "іскандер-м", "искандер-м",
        "кинджал", "кинжал", "х-47", "kn-23", "циркон", "с-300", "с-400",
        "точка-у", "високошвидкісн", "высокоскоростн", "швидкісна ціль", "швидкісні цілі",
        "быстрая цель", "скоростная цель"
    ),
    ThreatType.CAB_GLIDE_BOMB.name to listOf(
        "каб", "каби", "кабы", "умпб", "пуски каб", "авіабомб", "авиабомб", "фаб"
    ),
    ThreatType.AVIATION.name to listOf(
        "літак", "літаки", "самолёт", "самолет", "міг-31", "миг-31",
        "ту-95", "ту-22", "су-34", "су-35", "тактичної авіації", "тактической авиации",
        "борт", "зліт", "взлет"
    ),
    ThreatType.HELICOPTER.name to listOf(
        "вертоліт", "вертолёт", "вертолет", "гвинтокрил", "гелікоптер",
        "мі-8", "ми-8", "мі-24", "ми-24", "ка-52"
    ),
    ThreatType.RECON_DRONE.name to listOf(
        "розвід", "развед", "орлан", "zala", "суперкам", "supercam", "ланцет", "форпост"
    )
)

val DEFAULT_TYPE_PHYSICS: Map<String, TargetTypePhysics> = linkedMapOf(
    ThreatType.BALLISTIC.name to TargetTypePhysics(speedKmh = 3200, turnRadiusKm = 12f, ttlMinutes = 8),
    ThreatType.CRUISE_MISSILE.name to TargetTypePhysics(speedKmh = 850, turnRadiusKm = 6.5f, ttlMinutes = 25),
    ThreatType.AVIATION.name to TargetTypePhysics(speedKmh = 1050, turnRadiusKm = 9.0f, ttlMinutes = 30),
    ThreatType.CAB_GLIDE_BOMB.name to TargetTypePhysics(speedKmh = 640, turnRadiusKm = 4.0f, ttlMinutes = 10),
    ThreatType.REACTIVE_UAV.name to TargetTypePhysics(speedKmh = 380, turnRadiusKm = 3.2f, ttlMinutes = 35),
    ThreatType.UAV.name to TargetTypePhysics(speedKmh = 185, turnRadiusKm = 1.8f, ttlMinutes = 45),
    ThreatType.HELICOPTER.name to TargetTypePhysics(speedKmh = 240, turnRadiusKm = 1.4f, ttlMinutes = 30),
    ThreatType.RECON_DRONE.name to TargetTypePhysics(speedKmh = 120, turnRadiusKm = 1.0f, ttlMinutes = 45)
)

data class BenchmarkMessageCase(
    val id: String,
    val text: String,
    val category: String,
    val expectedThreat: ThreatType? = null,
    val expectDirectionArrow: Boolean? = null,
    val expectFalling: Boolean? = null,
    val expectExplosion: Boolean? = null,
    val expectCircling: Boolean? = null,
    val expectWaveNumber: Int? = null,
    val expectMinQuantity: Int? = null,
    val expectRejectedAsNews: Boolean = false
)

data class BenchmarkCaseResult(
    val caseItem: BenchmarkMessageCase,
    val passed: Boolean,
    val actualSummary: String
)

data class BenchmarkSuiteResult(
    val totalCases: Int,
    val passedCases: Int,
    val failedCases: Int,
    val durationMs: Long,
    val results: List<BenchmarkCaseResult>
)

/**
 * 60 real-world style messages covering slang, waves, direction arrows, groups,
 * split/merge cues, circling, falling, impacts, and aftermath news filtering.
 */
val REAL_WORLD_BENCHMARK_CASES: List<BenchmarkMessageCase> = listOf(
    // Slang & UAV types (12)
    BenchmarkMessageCase("sl_1", "Мопеди на Київщину", "Сленг БпЛА", expectedThreat = ThreatType.UAV),
    BenchmarkMessageCase("sl_2", "2 мотоцикли над Борисполем курс на Київ", "Сленг БпЛА", expectedThreat = ThreatType.UAV, expectMinQuantity = 2),
    BenchmarkMessageCase("sl_3", "Шахеди в районі Броварів", "Сленг БпЛА", expectedThreat = ThreatType.UAV),
    BenchmarkMessageCase("sl_4", "Герань-2 поблизу Білої Церкви на захід", "Сленг БпЛА", expectedThreat = ThreatType.UAV),
    BenchmarkMessageCase("sl_5", "РБпЛА над Полтавою курсом на Київ", "Реактивний", expectedThreat = ThreatType.REACTIVE_UAV),
    BenchmarkMessageCase("sl_6", "Реактивний шахед через Черкаси на північний захід", "Реактивний", expectedThreat = ThreatType.REACTIVE_UAV),
    BenchmarkMessageCase("sl_7", "Герань-4 на висоті 1.5 км біля Умані", "Реактивний", expectedThreat = ThreatType.REACTIVE_UAV),
    BenchmarkMessageCase("sl_8", "Група ударних дронів через Ніжин на Бровари", "Група БпЛА", expectedThreat = ThreatType.UAV, expectMinQuantity = 3),
    BenchmarkMessageCase("sl_9", "БпЛА над Ірпенем на Київ", "БпЛА", expectedThreat = ThreatType.UAV),
    BenchmarkMessageCase("sl_10", "Розвід-БпЛА Орлан біля Харкова", "Розвідка", expectedThreat = ThreatType.RECON_DRONE),
    BenchmarkMessageCase("sl_11", "ZALA кружляє над Сумами", "Розвідка", expectedThreat = ThreatType.RECON_DRONE, expectCircling = true),
    BenchmarkMessageCase("sl_12", "Суперкам західніше Запоріжжя", "Розвідка", expectedThreat = ThreatType.RECON_DRONE),

    // Missiles, Ballistics, CAB, Aviation, Helicopter (14)
    BenchmarkMessageCase("ms_1", "Крилата ракета над Вінницею на Львів", "КР", expectedThreat = ThreatType.CRUISE_MISSILE),
    BenchmarkMessageCase("ms_2", "Калібр через Миколаївщину на північний захід", "КР", expectedThreat = ThreatType.CRUISE_MISSILE),
    BenchmarkMessageCase("ms_3", "Х-101 на Житомир", "КР", expectedThreat = ThreatType.CRUISE_MISSILE),
    BenchmarkMessageCase("ms_4", "Іскандер-К на Дніпро", "КР", expectedThreat = ThreatType.CRUISE_MISSILE),
    BenchmarkMessageCase("ms_5", "Х-59 на Кривий Ріг", "КР", expectedThreat = ThreatType.CRUISE_MISSILE),
    BenchmarkMessageCase("ms_6", "Кинджал у напрямку Старокостянтинова", "Балістика", expectedThreat = ThreatType.BALLISTIC),
    BenchmarkMessageCase("ms_7", "Балістика на Київ", "Балістика", expectedThreat = ThreatType.BALLISTIC),
    BenchmarkMessageCase("ms_8", "Іскандер на Харків", "Балістика", expectedThreat = ThreatType.BALLISTIC),
    BenchmarkMessageCase("ms_9", "Пуск С-400 по Сумах", "Балістика", expectedThreat = ThreatType.BALLISTIC),
    BenchmarkMessageCase("ms_10", "КАБ на Куп'янськ", "КАБ", expectedThreat = ThreatType.CAB_GLIDE_BOMB),
    BenchmarkMessageCase("ms_11", "УМПБ в районі Херсона", "КАБ", expectedThreat = ThreatType.CAB_GLIDE_BOMB),
    BenchmarkMessageCase("ms_12", "Літак Су-34 біля кордону Сумщини", "Авіація", expectedThreat = ThreatType.AVIATION),
    BenchmarkMessageCase("ms_13", "Зліт МіГ-31К", "Авіація", expectedThreat = ThreatType.AVIATION),
    BenchmarkMessageCase("ms_14", "Вертоліт Мі-8 на північ від Чернігова", "Вертоліт", expectedThreat = ThreatType.HELICOPTER),

    // Waves & additive counts (8)
    BenchmarkMessageCase("wv_1", "Перша хвиля шахедів на Чернігівщину", "Хвилі", expectedThreat = ThreatType.UAV, expectWaveNumber = 1),
    BenchmarkMessageCase("wv_2", "Друга хвиля БпЛА на Київщину", "Хвилі", expectedThreat = ThreatType.UAV, expectWaveNumber = 2),
    BenchmarkMessageCase("wv_3", "Третя хвиля ракет Х-101 через Полтавщину", "Хвилі", expectedThreat = ThreatType.CRUISE_MISSILE, expectWaveNumber = 3),
    BenchmarkMessageCase("wv_4", "2 хвиля мопедів з півдня на Одесу", "Хвилі", expectedThreat = ThreatType.UAV, expectWaveNumber = 2),
    BenchmarkMessageCase("wv_5", "Ще 3 цілі на Бровари", "Кількість", expectMinQuantity = 3),
    BenchmarkMessageCase("wv_6", "Ще 5 шахедів над Сумами", "Кількість", expectedThreat = ThreatType.UAV, expectMinQuantity = 5),
    BenchmarkMessageCase("wv_7", "4х БпЛА на Васильків", "Кількість", expectedThreat = ThreatType.UAV, expectMinQuantity = 4),
    BenchmarkMessageCase("wv_8", "Ещё 2 ракеты через Кривой Рог", "Кількість", expectedThreat = ThreatType.CRUISE_MISSILE, expectMinQuantity = 2),

    // Direction-only arrows (6)
    BenchmarkMessageCase("dr_1", "У напрямку Київщини з півночі", "Напрямок", expectDirectionArrow = true),
    BenchmarkMessageCase("dr_2", "В напрямку Київщини", "Напрямок", expectDirectionArrow = true),
    BenchmarkMessageCase("dr_3", "Група БпЛА на північ від області", "Напрямок", expectedThreat = ThreatType.UAV, expectDirectionArrow = true),
    BenchmarkMessageCase("dr_4", "Мопеди у напрямку Полтавщини зі сходу", "Напрямок", expectedThreat = ThreatType.UAV, expectDirectionArrow = true),
    BenchmarkMessageCase("dr_5", "Шахеди в напрямку Одещини з півдня", "Напрямок", expectedThreat = ThreatType.UAV, expectDirectionArrow = true),
    BenchmarkMessageCase("dr_6", "Крилата ракета у напрямку Львівщини зі сходу", "Напрямок", expectedThreat = ThreatType.CRUISE_MISSILE, expectDirectionArrow = true),

    // Circling, Falling, Impact, Clear (12)
    BenchmarkMessageCase("ev_1", "БпЛА кружляє над Борисполем", "Кружляє", expectedThreat = ThreatType.UAV, expectCircling = true),
    BenchmarkMessageCase("ev_2", "Шахед нарізає кола біля Фастова", "Кружляє", expectedThreat = ThreatType.UAV, expectCircling = true),
    BenchmarkMessageCase("ev_3", "Падає шахед біля Обухова", "Падіння", expectFalling = true),
    BenchmarkMessageCase("ev_4", "Ціль падає над Броварами", "Падіння", expectFalling = true),
    BenchmarkMessageCase("ev_5", "Приліт у районі Дніпра", "Приліт", expectExplosion = true),
    BenchmarkMessageCase("ev_6", "Вибух у Харкові", "Вибух", expectExplosion = true),
    BenchmarkMessageCase("ev_7", "Попадание в Одессе", "Приліт", expectExplosion = true),
    BenchmarkMessageCase("ev_8", "ППО працює по БпЛА над Києвом", "ППО", expectedThreat = ThreatType.UAV),
    BenchmarkMessageCase("ev_9", "БпЛА розділились над Полтавою: 1 на Київ, 1 на Черкаси", "Розділення", expectedThreat = ThreatType.UAV),
    BenchmarkMessageCase("ev_10", "Дві групи БпЛА об'єдналися біля Житомира", "Об'єднання", expectedThreat = ThreatType.UAV),
    BenchmarkMessageCase("ev_11", "Відбій тривоги в Київській області", "Відбій", expectedThreat = ThreatType.ALL_CLEAR),
    BenchmarkMessageCase("ev_12", "Повітряна тривога в Львівській області", "Тривога", expectedThreat = ThreatType.AIR_ALERT),

    // News / Aftermath noise filter (8)
    BenchmarkMessageCase("nw_1", "Вчора внаслідок удару ракетою загинули двоє людей, ДСНС гасять пожежу", "Новини", expectRejectedAsNews = true),
    BenchmarkMessageCase("nw_2", "Рятувальники ліквідують наслідки нічної атаки шахедами", "Новини", expectRejectedAsNews = true),
    BenchmarkMessageCase("nw_3", "У місті пошкоджено 12 будинків після ранкового обстрілу", "Новини", expectRejectedAsNews = true),
    BenchmarkMessageCase("nw_4", "Через ракетний удар постраждали 5 людей, триває розбір завалів", "Новини", expectRejectedAsNews = true),
    BenchmarkMessageCase("nw_5", "Поліція документує наслідки влучання БпЛА у склад", "Новини", expectRejectedAsNews = true),
    BenchmarkMessageCase("nw_6", "ДСНС повідомляє про ліквідацію пожежі після атаки", "Новини", expectRejectedAsNews = true),
    BenchmarkMessageCase("nw_7", "ППО збила 45 із 50 ударних дронів за ніч", "Зведення", expectRejectedAsNews = true),
    BenchmarkMessageCase("nw_8", "Внаслідок обстрілу є поранені, медики надають допомогу", "Новини", expectRejectedAsNews = true)
)
