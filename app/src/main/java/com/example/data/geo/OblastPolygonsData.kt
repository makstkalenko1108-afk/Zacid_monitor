package com.example.data.geo

/**
 * High-resolution topologically shared polygon boundaries for Ukraine's national border,
 * full Black Sea / Sea of Azov basin, Dnipro cascade reservoirs & estuaries,
 * neighboring European international borders, all 26 administrative regions, and major rivers.
 */
object OblastPolygonsData {

    private fun p(lat: Double, lon: Double) = LatLon(lat, lon)

    /** Stitches consecutive polyline chains while removing duplicate junction vertices. */
    private fun stitch(vararg segments: List<LatLon>): List<LatLon> {
        val out = ArrayList<LatLon>(96)
        for (seg in segments) {
            for (pt in seg) {
                val last = out.lastOrNull()
                if (last == null || last.lat != pt.lat || last.lon != pt.lon) {
                    out.add(pt)
                }
            }
        }
        if (out.size >= 2 && out.first() == out.last()) {
            out.removeAt(out.lastIndex)
        }
        return out
    }

    private fun rev(seg: List<LatLon>): List<LatLon> = seg.asReversed()

    // =========================================================================
    // SHARED OBLAST & INTERNATIONAL TRIPOINTS
    // =========================================================================
    private val jPolBlrVol = p(51.508, 23.615)
    private val jVolRivBlr = p(51.925, 25.055)
    private val jRivZhyBlr = p(51.622, 27.385)
    private val jZhyKyvBlr = p(51.452, 29.420)
    private val jKyvChnBlr = p(51.502, 30.562)
    private val jChnSumRu = p(52.102, 33.480)
    private val jSumKhaRu = p(50.452, 35.420)
    private val jKhaLuhRu = p(49.915, 38.040)
    private val jLuhDonRu = p(47.825, 39.145)

    private val jVolLvivPol = p(50.472, 24.090)
    private val jVolRivLviv = p(50.320, 25.085)
    private val jLvivTerRiv = p(50.105, 25.350)
    private val jRivTerKhm = p(50.080, 26.220)
    private val jRivKhmZhy = p(50.382, 27.250)

    private val jLvivZakPol = p(49.002, 22.562)
    private val jLvivIfrZak = p(48.780, 23.620)
    private val jLvivIfrTer = p(49.420, 24.750)
    private val jIfrTerChv = p(48.620, 25.460)
    private val jTerKhmChv = p(48.550, 26.420)
    private val jZakIfrRom = p(47.940, 24.550)
    private val jIfrChvRom = p(47.742, 24.920)
    private val jChvVinMda = p(48.462, 27.358)

    private val jZhyVinKhm = p(49.550, 27.950)
    private val jKhmVinChv = p(48.470, 27.355)
    private val jZhyKyvVin = p(49.700, 29.550)
    private val jKyvChkVin = p(49.380, 29.920)
    private val jVinOdeMda = p(48.130, 28.480)
    private val jVinKirOde = p(48.100, 29.740)
    private val jVinChkKir = p(48.920, 29.850)

    private val jKyvChnPol = p(50.560, 31.780)
    private val jKyvChkPol = p(49.750, 31.480)
    private val jChnPolSum = p(50.620, 32.950)
    private val jChkPolKir = p(49.120, 32.880)
    private val jPolSumKha = p(50.140, 34.950)
    private val jPolKhaDni = p(49.180, 35.120)
    private val jPolKirDni = p(48.880, 33.680)

    private val jKirOdeMyk = p(47.980, 30.250)
    private val jKirMykDni = p(47.920, 32.950)
    private val jOdeMykSea = p(46.612, 31.180)
    private val jMykKheDni = p(47.420, 33.420)
    private val jMykKheSea = p(46.620, 31.880)

    private val jKhaDniDon = p(48.560, 36.780)
    private val jKhaLuhDon = p(49.060, 37.820)
    private val jDniZapDon = p(47.720, 36.680)
    private val jDniKheZap = p(47.550, 34.480)
    private val jKheZapSea = p(46.460, 35.120)
    private val jKheCrmWest = p(46.120, 33.660)
    private val jKheCrmEast = p(46.170, 34.820)

