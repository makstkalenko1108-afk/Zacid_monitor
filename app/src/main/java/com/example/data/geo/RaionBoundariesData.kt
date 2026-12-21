package com.example.data.geo

/**
 * Complete administrative districts (Районы) of Ukraine across all regions.
 * Each raion boundary is tessellated inside its parent oblast via Voronoi clipping
 * so all districts fit seamlessly with zero gaps and support independent per-raion alerts & ETAs.
 */
object RaionBoundariesData {

    private data class RaionSeed(
        val id: String,
        val nameRu: String,
        val nameUk: String,
        val oblastId: String,
        val lat: Double,
        val lon: Double,
        val aliases: List<String>
    )

    private fun ukStemVariants(token: String): List<String> {
        val clean = token.lowercase().replace('’', '\'').trim()
        if (clean.length < 4) return listOf(clean)
        val out = LinkedHashSet<String>()
        out.add(clean)
        if (clean.contains('-')) out.add(clean.replace('-', ' '))

        val variants = when {
            clean.endsWith("ський") -> {
                val base = clean.removeSuffix("ський")
                listOf(
                    "${base}ський", "${base}ського", "${base}ському", "${base}ським", "${base}ськім",
                    "${base}ськ район", "${base}ськ р-н", "${base}ськ р-ні", "${base}ськ р-ну"
                )
            }
            clean.endsWith("цький") -> {
                val base = clean.removeSuffix("цький")
                listOf(
                    "${base}цький", "${base}цького", "${base}цькому", "${base}цьким", "${base}цькім",
                    "${base}цьк район", "${base}цьк р-н", "${base}цьк р-ні", "${base}цьк р-ну"
                )
            }
            clean.endsWith("зький") -> {
                val base = clean.removeSuffix("зький")
                listOf(
                    "${base}зький", "${base}зького", "${base}зькому", "${base}зьким", "${base}зькім",
                    "${base}зьк район", "${base}зьк р-н", "${base}зьк р-ні", "${base}зьк р-ну"
                )
            }
            clean.endsWith("кий") -> {
                val base = clean.removeSuffix("кий")
                listOf(
                    "${base}кий", "${base}кого", "${base}кому", "${base}ким", "${base}кім",
                    "${base}к район", "${base}к р-н"
                )
            }
            clean.endsWith("ний") -> {
                val base = clean.removeSuffix("ний")
                listOf(
                    "${base}ний", "${base}ного", "${base}ному", "${base}ним", "${base}нім",
                    "${base}н район", "${base}н р-н"
                )
            }
            clean.endsWith("ский") -> {
                val base = clean.removeSuffix("ский")
                listOf(
                    "${base}ский", "${base}ского", "${base}скому", "${base}ским", "${base}ском",
                    "${base}ск район", "${base}ск р-н"
                )
            }
            clean.endsWith("цкий") -> {
                val base = clean.removeSuffix("цкий")
                listOf(
                    "${base}цкий", "${base}цкого", "${base}цкому", "${base}цким", "${base}цком",
                    "${base}цк район", "${base}цк р-н"
                )
            }
            clean.endsWith("зкий") -> {
                val base = clean.removeSuffix("зкий")
                listOf(
                    "${base}зкий", "${base}зкого", "${base}зкому", "${base}зким", "${base}зком",
                    "${base}зк район", "${base}зк р-н"
                )
            }
            clean.endsWith("ий") -> {
                val base = clean.removeSuffix("ий")
                listOf("${base}ий", "${base}ого", "${base}ому", "${base}им", "${base}ім")
            }
            clean.endsWith("ой") -> {
                val base = clean.removeSuffix("ой")
                listOf("${base}ой", "${base}ого", "${base}ому", "${base}ым", "${base}ом")
            }
            else -> emptyList()
        }
        for (v in variants) {
            if (v.length >= 4) {
                out.add(v)
                if (v.contains('-')) out.add(v.replace('-', ' '))
            }
        }
        return out.toList()
    }

