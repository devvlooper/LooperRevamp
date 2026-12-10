package com.looper.music.core.theme

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin port of Google's `material-color-utilities` HCT color space and Celebi quantizer,
 * matching Dart's `package:material_color_utilities/material_color_utilities.dart` so artwork
 * extraction, `readableOnDark`, `boostChroma`, and `lyricsActiveColor` produce identical ARGB
 * values on JVM and Android without framework dependencies.
 */
internal object MaterialMathUtils {
    fun sanitizeDegreesDouble(degrees: Double): Double {
        var deg = degrees % 360.0
        if (deg < 0.0) deg += 360.0
        return deg
    }

    fun sanitizeDegreesInt(degrees: Int): Int {
        var deg = degrees % 360
        if (deg < 0) deg += 360
        return deg
    }

    fun differenceDegrees(a: Double, b: Double): Double =
        180.0 - abs(abs(a - b) - 180.0)

    fun matrixMultiply(row: DoubleArray, matrix: Array<DoubleArray>): DoubleArray {
        val a = row[0] * matrix[0][0] + row[1] * matrix[0][1] + row[2] * matrix[0][2]
        val b = row[0] * matrix[1][0] + row[1] * matrix[1][1] + row[2] * matrix[1][2]
        val c = row[0] * matrix[2][0] + row[1] * matrix[2][1] + row[2] * matrix[2][2]
        return doubleArrayOf(a, b, c)
    }

    fun lerp(start: Double, stop: Double, amount: Double): Double =
        (1.0 - amount) * start + amount * stop
}

internal object MaterialColorUtils {
    val SRGB_TO_XYZ = arrayOf(
        doubleArrayOf(0.41233895, 0.35762064, 0.18051042),
        doubleArrayOf(0.2126, 0.7152, 0.0722),
        doubleArrayOf(0.01932141, 0.11916382, 0.95034478),
    )

    val XYZ_TO_SRGB = arrayOf(
        doubleArrayOf(3.2413774792388685, -1.5376652402851851, -0.49885366846268053),
        doubleArrayOf(-0.9691452513005321, 1.8758853451067872, 0.04156585616912061),
        doubleArrayOf(0.05562093689691305, -0.20395524564742123, 1.0571799111220335),
    )

    val WHITE_POINT_D65 = doubleArrayOf(95.047, 100.0, 108.883)

    fun argbFromRgb(red: Int, green: Int, blue: Int): Int =
        (255 shl 24) or ((red and 255) shl 16) or ((green and 255) shl 8) or (blue and 255)

    fun argbFromLinrgb(linrgb: DoubleArray): Int {
        val r = delinearized(linrgb[0])
        val g = delinearized(linrgb[1])
        val b = delinearized(linrgb[2])
        return argbFromRgb(r, g, b)
    }

    fun redFromArgb(argb: Int): Int = (argb shr 16) and 255
    fun greenFromArgb(argb: Int): Int = (argb shr 8) and 255
    fun blueFromArgb(argb: Int): Int = argb and 255

    fun xyzFromArgb(argb: Int): DoubleArray {
        val r = linearized(redFromArgb(argb))
        val g = linearized(greenFromArgb(argb))
        val b = linearized(blueFromArgb(argb))
        return MaterialMathUtils.matrixMultiply(doubleArrayOf(r, g, b), SRGB_TO_XYZ)
    }

    fun argbFromXyz(x: Double, y: Double, z: Double): Int {
        val linearRgb = MaterialMathUtils.matrixMultiply(doubleArrayOf(x, y, z), XYZ_TO_SRGB)
        val r = delinearized(linearRgb[0])
        val g = delinearized(linearRgb[1])
        val b = delinearized(linearRgb[2])
        return argbFromRgb(r, g, b)
    }

    fun lstarFromArgb(argb: Int): Double {
        val y = xyzFromArgb(argb)[1]
        return 116.0 * labF(y / 100.0) - 16.0
    }

    fun yFromLstar(lstar: Double): Double = 100.0 * labInvf((lstar + 16.0) / 116.0)

    fun lstarFromY(y: Double): Double = labF(y / 100.0) * 116.0 - 16.0

    fun linearized(rgbComponent: Int): Double {
        val normalized = rgbComponent / 255.0
        return if (normalized <= 0.040449936) {
            normalized / 12.92 * 100.0
        } else {
            ((normalized + 0.055) / 1.055).pow(2.4) * 100.0
        }
    }

    fun delinearized(rgbComponent: Double): Int {
        val normalized = rgbComponent / 100.0
        val delinearized = if (normalized <= 0.0031308) {
            normalized * 12.92
        } else {
            1.055 * normalized.pow(1.0 / 2.4) - 0.055
        }
        return (delinearized * 255.0).roundToInt().coerceIn(0, 255)
    }

    fun labFromArgb(argb: Int): DoubleArray {
        val e = xyzFromArgb(argb)
        val fx = labF(e[0] / WHITE_POINT_D65[0])
        val fy = labF(e[1] / WHITE_POINT_D65[1])
        val fz = labF(e[2] / WHITE_POINT_D65[2])
        val l = 116.0 * fy - 16.0
        val a = 500.0 * (fx - fy)
        val b = 200.0 * (fy - fz)
        return doubleArrayOf(l, a, b)
    }

    private fun labF(t: Double): Double {
        val e = 216.0 / 24389.0
        val kappa = 24389.0 / 27.0
        return if (t > e) cbrt(t) else (kappa * t + 16.0) / 116.0
    }

    private fun labInvf(ft: Double): Double {
        val e = 216.0 / 24389.0
        val kappa = 24389.0 / 27.0
        val ft3 = ft * ft * ft
        return if (ft3 > e) ft3 else (116.0 * ft - 16.0) / kappa
    }
}