    // =========================================================================
    // OUTER NATIONAL & COASTLINE BORDER SEGMENTS (clockwise from Volyn-Pol-Blr)
    // =========================================================================
    private val oVolBlr = listOf(
        jPolBlrVol, p(51.56, 23.62), p(51.64, 23.63), p(51.74, 23.66), p(51.82, 23.73),
        p(51.89, 23.82), p(51.94, 23.97), p(51.98, 24.16), p(51.99, 24.38), p(51.98, 24.58),
        p(51.96, 24.78), p(51.94, 24.94), jVolRivBlr
    )
    private val oRivBlr = listOf(
        jVolRivBlr, p(51.94, 25.24), p(51.96, 25.52), p(51.98, 25.82), p(51.96, 26.15),
        p(51.93, 26.42), p(51.90, 26.68), p(51.84, 26.92), p(51.76, 27.14), p(51.68, 27.28),
        jRivZhyBlr
    )
    private val oZhyBlr = listOf(
        jRivZhyBlr, p(51.64, 27.58), p(51.65, 27.88), p(51.65, 28.18), p(51.63, 28.46),
        p(51.60, 28.76), p(51.56, 29.04), p(51.50, 29.26), jZhyKyvBlr
    )
    private val oKyvBlr = listOf(
        jZhyKyvBlr, p(51.47, 29.58), p(51.51, 29.84), p(51.56, 30.08), p(51.54, 30.28),
        p(51.51, 30.44), jKyvChnBlr
    )
    private val oChnNorth = listOf(
        jKyvChnBlr, p(51.64, 30.62), p(51.78, 30.71), p(51.93, 30.82), p(52.08, 30.97),
        p(52.19, 31.16), p(52.27, 31.42), p(52.33, 31.70), p(52.37, 32.00), p(52.39, 32.30),
        p(52.38, 32.64), p(52.36, 32.96), p(52.28, 33.22), p(52.20, 33.37), jChnSumRu
    )
    private val oSumEast = listOf(
        jChnSumRu, p(52.25, 33.64), p(52.27, 33.86), p(52.20, 34.08), p(52.06, 34.24),
        p(51.90, 34.36), p(51.74, 34.50), p(51.58, 34.68), p(51.42, 34.90), p(51.25, 35.10),
        p(51.08, 35.26), p(50.90, 35.40), p(50.72, 35.45), p(50.56, 35.44), jSumKhaRu
    )
    private val oKhaEast = listOf(
        jSumKhaRu, p(50.45, 35.66), p(50.45, 35.94), p(50.42, 36.22), p(50.39, 36.52),
        p(50.36, 36.84), p(50.32, 37.16), p(50.23, 37.46), p(50.11, 37.72), p(49.99, 37.90),
        jKhaLuhRu
    )
    private val oLuhEast = listOf(
        jKhaLuhRu, p(49.97, 38.28), p(49.99, 38.58), p(49.96, 38.86), p(49.89, 39.18),
        p(49.76, 39.52), p(49.59, 39.88), p(49.40, 40.14), p(49.24, 40.24), p(49.06, 40.20),
        p(48.88, 40.08), p(48.70, 39.99), p(48.48, 39.96), p(48.28, 39.86), p(48.08, 39.68),
        p(47.92, 39.42), jLuhDonRu
    )
    private val oDonEastCoast = listOf(
        jLuhDonRu, p(47.66, 38.88), p(47.50, 38.62), p(47.34, 38.42), p(47.18, 38.24),
        p(47.10, 38.08), p(47.07, 37.84), p(47.08, 37.62), p(47.02, 37.42), p(46.91, 37.26),
        p(46.94, 37.08), p(46.84, 36.88)
    )
    private val oZapCoast = listOf(
        p(46.84, 36.88), p(46.63, 36.79), p(46.75, 36.64), p(46.66, 36.32), p(46.58, 35.98),
        p(46.48, 35.62), p(46.33, 35.24), p(46.41, 35.20), jKheZapSea
    )
    private val oKheAzovCoast = listOf(
        jKheZapSea, p(46.25, 34.96), p(46.06, 34.95), jKheCrmEast
    )
    private val oCrmCoast = listOf(
        jKheCrmEast, p(45.92, 34.98), p(45.70, 35.16), p(45.46, 35.34), p(45.30, 35.48),
        p(45.36, 35.72), p(45.43, 35.98), p(45.46, 36.26), p(45.44, 36.58), p(45.34, 36.65),
        p(45.19, 36.55), p(45.10, 36.38), p(45.03, 36.12), p(45.00, 35.84), p(44.96, 35.56),
        p(44.97, 35.34), p(44.84, 35.04), p(44.73, 34.72), p(44.62, 34.42), p(44.48, 34.18),
        p(44.39, 33.92), p(44.38, 33.76), p(44.48, 33.54), p(44.58, 33.40), p(44.66, 33.48),
        p(44.84, 33.56), p(45.06, 33.54), p(45.19, 33.36), p(45.22, 33.14), p(45.28, 32.80),
        p(45.35, 32.49), p(45.49, 32.58), p(45.58, 32.82), p(45.68, 33.04), p(45.78, 33.24),
        p(45.89, 33.44), p(45.97, 33.62), jKheCrmWest
    )
    private val oKheBlackCoast = listOf(
        jKheCrmWest, p(46.09, 33.40), p(46.08, 33.04), p(46.08, 32.72), p(46.14, 32.40),
        p(46.22, 32.02), p(46.24, 31.64), p(46.42, 31.68), p(46.56, 31.54), jMykKheSea
    )
    private val oMykCoast = listOf(
        jMykKheSea, p(46.64, 31.66), p(46.63, 31.42), jOdeMykSea
    )
    private val oOdeCoastAndWest = listOf(
        jOdeMykSea, p(46.56, 30.98), p(46.48, 30.78), p(46.32, 30.68), p(46.12, 30.48),
        p(45.96, 30.32), p(45.82, 30.12), p(45.66, 29.88), p(45.48, 29.74), p(45.34, 29.70),
        p(45.20, 29.54), p(45.22, 29.18), p(45.22, 28.82), p(45.27, 28.50), p(45.44, 28.20),
        p(45.64, 28.44), p(45.84, 28.68), p(46.03, 28.94), p(46.23, 29.18), p(46.39, 29.52),
        p(46.46, 29.88), p(46.66, 29.98), p(46.84, 29.76), p(47.06, 29.42), p(47.28, 29.16),
        p(47.52, 28.98), p(47.78, 28.88), p(47.98, 28.70), jVinOdeMda
    )
    private val oVinMda = listOf(
        jVinOdeMda, p(48.18, 28.34), p(48.27, 28.14), p(48.38, 27.94), p(48.45, 27.68),
        jChvVinMda
    )
    private val oChvWest = listOf(
        jChvVinMda, p(48.38, 27.26), p(48.24, 27.18), p(48.14, 26.76), p(48.06, 26.32),
        p(47.96, 25.92), p(47.84, 25.52), p(47.74, 25.15), jIfrChvRom
    )
    private val oIfrRom = listOf(
        jIfrChvRom, p(47.78, 24.78), p(47.86, 24.66), jZakIfrRom
    )
    private val oZakWest = listOf(
        jZakIfrRom, p(47.92, 24.34), p(47.94, 24.06), p(47.97, 23.78), p(48.05, 23.44),
        p(48.10, 23.12), p(48.13, 22.82), p(48.24, 22.46), p(48.42, 22.14), p(48.59, 22.16),
        p(48.75, 22.27), p(48.89, 22.40), jLvivZakPol
    )
    private val oLvivPol = listOf(
        jLvivZakPol, p(49.16, 22.64), p(49.36, 22.76), p(49.58, 22.90), p(49.78, 23.06),
        p(49.98, 23.24), p(50.16, 23.46), p(50.32, 23.76), jVolLvivPol
    )
    private val oVolPol = listOf(
        jVolLvivPol, p(50.62, 24.10), p(50.82, 24.04), p(51.02, 23.88), p(51.22, 23.76),
        p(51.38, 23.66), jPolBlrVol
    )