    private fun r(
        id: String,
        nameRu: String,
        nameUk: String,
        oblastId: String,
        lat: Double,
        lon: Double,
        vararg extraAliases: String
    ): RaionSeed {
        val ruBase = nameRu.substringBefore(" (").substringBefore(" р-н").lowercase()
        val ukBase = nameUk.substringBefore(" (").substringBefore(" р-н").lowercase()
        val generated = buildList {
            add(nameRu.lowercase())
            add(nameUk.lowercase())
            add(nameRu.replace(" р-н", " район").lowercase())
            add(nameUk.replace(" р-н", " район").lowercase())
            addAll(ukStemVariants(ruBase))
            addAll(ukStemVariants(ukBase))
            addAll(extraAliases.toList().map { it.lowercase() })
        }.filter { it.length >= 3 }.distinct()
        return RaionSeed(
            id = id,
            nameRu = nameRu,
            nameUk = nameUk,
            oblastId = oblastId,
            lat = lat,
            lon = lon,
            aliases = generated
        )
    }

    private val seeds: List<RaionSeed> = listOf(
        // Kyiv City — 10 Official Administrative Districts
        r("r_kyiv_shevchenkivskyi", "Шевченковский р-н (Киев)", "Шевченківський р-н (Київ)", "kyiv_city", 50.464, 30.466, "шевченків", "шевченков", "лук'янівка", "лукьяновка", "сирець", "сырец", "нивки", "татарка"),
        r("r_kyiv_pecherskyi", "Печерский р-н (Киев)", "Печерський р-н (Київ)", "kyiv_city", 50.427, 30.548, "печерськ", "печерск", "липки", "звіринець", "видубичі"),
        r("r_kyiv_podilskyi", "Подольский р-н (Киев)", "Подільський р-н (Київ)", "kyiv_city", 50.494, 30.448, "подільськ", "подольск", "поділ", "подол", "виноградар", "виноградарь", "куренівка", "куреневка", "вітряні гори"),
        r("r_kyiv_obolonskyi", "Оболонский р-н (Киев)", "Оболонський р-н (Київ)", "kyiv_city", 50.532, 30.465, "оболон", "мінський масив", "минский массив", "пуща-водиця", "пуща водиця"),
        r("r_kyiv_sviatoshynskyi", "Святошинский р-н (Киев)", "Святошинський р-н (Київ)", "kyiv_city", 50.458, 30.365, "святошин", "академмістечко", "академгородок", "борщагівк", "борщаговк", "біличі", "новобіличі"),
        r("r_kyiv_solomianskyi", "Соломенский р-н (Киев)", "Солом'янський р-н (Київ)", "kyiv_city", 50.422, 30.445, "солом'ян", "соломян", "соломен", "жуляни", "жуляны", "відрадний", "караваєві дачі", "шулявк"),
        r("r_kyiv_holosiivskyi", "Голосеевский р-н (Киев)", "Голосіївський р-н (Київ)", "kyiv_city", 50.356, 30.535, "голосіїв", "голосеев", "теремки", "корчувате", "конча-заспа", "деміївка", "феофанія", "пирогів"),
        r("r_kyiv_darnytskyi", "Дарницкий р-н (Киев)", "Дарницький р-н (Київ)", "kyiv_city", 50.398, 30.675, "дарницьк", "дарницк", "позняки", "осокорки", "харківський масив", "бортничі", "бортничи"),
        r("r_kyiv_dniprovskyi", "Днепровский р-н (Киев)", "Дніпровський р-н (Київ)", "kyiv_city", 50.456, 30.625, "дніпровськ", "днепровск", "русан", "березняки", "лівобережн", "левобережн", "дврз", "гідропарк", "воскресенк", "райдужний"),
        r("r_kyiv_desnianskyi", "Деснянский р-н (Киев)", "Деснянський р-н (Київ)", "kyiv_city", 50.525, 30.635, "деснянськ", "деснянск", "троєщин", "троещин", "лісовий масив", "лесной массив", "биківня"),

        // Kyiv Oblast (7)
        r("r_kyiv_bila_tserkva", "Белоцерковский р-н", "Білоцерківський р-н", "kyiv_oblast", 49.79, 30.12, "белоцерков"),
        r("r_kyiv_boryspil", "Бориспольский р-н", "Бориспільський р-н", "kyiv_oblast", 50.30, 31.12, "бориспольск"),
        r("r_kyiv_brovary", "Броварской р-н", "Броварський р-н", "kyiv_oblast", 50.56, 30.98, "броварск"),
        r("r_kyiv_bucha", "Бучанский р-н", "Бучанський р-н", "kyiv_oblast", 50.52, 29.95, "бучанск", "ирпен"),
        r("r_kyiv_vyshhorod", "Вышгородский р-н", "Вишгородський р-н", "kyiv_oblast", 50.95, 30.25, "вышгородск"),
        r("r_kyiv_obukhiv", "Обуховский р-н", "Обухівський р-н", "kyiv_oblast", 50.05, 30.72, "обуховск"),
        r("r_kyiv_fastiv", "Фастовский р-н", "Фастівський р-н", "kyiv_oblast", 50.10, 29.88, "фастовск"),

        // Volyn (4)
        r("r_volyn_lutsk", "Луцкий р-н", "Луцький р-н", "volyn", 50.74, 25.25, "луцк"),
        r("r_volyn_volodymyr", "Владимирский р-н", "Володимирський р-н", "volyn", 50.85, 24.32, "владимирск"),
        r("r_volyn_kovel", "Ковельский р-н", "Ковельський р-н", "volyn", 51.32, 24.48, "ковельск"),
        r("r_volyn_kamin", "Камень-Каширский р-н", "Камінь-Каширський р-н", "volyn", 51.60, 25.02, "камень-кашир"),

        // Rivne (4)
        r("r_rivne_rivne", "Ровненский р-н", "Рівненський р-н", "rivne", 50.62, 26.35, "ровненск"),
        r("r_rivne_varash", "Варашский р-н", "Вараський р-н", "rivne", 51.55, 25.92, "варашск"),
        r("r_rivne_dubno", "Дубенский р-н", "Дубенський р-н", "rivne", 50.36, 25.68, "дубенск"),
        r("r_rivne_sarny", "Сарненский р-н", "Сарненський р-н", "rivne", 51.45, 26.75, "сарненск"),

        // Zhytomyr (4)
        r("r_zhy_zhytomyr", "Житомирский р-н", "Житомирський р-н", "zhytomyr", 50.32, 28.65, "житомирск"),
        r("r_zhy_berdychiv", "Бердичевский р-н", "Бердичівський р-н", "zhytomyr", 49.88, 28.65, "бердичевск"),
        r("r_zhy_zviahel", "Звягельский р-н", "Звягельський р-н", "zhytomyr", 50.68, 27.68, "звягельск", "новоград"),
        r("r_zhy_korosten", "Коростенский р-н", "Коростенський р-н", "zhytomyr", 51.12, 28.65, "коростенск"),

        // Chernihiv (5)
        r("r_chn_chernihiv", "Черниговский р-н", "Чернігівський р-н", "chernihiv", 51.55, 31.22, "черниговск"),
        r("r_chn_koriukivka", "Корюковский р-н", "Корюківський р-н", "chernihiv", 51.85, 32.28, "корюковск"),
        r("r_chn_nizhyn", "Нежинский р-н", "Ніжинський р-н", "chernihiv", 51.05, 31.95, "нежинск"),
        r("r_chn_novhorod", "Новгород-Северский р-н", "Новгород-Сіверський р-н", "chernihiv", 52.00, 33.15, "новгород-север"),
        r("r_chn_pryluky", "Прилукский р-н", "Прилуцький р-н", "chernihiv", 50.62, 32.42, "прилукск"),

        // Sumy (5)
        r("r_sum_sumy", "Сумской р-н", "Сумський р-н", "sumy", 51.02, 34.72, "сумск"),
        r("r_sum_konotop", "Конотопский р-н", "Конотопський р-н", "sumy", 51.25, 33.42, "конотопск"),
        r("r_sum_okhtyrka", "Ахтырский р-н", "Охтирський р-н", "sumy", 50.36, 34.82, "ахтырск"),
        r("r_sum_romny", "Роменский р-н", "Роменський р-н", "sumy", 50.75, 33.48, "роменск"),
        r("r_sum_shostka", "Шосткинский р-н", "Шосткинський р-н", "sumy", 51.88, 33.75, "шосткинск"),

        // Lviv (7)
        r("r_lviv_lviv", "Львовский р-н", "Львівський р-н", "lviv", 49.85, 24.05, "львовск"),
        r("r_lviv_drohobych", "Дрогобычский р-н", "Дрогобицький р-н", "lviv", 49.32, 23.48, "дрогобычск"),
        r("r_lviv_zolochiv", "Золочевский р-н", "Золочівський р-н", "lviv", 49.85, 24.92, "золочевск"),
        r("r_lviv_sambir", "Самборский р-н", "Самбірський р-н", "lviv", 49.35, 23.02, "самборск"),
        r("r_lviv_stryi", "Стрыйский р-н", "Стрийський р-н", "lviv", 49.20, 23.88, "стрыйск"),
        r("r_lviv_sheptytskyi", "Шептицкий р-н", "Шептицький р-н", "lviv", 50.35, 24.35, "червоноградск"),
        r("r_lviv_yavoriv", "Яворовский р-н", "Яворівський р-н", "lviv", 49.94, 23.35, "яворовск"),

        // Zakarpattia (6)
        r("r_zak_uzhhorod", "Ужгородский р-н", "Ужгородський р-н", "zakarpattia", 48.66, 22.42, "ужгородск"),
        r("r_zak_berehove", "Береговский р-н", "Берегівський р-н", "zakarpattia", 48.20, 22.85, "береговск"),
        r("r_zak_mukachevo", "Мукачевский р-н", "Мукачівський р-н", "zakarpattia", 48.55, 22.88, "мукачевск"),
        r("r_zak_rakhiv", "Раховский р-н", "Рахівський р-н", "zakarpattia", 48.10, 24.18, "раховск"),
        r("r_zak_tiachiv", "Тячевский р-н", "Тячівський р-н", "zakarpattia", 48.15, 23.75, "тячевск"),
        r("r_zak_khust", "Хустский р-н", "Хустський р-н", "zakarpattia", 48.35, 23.38, "хустск"),

        // Ivano-Frankivsk (6)
        r("r_ifr_ivano", "Ивано-Франковский р-н", "Івано-Франківський р-н", "ivano_frankivsk", 49.02, 24.75, "франковск"),
        r("r_ifr_verkhovyna", "Верховинский р-н", "Верховинський р-н", "ivano_frankivsk", 48.12, 24.82, "верховинск"),
        r("r_ifr_kalush", "Калушский р-н", "Калуський р-н", "ivano_frankivsk", 48.95, 24.15, "калушск"),
        r("r_ifr_kolomyia", "Коломыйский р-н", "Коломийський р-н", "ivano_frankivsk", 48.62, 25.12, "коломыйск"),
        r("r_ifr_kosiv", "Косовский р-н", "Косівський р-н", "ivano_frankivsk", 48.35, 25.05, "косовск"),
        r("r_ifr_nadvirna", "Надворнянский р-н", "Надвірнянський р-н", "ivano_frankivsk", 48.52, 24.55, "надворнянск"),

        // Ternopil (3)
        r("r_ter_ternopil", "Тернопольский р-н", "Тернопільський р-н", "ternopil", 49.55, 25.52, "тернопольск"),
        r("r_ter_kremenets", "Кременецкий р-н", "Кременецький р-н", "ternopil", 50.02, 25.75, "кременецк"),
        r("r_ter_chortkiv", "Чортковский р-н", "Чортківський р-н", "ternopil", 49.00, 25.78, "чортковск"),

        // Khmelnytskyi (3)
        r("r_khm_khmelnytskyi", "Хмельницкий р-н", "Хмельницький р-н", "khmelnytskyi", 49.52, 27.02, "хмельницк"),
        r("r_khm_kamianets", "Каменец-Подольский р-н", "Кам'янець-Подільський р-н", "khmelnytskyi", 48.78, 26.75, "каменец-подольск"),
        r("r_khm_shepetivka", "Шепетовский р-н", "Шепетівський р-н", "khmelnytskyi", 50.10, 27.02, "шепетовск"),

        // Chernivtsi (3)
        r("r_chv_chernivtsi", "Черновицкий р-н", "Чернівецький р-н", "chernivtsi", 48.26, 25.95, "черновицк"),
        r("r_chv_vyzhnytsia", "Вижницкий р-н", "Вижницький р-н", "chernivtsi", 48.10, 25.28, "вижницк"),
        r("r_chv_dnistrovskyi", "Днестровский р-н", "Дністровський р-н", "chernivtsi", 48.42, 26.82, "днестровск"),

        // Vinnytsia (6)
        r("r_vin_vinnytsia", "Винницкий р-н", "Вінницький р-н", "vinnytsia", 49.25, 28.55, "винницк"),
        r("r_vin_haisyn", "Гайсинский р-н", "Гайсинський р-н", "vinnytsia", 48.68, 29.42, "гайсинск"),
        r("r_vin_zhmerynka", "Жмеринский р-н", "Жмеринський р-н", "vinnytsia", 49.02, 28.05, "жмеринск"),
        r("r_vin_mohyliv", "Могилёв-Подольский р-н", "Могилів-Подільський р-н", "vinnytsia", 48.50, 27.85, "могилев-подольск"),
        r("r_vin_tulchyn", "Тульчинский р-н", "Тульчинський р-н", "vinnytsia", 48.55, 28.82, "тульчинск"),
        r("r_vin_khmilnyk", "Хмельникский р-н", "Хмільницький р-н", "vinnytsia", 49.62, 28.25, "хмельникск"),

        // Cherkasy (4)
        r("r_chk_cherkasy", "Черкасский р-н", "Черкаський р-н", "cherkasy", 49.40, 31.95, "черкасск"),
        r("r_chk_zvenyhorodka", "Звенигородский р-н", "Звенигородський р-н", "cherkasy", 49.08, 31.02, "звенигородск"),
        r("r_chk_zolotonosha", "Золотоношский р-н", "Золотоніський р-н", "cherkasy", 49.72, 32.15, "золотоношск"),
        r("r_chk_uman", "Уманский р-н", "Уманський р-н", "cherkasy", 48.85, 30.18, "уманск"),

        // Poltava (4)
        r("r_pol_poltava", "Полтавский р-н", "Полтавський р-н", "poltava", 49.55, 34.55, "полтавск"),
        r("r_pol_kremenchuk", "Кременчугский р-н", "Кременчуцький р-н", "poltava", 49.15, 33.42, "кременчугск"),
        r("r_pol_lubny", "Лубенский р-н", "Лубенський р-н", "poltava", 50.05, 32.88, "лубенск"),
        r("r_pol_myrhorod", "Миргородский р-н", "Миргородський р-н", "poltava", 50.08, 33.75, "миргородск"),

        // Kirovohrad (4)
        r("r_kir_kropyvnytskyi", "Кропивницкий р-н", "Кропивницький р-н", "kirovohrad", 48.45, 32.32, "кропивницк"),
        r("r_kir_holovanivsk", "Голованевский р-н", "Голованівський р-н", "kirovohrad", 48.42, 30.45, "голованевск"),
        r("r_kir_novoukrainka", "Новоукраинский р-н", "Новоукраїнський р-н", "kirovohrad", 48.45, 31.52, "новоукраинск"),
        r("r_kir_oleksandriia", "Александрийский р-н", "Олександрійський р-н", "kirovohrad", 48.75, 33.25, "александрийск"),

        // Kharkiv (7)
        r("r_kha_kharkiv", "Харьковский р-н", "Харківський р-н", "kharkiv", 50.02, 36.18, "харьковск"),
        r("r_kha_bohodukhiv", "Богодуховский р-н", "Богодухівський р-н", "kharkiv", 50.15, 35.55, "богодуховск"),
        r("r_kha_izium", "Изюмский р-н", "Ізюмський р-н", "kharkiv", 49.25, 37.25, "изюмск"),
        r("r_kha_berestyn", "Берестинский (Красноград) р-н", "Берестинський р-н", "kharkiv", 49.35, 35.55, "красноградск", "берестинск"),
        r("r_kha_kupiansk", "Купянский р-н", "Куп'янський р-н", "kharkiv", 49.75, 37.55, "купянск"),
        r("r_kha_lozova", "Лозовский р-н", "Лозівський р-н", "kharkiv", 48.92, 36.32, "лозовск"),
        r("r_kha_chuhuiv", "Чугуевский р-н", "Чугуївський р-н", "kharkiv", 49.88, 36.85, "чугуевск"),

        // Dnipropetrovsk (7)
        r("r_dni_dnipro", "Днепровский р-н", "Дніпровський р-н", "dnipro", 48.45, 34.95, "днепровск"),
        r("r_dni_kamianske", "Каменский р-н", "Кам'янський р-н", "dnipro", 48.55, 34.15, "каменск"),
        r("r_dni_kryvyi_rih", "Криворожский р-н", "Криворізький р-н", "dnipro", 47.92, 33.42, "криворожск"),
        r("r_dni_nikopol", "Никопольский р-н", "Нікопольський р-н", "dnipro", 47.65, 34.35, "никопольск"),
        r("r_dni_samar", "Самаровский (Новомосковск) р-н", "Самарівський р-н", "dnipro", 48.75, 35.35, "новомосковск", "самар"),
        r("r_dni_pavlohrad", "Павлоградский р-н", "Павлоградський р-н", "dnipro", 48.55, 35.95, "павлоградск"),
        r("r_dni_synelnykove", "Синельниковский р-н", "Синельниківський р-н", "dnipro", 48.15, 36.02, "синельниковск"),

        // Odesa (7)
        r("r_ode_odesa", "Одесский р-н", "Одеський р-н", "odesa", 46.48, 30.65, "одесск", "одеськ"),
        r("r_ode_berezivka", "Березовский р-н", "Березівський р-н", "odesa", 47.22, 30.82, "березовск"),
        r("r_ode_bilhorod", "Белгород-Днестровский р-н", "Білгород-Дністровський р-н", "odesa", 46.10, 30.02, "белгород"),
        r("r_ode_bolhrad", "Болградский р-н", "Болградський р-н", "odesa", 46.02, 29.15, "болградск"),
        r("r_ode_izmail", "Измаильский р-н", "Ізмаїльський р-н", "odesa", 45.45, 29.05, "измаильск"),
        r("r_ode_podilsk", "Подольский р-н", "Подільський р-н", "odesa", 47.78, 29.55, "подольск"),
        r("r_ode_rozdelna", "Раздельнянский р-н", "Роздільнянський р-н", "odesa", 47.05, 29.95, "раздельнянск"),

        // Mykolaiv (4)
        r("r_myk_mykolaiv", "Николаевский р-н", "Миколаївський р-н", "mykolaiv", 46.92, 31.82, "николаевск"),
        r("r_myk_bashtanka", "Баштанский р-н", "Баштанський р-н", "mykolaiv", 47.42, 32.55, "баштанск"),
        r("r_myk_voznesensk", "Вознесенский р-н", "Вознесенський р-н", "mykolaiv", 47.58, 31.32, "вознесенск"),
        r("r_myk_pervomaisk", "Первомайский р-н", "Первомайський р-н", "mykolaiv", 47.95, 30.85, "первомайск"),

        // Kherson (5)
        r("r_khe_kherson", "Херсонский р-н", "Херсонський р-н", "kherson", 46.62, 32.62, "херсонск"),
        r("r_khe_beryslav", "Бериславский р-н", "Бериславський р-н", "kherson", 47.08, 33.42, "бериславск"),
        r("r_khe_henichesk", "Генический р-н", "Генічеський р-н", "kherson", 46.45, 34.62, "геническ"),
        r("r_khe_kakhovka", "Каховский р-н", "Каховський р-н", "kherson", 46.72, 33.65, "каховск"),
        r("r_khe_skadovsk", "Скадовский р-н", "Скадовський р-н", "kherson", 46.22, 32.92, "скадовск"),

        // Zaporizhzhia (5)
        r("r_zap_zaporizhzhia", "Запорожский р-н", "Запорізький р-н", "zaporizhzhia", 47.82, 35.15, "запорожск"),
        r("r_zap_berdiansk", "Бердянский р-н", "Бердянський р-н", "zaporizhzhia", 46.88, 36.52, "бердянск"),
        r("r_zap_vasylivka", "Васильевский р-н", "Василівський р-н", "zaporizhzhia", 47.42, 34.92, "васильевск"),
        r("r_zap_melitopol", "Мелитопольский р-н", "Мелітопольський р-н", "zaporizhzhia", 46.88, 35.35, "мелитопольск"),
        r("r_zap_polohy", "Пологовский р-н", "Пологівський р-н", "zaporizhzhia", 47.45, 36.18, "пологовск"),

        // Donetsk (8)
        r("r_don_donetsk", "Донецкий р-н", "Донецький р-н", "donetsk", 47.95, 38.05, "донецк"),
        r("r_don_bakhmut", "Бахмутский р-н", "Бахмутський р-н", "donetsk", 48.55, 37.98, "бахмутск"),
        r("r_don_volnovakha", "Волновахский р-н", "Волноваський р-н", "donetsk", 47.62, 37.38, "волновахск"),
        r("r_don_horlivka", "Горловский р-н", "Горлівський р-н", "donetsk", 48.28, 38.25, "горловск"),
        r("r_don_kalmiuske", "Кальмиусский р-н", "Кальміуський р-н", "donetsk", 47.55, 38.12, "кальмиусск"),
        r("r_don_kramatorsk", "Краматорский р-н", "Краматорський р-н", "donetsk", 48.72, 37.55, "краматорск"),
        r("r_don_mariupol", "Мариупольский р-н", "Маріупольський р-н", "donetsk", 47.15, 37.45, "мариупольск"),
        r("r_don_pokrovsk", "Покровский р-н", "Покровський р-н", "donetsk", 48.22, 37.18, "покровск"),

        // Luhansk (8)
        r("r_luh_luhansk", "Луганский р-н", "Луганський р-н", "luhansk", 48.55, 39.25, "луганск"),
        r("r_luh_alchevsk", "Алчевский р-н", "Алчевський р-н", "luhansk", 48.45, 38.78, "алчевск"),
        r("r_luh_dovzhansk", "Должанский р-н", "Довжанський р-н", "luhansk", 48.08, 39.62, "должанск"),
        r("r_luh_rovenky", "Ровеньковский р-н", "Ровеньківський р-н", "luhansk", 48.15, 39.25, "ровеньковск"),
        r("r_luh_svatove", "Сватовский р-н", "Сватівський р-н", "luhansk", 49.45, 38.28, "сватовск"),
        r("r_luh_sievier", "Северодонецкий р-н", "Сєвєродонецький р-н", "luhansk", 48.95, 38.52, "северодонецк"),
        r("r_luh_starobilsk", "Старобельский р-н", "Старобільський р-н", "luhansk", 49.35, 39.02, "старобельск"),
        r("r_luh_shchastia", "Счастьенский р-н", "Щастинський р-н", "luhansk", 48.85, 39.32, "счастьенск"),

        // Crimea (10 + Sevastopol)
        r("r_crm_simferopol", "Симферопольский р-н", "Сімферопольський р-н", "crimea", 45.02, 34.05, "симферопольск"),
        r("r_crm_bakhchysarai", "Бахчисарайский р-н", "Бахчисарайський р-н", "crimea", 44.72, 33.78, "бахчисарайск"),
        r("r_crm_bilohirsk", "Белогорский р-н", "Білогірський р-н", "crimea", 45.05, 34.62, "белогорск"),
        r("r_crm_dzhankoi", "Джанкойский р-н", "Джанкойський р-н", "crimea", 45.68, 34.42, "джанкойск"),
        r("r_crm_yevpatoria", "Евпаторийский р-н", "Євпаторійський р-н", "crimea", 45.28, 33.22, "евпаторийск"),
        r("r_crm_kerch", "Керченский р-н", "Керченський р-н", "crimea", 45.28, 36.12, "керченск"),
        r("r_crm_kurman", "Курманский (Красногв.) р-н", "Курманський р-н", "crimea", 45.45, 34.25, "красногвардейск"),
        r("r_crm_perekop", "Перекопский (Краснопер.) р-н", "Перекопський р-н", "crimea", 45.82, 33.68, "перекопск"),
        r("r_crm_feodosia", "Феодосийский р-н", "Феодосійський р-н", "crimea", 45.08, 35.32, "феодосийск"),
        r("r_crm_yalta", "Ялтинский р-н", "Ялтинський р-н", "crimea", 44.52, 34.18, "ялтинск")
    )