internal class ViewingConditions private constructor(
    val aw: Double,
    val nbb: Double,
    val ncb: Double,
    val c: Double,
    val nc: Double,
    val n: Double,
    val rgbD: DoubleArray,
    val fl: Double,
    val flRoot: Double,
    val z: Double,
) {
    companion object {
        val DEFAULT: ViewingConditions = make(
            whitePoint = MaterialColorUtils.WHITE_POINT_D65,
            adaptingLuminance = (200.0 / PI) * MaterialColorUtils.yFromLstar(50.0) / 100.0,
            backgroundLstar = 50.0,
            surround = 2.0,
            discountingIlluminant = false,
        )

        fun make(
            whitePoint: DoubleArray,
            adaptingLuminance: Double,
            backgroundLstar: Double,
            surround: Double,
            discountingIlluminant: Boolean,
        ): ViewingConditions {
            val lstar = max(0.1, backgroundLstar)
            val matrix = Cam16.XYZ_TO_CAM16RGB
            val rW = whitePoint[0] * matrix[0][0] + whitePoint[1] * matrix[0][1] + whitePoint[2] * matrix[0][2]
            val gW = whitePoint[0] * matrix[1][0] + whitePoint[1] * matrix[1][1] + whitePoint[2] * matrix[1][2]
            val bW = whitePoint[0] * matrix[2][0] + whitePoint[1] * matrix[2][1] + whitePoint[2] * matrix[2][2]
            val f = 0.8 + surround / 10.0
            val c = if (f >= 0.9) {
                MaterialMathUtils.lerp(0.59, 0.69, (f - 0.9) * 10.0)
            } else {
                MaterialMathUtils.lerp(0.525, 0.59, (f - 0.8) * 10.0)
            }
            var d = if (discountingIlluminant) {
                1.0
            } else {
                f * (1.0 - (1.0 / 3.6) * exp((-adaptingLuminance - 42.0) / 92.0))
            }
            d = d.coerceIn(0.0, 1.0)
            val nc = f
            val rgbD = doubleArrayOf(
                d * (100.0 / rW) + 1.0 - d,
                d * (100.0 / gW) + 1.0 - d,
                d * (100.0 / bW) + 1.0 - d,
            )
            val k = 1.0 / (5.0 * adaptingLuminance + 1.0)
            val k4 = k * k * k * k
            val k4F = 1.0 - k4
            val fl = k4 * adaptingLuminance + 0.1 * k4F * k4F * cbrt(5.0 * adaptingLuminance)
            val n = MaterialColorUtils.yFromLstar(lstar) / whitePoint[1]
            val z = 1.48 + sqrt(n)
            val nbb = 0.725 / n.pow(0.2)
            val ncb = nbb
            val rgbAFactors = doubleArrayOf(
                (fl * rgbD[0] * rW / 100.0).pow(0.42),
                (fl * rgbD[1] * gW / 100.0).pow(0.42),
                (fl * rgbD[2] * bW / 100.0).pow(0.42),
            )
            val rgbA = doubleArrayOf(
                400.0 * rgbAFactors[0] / (rgbAFactors[0] + 27.13),
                400.0 * rgbAFactors[1] / (rgbAFactors[1] + 27.13),
                400.0 * rgbAFactors[2] / (rgbAFactors[2] + 27.13),
            )
            val aw = (2.0 * rgbA[0] + rgbA[1] + 0.05 * rgbA[2]) * nbb
            return ViewingConditions(
                aw = aw,
                nbb = nbb,
                ncb = ncb,
                c = c,
                nc = nc,
                n = n,
                rgbD = rgbD,
                fl = fl,
                flRoot = fl.pow(0.25),
                z = z,
            )
        }
    }
}

internal class Cam16 private constructor(
    val hue: Double,
    val chroma: Double,
    val j: Double,
    val q: Double,
    val m: Double,
    val s: Double,
    val jstar: Double,
    val astar: Double,
    val bstar: Double,
) {
    fun viewed(vc: ViewingConditions): Int {
        val alpha = if (chroma == 0.0 || j == 0.0) 0.0 else chroma / sqrt(j / 100.0)
        val t = (alpha / (1.64 - 0.29.pow(vc.n)).pow(0.73)).pow(1.0 / 0.9)
        val hRad = Math.toRadians(hue)
        val eHue = 0.25 * (cos(hRad + 2.0) + 3.8)
        val ac = vc.aw * (j / 100.0).pow(1.0 / vc.c / vc.z)
        val p1 = eHue * (50000.0 / 13.0) * vc.nc * vc.ncb
        val p2 = ac / vc.nbb
        val hSin = sin(hRad)
        val hCos = cos(hRad)
        val gamma = 23.0 * (p2 + 0.305) * t / (23.0 * p1 + 11.0 * t * hCos + 108.0 * t * hSin)
        val a = gamma * hCos
        val b = gamma * hSin
        val rA = (460.0 * p2 + 451.0 * a + 288.0 * b) / 1403.0
        val gA = (460.0 * p2 - 891.0 * a - 261.0 * b) / 1403.0
        val bA = (460.0 * p2 - 220.0 * a - 6300.0 * b) / 1403.0

        val rCBase = max(0.0, (27.13 * abs(rA)) / (400.0 - abs(rA)))
        val rC = sign(rA) * (100.0 / vc.fl) * rCBase.pow(1.0 / 0.42)
        val gCBase = max(0.0, (27.13 * abs(gA)) / (400.0 - abs(gA)))
        val gC = sign(gA) * (100.0 / vc.fl) * gCBase.pow(1.0 / 0.42)
        val bCBase = max(0.0, (27.13 * abs(bA)) / (400.0 - abs(bA)))
        val bC = sign(bA) * (100.0 / vc.fl) * bCBase.pow(1.0 / 0.42)

        val rF = rC / vc.rgbD[0]
        val gF = gC / vc.rgbD[1]
        val bF = bC / vc.rgbD[2]

        val matrix = CAM16RGB_TO_XYZ
        val x = rF * matrix[0][0] + gF * matrix[0][1] + bF * matrix[0][2]
        val y = rF * matrix[1][0] + gF * matrix[1][1] + bF * matrix[1][2]
        val z = rF * matrix[2][0] + gF * matrix[2][1] + bF * matrix[2][2]
        return MaterialColorUtils.argbFromXyz(x, y, z)
    }

    companion object {
        val XYZ_TO_CAM16RGB = arrayOf(
            doubleArrayOf(0.401288, 0.650173, -0.051461),
            doubleArrayOf(-0.250268, 1.204414, 0.045854),
            doubleArrayOf(-0.002079, 0.048952, 0.953127),
        )

        val CAM16RGB_TO_XYZ = arrayOf(
            doubleArrayOf(1.8620678, -1.0112547, 0.14918678),
            doubleArrayOf(0.38752654, 0.62144744, -0.00897398),
            doubleArrayOf(-0.01584150, -0.03412294, 1.04996444),
        )

        fun fromInt(argb: Int): Cam16 = fromIntInViewingConditions(argb, ViewingConditions.DEFAULT)

        fun fromIntInViewingConditions(argb: Int, vc: ViewingConditions): Cam16 {
            val xyz = MaterialColorUtils.xyzFromArgb(argb)
            return fromXyzInViewingConditions(xyz[0], xyz[1], xyz[2], vc)
        }

        fun fromXyzInViewingConditions(
            x: Double,
            y: Double,
            z: Double,
            vc: ViewingConditions,
        ): Cam16 {
            val matrix = XYZ_TO_CAM16RGB
            val rT = x * matrix[0][0] + y * matrix[0][1] + z * matrix[0][2]
            val gT = x * matrix[1][0] + y * matrix[1][1] + z * matrix[1][2]
            val bT = x * matrix[2][0] + y * matrix[2][1] + z * matrix[2][2]

            val rD = vc.rgbD[0] * rT
            val gD = vc.rgbD[1] * gT
            val bD = vc.rgbD[2] * bT

            val rAF = (vc.fl * abs(rD) / 100.0).pow(0.42)
            val gAF = (vc.fl * abs(gD) / 100.0).pow(0.42)
            val bAF = (vc.fl * abs(bD) / 100.0).pow(0.42)

            val rA = sign(rD) * 400.0 * rAF / (rAF + 27.13)
            val gA = sign(gD) * 400.0 * gAF / (gAF + 27.13)
            val bA = sign(bD) * 400.0 * bAF / (bAF + 27.13)

            val a = (11.0 * rA + -12.0 * gA + bA) / 11.0
            val b = (rA + gA - 2.0 * bA) / 9.0
            val u = (20.0 * rA + 20.0 * gA + 21.0 * bA) / 20.0
            val p2 = (40.0 * rA + 20.0 * gA + bA) / 20.0

            val atan2 = atan2(b, a)
            val atanDegrees = Math.toDegrees(atan2)
            val hue = MaterialMathUtils.sanitizeDegreesDouble(atanDegrees)
            val hueRadians = Math.toRadians(hue)

            val ac = p2 * vc.nbb
            val j = 100.0 * (ac / vc.aw).pow(vc.c * vc.z)
            val q = (4.0 / vc.c) * sqrt(j / 100.0) * (vc.aw + 4.0) * vc.flRoot

            val huePrime = if (hue < 20.14) hue + 360.0 else hue
            val eHue = 0.25 * (cos(Math.toRadians(huePrime) + 2.0) + 3.8)
            val p1 = (50000.0 / 13.0) * eHue * vc.nc * vc.ncb
            val t = p1 * hypot(a, b) / (u + 0.305)
            val alpha = t.pow(0.9) * (1.64 - 0.29.pow(vc.n)).pow(0.73)
            val c = alpha * sqrt(j / 100.0)
            val m = c * vc.flRoot
            val s = 50.0 * sqrt((alpha * vc.c) / (vc.aw + 4.0))
            val jstar = (1.0 + 100.0 * 0.007) * j / (1.0 + 0.007 * j)
            val mstar = (1.0 / 0.0228) * ln(1.0 + 0.0228 * m)
            val astar = mstar * cos(hueRadians)
            val bstar = mstar * sin(hueRadians)
            return Cam16(hue, c, j, q, m, s, jstar, astar, bstar)
        }
    }
}

