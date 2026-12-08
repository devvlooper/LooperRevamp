package com.looper.music.features.online

/**
 * ISO 3166-1 alpha-2 content regions supported by YouTube Music (all 46 regions)
 * plus normalization of the 11 restricted regions -> `US`.
 */
data class ContentRegion(
    val code: String,
    val name: String,
)

object ContentRegions {
    val all: List<ContentRegion> = listOf(
        ContentRegion("US", "United States"),
        ContentRegion("IN", "India"),
        ContentRegion("GB", "United Kingdom"),
        ContentRegion("CA", "Canada"),
        ContentRegion("AU", "Australia"),
        ContentRegion("DE", "Germany"),
        ContentRegion("FR", "France"),
        ContentRegion("JP", "Japan"),
        ContentRegion("KR", "South Korea"),
        ContentRegion("BR", "Brazil"),
        ContentRegion("MX", "Mexico"),
        ContentRegion("ES", "Spain"),
        ContentRegion("IT", "Italy"),
        ContentRegion("NL", "Netherlands"),
        ContentRegion("SE", "Sweden"),
        ContentRegion("NO", "Norway"),
        ContentRegion("DK", "Denmark"),
        ContentRegion("FI", "Finland"),
        ContentRegion("PL", "Poland"),
        ContentRegion("RU", "Russia"),
        ContentRegion("TR", "Turkey"),
        ContentRegion("ID", "Indonesia"),
        ContentRegion("PH", "Philippines"),
        ContentRegion("VN", "Vietnam"),
        ContentRegion("TH", "Thailand"),
        ContentRegion("MY", "Malaysia"),
        ContentRegion("SG", "Singapore"),
        ContentRegion("NZ", "New Zealand"),
        ContentRegion("IE", "Ireland"),
        ContentRegion("AT", "Austria"),
        ContentRegion("CH", "Switzerland"),
        ContentRegion("BE", "Belgium"),
        ContentRegion("PT", "Portugal"),
        ContentRegion("AR", "Argentina"),
        ContentRegion("CL", "Chile"),
        ContentRegion("CO", "Colombia"),
        ContentRegion("ZA", "South Africa"),
        ContentRegion("AE", "United Arab Emirates"),
        ContentRegion("SA", "Saudi Arabia"),
        ContentRegion("EG", "Egypt"),
        ContentRegion("NG", "Nigeria"),
        ContentRegion("KE", "Kenya"),
        ContentRegion("PK", "Pakistan"),
        ContentRegion("BD", "Bangladesh"),
        ContentRegion("LK", "Sri Lanka"),
        ContentRegion("NP", "Nepal"),
    )

    /**
     * Regions YouTube Music answers every call from with 400 `INVALID_ARGUMENT`;
     * normalized to `US`.
     */
    val unsupportedRegions: Set<String> = setOf(
        "AF", "CN", "CU", "ER", "IR", "KP", "MM", "SD", "SS", "SY", "TM",
    )

    fun normalizeRegion(code: String?): String {
        val clean = code?.trim()?.uppercase().orEmpty()
        if (!Regex("^[A-Z]{2}$").matches(clean)) return "US"
        return if (clean in unsupportedRegions) "US" else clean
    }

    fun nameFor(code: String): String {
        val upper = code.trim().toUpperCaseFallback()
        return all.firstOrNull { it.code == upper }?.name ?: upper
    }

    private fun String.toUpperCaseFallback(): String = uppercase()
}