    private val kyivLeftBankIds = setOf(
        "r_kyiv_desnianskyi",
        "r_kyiv_dniprovskyi",
        "r_kyiv_darnytskyi"
    )

    private val kyivRightBankPoly = listOf(
        LatLon(50.590, 30.485), LatLon(50.562, 30.548), LatLon(50.515, 30.542),
        LatLon(50.470, 30.528), LatLon(50.442, 30.564), LatLon(50.410, 30.576),
        LatLon(50.365, 30.568), LatLon(50.285, 30.558), LatLon(50.342, 30.492),
        LatLon(50.355, 30.415), LatLon(50.395, 30.352), LatLon(50.438, 30.242),
        LatLon(50.478, 30.282), LatLon(50.505, 30.335), LatLon(50.558, 30.332),
        LatLon(50.582, 30.415)
    )

    private val kyivLeftBankPoly = listOf(
        LatLon(50.562, 30.548), LatLon(50.578, 30.652), LatLon(50.562, 30.728),
        LatLon(50.492, 30.822), LatLon(50.440, 30.772), LatLon(50.398, 30.804),
        LatLon(50.355, 30.718), LatLon(50.258, 30.625), LatLon(50.285, 30.558),
        LatLon(50.365, 30.568), LatLon(50.410, 30.576), LatLon(50.442, 30.564),
        LatLon(50.470, 30.528), LatLon(50.515, 30.542)
    )