internal object HctSolver {
    private val SCALED_DISCOUNT_FROM_LINRGB = arrayOf(
        doubleArrayOf(0.001200833568784504, 0.002389694492170889, 0.0002795742885861124),
        doubleArrayOf(0.0005891086651375999, 0.0029785502573438758, 0.0003270666104008398),
        doubleArrayOf(0.00010146692491640572, 0.0005364214359186694, 0.0032979401770712076),
    )

    private val LINRGB_FROM_SCALED_DISCOUNT = arrayOf(
        doubleArrayOf(1373.2198709594231, -1100.4251190754821, -7.278681089101213),
        doubleArrayOf(-271.815969077903, 559.6580465940733, -32.46047482791194),
        doubleArrayOf(1.9622899599665666, -57.173814538844006, 308.7233197812385),
    )

    private val Y_FROM_LINRGB = doubleArrayOf(0.2126, 0.7152, 0.0722)

    private val CRITICAL_PLANES = doubleArrayOf(
        0.015176349177441876, 0.045529047532325624, 0.07588174588720938,
        0.10623444424209313, 0.13658714259697685, 0.16693984095186062,
        0.19729253930674434, 0.2276452376616281, 0.2579979360165119,
        0.28835063437139563, 0.3188300904430532, 0.350925934958123,
        0.3848314933096426, 0.42057480301049466, 0.458183274052838,
        0.4976837250274023, 0.5391024159806381, 0.5824650784040898,
        0.6277969426914107, 0.6751227633498623, 0.7244668422128921,
        0.775853049866786, 0.829304845476233, 0.8848452951698498,
        0.942497089126609, 1.0022825574869039, 1.0642236851973577,
        1.1283421258858297, 1.1946592148522128, 1.2631959812511864,
        1.3339731595349034, 1.407011200216447, 1.4823302800086415,
        1.5599503113873272, 1.6398909516233677, 1.7221716113234105,
        1.8068114625156377, 1.8938294463134073, 1.9832442801866852,
        2.075074464868551, 2.1693382909216234, 2.2660538449872063,
        2.36523901573795, 2.4669114995532007, 2.5710888059345764,
        2.6777882626779785, 2.7870270208169257, 2.898822059350997,
        3.0131901897720907, 3.1301480604002863, 3.2497121605402226,
        3.3718988244681087, 3.4967242352587946, 3.624204428461639,
        3.754355295633311, 3.887192587735158, 4.022731918402185,
        4.160988767090289, 4.301978482107941, 4.445716283538092,
        4.592217266055746, 4.741496401646282, 4.893568542229298,
        5.048448422192488, 5.20615066083972, 5.3666897647573375,
        5.5300801301023865, 5.696336044816294, 5.865471690767354,
        6.037501145825082, 6.212438385869475, 6.390297286737924,
        6.571091626112461, 6.7548350853498045, 6.941541251256611,
        7.131223617812143, 7.323895587840543, 7.5195704746346665,
        7.7182615035334345, 7.919981813454504, 8.124744458384042,
        8.332562408825165, 8.543448553206703, 8.757415699253682,
        8.974476575321063, 9.194643831691977, 9.417930041841839,
        9.644347703669503, 9.873909240696694, 10.106627003236781,
        10.342513269534024, 10.58158024687427, 10.8238400726681,
        11.069304815507364, 11.317986476196008, 11.569896988756009,
        11.825048221409341, 12.083451977536606, 12.345119996613247,
        12.610063955123938, 12.878295467455942, 13.149826086772048,
        13.42466730586372, 13.702830557985108, 13.984327217668513,
        14.269168601521828, 14.55736596900856, 14.848930523210871,
        15.143873411576273, 15.44220572664832, 15.743938506781891,
        16.04908273684337, 16.35764934889634, 16.66964922287304,
        16.985093187232053, 17.30399201960269, 17.62635644741625,
        17.95219714852476, 18.281524751807332, 18.614349837764564,
        18.95068293910138, 19.290534541298456, 19.633915083172692,
        19.98083495742689, 20.331304511189067, 20.685334046541502,
        21.042933821039977, 21.404114048223256, 21.76888489811322,
        22.137256497705877, 22.50923893145328, 22.884842241736916,
        23.264076429332462, 23.6469514538663, 24.033477234264016,
        24.42366364919083, 24.817520537484558, 25.21505769858089,
        25.61628489293138, 26.021211842414342, 26.429848230738664,
        26.842203703840827, 27.258287870275353, 27.678110301598522,
        28.10168053274597, 28.529008062403893, 28.96010235337422,
        29.39497283293396, 29.83362889318845, 30.276079891419332,
        30.722335150426627, 31.172403958865512, 31.62629557157785,
        32.08401920991837, 32.54558406207592, 33.010999283389665,
        33.4802739966603, 33.953417292456834, 34.430438229418264,
        34.911345834551085, 35.39614910352207, 35.88485700094671,
        36.37747846067349, 36.87402238606382, 37.37449765026789,
        37.87891309649659, 38.38727753828926, 38.89959975977785,
        39.41588851594697, 39.93615253289054, 40.460400508064545,
        40.98864111053629, 41.520882981230194, 42.05713473317016,
        42.597404951718396, 43.141702194811224, 43.6900349931913,
        44.24241185063697, 44.798841244188324, 45.35933162437017,
        45.92389141541209, 46.49252901546552, 47.065252796817916,
        47.64207110610409, 48.22299226451468, 48.808024568002054,
        49.3971762874833, 49.9904556690408, 50.587870934119984,
        51.189430279724725, 51.79514187861014, 52.40501387947288,
        53.0190544071392, 53.637271562750364, 54.259673423945976,
        54.88626804504493, 55.517063457223934, 56.15206766869424,
        56.79128866487574, 57.43473440856916, 58.08241284012621,
        58.734331877617365, 59.39049941699807, 60.05092333227251,
        60.715611475655585, 61.38457167773311, 62.057811747619894,
        62.7353394731159, 63.417162620860914, 64.10328893648692,
        64.79372614476921, 65.48848194977529, 66.18756403501224,
        66.89098006357258, 67.59873767827808, 68.31084450182222,
        69.02730813691093, 69.74813616640164, 70.47333615344107,
        71.20291564160104, 71.93688215501312, 72.67524319850172,
        73.41800625771542, 74.16517879925733, 74.9167682708136,
        75.67278210128072, 76.43322770089146, 77.1981124613393,
        77.96744375590167, 78.74122893956174, 79.51947534912904,
        80.30219030335869, 81.08938110306934, 81.88105503125999,
        82.67721935322541, 83.4778813166706, 84.28304815182372,
        85.09272707154808, 85.90692527145302, 86.72564993000343,
        87.54890820862819, 88.3767072518277, 89.2090541872801,
        90.04595612594655, 90.88742016217518, 91.73345337380438,
        92.58406282226491, 93.43925555268066, 94.29903859396902,
        95.16341895893969, 96.03240364439274, 96.9059996312159,
        97.78421388448044, 98.6670533535366, 99.55452497210776,
    )