    // =========================================================================
    // SHARED INTERNAL OBLAST-TO-OBLAST BORDERS (high-resolution contours)
    // =========================================================================
    private val eVolRiv = listOf(
        jVolRivBlr, p(51.78, 25.26), p(51.58, 25.38), p(51.38, 25.44), p(51.18, 25.46),
        p(50.96, 25.56), p(50.74, 25.72), p(50.56, 25.52), p(50.42, 25.28), jVolRivLviv
    )
    private val eVolLviv = listOf(
        jVolRivLviv, p(50.38, 24.88), p(50.42, 24.64), p(50.46, 24.38), jVolLvivPol
    )
    private val eRivZhy = listOf(
        jRivZhyBlr, p(51.42, 27.36), p(51.20, 27.28), p(50.98, 27.18), p(50.78, 27.08),
        p(50.62, 27.22), p(50.48, 27.24), jRivKhmZhy
    )
    private val eRivKhm = listOf(
        jRivKhmZhy, p(50.32, 27.02), p(50.25, 26.78), p(50.22, 26.52), p(50.14, 26.36),
        jRivTerKhm
    )
    private val eRivTer = listOf(
        jRivTerKhm, p(50.12, 25.98), p(50.18, 25.74), p(50.14, 25.52), jLvivTerRiv
    )
    private val eRivLviv = listOf(
        jLvivTerRiv, p(50.20, 25.22), jVolRivLviv
    )

    private val eLvivTer = listOf(
        jLvivTerRiv, p(49.94, 25.26), p(49.78, 25.18), p(49.62, 25.02), p(49.50, 24.88),
        jLvivIfrTer
    )
    private val eLvivIfr = listOf(
        jLvivIfrTer, p(49.36, 24.56), p(49.24, 24.34), p(49.12, 24.08), p(48.98, 23.82),
        jLvivIfrZak
    )
    private val eLvivZak = listOf(
        jLvivIfrZak, p(48.80, 23.38), p(48.86, 23.08), p(48.94, 22.82), jLvivZakPol
    )
    private val eZakIfr = listOf(
        jLvivIfrZak, p(48.62, 23.84), p(48.46, 24.06), p(48.32, 24.28), p(48.14, 24.42),
        jZakIfrRom
    )
    private val eIfrTer = listOf(
        jLvivIfrTer, p(49.28, 24.92), p(49.14, 25.06), p(48.96, 25.18), p(48.78, 25.30),
        jIfrTerChv
    )
    private val eIfrChv = listOf(
        jIfrTerChv, p(48.48, 25.32), p(48.32, 25.18), p(48.14, 25.04), p(47.94, 24.94),
        jIfrChvRom
    )
    private val eTerKhm = listOf(
        jRivTerKhm, p(49.92, 26.24), p(49.70, 26.26), p(49.45, 26.22), p(49.22, 26.26),
        p(48.98, 26.32), p(48.76, 26.38), jTerKhmChv
    )
    private val eTerChv = listOf(
        jTerKhmChv, p(48.56, 26.18), p(48.58, 25.88), p(48.62, 25.66), jIfrTerChv
    )
    private val eKhmChv = listOf(
        jTerKhmChv, p(48.52, 26.64), p(48.50, 26.90), p(48.48, 27.14), jKhmVinChv
    )
    private val eChvVinShort = listOf(
        jKhmVinChv, jChvVinMda
    )

    private val eZhyKhm = listOf(
        jRivKhmZhy, p(50.22, 27.42), p(50.06, 27.58), p(49.88, 27.72), p(49.72, 27.84),
        jZhyVinKhm
    )
    private val eKhmVin = listOf(
        jZhyVinKhm, p(49.42, 27.82), p(49.24, 27.72), p(49.04, 27.64), p(48.86, 27.54),
        p(48.68, 27.44), jKhmVinChv
    )
    private val eZhyKyv = listOf(
        jZhyKyvBlr, p(51.25, 29.46), p(51.02, 29.54), p(50.78, 29.62), p(50.56, 29.66),
        p(50.32, 29.56), p(50.10, 29.44), p(49.88, 29.48), jZhyKyvVin
    )
    private val eZhyVin = listOf(
        jZhyKyvVin, p(49.76, 29.26), p(49.80, 28.92), p(49.74, 28.62), p(49.64, 28.32),
        jZhyVinKhm
    )

    private val eKyvChn = listOf(
        jKyvChnBlr, p(51.34, 30.62), p(51.14, 30.68), p(50.98, 30.88), p(50.84, 31.12),
        p(50.72, 31.36), p(50.62, 31.58), jKyvChnPol
    )
    private val eKyvPol = listOf(
        jKyvChnPol, p(50.42, 31.92), p(50.24, 32.02), p(50.04, 31.88), p(49.88, 31.68),
        jKyvChkPol
    )
    private val eKyvChk = listOf(
        jKyvChkPol, p(49.66, 31.26), p(49.55, 31.02), p(49.42, 30.72), p(49.32, 30.42),
        p(49.34, 30.16), jKyvChkVin
    )
    private val eKyvVin = listOf(
        jKyvChkVin, p(49.48, 29.78), p(49.60, 29.66), jZhyKyvVin
    )

    private val eChnSum = listOf(
        jChnSumRu, p(51.92, 33.24), p(51.72, 33.10), p(51.48, 33.04), p(51.24, 33.08),
        p(51.00, 33.08), p(50.80, 33.02), jChnPolSum
    )
    private val eChnPol = listOf(
        jChnPolSum, p(50.56, 32.68), p(50.48, 32.38), p(50.52, 32.06), jKyvChnPol
    )
    private val eSumPol = listOf(
        jChnPolSum, p(50.52, 33.28), p(50.42, 33.64), p(50.32, 33.98), p(50.24, 34.34),
        p(50.18, 34.66), jPolSumKha
    )
    private val eSumKha = listOf(
        jPolSumKha, p(50.26, 35.14), p(50.36, 35.28), jSumKhaRu
    )

