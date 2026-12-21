package com.sagedial.app.data

data class CountryCode(
    val iso: String,
    val name: String,
    val dialCode: String, // e.g. "91" (no '+')
    val flag: String
) {
    val displayDialCode: String get() = "+$dialCode"
}

object CountryCodes {
    val all: List<CountryCode> = listOf(
        CountryCode("IN", "India", "91", "🇮🇳"),
        CountryCode("US", "United States", "1", "🇺🇸"),
        CountryCode("GB", "United Kingdom", "44", "🇬🇧"),
        CountryCode("AE", "United Arab Emirates", "971", "🇦🇪"),
        CountryCode("SA", "Saudi Arabia", "966", "🇸🇦"),
        CountryCode("SG", "Singapore", "65", "🇸🇬"),
        CountryCode("AU", "Australia", "61", "🇦🇺"),
        CountryCode("CA", "Canada", "1", "🇨🇦"),
        CountryCode("DE", "Germany", "49", "🇩🇪"),
        CountryCode("FR", "France", "33", "🇫🇷"),
        CountryCode("IT", "Italy", "39", "🇮🇹"),
        CountryCode("ES", "Spain", "34", "🇪🇸"),
        CountryCode("NL", "Netherlands", "31", "🇳🇱"),
        CountryCode("CH", "Switzerland", "41", "🇨🇭"),
        CountryCode("SE", "Sweden", "46", "🇸🇪"),
        CountryCode("NO", "Norway", "47", "🇳🇴"),
        CountryCode("DK", "Denmark", "45", "🇩🇰"),
        CountryCode("IE", "Ireland", "353", "🇮🇪"),
        CountryCode("NZ", "New Zealand", "64", "🇳🇿"),
        CountryCode("JP", "Japan", "81", "🇯🇵"),
        CountryCode("KR", "South Korea", "82", "🇰🇷"),
        CountryCode("MY", "Malaysia", "60", "🇲🇾"),
        CountryCode("ID", "Indonesia", "62", "🇮🇩"),
        CountryCode("PH", "Philippines", "63", "🇵🇭"),
        CountryCode("TH", "Thailand", "66", "🇹🇭"),
        CountryCode("VN", "Vietnam", "84", "🇻🇳"),
        CountryCode("PK", "Pakistan", "92", "🇵🇰"),
        CountryCode("BD", "Bangladesh", "880", "🇧🇩"),
        CountryCode("LK", "Sri Lanka", "94", "🇱🇰"),
        CountryCode("NP", "Nepal", "977", "🇳🇵"),
        CountryCode("QA", "Qatar", "974", "🇶🇦"),
        CountryCode("KW", "Kuwait", "965", "🇰🇼"),
        CountryCode("OM", "Oman", "968", "🇴🇲"),
        CountryCode("BH", "Bahrain", "973", "🇧🇭"),
        CountryCode("ZA", "South Africa", "27", "🇿🇦"),
        CountryCode("NG", "Nigeria", "234", "🇳🇬"),
        CountryCode("KE", "Kenya", "254", "🇰🇪"),
        CountryCode("EG", "Egypt", "20", "🇪🇬"),
        CountryCode("BR", "Brazil", "55", "🇧🇷"),
        CountryCode("MX", "Mexico", "52", "🇲🇽"),
        CountryCode("AR", "Argentina", "54", "🇦🇷"),
        CountryCode("TR", "Turkey", "90", "🇹🇷"),
        CountryCode("IL", "Israel", "972", "🇮🇱"),
        CountryCode("PL", "Poland", "48", "🇵🇱"),
        CountryCode("PT", "Portugal", "351", "🇵🇹"),
        CountryCode("HK", "Hong Kong", "852", "🇭🇰")
    )

    val defaultCountry: CountryCode = all.first() // India (+91)

    fun byIso(iso: String): CountryCode =
        all.find { it.iso.equals(iso, ignoreCase = true) } ?: defaultCountry

    fun findByDialPrefix(digits: String): CountryCode? {
        return all
            .sortedByDescending { it.dialCode.length }
            .firstOrNull { digits.startsWith(it.dialCode) && digits.length > it.dialCode.length + 5 }
    }
}