    fun solveToInt(hueDegrees: Double, chroma: Double, lstar: Double): Int {
        if (chroma < 0.0001 || lstar < 0.0001 || lstar > 99.9999) {
            return MaterialColorUtils.argbFromLstar(lstar)
        }
        val hueRadians = Math.toRadians(MaterialMathUtils.sanitizeDegreesDouble(hueDegrees))
        val y = MaterialColorUtils.yFromLstar(lstar)
        val exactAnswer = findResultByJ(hueRadians, chroma, y)
        if (exactAnswer != 0) return exactAnswer
        val linrgb = bisectToLimit(y, hueRadians)
        return MaterialColorUtils.argbFromLinrgb(linrgb)
    }

    private fun MaterialColorUtils.argbFromLstar(lstar: Double): Int {
        val y = yFromLstar(lstar)
        val component = delinearized(y)
        return argbFromRgb(component, component, component)
    }

    private fun sanitizeRadians(angle: Double): Double =
        (angle + PI * 8) % (PI * 2)

    private fun trueDelinearize(rgbComponent: Double): Double {
        val normalized = rgbComponent / 100.0
        val delinearized = if (normalized <= 0.0031308) {
            normalized * 12.92
        } else {
            1.055 * normalized.pow(1.0 / 2.4) - 0.055
        }
        return delinearized * 255.0
    }

    private fun chromaticAdaptation(component: Double): Double {
        val af = (abs(component)).pow(0.42)
        return sign(component) * 400.0 * af / (af + 27.13)
    }

    private fun inverseChromaticAdaptation(adapted: Double): Double {
        val adaptedAbs = abs(adapted)
        val base = max(0.0, 27.13 * adaptedAbs / (400.0 - adaptedAbs))
        return sign(adapted) * base.pow(1.0 / 0.42)
    }

    private fun hueOf(linrgb: DoubleArray): Double {
        val scaledDiscount = MaterialMathUtils.matrixMultiply(linrgb, SCALED_DISCOUNT_FROM_LINRGB)
        val rA = chromaticAdaptation(scaledDiscount[0])
        val gA = chromaticAdaptation(scaledDiscount[1])
        val bA = chromaticAdaptation(scaledDiscount[2])
        val a = (11.0 * rA + -12.0 * gA + bA) / 11.0
        val b = (rA + gA - 2.0 * bA) / 9.0
        return atan2(b, a)
    }

    private fun areInCyclicOrder(a: Double, b: Double, c: Double): Boolean {
        val deltaAB = sanitizeRadians(b - a)
        val deltaAC = sanitizeRadians(c - a)
        return deltaAB < deltaAC
    }

    private fun intercept(source: Double, mid: Double, target: Double): Double =
        (mid - source) / (target - source)

    private fun lerpPoint(source: DoubleArray, t: Double, target: DoubleArray): DoubleArray =
        doubleArrayOf(
            source[0] + (target[0] - source[0]) * t,
            source[1] + (target[1] - source[1]) * t,
            source[2] + (target[2] - source[2]) * t,
        )

    private fun setCoordinate(
        source: DoubleArray,
        coordinate: Double,
        target: DoubleArray,
        axis: Int,
    ): DoubleArray {
        val t = intercept(source[axis], coordinate, target[axis])
        return lerpPoint(source, t, target)
    }