    private val eVinChk = listOf(
        jKyvChkVin, p(49.26, 29.96), p(49.12, 29.92), p(49.00, 29.88), jVinChkKir
    )
    private val eVinKir = listOf(
        jVinChkKir, p(48.74, 29.86), p(48.52, 29.84), p(48.32, 29.78), jVinKirOde
    )
    private val eVinOde = listOf(
        jVinKirOde, p(48.10, 29.42), p(48.12, 29.08), p(48.13, 28.78), jVinOdeMda
    )

    private val eChkPol = listOf(
        jKyvChkPol, p(49.76, 31.82), p(49.72, 32.16), p(49.58, 32.48), p(49.40, 32.72),
        p(49.24, 32.84), jChkPolKir
    )
    private val eChkKir = listOf(
        jChkPolKir, p(49.06, 32.54), p(48.98, 32.18), p(48.88, 31.76), p(48.74, 31.34),
        p(48.64, 30.92), p(48.66, 30.48), p(48.76, 30.12), jVinChkKir
    )

    private val ePolKha = listOf(
        jPolSumKha, p(49.96, 35.12), p(49.76, 35.22), p(49.54, 35.24), p(49.34, 35.18),
        jPolKhaDni
    )
    private val ePolDni = listOf(
        jPolKhaDni, p(49.06, 34.78), p(48.96, 34.42), p(48.90, 34.04), jPolKirDni
    )
    private val ePolKir = listOf(
        jPolKirDni, p(48.96, 33.42), p(49.04, 33.16), jChkPolKir
    )

    private val eKhaLuh = listOf(
        jKhaLuhRu, p(49.72, 37.98), p(49.50, 37.98), p(49.28, 37.90), jKhaLuhDon
    )
    private val eKhaDon = listOf(
        jKhaLuhDon, p(48.96, 37.54), p(48.84, 37.26), p(48.70, 37.00), jKhaDniDon
    )
    private val eKhaDni = listOf(
        jKhaDniDon, p(48.68, 36.46), p(48.80, 36.10), p(48.94, 35.72), p(49.06, 35.42),
        jPolKhaDni
    )

    private val eLuhDon = listOf(
        jKhaLuhDon, p(48.82, 38.12), p(48.58, 38.32), p(48.36, 38.52), p(48.16, 38.74),
        p(47.98, 38.94), jLuhDonRu
    )

    private val eDonZap = listOf(
        jDniZapDon, p(47.52, 36.74), p(47.30, 36.82), p(47.08, 36.86), p(46.84, 36.88)
    )
    private val eDniDon = listOf(
        jKhaDniDon, p(48.36, 36.78), p(48.14, 36.76), p(47.94, 36.72), jDniZapDon
    )
    private val eDniZap = listOf(
        jDniZapDon, p(47.84, 36.32), p(47.98, 35.92), p(48.06, 35.48), p(48.02, 35.02),
        p(47.80, 34.72), jDniKheZap
    )
    private val eDniKhe = listOf(
        jDniKheZap, p(47.52, 34.14), p(47.46, 33.78), jMykKheDni
    )
    private val eDniMyk = listOf(
        jMykKheDni, p(47.60, 33.24), p(47.76, 33.08), jKirMykDni
    )
    private val eDniKir = listOf(
        jKirMykDni, p(48.06, 33.14), p(48.24, 33.28), p(48.46, 33.42), p(48.68, 33.54),
        jPolKirDni
    )

    private val eKirMyk = listOf(
        jKirMykDni, p(47.96, 32.56), p(48.02, 32.14), p(48.00, 31.68), p(47.96, 31.20),
        p(47.94, 30.72), jKirOdeMyk
    )
    private val eKirOde = listOf(
        jKirOdeMyk, p(48.04, 30.08), jVinKirOde
    )
    private val eOdeMyk = listOf(
        jKirOdeMyk, p(47.76, 30.48), p(47.50, 30.72), p(47.24, 30.88), p(46.96, 31.02),
        p(46.78, 31.12), jOdeMykSea
    )
    private val eMykKhe = listOf(
        jMykKheDni, p(47.26, 33.22), p(47.10, 32.92), p(46.94, 32.64), p(46.78, 32.34),
        p(46.68, 32.08), jMykKheSea
    )
    private val eZapKhe = listOf(
        jDniKheZap, p(47.30, 34.56), p(47.04, 34.68), p(46.76, 34.90), jKheZapSea
    )
    private val eKheCrm = listOf(
        jKheCrmEast, p(46.08, 34.62), p(45.96, 34.48), p(46.02, 34.08), jKheCrmWest
    )

    // =========================================================================
    // FULL NATIONAL BORDER (complete closed outer outline of Ukraine)
    // =========================================================================
    val nationalBorder: List<LatLon> = stitch(
        oVolBlr, oRivBlr, oZhyBlr, oKyvBlr, oChnNorth,
        oSumEast, oKhaEast, oLuhEast, oDonEastCoast,
        oZapCoast, oKheAzovCoast, oCrmCoast, oKheBlackCoast,
        oMykCoast, oOdeCoastAndWest, oVinMda, oChvWest,
        oIfrRom, oZakWest, oLvivPol, oVolPol
    )

