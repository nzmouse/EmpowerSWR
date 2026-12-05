package com.empowerswr.luksave.ui.contact

/** Pure helpers for the contact form (no Android classes, so they are unit tested on the JVM). */
object ContactNumbers {
    const val MAX_PHONE = 20
    const val MAX_EMAIL = 100
    const val MAX_SOCIAL = 120

    private val EMAIL = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}$")

    /** Trim, collapse spaces, cap the length. */
    fun cleanText(s: String?, max: Int): String =
        (s ?: "").trim().replace(Regex("\\s+"), " ").take(max)

    /** Digits only, with one leading + kept. No spaces. */
    fun cleanPhone(s: String?): String {
        val t = (s ?: "").trim()
        val digits = t.filter { it.isDigit() }
        return (if (t.startsWith("+")) "+$digits" else digits).take(MAX_PHONE)
    }

    fun isPlausiblePhone(s: String): Boolean {
        val d = s.filter { it.isDigit() }
        return d.length in 7..15
    }

    fun isValidEmail(s: String): Boolean = EMAIL.matches(s.trim())

    /**
     * Digits for https://wa.me/<digits>. A local Vanuatu number (7 digits) gets 678.
     * +61 / +64 (or 00 61 / 00 64) numbers are used as typed. Anything else returns null.
     */
    fun waDigits(input: String?): String? {
        val t = (input ?: "").trim()
        if (t.isEmpty()) return null
        var d = t.filter { it.isDigit() }
        val international = t.startsWith("+") || t.startsWith("00")
        if (t.startsWith("00")) d = d.drop(2)
        return when {
            international -> d.takeIf { it.length in 8..15 }
            d.length == 7 -> "678$d"
            d.startsWith("678") && d.length == 10 -> d
            else -> null
        }
    }

    fun waUrl(input: String?): String? = waDigits(input)?.let { "https://wa.me/$it" }

    /** A typed number that we cannot turn into a WhatsApp link (for example 0412... with no country code). */
    fun needsCountryCode(input: String?): Boolean =
        !input.isNullOrBlank() && waDigits(input) == null

    /** Phone Number Hint returns E.164. Local Vanuatu numbers are stored as 7 digits, like the rest of the database. */
    fun fromHint(e164: String?): String {
        val d = (e164 ?: "").filter { it.isDigit() }
        return when {
            d.startsWith("678") && d.length == 10 -> d.drop(3)
            d.isEmpty() -> ""
            else -> "+$d"
        }
    }

    /** Same number, ignoring spaces, a leading + and the 678 prefix. Used for the "same as my phone" switches. */
    fun sameNumber(a: String?, b: String?): Boolean {
        fun key(x: String?): String {
            val d = (x ?: "").filter { it.isDigit() }
            return if (d.startsWith("678") && d.length == 10) d.drop(3) else d
        }
        val ka = key(a)
        return ka.isNotEmpty() && ka == key(b)
    }
}