    private fun isBounded(x: Double): Boolean = x in 0.0..100.0

    private fun nthVertex(y: Double, n: Int): DoubleArray {
        val kR = Y_FROM_LINRGB[0]
        val kG = Y_FROM_LINRGB[1]
        val kB = Y_FROM_LINRGB[2]
        val coordA = if (n % 4 <= 1) 0.0 else 100.0
        val coordB = if (n % 2 == 0) 0.0 else 100.0
        return when {
            n < 4 -> {
                val g = coordA
                val b = coordB
                val r = (y - g * kG - b * kB) / kR
                if (isBounded(r)) doubleArrayOf(r, g, b) else doubleArrayOf(-1.0, -1.0, -1.0)
            }
            n < 8 -> {
                val b = coordA
                val r = coordB
                val g = (y - r * kR - b * kB) / kG
                if (isBounded(g)) doubleArrayOf(r, g, b) else doubleArrayOf(-1.0, -1.0, -1.0)
            }
            else -> {
                val r = coordA
                val g = coordB
                val b = (y - r * kR - g * kG) / kB
                if (isBounded(b)) doubleArrayOf(r, g, b) else doubleArrayOf(-1.0, -1.0, -1.0)
            }
        }
    }

    private fun bisectToSegment(y: Double, targetHue: Double): Array<DoubleArray> {
        var left = doubleArrayOf(-1.0, -1.0, -1.0)
        var right = doubleArrayOf(-1.0, -1.0, -1.0)
        var leftHue = 0.0
        var rightHue = 0.0
        var initialized = false
        var uncut = true
        for (n in 0 until 12) {
            val mid = nthVertex(y, n)
            if (mid[0] < 0.0) continue
            val midHue = hueOf(mid)
            if (!initialized) {
                left = mid
                right = mid
                leftHue = midHue
                rightHue = midHue
                initialized = true
                continue
            }
            if (uncut || areInCyclicOrder(leftHue, midHue, rightHue)) {
                uncut = false
                if (areInCyclicOrder(leftHue, targetHue, midHue)) {
                    right = mid
                    rightHue = midHue
                } else {
                    left = mid
                    leftHue = midHue
                }
            }
        }
        return arrayOf(left, right)
    }

    private fun midpoint(a: DoubleArray, b: DoubleArray): DoubleArray =
        doubleArrayOf((a[0] + b[0]) / 2.0, (a[1] + b[1]) / 2.0, (a[2] + b[2]) / 2.0)

    private fun criticalPlaneBelow(x: Double): Int =
        kotlin.math.floor(x - 0.5).toInt()

    private fun criticalPlaneAbove(x: Double): Int =
        kotlin.math.ceil(x - 0.5).toInt()

    private fun bisectToLimit(y: Double, targetHue: Double): DoubleArray {
        val segment = bisectToSegment(y, targetHue)
        var left = segment[0]
        var leftHue = hueOf(left)
        var right = segment[1]
        for (axis in 0 until 3) {
            if (left[axis] != right[axis]) {
                var lPlane = -1
                var rPlane = 255
                if (left[axis] < right[axis]) {
                    lPlane = criticalPlaneBelow(trueDelinearize(left[axis]))
                    rPlane = criticalPlaneAbove(trueDelinearize(right[axis]))
                } else {
                    lPlane = criticalPlaneAbove(trueDelinearize(left[axis]))
                    rPlane = criticalPlaneBelow(trueDelinearize(right[axis]))
                }
                for (i in 0 until 8) {
                    if (abs(rPlane - lPlane) <= 1) break
                    val mPlane = kotlin.math.floor((lPlane + rPlane) / 2.0).toInt()
                    val midPlaneCoordinate = CRITICAL_PLANES[mPlane]
                    val mid = setCoordinate(left, midPlaneCoordinate, right, axis)
                    val midHue = hueOf(mid)
                    if (areInCyclicOrder(leftHue, targetHue, midHue)) {
                        right = mid
                        rPlane = mPlane
                    } else {
                        left = mid
                        leftHue = midHue
                        lPlane = mPlane
                    }
                }
            }
        }
        return midpoint(left, right)
    }

    private fun inverseChromaticAdaptationVec(adapted: DoubleArray): DoubleArray =
        doubleArrayOf(
            inverseChromaticAdaptation(adapted[0]),
            inverseChromaticAdaptation(adapted[1]),
            inverseChromaticAdaptation(adapted[2]),
        )

    private fun findResultByJ(hueRadians: Double, chroma: Double, y: Double): Int {
        var j = sqrt(y) * 11.0
        val viewingConditions = ViewingConditions.DEFAULT
        val tInnerCoeff = 1.0 / (1.64 - 0.29.pow(viewingConditions.n)).pow(0.73)
        val eHue = 0.25 * (cos(hueRadians + 2.0) + 3.8)
        val p1 = eHue * (50000.0 / 13.0) * viewingConditions.nc * viewingConditions.ncb
        val hSin = sin(hueRadians)
        val hCos = cos(hueRadians)

        for (iterationRound in 0 until 5) {
            val jNormalized = j / 100.0
            val alpha = if (chroma == 0.0 || j == 0.0) 0.0 else chroma / sqrt(jNormalized)
            val t = (alpha * tInnerCoeff).pow(1.0 / 0.9)
            val ac = viewingConditions.aw * jNormalized.pow(1.0 / viewingConditions.c / viewingConditions.z)
            val p2 = ac / viewingConditions.nbb
            val gamma = 23.0 * (p2 + 0.305) * t / (23.0 * p1 + 11.0 * t * hCos + 108.0 * t * hSin)
            val a = gamma * hCos
            val b = gamma * hSin
            val rA = (460.0 * p2 + 451.0 * a + 288.0 * b) / 1403.0
            val gA = (460.0 * p2 - 891.0 * a - 261.0 * b) / 1403.0
            val bA = (460.0 * p2 - 220.0 * a - 6300.0 * b) / 1403.0
            val scaledDiscount = inverseChromaticAdaptationVec(doubleArrayOf(rA, gA, bA))
            val linrgb = MaterialMathUtils.matrixMultiply(scaledDiscount, LINRGB_FROM_SCALED_DISCOUNT)
            if (linrgb[0] < 0.0 || linrgb[1] < 0.0 || linrgb[2] < 0.0) {
                return 0
            }
            val kR = Y_FROM_LINRGB[0]
            val kG = Y_FROM_LINRGB[1]
            val kB = Y_FROM_LINRGB[2]
            val fnj = kR * linrgb[0] + kG * linrgb[1] + kB * linrgb[2]
            if (fnj <= 0.0) return 0
            if (iterationRound == 4 || abs(fnj - y) < 0.002) {
                if (linrgb[0] > 100.01 || linrgb[1] > 100.01 || linrgb[2] > 100.01) {
                    return 0
                }
                return MaterialColorUtils.argbFromLinrgb(linrgb)
            }
            j -= (fnj - y) * j / (2.0 * fnj)
        }
        return 0
    }
}