    // =========================================================================
    // NEIGHBORING EUROPEAN INTERNATIONAL BORDERS
    // =========================================================================
    val neighborBorderLines: List<List<LatLon>> = listOf(
        // Poland - Belarus (Bug river north to Lithuania)
        listOf(jPolBlrVol, p(52.08, 23.12), p(52.45, 23.22), p(52.88, 23.78), p(53.55, 23.62), p(54.15, 23.35)),
        // Poland - Slovakia (west along Beskids/Tatras)
        listOf(jLvivZakPol, p(49.18, 22.05), p(49.38, 21.15), p(49.42, 20.15), p(49.52, 18.85)),
        // Slovakia - Hungary (east-west Danube-Tisza divide)
        listOf(p(48.42, 22.15), p(48.38, 21.45), p(48.55, 20.45), p(48.12, 19.35)),
        // Hungary - Romania (Tisza -> Crisana south-west)
        listOf(p(47.98, 23.78), p(47.68, 23.15), p(47.42, 22.42), p(46.85, 21.68), p(46.12, 20.75)),
        // Moldova - Romania (Prut river from Chernivtsi tripoint down to Reni/Danube)
        listOf(p(48.24, 27.18), p(47.92, 27.20), p(47.48, 27.35), p(47.05, 27.85), p(46.48, 28.18), p(45.88, 28.16), p(45.46, 28.22)),
        // Romania - Bulgaria (Danube south from Reni/Tulcea to Black Sea)
        listOf(p(45.22, 28.18), p(44.65, 27.95), p(44.14, 27.32), p(43.92, 27.95), p(43.74, 28.58)),
        // Belarus - Russia (from Hremiach tripoint north through Smolensk/Pskov)
        listOf(jChnSumRu, p(52.42, 33.25), p(52.88, 32.78), p(53.48, 32.25), p(54.25, 31.65), p(55.25, 30.85)),
        // Belarus - Lithuania (north-west)
        listOf(p(54.15, 23.35), p(54.45, 24.45), p(54.92, 25.85)),
        // Russia - Georgia (Greater Caucasus from Black Sea Psou/Sochi east)
        listOf(p(43.39, 40.00), p(43.25, 41.20), p(42.95, 42.65))
    )

    // =========================================================================
    // COMPLETE BLACK SEA & SEA OF AZOV BASIN (never cuts off on pan/zoom out)
    // =========================================================================
    val seaBasinPolygon: List<LatLon> = stitch(
        // West Black Sea shore (Bulgaria / Romania north to Danube Delta)
        listOf(
            p(41.20, 29.12), p(41.98, 28.02), p(42.50, 27.47), p(43.20, 27.92),
            p(43.74, 28.58), p(44.18, 28.66), p(44.89, 29.61), p(45.16, 29.66),
            p(45.46, 28.22)
        ),
        // Northern Ukrainian Black Sea & Crimean coast (west -> east)
        listOf(
            p(45.44, 28.20), p(45.27, 28.50), p(45.22, 28.82), p(45.22, 29.18), p(45.20, 29.54),
            p(45.34, 29.70), p(45.48, 29.74), p(45.66, 29.88), p(45.82, 30.12), p(45.96, 30.32),
            p(46.12, 30.48), p(46.32, 30.68), p(46.48, 30.78), p(46.56, 30.98), jOdeMykSea,
            p(46.63, 31.42), p(46.64, 31.66), jMykKheSea, p(46.56, 31.54), p(46.42, 31.68),
            p(46.24, 31.64), p(46.22, 32.02), p(46.14, 32.40), p(46.08, 32.72), p(46.08, 33.04),
            p(46.09, 33.40), jKheCrmWest,
            p(45.97, 33.62), p(45.89, 33.44), p(45.78, 33.24), p(45.68, 33.04), p(45.58, 32.82),
            p(45.49, 32.58), p(45.35, 32.49), p(45.28, 32.80), p(45.22, 33.14), p(45.19, 33.36),
            p(45.06, 33.54), p(44.84, 33.56), p(44.66, 33.48), p(44.58, 33.40), p(44.48, 33.54),
            p(44.38, 33.76), p(44.39, 33.92), p(44.48, 34.18), p(44.62, 34.42), p(44.73, 34.72),
            p(44.84, 35.04), p(44.97, 35.34), p(44.96, 35.56), p(45.00, 35.84), p(45.03, 36.12),
            p(45.10, 36.38), p(45.19, 36.55), p(45.34, 36.65), p(45.44, 36.58), p(45.46, 36.26),
            p(45.43, 35.98), p(45.36, 35.72), p(45.30, 35.48), p(45.46, 35.34), p(45.70, 35.16),
            p(45.92, 34.98), jKheCrmEast, p(46.06, 34.95), p(46.25, 34.96), jKheZapSea, p(46.41, 35.20),
            p(46.33, 35.24), p(46.48, 35.62), p(46.58, 35.98), p(46.66, 36.32), p(46.75, 36.64),
            p(46.63, 36.79), p(46.84, 36.88), p(46.94, 37.08), p(46.91, 37.26), p(47.02, 37.42),
            p(47.08, 37.62), p(47.07, 37.84), p(47.10, 38.08), p(47.18, 38.24)
        ),
        // East Sea of Azov -> Taman -> Kuban / Caucasus -> Anatolia -> Bosphorus
        listOf(
            p(47.24, 38.92), p(47.12, 39.28), p(46.96, 38.95), p(46.71, 38.27), p(46.52, 37.86),
            p(46.05, 38.15), p(45.65, 37.85), p(45.36, 37.38), p(45.22, 36.72),
            p(45.08, 36.86), p(44.89, 37.31), p(44.72, 37.78), p(44.38, 38.25),
            p(44.08, 39.06), p(43.58, 39.72), p(43.38, 40.02), p(42.85, 41.15),
            p(42.15, 41.66), p(41.65, 41.62), p(41.02, 39.72), p(41.05, 37.85),
            p(42.02, 35.15), p(41.62, 32.35), p(41.20, 29.12)
        )
    )

