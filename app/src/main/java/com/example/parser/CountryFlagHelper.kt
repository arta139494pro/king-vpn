package com.example.parser

/**
 * Extracts a country flag ONLY when the server remark explicitly specifies a flag emoji
 * or a clear ISO 3166-1 alpha-2 country code. Never guesses or invents country flags.
 */
object CountryFlagHelper {
    private val knownIsoCodes = setOf(
        "AE", "AT", "AU", "BE", "BG", "BR", "CA", "CH", "CZ", "DE", "DK", "EE", "ES",
        "FI", "FR", "GB", "GR", "HK", "HR", "HU", "ID", "IE", "IL", "IN", "IR", "IS",
        "IT", "JP", "KR", "KZ", "LT", "LU", "LV", "MD", "MX", "MY", "NL", "NO", "NZ",
        "PL", "PT", "RO", "RS", "RU", "SE", "SG", "SI", "SK", "TH", "TR", "TW", "UA",
        "UK", "US", "VN", "ZA"
    )

    private val bracketedIsoRegex = Regex("""[\[(|\s](AC|AE|AT|AU|BE|BG|BR|CA|CH|CZ|DE|DK|EE|ES|FI|FR|GB|GR|HK|HR|HU|ID|IE|IL|IN|IR|IS|IT|JP|KR|KZ|LT|LU|LV|MD|MX|MY|NL|NO|NZ|PL|PT|RO|RS|RU|SE|SG|SI|SK|TH|TR|TW|UA|UK|US|VN|ZA)[\])|\s\-_:]""")
    private val leadingIsoRegex = Regex("""^(AE|AT|AU|BE|BG|BR|CA|CH|CZ|DE|DK|EE|ES|FI|FR|GB|GR|HK|HR|HU|ID|IE|IL|IN|IR|IS|IT|JP|KR|KZ|LT|LU|LV|MD|MX|MY|NL|NO|NZ|PL|PT|RO|RS|RU|SE|SG|SI|SK|TH|TR|TW|UA|UK|US|VN|ZA)(?:[\s\-_|]+|$)""")

    fun extractFlagIfKnown(remark: String?): String? {
        if (remark.isNullOrBlank()) return null

        // 1. Check explicit Unicode regional indicator flag pair (e.g. 🇩🇪).
        var i = 0
        while (i < remark.length) {
            val cp = remark.codePointAt(i)
            val charCount = Character.charCount(cp)
            if (isRegionalIndicator(cp) && i + charCount < remark.length) {
                val nextCp = remark.codePointAt(i + charCount)
                if (isRegionalIndicator(nextCp)) {
                    val c1 = ('A' + (cp - 0x1F1E6))
                    val c2 = ('A' + (nextCp - 0x1F1E6))
                    val iso = "$c1$c2"
                    if (iso in knownIsoCodes) {
                        return String(intArrayOf(cp, nextCp), 0, 2)
                    }
                }
            }
            i += charCount
        }

        // 2. Check explicit uppercase ISO tag in brackets or prefix.
        val trimmed = remark.trim()
        val match = bracketedIsoRegex.find(" $trimmed ") ?: leadingIsoRegex.find(trimmed)
        if (match != null) {
            val rawIso = match.groupValues[1].uppercase()
            val normalized = if (rawIso == "UK") "GB" else rawIso
            if (normalized in knownIsoCodes) {
                return isoToFlagEmoji(normalized)
            }
        }

        return null
    }

    private fun isRegionalIndicator(cp: Int): Boolean = cp in 0x1F1E6..0x1F1FF

    private fun isoToFlagEmoji(iso: String): String {
        val first = 0x1F1E6 + (iso[0] - 'A')
        val second = 0x1F1E6 + (iso[1] - 'A')
        return String(intArrayOf(first, second), 0, 2)
    }
}