class Hct private constructor(argb: Int) {
    var hue: Double = 0.0
        private set
    var chroma: Double = 0.0
        private set
    var tone: Double = 0.0
        private set
    private var argb: Int = argb

    init {
        setInternalState(argb)
    }

    fun toInt(): Int = argb

    private fun setInternalState(argb: Int) {
        this.argb = argb
        val cam = Cam16.fromInt(argb)
        hue = cam.hue
        chroma = cam.chroma
        tone = MaterialColorUtils.lstarFromArgb(argb)
    }

    companion object {
        fun from(hue: Double, chroma: Double, tone: Double): Hct =
            Hct(HctSolver.solveToInt(hue, chroma, tone))

        fun fromInt(argb: Int): Hct = Hct(argb)
    }
}

/**
 * Celebi color quantizer (Wu initialization + weighted-squared-means refinement),
 * matching `QuantizerCelebi` in `material_color_utilities`.
 */
internal object QuantizerCelebi {
    fun quantize(pixels: IntArray, maxColors: Int): Map<Int, Int> {
        if (pixels.isEmpty() || maxColors <= 0) return emptyMap()
        val wuResult = QuantizerWu().quantize(pixels, maxColors)
        return QuantizerWsmeans.quantize(pixels, wuResult.keys.toIntArray(), maxColors)
    }
}

private class QuantizerWu {
    private val weights = IntArray(TOTAL_SIZE)
    private val momentsR = IntArray(TOTAL_SIZE)
    private val momentsG = IntArray(TOTAL_SIZE)
    private val momentsB = IntArray(TOTAL_SIZE)
    private val moments = DoubleArray(TOTAL_SIZE)
    private val cubes = Array(MAX_COLORS) { Box() }

    private enum class Direction { RED, GREEN, BLUE }

    private class Box(
        var r0: Int = 0,
        var r1: Int = 0,
        var g0: Int = 0,
        var g1: Int = 0,
        var b0: Int = 0,
        var b1: Int = 0,
        var vol: Int = 0,
    )

    fun quantize(pixels: IntArray, maxColors: Int): Map<Int, Int> {
        constructHistogram(pixels)
        createMoments()
        val colorCount = createBoxes(maxColors)
        val result = LinkedHashMap<Int, Int>(colorCount)
        for (i in 0 until colorCount) {
            val cube = cubes[i]
            val weight = volume(cube, weights)
            if (weight > 0) {
                val r = volume(cube, momentsR) / weight
                val g = volume(cube, momentsG) / weight
                val b = volume(cube, momentsB) / weight
                val argb = (255 shl 24) or ((r and 255) shl 16) or ((g and 255) shl 8) or (b and 255)
                result[argb] = weight
            }
        }
        return result
    }

    private fun constructHistogram(pixels: IntArray) {
        val bitsToRemove = 8 - INDEX_BITS
        for (pixel in pixels) {
            val alpha = (pixel ushr 24) and 255
            if (alpha < 255) continue
            val red = (pixel shr 16) and 255
            val green = (pixel shr 8) and 255
            val blue = pixel and 255
            val iR = (red shr bitsToRemove) + 1
            val iG = (green shr bitsToRemove) + 1
            val iB = (blue shr bitsToRemove) + 1
            val index = getIndex(iR, iG, iB)
            weights[index]++
            momentsR[index] += red
            momentsG[index] += green
            momentsB[index] += blue
            moments[index] += (red * red + green * green + blue * blue).toDouble()
        }
    }

    private fun createMoments() {
        for (r in 1 until SIDE_LENGTH) {
            val area = IntArray(SIDE_LENGTH)
            val areaR = IntArray(SIDE_LENGTH)
            val areaG = IntArray(SIDE_LENGTH)
            val areaB = IntArray(SIDE_LENGTH)
            val area2 = DoubleArray(SIDE_LENGTH)
            for (g in 1 until SIDE_LENGTH) {
                var line = 0
                var lineR = 0
                var lineG = 0
                var lineB = 0
                var line2 = 0.0
                for (b in 1 until SIDE_LENGTH) {
                    val index = getIndex(r, g, b)
                    line += weights[index]
                    lineR += momentsR[index]
                    lineG += momentsG[index]
                    lineB += momentsB[index]
                    line2 += moments[index]

                    area[b] += line
                    areaR[b] += lineR
                    areaG[b] += lineG
                    areaB[b] += lineB
                    area2[b] += line2

                    val prev = getIndex(r - 1, g, b)
                    weights[index] = weights[prev] + area[b]
                    momentsR[index] = momentsR[prev] + areaR[b]
                    momentsG[index] = momentsG[prev] + areaG[b]
                    momentsB[index] = momentsB[prev] + areaB[b]
                    moments[index] = moments[prev] + area2[b]
                }
            }
        }
    }

    private fun createBoxes(maxColorCount: Int): Int {
        cubes[0] = Box(0, INDEX_COUNT, 0, INDEX_COUNT, 0, INDEX_COUNT, 0)
        val volumeVariance = DoubleArray(maxColorCount)
        var next = 0
        var generatedColorCount = maxColorCount
        var i = 1
        while (i < maxColorCount) {
            if (cut(cubes[next], cubes[i])) {
                volumeVariance[next] = if (cubes[next].vol > 1) variance(cubes[next]) else 0.0
                volumeVariance[i] = if (cubes[i].vol > 1) variance(cubes[i]) else 0.0
            } else {
                volumeVariance[next] = 0.0
                i--
            }
            next = 0
            var temp = volumeVariance[0]
            for (j in 1..i) {
                if (volumeVariance[j] > temp) {
                    temp = volumeVariance[j]
                    next = j
                }
            }
            if (temp <= 0.0) {
                generatedColorCount = i + 1
                break
            }
            i++
        }
        return generatedColorCount
    }