    // =========================================================================
    // MAJOR WATER RESERVOIRS, ESTUARIES & LAGOONS (distinctive map silhouette!)
    // =========================================================================
    val waterBodies: List<List<LatLon>> = listOf(
        // Київське водосховище (Kyiv Reservoir)
        listOf(
            p(51.14, 30.48), p(51.02, 30.58), p(50.85, 30.56), p(50.68, 30.54),
            p(50.59, 30.50), p(50.59, 30.45), p(50.74, 30.38), p(50.92, 30.36),
            p(51.08, 30.42)
        ),
        // Канівське водосховище (Kaniv Reservoir)
        listOf(
            p(50.34, 30.62), p(50.24, 30.72), p(50.08, 30.92), p(49.94, 31.22),
            p(49.76, 31.48), p(49.74, 31.42), p(49.90, 31.12), p(50.06, 30.82),
            p(50.22, 30.65)
        ),
        // Кременчуцьке водосховище (Kremenchuk Reservoir — iconic wide central lake)
        listOf(
            p(49.64, 31.80), p(49.54, 32.02), p(49.42, 32.34), p(49.30, 32.68),
            p(49.20, 32.98), p(49.08, 33.24), p(49.05, 33.22), p(49.12, 32.92),
            p(49.18, 32.62), p(49.30, 32.28), p(49.46, 31.96), p(49.60, 31.76)
        ),
        // Кам'янське водосховище (Kamianske Reservoir)
        listOf(
            p(49.02, 33.46), p(48.92, 33.78), p(48.78, 34.12), p(48.62, 34.44),
            p(48.53, 34.62), p(48.51, 34.58), p(48.62, 34.34), p(48.78, 33.98),
            p(48.94, 33.62), p(49.00, 33.42)
        ),
        // Дніпровське та Нижньодніпровське русло (Dnipro-Zaporizhzhia-Kakhovka corridor)
        listOf(
            p(47.80, 35.16), p(47.66, 34.96), p(47.56, 34.64), p(47.46, 34.28),
            p(47.26, 33.94), p(47.04, 33.64), p(46.84, 33.40), p(46.82, 33.34),
            p(47.08, 33.58), p(47.34, 33.92), p(47.54, 34.36), p(47.64, 34.86),
            p(47.78, 35.10)
        ),
        // Дніпровсько-Бузький лиман (Dnipro-Bug Estuary)
        listOf(
            p(46.63, 31.56), p(46.66, 31.86), p(46.86, 31.98), p(46.94, 31.98),
            p(46.82, 31.92), p(46.66, 32.16), p(46.62, 32.56), p(46.54, 32.46),
            p(46.56, 32.04), p(46.58, 31.66)
        ),
        // Дністровський лиман (Dniester Estuary)
        listOf(
            p(46.36, 30.14), p(46.30, 30.30), p(46.18, 30.42), p(46.08, 30.46),
            p(46.12, 30.38), p(46.22, 30.22), p(46.32, 30.10)
        ),
        // Сиваш (Syvash Bay lagoons)
        listOf(
            p(46.16, 34.78), p(46.08, 34.88), p(45.88, 34.98), p(45.76, 34.92),
            p(45.88, 34.58), p(45.96, 34.18), p(46.05, 33.92), p(46.10, 34.18),
            p(46.04, 34.52)
        )
    )

    val dniproRiver = RiverPath(
        name = "Дніпро",
        points = listOf(
            p(51.50, 30.56), p(51.24, 30.52), p(50.96, 30.48), p(50.62, 30.50),
            p(50.45, 30.53), p(50.28, 30.65), p(50.10, 30.80), p(49.88, 31.18),
            p(49.72, 31.48), p(49.55, 31.82), p(49.42, 32.10), p(49.24, 32.56),
            p(49.08, 33.12), p(48.94, 33.54), p(48.72, 34.08), p(48.54, 34.58),
            p(48.46, 35.06), p(48.24, 35.14), p(47.96, 35.14), p(47.76, 35.06),
            p(47.55, 34.48), p(47.34, 34.08), p(47.08, 33.68), p(46.78, 33.35),
            p(46.63, 32.62), p(46.52, 32.28)
        )
    )

    val majorRivers: List<RiverPath> = listOf(
        dniproRiver,
        RiverPath(
            name = "Десна",
            points = listOf(
                p(52.28, 33.35), p(52.02, 33.18), p(51.82, 32.96), p(51.62, 32.48),
                p(51.50, 31.78), p(51.46, 31.26), p(51.18, 30.95), p(50.84, 30.76),
                p(50.56, 30.56)
            )
        ),
        RiverPath(
            name = "Дністер",
            points = listOf(
                p(49.28, 22.95), p(49.45, 23.48), p(49.28, 24.08), p(49.14, 24.55),
                p(48.88, 25.12), p(48.66, 25.72), p(48.54, 26.48), p(48.50, 27.18),
                p(48.44, 27.78), p(48.20, 28.45), p(47.62, 29.02), p(46.96, 29.58),
                p(46.42, 30.12), p(46.15, 30.45)
            )
        ),
        RiverPath(
            name = "Південний Буг",
            points = listOf(
                p(49.44, 26.98), p(49.32, 27.72), p(49.22, 28.46), p(48.88, 28.96),
                p(48.54, 29.52), p(48.22, 30.28), p(48.04, 30.85), p(47.56, 31.32),
                p(47.22, 31.72), p(46.97, 31.98), p(46.65, 31.85)
            )
        ),
        RiverPath(
            name = "Сіверський Донець",
            points = listOf(
                p(50.32, 36.92), p(50.06, 36.84), p(49.82, 36.68), p(49.46, 36.85),
                p(49.22, 37.24), p(49.04, 37.68), p(48.92, 38.48), p(48.72, 39.12),
                p(48.58, 39.62)
            )
        )
    )