    val raions: List<RaionBoundary> by lazy {
        val byOblast = seeds.groupBy { it.oblastId }
        OblastPolygonsData.oblasts.flatMap { oblast ->
            val group = byOblast[oblast.id].orEmpty()
            if (oblast.id == "kyiv_city") {
                val leftSeeds = group.filter { it.id in kyivLeftBankIds }
                val rightSeeds = group.filter { it.id !in kyivLeftBankIds }
                group.map { seed ->
                    val isLeft = seed.id in kyivLeftBankIds
                    val bankPoly = if (isLeft) kyivLeftBankPoly else kyivRightBankPoly
                    val bankPeers = (if (isLeft) leftSeeds else rightSeeds)
                        .filter { it.id != seed.id }
                        .map { LatLon(it.lat, it.lon) }
                    val poly = if (bankPeers.isEmpty()) bankPoly else GeoMath.clipVoronoiToPolygon(
                        bankPoly,
                        LatLon(seed.lat, seed.lon),
                        bankPeers
                    )
                    RaionBoundary(
                        id = seed.id,
                        nameRu = seed.nameRu,
                        nameUk = seed.nameUk,
                        oblastId = oblast.id,
                        center = LatLon(seed.lat, seed.lon),
                        polygon = poly,
                        aliases = seed.aliases
                    )
                }
            } else {
                group.map { seed ->
                    val others = group.filter { it.id != seed.id }.map { LatLon(it.lat, it.lon) }
                    val poly = if (others.isEmpty()) {
                        oblast.polygon
                    } else {
                        GeoMath.clipVoronoiToPolygon(oblast.polygon, LatLon(seed.lat, seed.lon), others)
                    }
                    RaionBoundary(
                        id = seed.id,
                        nameRu = seed.nameRu,
                        nameUk = seed.nameUk,
                        oblastId = oblast.id,
                        center = LatLon(seed.lat, seed.lon),
                        polygon = poly,
                        aliases = seed.aliases
                    )
                }
            }
        }
    }

    fun findRaionById(id: String): RaionBoundary? =
        raions.find { it.id == id }
            ?: if (id == "r_kyiv_city") raions.find { it.id == "r_kyiv_shevchenkivskyi" } else null

    fun kyivDistricts(): List<RaionBoundary> = raions.filter { it.oblastId == "kyiv_city" }

    fun findNearestRaion(coord: LatLon, oblastId: String?): RaionBoundary? {
        val pool = if (oblastId != null) raions.filter { it.oblastId == oblastId } else raions
        val containing = pool.firstOrNull { GeoMath.containsPoint(it.polygon, coord) }
        return containing ?: pool.minByOrNull { GeoMath.distanceKm(it.center, coord) }
    }
}