    private fun variance(cube: Box): Double {
        val dr = volume(cube, momentsR).toDouble()
        val dg = volume(cube, momentsG).toDouble()
        val db = volume(cube, momentsB).toDouble()
        val xx =
            moments[getIndex(cube.r1, cube.g1, cube.b1)] -
                moments[getIndex(cube.r1, cube.g1, cube.b0)] -
                moments[getIndex(cube.r1, cube.g0, cube.b1)] +
                moments[getIndex(cube.r1, cube.g0, cube.b0)] -
                moments[getIndex(cube.r0, cube.g1, cube.b1)] +
                moments[getIndex(cube.r0, cube.g1, cube.b0)] +
                moments[getIndex(cube.r0, cube.g0, cube.b1)] -
                moments[getIndex(cube.r0, cube.g0, cube.b0)]
        val hypotenuse = dr * dr + dg * dg + db * db
        val vol = volume(cube, weights)
        return xx - hypotenuse / vol
    }

    private fun cut(one: Box, two: Box): Boolean {
        val wholeR = volume(one, momentsR)
        val wholeG = volume(one, momentsG)
        val wholeB = volume(one, momentsB)
        val wholeW = volume(one, weights)

        val maxR = maximize(one, Direction.RED, one.r0 + 1, one.r1, wholeR, wholeG, wholeB, wholeW)
        val maxG = maximize(one, Direction.GREEN, one.g0 + 1, one.g1, wholeR, wholeG, wholeB, wholeW)
        val maxB = maximize(one, Direction.BLUE, one.b0 + 1, one.b1, wholeR, wholeG, wholeB, wholeW)

        val dir: Direction
        val cutLoc: Int
        if (maxR.maximum >= maxG.maximum && maxR.maximum >= maxB.maximum) {
            if (maxR.cutLocation < 0) return false
            dir = Direction.RED
            cutLoc = maxR.cutLocation
        } else if (maxG.maximum >= maxR.maximum && maxG.maximum >= maxB.maximum) {
            dir = Direction.GREEN
            cutLoc = maxG.cutLocation
        } else {
            dir = Direction.BLUE
            cutLoc = maxB.cutLocation
        }

        two.r1 = one.r1
        two.g1 = one.g1
        two.b1 = one.b1
        when (dir) {
            Direction.RED -> {
                one.r1 = cutLoc
                two.r0 = cutLoc
                two.g0 = one.g0
                two.b0 = one.b0
            }
            Direction.GREEN -> {
                one.g1 = cutLoc
                two.r0 = one.r0
                two.g0 = cutLoc
                two.b0 = one.b0
            }
            Direction.BLUE -> {
                one.b1 = cutLoc
                two.r0 = one.r0
                two.g0 = one.g0
                two.b0 = cutLoc
            }
        }
        one.vol = (one.r1 - one.r0) * (one.g1 - one.g0) * (one.b1 - one.b0)
        two.vol = (two.r1 - two.r0) * (two.g1 - two.g0) * (two.b1 - two.b0)
        return true
    }

    private class MaximizeResult(val cutLocation: Int, val maximum: Double)

    private fun maximize(
        cube: Box,
        direction: Direction,
        first: Int,
        last: Int,
        wholeR: Int,
        wholeG: Int,
        wholeB: Int,
        wholeW: Int,
    ): MaximizeResult {
        val bottomR = bottom(cube, direction, momentsR)
        val bottomG = bottom(cube, direction, momentsG)
        val bottomB = bottom(cube, direction, momentsB)
        val bottomW = bottom(cube, direction, weights)

        var maxVal = 0.0
        var cut = -1
        for (i in first until last) {
            var halfR = bottomR + top(cube, direction, i, momentsR)
            var halfG = bottomG + top(cube, direction, i, momentsG)
            var halfB = bottomB + top(cube, direction, i, momentsB)
            var halfW = bottomW + top(cube, direction, i, weights)
            if (halfW == 0) continue

            var temp = (halfR.toDouble() * halfR + halfG.toDouble() * halfG + halfB.toDouble() * halfB) / halfW
            halfR = wholeR - halfR
            halfG = wholeG - halfG
            halfB = wholeB - halfB
            halfW = wholeW - halfW
            if (halfW == 0) continue

            temp += (halfR.toDouble() * halfR + halfG.toDouble() * halfG + halfB.toDouble() * halfB) / halfW
            if (temp > maxVal) {
                maxVal = temp
                cut = i
            }
        }
        return MaximizeResult(cut, maxVal)
    }

    private fun volume(cube: Box, moment: IntArray): Int =
        moment[getIndex(cube.r1, cube.g1, cube.b1)] -
            moment[getIndex(cube.r1, cube.g1, cube.b0)] -
            moment[getIndex(cube.r1, cube.g0, cube.b1)] +
            moment[getIndex(cube.r1, cube.g0, cube.b0)] -
            moment[getIndex(cube.r0, cube.g1, cube.b1)] +
            moment[getIndex(cube.r0, cube.g1, cube.b0)] +
            moment[getIndex(cube.r0, cube.g0, cube.b1)] -
            moment[getIndex(cube.r0, cube.g0, cube.b0)]

    private fun bottom(cube: Box, direction: Direction, moment: IntArray): Int = when (direction) {
        Direction.RED ->
            -moment[getIndex(cube.r0, cube.g1, cube.b1)] +
                moment[getIndex(cube.r0, cube.g1, cube.b0)] +
                moment[getIndex(cube.r0, cube.g0, cube.b1)] -
                moment[getIndex(cube.r0, cube.g0, cube.b0)]
        Direction.GREEN ->
            -moment[getIndex(cube.r1, cube.g0, cube.b1)] +
                moment[getIndex(cube.r1, cube.g0, cube.b0)] +
                moment[getIndex(cube.r0, cube.g0, cube.b1)] -
                moment[getIndex(cube.r0, cube.g0, cube.b0)]
        Direction.BLUE ->
            -moment[getIndex(cube.r1, cube.g1, cube.b0)] +
                moment[getIndex(cube.r1, cube.g0, cube.b0)] +
                moment[getIndex(cube.r0, cube.g1, cube.b0)] -
                moment[getIndex(cube.r0, cube.g0, cube.b0)]
    }

    private fun top(cube: Box, direction: Direction, position: Int, moment: IntArray): Int = when (direction) {
        Direction.RED ->
            moment[getIndex(position, cube.g1, cube.b1)] -
                moment[getIndex(position, cube.g1, cube.b0)] -
                moment[getIndex(position, cube.g0, cube.b1)] +
                moment[getIndex(position, cube.g0, cube.b0)]
        Direction.GREEN ->
            moment[getIndex(cube.r1, position, cube.b1)] -
                moment[getIndex(cube.r1, position, cube.b0)] -
                moment[getIndex(cube.r0, position, cube.b1)] +
                moment[getIndex(cube.r0, position, cube.b0)]
        Direction.BLUE ->
            moment[getIndex(cube.r1, cube.g1, position)] -
                moment[getIndex(cube.r1, cube.g0, position)] -
                moment[getIndex(cube.r0, cube.g1, position)] +
                moment[getIndex(cube.r0, cube.g0, position)]
    }