    // =========================================================================
    // 26 TOPOLOGICALLY INTERLOCKING ADMINISTRATIVE REGIONS
    // =========================================================================
    val oblasts: List<OblastBoundary> = listOf(
        OblastBoundary(
            id = "volyn",
            nameRu = "Волынская область",
            nameUk = "Волинська область",
            shortCode = "ВЛН",
            capitalName = "Луцьк",
            center = p(51.08, 24.82),
            polygon = stitch(oVolBlr, eVolRiv, eVolLviv, oVolPol),
            aliases = listOf("волын", "волин", "волинськ", "volyn", "луцк", "луцьк")
        ),
        OblastBoundary(
            id = "rivne",
            nameRu = "Ровненская область",
            nameUk = "Рівненська область",
            shortCode = "РВН",
            capitalName = "Рівне",
            center = p(51.05, 26.35),
            polygon = stitch(oRivBlr, eRivZhy, eRivKhm, eRivTer, eRivLviv, rev(eVolRiv)),
            aliases = listOf("ровен", "рівнен", "рівненщ", "ровно", "рівне", "rivne")
        ),
        OblastBoundary(
            id = "zhytomyr",
            nameRu = "Житомирская область",
            nameUk = "Житомирська область",
            shortCode = "ЖТМ",
            capitalName = "Житомир",
            center = p(50.65, 28.45),
            polygon = stitch(oZhyBlr, eZhyKyv, eZhyVin, rev(eZhyKhm), rev(eRivZhy)),
            aliases = listOf("житомир", "житомирщ", "zhytomyr", "житомиру")
        ),
        OblastBoundary(
            id = "kyiv_oblast",
            nameRu = "Киевская область",
            nameUk = "Київська область",
            shortCode = "КИЇВ",
            capitalName = "Київ",
            center = p(50.22, 30.48),
            polygon = stitch(oKyvBlr, eKyvChn, eKyvPol, eKyvChk, eKyvVin, rev(eZhyKyv)),
            aliases = listOf("киевск", "київськ", "київській", "київської", "київську", "kyiv oblast", "київщина", "киевщина")
        ),
        OblastBoundary(
            id = "kyiv_city",
            nameRu = "г. Киев",
            nameUk = "м. Київ",
            shortCode = "КВ",
            capitalName = "Київ",
            center = p(50.450, 30.523),
            polygon = listOf(
                p(50.590, 30.485), p(50.562, 30.548), p(50.578, 30.652), p(50.562, 30.728),
                p(50.492, 30.822), p(50.440, 30.772), p(50.398, 30.804), p(50.355, 30.718),
                p(50.258, 30.625), p(50.285, 30.558), p(50.342, 30.492), p(50.355, 30.415),
                p(50.395, 30.352), p(50.438, 30.242), p(50.478, 30.282), p(50.505, 30.335),
                p(50.558, 30.332), p(50.582, 30.415)
            ),
            aliases = listOf("м. київ", "м київ", "місті київ", "місто київ", "г. киев", "киев", "київ", "киева", "києва", "киеву", "києву", "киеве", "києві", "kyiv", "kiev")
        ),
        OblastBoundary(
            id = "chernihiv",
            nameRu = "Черниговская область",
            nameUk = "Чернігівська область",
            shortCode = "ЧРН",
            capitalName = "Чернігів",
            center = p(51.35, 31.88),
            polygon = stitch(oChnNorth, eChnSum, eChnPol, rev(eKyvChn)),
            aliases = listOf("чернигов", "чернігів", "чернігова", "чернігові", "chernihiv", "чернігівщин")
        ),
        OblastBoundary(
            id = "sumy",
            nameRu = "Сумская область",
            nameUk = "Сумська область",
            shortCode = "СУМ",
            capitalName = "Суми",
            center = p(51.05, 34.18),
            polygon = stitch(oSumEast, rev(eSumKha), rev(eSumPol), rev(eChnSum)),
            aliases = listOf("сумск", "сумськ", "сумы", "суми", "сумах", "sumy", "сумщин")
        ),
        OblastBoundary(
            id = "lviv",
            nameRu = "Львовская область",
            nameUk = "Львівська область",
            shortCode = "ЛЬВ",
            capitalName = "Львів",
            center = p(49.72, 23.85),
            polygon = stitch(rev(eVolLviv), rev(eRivLviv), eLvivTer, eLvivIfr, eLvivZak, oLvivPol),
            aliases = listOf("львов", "львів", "львова", "львові", "lviv", "львівщин")
        ),
        OblastBoundary(
            id = "zakarpattia",
            nameRu = "Закарпатская область",
            nameUk = "Закарпатська область",
            shortCode = "ЗКР",
            capitalName = "Ужгород",
            center = p(48.42, 23.22),
            polygon = stitch(rev(eLvivZak), eZakIfr, oZakWest),
            aliases = listOf("закарпат", "закарпатськ", "zakarpattia")
        ),
        OblastBoundary(
            id = "ivano_frankivsk",
            nameRu = "Ивано-Франковская область",
            nameUk = "Івано-Франківська область",
            shortCode = "ІФ",
            capitalName = "Івано-Франківськ",
            center = p(48.72, 24.58),
            polygon = stitch(rev(eLvivIfr), eIfrTer, eIfrChv, oIfrRom, rev(eZakIfr)),
            aliases = listOf("ивано-франков", "івано-франків", "івано франків", "франківщ", "прикарпат")
        ),
        OblastBoundary(
            id = "ternopil",
            nameRu = "Тернопольская область",
            nameUk = "Тернопільська область",
            shortCode = "ТРН",
            capitalName = "Тернопіль",
            center = p(49.42, 25.62),
            polygon = stitch(rev(eRivTer), eTerKhm, eTerChv, rev(eIfrTer), rev(eLvivTer)),
            aliases = listOf("тернопол", "тернопіль", "тернопільщ", "ternopil")
        ),
        OblastBoundary(
            id = "khmelnytskyi",
            nameRu = "Хмельницкая область",
            nameUk = "Хмельницька область",
            shortCode = "ХМЛ",
            capitalName = "Хмельницький",
            center = p(49.48, 26.95),
            polygon = stitch(rev(eRivKhm), eZhyKhm, eKhmVin, rev(eKhmChv), rev(eTerKhm)),
            aliases = listOf("хмельниц", "хмельниць", "хмельнич", "khmelnytskyi")
        ),
        OblastBoundary(
            id = "chernivtsi",
            nameRu = "Черновицкая область",
            nameUk = "Чернівецька область",
            shortCode = "ЧРВ",
            capitalName = "Чернівці",
            center = p(48.26, 25.95),
            polygon = stitch(rev(eTerChv), eKhmChv, eChvVinShort, oChvWest, rev(eIfrChv)),
            aliases = listOf("черновиц", "чернівець", "чернівц", "буковин", "chernivtsi")
        ),
        OblastBoundary(
            id = "vinnytsia",
            nameRu = "Винницкая область",
            nameUk = "Вінницька область",
            shortCode = "ВНЦ",
            capitalName = "Вінниця",
            center = p(48.92, 28.58),
            polygon = stitch(rev(eZhyVin), rev(eKyvVin), eVinChk, eVinKir, eVinOde, oVinMda, rev(eChvVinShort), rev(eKhmVin)),
            aliases = listOf("винниц", "вінниц", "вінниць", "vinnytsia", "вінниччин", "вінніч", "вінич")
        ),
        OblastBoundary(
            id = "cherkasy",
            nameRu = "Черкасская область",
            nameUk = "Черкаська область",
            shortCode = "ЧРК",
            capitalName = "Черкаси",
            center = p(49.28, 31.35),
            polygon = stitch(rev(eKyvChk), eChkPol, eChkKir, rev(eVinChk)),
            aliases = listOf("черкас", "черкасс", "черкаськ", "cherkasy", "черкащин")
        ),
        OblastBoundary(
            id = "poltava",
            nameRu = "Полтавская область",
            nameUk = "Полтавська область",
            shortCode = "ПЛТ",
            capitalName = "Полтава",
            center = p(49.68, 33.78),
            polygon = stitch(rev(eChnPol), eSumPol, ePolKha, ePolDni, ePolKir, rev(eChkPol), rev(eKyvPol)),
            aliases = listOf("полтав", "полтавськ", "poltava", "полтавщин")
        ),
        OblastBoundary(
            id = "kharkiv",
            nameRu = "Харьковская область",
            nameUk = "Харківська область",
            shortCode = "ХРК",
            capitalName = "Харків",
            center = p(49.65, 36.45),
            polygon = stitch(oKhaEast, eKhaLuh, eKhaDon, eKhaDni, rev(ePolKha), eSumKha),
            aliases = listOf("харьков", "харків", "харкова", "харкові", "kharkiv", "харківщин")
        ),
        OblastBoundary(
            id = "luhansk",
            nameRu = "Луганская область",
            nameUk = "Луганська область",
            shortCode = "ЛУГ",
            capitalName = "Луганськ",
            center = p(49.02, 38.95),
            polygon = stitch(oLuhEast, rev(eLuhDon), rev(eKhaLuh)),
            aliases = listOf("луган", "луганськ", "luhansk", "луганщин")
        ),
        OblastBoundary(
            id = "donetsk",
            nameRu = "Донецкая область",
            nameUk = "Донецька область",
            shortCode = "ДОН",
            capitalName = "Донецьк",
            center = p(48.02, 37.58),
            polygon = stitch(eLuhDon, oDonEastCoast, rev(eDonZap), rev(eDniDon), rev(eKhaDon)),
            aliases = listOf("донецк", "донецьк", "donetsk", "донеччин")
        ),
        OblastBoundary(
            id = "dnipro",
            nameRu = "Днепропетровская область",
            nameUk = "Дніпропетровська область",
            shortCode = "ДНП",
            capitalName = "Дніпро",
            center = p(48.42, 34.85),
            polygon = stitch(rev(ePolDni), rev(eKhaDni), eDniDon, eDniZap, eDniKhe, eDniMyk, eDniKir),
            aliases = listOf("днепропетров", "дніпропетров", "днепр", "дніпр", "дніпропетровщин", "січеслав")
        ),
        OblastBoundary(
            id = "kirovohrad",
            nameRu = "Кировоградская область",
            nameUk = "Кіровоградська область",
            shortCode = "КРП",
            capitalName = "Кропивницький",
            center = p(48.52, 31.85),
            polygon = stitch(rev(eChkKir), rev(ePolKir), rev(eDniKir), eKirMyk, eKirOde, rev(eVinKir)),
            aliases = listOf("кировоград", "кіровоград", "кропивниц", "кіровоградщин", "кропивнич")
        ),
        OblastBoundary(
            id = "odesa",
            nameRu = "Одесская область",
            nameUk = "Одеська область",
            shortCode = "ОДС",
            capitalName = "Одеса",
            center = p(46.85, 29.95),
            polygon = stitch(rev(eVinOde), rev(eKirOde), eOdeMyk, oOdeCoastAndWest),
            aliases = listOf("одес", "одесс", "одеськ", "odesa", "одещин")
        ),
        OblastBoundary(
            id = "mykolaiv",
            nameRu = "Николаевская область",
            nameUk = "Миколаївська область",
            shortCode = "МИК",
            capitalName = "Миколаїв",
            center = p(47.48, 31.78),
            polygon = stitch(rev(eKirMyk), rev(eDniMyk), eMykKhe, oMykCoast, rev(eOdeMyk)),
            aliases = listOf("николаев", "миколаїв", "миколаєв", "mykolaiv", "миколаївщин")
        ),
        OblastBoundary(
            id = "kherson",
            nameRu = "Херсонская область",
            nameUk = "Херсонська область",
            shortCode = "ХРС",
            capitalName = "Херсон",
            center = p(46.68, 33.48),
            polygon = stitch(rev(eDniKhe), rev(eZapKhe), oKheAzovCoast, eKheCrm, oKheBlackCoast, rev(eMykKhe)),
            aliases = listOf("херсон", "херсонськ", "kherson", "херсонщин")
        ),
        OblastBoundary(
            id = "zaporizhzhia",
            nameRu = "Запорожская область",
            nameUk = "Запорізька область",
            shortCode = "ЗПР",
            capitalName = "Запоріжжя",
            center = p(47.35, 35.65),
            polygon = stitch(rev(eDniZap), eDonZap, oZapCoast, eZapKhe),
            aliases = listOf("запорож", "запоріж", "zaporizhzhia", "запорізь")
        ),
        OblastBoundary(
            id = "crimea",
            nameRu = "АР Крым",
            nameUk = "АР Крим",
            shortCode = "КРМ",
            capitalName = "Сімферополь",
            center = p(45.28, 34.25),
            polygon = stitch(oCrmCoast, rev(eKheCrm)),
            aliases = listOf("крым", "крим", "crimea", "севастопол")
        )
    )

    fun findOblastById(id: String): OblastBoundary? = oblasts.find { it.id == id }
}