    companion object {
        private const val INDEX_BITS = 5
        private const val INDEX_COUNT = 32
        private const val SIDE_LENGTH = 33
        private const val TOTAL_SIZE = 35937
        private const val MAX_COLORS = 256

        private fun getIndex(r: Int, g: Int, b: Int): Int =
            (r shl (INDEX_BITS * 2)) + (r shl (INDEX_BITS + 1)) + r + (g shl INDEX_BITS) + g + b
    }
}

private object QuantizerWsmeans {
    private const val MAX_ITERATIONS = 10
    private const val MIN_MOVEMENT_DISTANCE = 3.0

    fun quantize(inputPixels: IntArray, startingClusters: IntArray, maxColors: Int): Map<Int, Int> {
        val pixelToCount = LinkedHashMap<Int, Int>()
        val points = ArrayList<DoubleArray>()
        val pixels = ArrayList<Int>()
        var pointCount = 0
        for (inputPixel in inputPixels) {
            val existing = pixelToCount[inputPixel]
            if (existing == null) {
                points.add(MaterialColorUtils.labFromArgb(inputPixel))
                pixels.add(inputPixel)
                pointCount++
                pixelToCount[inputPixel] = 1
            } else {
                pixelToCount[inputPixel] = existing + 1
            }
        }
        val counts = IntArray(pointCount) { i -> pixelToCount[pixels[i]] ?: 0 }
        var clusterCount = min(maxColors, pointCount)
        if (startingClusters.isNotEmpty()) {
            clusterCount = min(clusterCount, startingClusters.size)
        }
        val clusters = Array(clusterCount) { i ->
            if (i < startingClusters.size) {
                MaterialColorUtils.labFromArgb(startingClusters[i])
            } else {
                points[i]
            }
        }
        val clusterIndices = IntArray(pointCount) { it % clusterCount }
        val indexMatrix = Array(clusterCount) { IntArray(clusterCount) }
        val distanceToIndexMatrix = Array(clusterCount) { i -> Array(clusterCount) { i to 0.0 } }
        val pixelCountSums = IntArray(clusterCount)

        for (iteration in 0 until MAX_ITERATIONS) {
            for (i in 0 until clusterCount) {
                distanceToIndexMatrix[i][i] = i to 0.0
                for (j in i + 1 until clusterCount) {
                    val distance = labDistance(clusters[i], clusters[j])
                    distanceToIndexMatrix[j][i] = i to distance
                    distanceToIndexMatrix[i][j] = j to distance
                }
                distanceToIndexMatrix[i].sortBy { it.second }
                for (j in 0 until clusterCount) {
                    indexMatrix[i][j] = distanceToIndexMatrix[i][j].first
                }
            }

            var pointsMoved = 0
            for (i in 0 until pointCount) {
                val point = points[i]
                val previousClusterIndex = clusterIndices[i]
                val previousCluster = clusters[previousClusterIndex]
                val previousDistance = labDistance(point, previousCluster)
                var minimumDistance = previousDistance
                var newClusterIndex = -1
                for (j in 0 until clusterCount) {
                    if (distanceToIndexMatrix[previousClusterIndex][j].second >= 4.0 * previousDistance) {
                        continue
                    }
                    val currentIndex = indexMatrix[previousClusterIndex][j]
                    val distance = labDistance(point, clusters[currentIndex])
                    if (distance < minimumDistance) {
                        minimumDistance = distance
                        newClusterIndex = currentIndex
                    }
                }
                if (newClusterIndex != -1) {
                    val distanceChange = abs(sqrt(minimumDistance) - sqrt(previousDistance))
                    if (distanceChange > MIN_MOVEMENT_DISTANCE) {
                        pointsMoved++
                        clusterIndices[i] = newClusterIndex
                    }
                }
            }
            if (pointsMoved == 0 && iteration != 0) break

            val componentASums = DoubleArray(clusterCount)
            val componentBSums = DoubleArray(clusterCount)
            val componentCSums = DoubleArray(clusterCount)
            pixelCountSums.fill(0)
            for (i in 0 until pointCount) {
                val clusterIndex = clusterIndices[i]
                val point = points[i]
                val count = counts[i]
                pixelCountSums[clusterIndex] += count
                componentASums[clusterIndex] += point[0] * count
                componentBSums[clusterIndex] += point[1] * count
                componentCSums[clusterIndex] += point[2] * count
            }
            for (i in 0 until clusterCount) {
                val count = pixelCountSums[i]
                if (count == 0) {
                    clusters[i] = doubleArrayOf(0.0, 0.0, 0.0)
                } else {
                    clusters[i] = doubleArrayOf(
                        componentASums[i] / count,
                        componentBSums[i] / count,
                        componentCSums[i] / count,
                    )
                }
            }
        }

        val argbToPopulation = LinkedHashMap<Int, Int>()
        for (i in 0 until clusterCount) {
            val count = pixelCountSums[i]
            if (count == 0) continue
            val lab = clusters[i]
            val possibleNewCluster = argbFromLab(lab[0], lab[1], lab[2])
            if (argbToPopulation.containsKey(possibleNewCluster)) continue
            argbToPopulation[possibleNewCluster] = count
        }
        return argbToPopulation
    }

    private fun labDistance(a: DoubleArray, b: DoubleArray): Double {
        val dL = a[0] - b[0]
        val dA = a[1] - b[1]
        val dB = a[2] - b[2]
        return dL * dL + dA * dA + dB * dB
    }

    private fun argbFromLab(l: Double, a: Double, b: Double): Int {
        val fy = (l + 16.0) / 116.0
        val fx = a / 500.0 + fy
        val fz = fy - b / 200.0
        val x = labInvf(fx) * MaterialColorUtils.WHITE_POINT_D65[0]
        val y = labInvf(fy) * MaterialColorUtils.WHITE_POINT_D65[1]
        val z = labInvf(fz) * MaterialColorUtils.WHITE_POINT_D65[2]
        return MaterialColorUtils.argbFromXyz(x, y, z)
    }

    private fun labInvf(ft: Double): Double {
        val e = 216.0 / 24389.0
        val kappa = 24389.0 / 27.0
        val ft3 = ft * ft * ft
        return if (ft3 > e) ft3 else (116.0 * ft - 16.0) / kappa
    }
}
