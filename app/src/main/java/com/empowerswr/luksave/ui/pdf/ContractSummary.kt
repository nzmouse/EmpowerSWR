package com.empowerswr.luksave.ui.pdf

/**
 * The contract SUMMARY the worker walks through before the conditions. Pure Kotlin (no Android classes), so it is tested on a computer.
 *
 * Source: ONE JSON file per team that File Bot writes to R2 (`summaries/<team key>/summary.json`) and the server returns
 * through `summary.php` (see docs/server-fix/summary.php, docs/luksave-forms/FORM-SIGNING.md). The app never reads the PDF text
 * and never invents a value: whatever is missing is simply not shown. Bislama is the main language, English a toggle.
 *
 * Schema (every key optional):
 *   version, team, start_date, end_date ("YYYY-MM-DD"; the app works out the contract length from them),
 *   hours_per_week, pay_rate, pay_rate_level2, pay_rate_level2_note_bi, pay_rate_level2_note_en, pay_currency,
 *   place:  {lat, lon, town, label_bi, label_en},
 *   fx:     {AUD_VUV, NZD_VUV, date}   mid-market rates (from summary.php or File Bot). The app applies mid × 0.97 and never invents a rate.
 *   facts:    [{icon, label_bi, label_en, value_bi, value_en, memo_bi, memo_en, lines_bi[], lines_en[]}]
 *   sections: [{icon, title_bi, title_en, lines_bi[], lines_en[],
 *               blocks_bi[], blocks_en[]: [{type: heading|text|bullets, text, items, bold}],
 *               cols_bi[], cols_en[], rows:[{bi, en, a, b, bold}]}]
 * Old files that only have lines_bi / lines_en still work. Icons: employer, farm, place, calendar, clock, money, deductions, conditions, phone, health, rights, info.
 */
object ContractSummary {

    enum class Lang { BI, EN }

    data class Fact(
        val icon: String, val labelBi: String?, val labelEn: String?, val valueBi: String?, val valueEn: String?,
        val memoBi: String? = null, val memoEn: String? = null,
        val linesBi: List<String> = emptyList(), val linesEn: List<String> = emptyList()
    )
    data class Row(val bi: String?, val en: String?, val a: String?, val b: String?, val bold: Boolean)
    data class Block(val type: String, val text: String?, val items: List<String>, val bold: Boolean)
    data class Section(
        val icon: String, val titleBi: String?, val titleEn: String?,
        val linesBi: List<String>, val linesEn: List<String>,
        val colsBi: List<String>, val colsEn: List<String>, val rows: List<Row>,
        val blocksBi: List<Block> = emptyList(), val blocksEn: List<Block> = emptyList()
    )
    data class ConditionCopy(
        val titleBi: String?, val titleEn: String?, val textBi: String?, val textEn: String?, val amount: String?
    )
    data class Place(val lat: Double?, val lon: Double?, val town: String?, val labelBi: String?, val labelEn: String?)
    data class Fx(val audVuv: Double?, val nzdVuv: Double?, val date: String?)
    data class Summary(
        val team: String?, val startDate: String?, val endDate: String?,
        val facts: List<Fact>, val sections: List<Section>,
        val conditions: Map<String, ConditionCopy> = emptyMap(),
        val hoursPerWeek: Double? = null,
        val payRate: Double? = null,
        val payRateLevel2: Double? = null,
        val payCurrency: String? = null,
        val place: Place? = null,
        val fx: Fx? = null,
        /** Where fx was found: "summary" (inside summary.json), "wrapper" (summary.php), or null. */
        val fxSource: String? = null,
        /** Optional award-specific Level 2 criterion from the contract (File Bot); not invented by the app. */
        val payRateLevel2NoteBi: String? = null,
        val payRateLevel2NoteEn: String? = null
    )

    /** One line on a card. Place and the date card use centre/bold/large. */
    data class ShownLine(val text: String, val center: Boolean = false, val bold: Boolean = false, val large: Boolean = false)

    /** What one step-through card shows, already in the chosen language. */
    data class Card(
        val icon: String, val title: String, val big: String?, val lines: List<ShownLine>,
        val cols: List<String>, val rows: List<CardRow>, val isNext: Boolean = false,
        val blocks: List<Block> = emptyList(),
        val mapLat: Double? = null, val mapLon: Double? = null, val mapTown: String? = null
    ) {
        val lineTexts: List<String> get() = lines.map { it.text }
    }
    data class CardRow(val label: String, val a: String?, val b: String?, val bold: Boolean)

    /** Mid-market rate haircut applied in the app only. Never used as a mid-rate itself. */
    const val VATU_HAIRCUT = 0.97

    val DEFAULT_EMPLOYER_MEMO_BI = "Hem i sponsa blong visa blong yu, mo hem i emplea we yu wok long hem."
    val DEFAULT_EMPLOYER_MEMO_EN = "This is your visa sponsor, and the one who employs you."

    // ------------------------------------------------------------------ parse

    /** Parses summary.json. Returns null if it is not valid JSON or has nothing to show. */
    fun parse(json: String?): Summary? {
        if (json.isNullOrBlank()) return null
        val root = try { MiniJson(json).readAll() } catch (e: Exception) { return null }
        @Suppress("UNCHECKED_CAST")
        val m = root as? Map<String, Any?> ?: return null
        // The server wraps it as {"found":true,"summary":{...}}; accept both shapes. fx may sit on the wrapper or inside.
        @Suppress("UNCHECKED_CAST")
        val o = (m["summary"] as? Map<String, Any?>) ?: m
        val facts = (o["facts"] as? List<*>).orEmpty().mapNotNull { f ->
            @Suppress("UNCHECKED_CAST") val fm = f as? Map<String, Any?> ?: return@mapNotNull null
            val x = Fact(
                str(fm["icon"]) ?: "info", str(fm["label_bi"]), str(fm["label_en"]), str(fm["value_bi"]), str(fm["value_en"]),
                str(fm["memo_bi"]), str(fm["memo_en"]), strList(fm["lines_bi"]), strList(fm["lines_en"])
            )
            if (x.valueBi == null && x.valueEn == null) null else x
        }
        val sections = (o["sections"] as? List<*>).orEmpty().mapNotNull { s ->
            @Suppress("UNCHECKED_CAST") val sm = s as? Map<String, Any?> ?: return@mapNotNull null
            val rows = (sm["rows"] as? List<*>).orEmpty().mapNotNull { r ->
                @Suppress("UNCHECKED_CAST") val rm = r as? Map<String, Any?> ?: return@mapNotNull null
                val row = Row(str(rm["bi"]), str(rm["en"]), str(rm["a"]), str(rm["b"]), rm["bold"] == true)
                if (row.bi == null && row.en == null) null else row
            }
            val sec = Section(
                str(sm["icon"]) ?: "info", str(sm["title_bi"]), str(sm["title_en"]),
                strList(sm["lines_bi"]), strList(sm["lines_en"]), strList(sm["cols_bi"]), strList(sm["cols_en"]), rows,
                blocks(sm["blocks_bi"]), blocks(sm["blocks_en"])
            )
            if (sec.linesBi.isEmpty() && sec.linesEn.isEmpty() && sec.rows.isEmpty() && sec.blocksBi.isEmpty() && sec.blocksEn.isEmpty()) null else sec
        }
        val conditions = LinkedHashMap<String, ConditionCopy>()
        val rawCond = o["conditions"] as? Map<*, *>
        if (rawCond != null) {
            for ((k, v) in rawCond) {
                val key = str(k)?.lowercase() ?: continue
                @Suppress("UNCHECKED_CAST")
                val cm = v as? Map<String, Any?> ?: continue
                val copy = ConditionCopy(str(cm["title_bi"]), str(cm["title_en"]), str(cm["text_bi"]), str(cm["text_en"]), str(cm["amount"]))
                if (copy.titleBi == null && copy.titleEn == null && copy.textBi == null && copy.textEn == null && copy.amount == null) continue
                conditions[key] = copy
            }
        }
        val placeMap = (o["place"] as? Map<*, *>)
        val place = if (placeMap == null) null else Place(
            num(placeMap["lat"]), num(placeMap["lon"]), str(placeMap["town"]), str(placeMap["label_bi"]), str(placeMap["label_en"])
        )
        val fxInSummary = o["fx"] as? Map<*, *>
        val fxOnWrapper = m["fx"] as? Map<*, *>
        val fxMap = fxInSummary ?: fxOnWrapper
        val fx = if (fxMap == null) null else Fx(
            num(fxMap["AUD_VUV"]) ?: num(fxMap["aud_vuv"]) ?: num(fxMap["audVuv"]),
            num(fxMap["NZD_VUV"]) ?: num(fxMap["nzd_vuv"]) ?: num(fxMap["nzdVuv"]),
            str(fxMap["date"]) ?: str(fxMap["as_of"]) ?: str(fxMap["asOf"])
        ).takeIf { it.audVuv != null || it.nzdVuv != null || it.date != null }
        val fxSource = when {
            fx == null -> null
            fxInSummary != null && (num(fxInSummary["AUD_VUV"]) ?: num(fxInSummary["aud_vuv"]) ?: num(fxInSummary["audVuv"])) != null ->
                str(m["fx_source"]) ?: "summary"
            fxOnWrapper != null -> str(m["fx_source"]) ?: "wrapper"
            else -> str(m["fx_source"])
        }
        val sum = Summary(
            str(o["team"]), str(o["start_date"]), str(o["end_date"]), facts, sections, conditions,
            num(o["hours_per_week"]), num(o["pay_rate"]), num(o["pay_rate_level2"]), str(o["pay_currency"])?.uppercase(),
            place, fx, fxSource,
            str(o["pay_rate_level2_note_bi"]), str(o["pay_rate_level2_note_en"])
        )
        return if (facts.isEmpty() && sections.isEmpty() && conditions.isEmpty() && lengthOf(sum.startDate, sum.endDate) == null) null else sum
    }

    fun conditionCopy(summary: Summary?, fieldName: String): ContractExplanations.Copy? {
        val c = summary?.conditions?.get(ContractExplanations.fieldKey(fieldName)) ?: return null
        return ContractExplanations.Copy(c.titleBi, c.titleEn, c.textBi, c.textEn, c.amount)
    }

    private fun str(v: Any?): String? = when (v) {
        is String -> v.trim().takeIf { it.isNotEmpty() }
        is Double -> (if (v % 1.0 == 0.0) v.toLong().toString() else v.toString())
        is Boolean -> null
        else -> null
    }
    private fun strList(v: Any?): List<String> = (v as? List<*>).orEmpty().mapNotNull { str(it) }
    private fun num(v: Any?): Double? = when (v) {
        is Number -> v.toDouble()
        is String -> v.trim().replace(",", "").toDoubleOrNull()
        else -> null
    }
    private fun blocks(v: Any?): List<Block> = (v as? List<*>).orEmpty().mapNotNull { b ->
        @Suppress("UNCHECKED_CAST")
        val bm = b as? Map<String, Any?> ?: return@mapNotNull null
        val type = (str(bm["type"]) ?: "text").lowercase()
        val text = str(bm["text"])
        val items = strList(bm["items"])
        val bold = bm["bold"] == true
        when (type) {
            "bullets" -> if (items.isEmpty()) null else Block("bullets", text, items, bold)
            "heading", "text" -> if (text == null) null else Block(type, text, items, bold || type == "heading")
            else -> if (text == null && items.isEmpty()) null else Block(type, text, items, bold)
        }
    }

    // ------------------------------------------------------------------ contract length and dates

    data class Length(val count: Int, val inWeeks: Boolean)

    /**
     * Length from start and end date (both included), rounded: months, or weeks when it is under about 3 months.
     * Null if a date is missing / not a real date / the end is before the start.
     */
    fun lengthOf(start: String?, end: String?): Length? {
        val s = dayNumber(start) ?: return null
        val e = dayNumber(end) ?: return null
        val days = e - s + 1
        if (days < 1) return null
        val months = days / 30.4375
        return if (months < 3.0) Length(maxOf(1, Math.floor(days / 7.0 + 0.5).toInt()), true)
        else Length(Math.floor(months + 0.5).toInt(), false)
    }

    /** Days since 1970-01-01 for "YYYY-MM-DD" (also "DD/MM/YYYY"); null if it is not a real date. */
    fun dayNumber(text: String?): Long? {
        val t = text?.trim() ?: return null
        val iso = Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})$""").find(t)
        val dmy = Regex("""^(\d{1,2})/(\d{1,2})/(\d{4})$""").find(t)
        val (y, m, d) = when {
            iso != null -> Triple(iso.groupValues[1].toInt(), iso.groupValues[2].toInt(), iso.groupValues[3].toInt())
            dmy != null -> Triple(dmy.groupValues[3].toInt(), dmy.groupValues[2].toInt(), dmy.groupValues[1].toInt())
            else -> return null
        }
        if (m !in 1..12 || d < 1 || d > daysInMonth(y, m)) return null
        // days-from-civil (Howard Hinnant)
        val yy = if (m <= 2) y - 1 else y
        val era = (if (yy >= 0) yy else yy - 399) / 400
        val yoe = yy - era * 400
        val doy = (153 * (m + (if (m > 2) -3 else 9)) + 2) / 5 + d - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era.toLong() * 146097 + doe - 719468
    }

    private fun daysInMonth(y: Int, m: Int): Int = when (m) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        else -> if ((y % 4 == 0 && y % 100 != 0) || y % 400 == 0) 29 else 28
    }

    private val MONTHS = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    /** Dates as "01 Mar 2027". Returns null when the text is not a real date (the caller may show the original text). */
    fun formatDate(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val iso = Regex("""(\d{4})-(\d{1,2})-(\d{1,2})""").find(text)
        val dmy = Regex("""(\d{1,2})/(\d{1,2})/(\d{4})""").find(text)
        val y: Int; val mo: Int; val d: Int
        when {
            iso != null -> { y = iso.groupValues[1].toInt(); mo = iso.groupValues[2].toInt(); d = iso.groupValues[3].toInt() }
            dmy != null -> { d = dmy.groupValues[1].toInt(); mo = dmy.groupValues[2].toInt(); y = dmy.groupValues[3].toInt() }
            else -> return null
        }
        if (mo !in 1..12 || d < 1 || d > daysInMonth(y, mo)) return null
        return "${d.toString().padStart(2, '0')} ${MONTHS[mo - 1]} $y"
    }

    fun lengthText(l: Length, lang: Lang): String = when (lang) {
        Lang.BI -> "Klosap ${l.count} ${if (l.inWeeks) "wik" else "manis"}"
        Lang.EN -> "About ${l.count} ${if (l.inWeeks) (if (l.count == 1) "week" else "weeks") else (if (l.count == 1) "month" else "months")}"
    }

    // ------------------------------------------------------------------ FX / Vatu (mid × 0.97). Never invent a mid-rate or hours.

    fun midRate(fx: Fx?, currency: String?): Double? {
        val c = currency?.uppercase()
        val rate = when (c) {
            "AUD" -> fx?.audVuv
            "NZD" -> fx?.nzdVuv
            // Old files often omit pay_currency; $ amounts on AU PALM contracts default to AUD, else any mid we have.
            null, "" -> fx?.audVuv ?: fx?.nzdVuv
            else -> null
        }
        return rate?.takeIf { it > 0.0 }
    }

    /** One-line Logcat / test description of whether fx was found and where. */
    fun fxDebug(s: Summary): String {
        val fx = s.fx
        return if (fx == null) "fx=none source=none"
        else "fx source=${s.fxSource ?: "present"} date=${fx.date ?: "none"} AUD_VUV=${fx.audVuv ?: "none"} NZD_VUV=${fx.nzdVuv ?: "none"}"
    }

    /** Rounded Vatu after the 3% haircut. Null if the mid-rate is missing (caller must hide the line). */
    fun vatuOf(amount: Double, mid: Double): Long = Math.round(amount * mid * VATU_HAIRCUT)

    fun formatVatu(vt: Long): String {
        val sign = if (vt < 0) "-" else ""
        val n = kotlin.math.abs(vt)
        val s = n.toString()
        val sb = StringBuilder()
        val rem = s.length % 3
        if (rem > 0) sb.append(s.substring(0, rem))
        var i = rem
        while (i < s.length) {
            if (sb.isNotEmpty()) sb.append(',')
            sb.append(s.substring(i, i + 3))
            i += 3
        }
        return "${sign}VT ${sb}"
    }

    fun moneyText(amount: Double, currency: String?): String {
        val n = if (amount % 1.0 == 0.0) amount.toLong().toString() else {
            val cents = kotlin.math.round(amount * 100.0).toLong()
            val neg = cents < 0
            val a = kotlin.math.abs(cents)
            val whole = a / 100
            val frac = (a % 100).toString().padStart(2, '0')
            (if (neg) "-" else "") + whole + "." + frac
        }
        val c = currency?.uppercase()
        val sym = if (c == "AUD" || c == "NZD" || c == null) "$" else "$c "
        return "$sym$n"
    }

    data class PayInfo(
        val currency: String?,
        val rate: Double?,
        val rateLevel2: Double?,
        val hours: Double,
        val hoursFrom: String
    )

    /** All pay / place / farm text used to infer rates, hours, currency and a map pin when JSON fields are missing. */
    fun payCorpus(s: Summary): String {
        val sb = StringBuilder()
        fun add(x: String?) { if (!x.isNullOrBlank()) { sb.append(x).append('\n') } }
        add(s.payCurrency)
        for (f in s.facts) {
            add(f.valueBi); add(f.valueEn); add(f.memoBi); add(f.memoEn)
            f.linesBi.forEach { add(it) }; f.linesEn.forEach { add(it) }
        }
        for (sec in s.sections) {
            add(sec.titleBi); add(sec.titleEn)
            sec.linesBi.forEach { add(it) }; sec.linesEn.forEach { add(it) }
        }
        add(s.place?.town); add(s.place?.labelBi); add(s.place?.labelEn)
        return sb.toString()
    }

    fun inferCurrency(s: Summary): String? {
        s.payCurrency?.uppercase()?.let { if (it == "AUD" || it == "NZD") return it }
        val t = payCorpus(s)
        if (Regex("\\bNZD\\b").containsMatchIn(t) ||
            Regex("\\bnew zealand\\b|\\baotearoa\\b|\\bhawke'?s bay\\b|\\bhastings\\b|\\bnapier\\b|\\bnelson\\b|\\bblenheim\\b", RegexOption.IGNORE_CASE).containsMatchIn(t)
        ) return "NZD"
        if (Regex("\\bAUD\\b").containsMatchIn(t) ||
            Regex("\\bNSW\\b|\\bQLD\\b|\\bVIC\\b|\\bSA\\b|\\bWA\\b|\\bTAS\\b|\\bNT\\b|\\bAustralia\\b|\\bHorticulture Award\\b", RegexOption.IGNORE_CASE).containsMatchIn(t)
        ) return "AUD"
        if (t.contains("$")) return "AUD"
        return null
    }

    /**
     * Hourly rates from structured fields, or from text such as "$32.18/aoa", "$32.18 an hour",
     * "$32.18 long wan aoa", "$33.05 (Level 2)". Weekly / rent figures are ignored.
     */
    fun parseHourlyRates(text: String): Pair<Double?, Double?> {
        val dollar = "[$]"
        val hourly = Regex(
            "(?:AUD|NZD|$dollar)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:/\\s*)?(?:hrs?|hours?|aoa|long wan aoa|an hour|per hour|wan aoa)\\b",
            RegexOption.IGNORE_CASE
        )
        val found = hourly.findAll(text).map { it.groupValues[1].toDouble() }.toList()
        val l2 = Regex(
            "(?:AUD|NZD|$dollar)\\s*(\\d+(?:\\.\\d+)?)\\s*\\([^)]*Level\\s*2|(?:afta|after)[^$]{0,80}(?:AUD|NZD|$dollar)\\s*(\\d+(?:\\.\\d+)?)|Level\\s*2[^$]{0,60}(?:AUD|NZD|$dollar)\\s*(\\d+(?:\\.\\d+)?)",
            RegexOption.IGNORE_CASE
        )
        val level2 = l2.findAll(text).map { m ->
            m.groupValues.drop(1).firstOrNull { it.isNotBlank() }?.toDouble()
        }.firstOrNull()
        val rate1 = found.firstOrNull()
        val rate2 = level2?.takeIf { rate1 == null || it != rate1 } ?: found.drop(1).firstOrNull()
        return rate1 to rate2
    }

    /** Weekly hours from "work 30 hours in a week" / "wok 30 aoa long wan wik". Ignores 120/4-week guarantees and daily hours. */
    fun parseContractHours(text: String): Double? {
        val re = Regex(
            "(?:wok|work)\\s+(\\d{1,2}(?:\\.\\d+)?)\\s*(?:aoa|hours?|hrs?)\\s+(?:long wan wik|in a week|a week|per week)\\b",
            RegexOption.IGNORE_CASE
        )
        val n = re.find(text)?.groupValues?.get(1)?.toDouble()
        return n?.takeIf { it in 15.0..50.0 }
    }

    fun resolvedPay(s: Summary): PayInfo {
        val text = payCorpus(s)
        val parsed = parseHourlyRates(text)
        val rate = s.payRate ?: parsed.first
        val rate2 = s.payRateLevel2 ?: parsed.second
        val currency = inferCurrency(s)
        val (hours, from) = when {
            s.hoursPerWeek != null && s.hoursPerWeek > 0.0 -> s.hoursPerWeek to "json"
            parseContractHours(text) != null -> parseContractHours(text)!! to "text"
            else -> 30.0 to "default_30"
        }
        return PayInfo(currency, rate, rate2, hours, from)
    }

    /** Built-in, general (not award-specific). Translation Assistant should check the Bislama. */
    fun level1Label(lang: Lang): String =
        if (lang == Lang.BI) "Level 1 – pei we yu stat long hem" else "Level 1 – your starting rate"

    fun level2Label(lang: Lang): String =
        if (lang == Lang.BI) "Level 2 – pei we yu save stap long hem sapos yu kasem kriteria blong eksperiens"
        else "Level 2 – the rate you may be on if you meet the experience criteria"

    /**
     * Pay lines the worker sees. Level 1 and Level 2 are labelled in general terms; an optional
     * pay_rate_level2_note_* from the contract is shown under Level 2 when File Bot sent one.
     * Hours come from hours_per_week, or a weekly-hours phrase in the text, or 30.
     * Vatu lines are omitted when there is no mid-rate.
     */
    fun payVatuLines(s: Summary, lang: Lang): List<ShownLine> {
        val pay = resolvedPay(s)
        val mid = midRate(s.fx, pay.currency) ?: return emptyList()
        if (pay.rate == null && pay.rateLevel2 == null) return emptyList()
        val klosap = if (lang == Lang.BI) "Klosap" else "About"
        val out = ArrayList<ShownLine>()
        fun lineFor(rate: Double) {
            val vtHr = formatVatu(vatuOf(rate, mid))
            out += ShownLine("${moneyText(rate, pay.currency)}/hr = $klosap $vtHr/hr")
            val hours = pay.hours
            if (hours > 0.0) {
                val weekly = rate * hours
                val hrs = if (hours % 1.0 == 0.0) hours.toInt().toString() else hours.toString()
                out += ShownLine("$hrs hrs = $klosap ${formatVatu(vatuOf(weekly, mid))}/wik")
            }
        }
        pay.rate?.let {
            out += ShownLine(level1Label(lang), bold = true)
            lineFor(it)
        }
        pay.rateLevel2?.let {
            out += ShownLine(level2Label(lang), bold = true)
            pick(s.payRateLevel2NoteBi, s.payRateLevel2NoteEn, lang)?.let { note -> out += ShownLine(note) }
            lineFor(it)
        }
        s.fx?.date?.let { raw ->
            val shown = formatDate(raw) ?: raw
            out += ShownLine(if (lang == Lang.BI) "Reit long $shown" else "Rate at $shown")
        }
        return out
    }

    // ------------------------------------------------------------------ map pin from lat/lon or a known town name in the text

    data class Town(val name: String, val lat: Double, val lon: Double)

    /** Common AU / NZ horticulture towns. Used only when summary.json has no lat/lon. */
    val KNOWN_TOWNS: List<Town> = listOf(
        Town("Leeton", -34.548, 146.406), Town("Griffith", -34.287, 146.046), Town("Yanco", -34.605, 146.409),
        Town("Narrandera", -34.748, 146.551), Town("Coleambally", -34.803, 145.880), Town("Hillston", -33.485, 145.533),
        Town("Hay", -34.509, 144.844), Town("Dareton", -34.095, 142.045), Town("Wentworth", -34.107, 141.913),
        Town("Mildura", -34.185, 142.162), Town("Robinvale", -34.584, 142.772), Town("Swan Hill", -35.338, 143.554),
        Town("Kerang", -35.735, 143.920), Town("Shepparton", -36.380, 145.399), Town("Mooroopna", -36.395, 145.351),
        Town("Tatura", -36.440, 145.230), Town("Cobram", -35.920, 145.650), Town("Echuca", -36.146, 144.750),
        Town("Bundaberg", -24.866, 152.349), Town("Childers", -25.237, 152.278), Town("Mundubbera", -25.588, 151.299),
        Town("Bowen", -20.013, 148.247), Town("Ayr", -19.574, 147.406), Town("Innisfail", -17.525, 146.031),
        Town("Mareeba", -16.991, 145.423), Town("Stanthorpe", -28.655, 151.934), Town("Gatton", -27.559, 152.277),
        Town("Emerald", -23.527, 148.162), Town("Renmark", -34.174, 140.747), Town("Loxton", -34.451, 140.569),
        Town("Berri", -34.283, 140.600), Town("Waikerie", -34.185, 139.983), Town("Murray Bridge", -35.120, 139.275),
        Town("Virginia", -34.666, 138.560), Town("Katherine", -14.465, 132.263), Town("Kununurra", -15.773, 128.739),
        Town("Carnarvon", -24.882, 113.659), Town("Harvey", -33.082, 115.894), Town("Manjimup", -34.241, 116.146),
        Town("Donnybrook", -33.577, 115.829), Town("Nericon", -34.236, 146.008), Town("Corbie Hill", -34.480, 146.280),
        Town("Cudgel", -34.620, 146.280), Town("Hastings", -39.640, 176.843), Town("Napier", -39.492, 176.912),
        Town("Nelson", -41.271, 173.284), Town("Blenheim", -41.513, 173.961), Town("Kerikeri", -35.224, 173.947),
        Town("Pukekohe", -37.200, 174.910), Town("Tauranga", -37.687, 176.165), Town("Gisborne", -38.662, 178.018),
        Town("Ashburton", -43.905, 171.749), Town("Timaru", -44.397, 171.255), Town("Motueka", -41.123, 173.011)
    )

    /** Earliest whole-word town name in the texts. */
    fun lookupTown(vararg texts: String?): Town? {
        val hay = texts.mapNotNull { it?.takeIf { s -> s.isNotBlank() } }.joinToString("\n")
        if (hay.isEmpty()) return null
        var best: Town? = null
        var bestAt = Int.MAX_VALUE
        for (town in KNOWN_TOWNS) {
            val re = Regex("""(?i)(?<![A-Za-z])${Regex.escape(town.name)}(?![A-Za-z])""")
            val m = re.find(hay) ?: continue
            if (m.range.first < bestAt || (m.range.first == bestAt && town.name.length > (best?.name?.length ?: 0))) {
                best = town
                bestAt = m.range.first
            }
        }
        return best
    }

    fun resolveMap(s: Summary, vararg extra: String?): Triple<Double?, Double?, String?> {
        val lat = s.place?.lat
        val lon = s.place?.lon
        if (lat != null && lon != null) return Triple(lat, lon, s.place.town ?: lookupTown(*extra, s.place.town)?.name)
        val town = lookupTown(
            s.place?.town, s.place?.labelBi, s.place?.labelEn,
            *extra
        ) ?: return Triple(null, null, s.place?.town)
        return Triple(town.lat, town.lon, s.place?.town ?: town.name)
    }

    // ------------------------------------------------------------------ old-format line heuristics (farms, welfare, pay)

    /** Split a "A, B (x, y) mo C" list without breaking commas inside parentheses. */
    fun splitFarmList(body: String): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var depth = 0
        var i = 0
        val s = body.trim().trimEnd('.')
        while (i < s.length) {
            val c = s[i]
            val rest = s.substring(i)
            when {
                c == '(' -> { depth++; cur.append(c); i++ }
                c == ')' -> { depth--; cur.append(c); i++ }
                depth == 0 && c == ',' -> {
                    cur.toString().trim().takeIf { it.isNotEmpty() }?.let { out += it }
                    cur.clear(); i++
                    while (i < s.length && s[i].isWhitespace()) i++
                }
                depth == 0 && (rest.startsWith(" mo ", ignoreCase = true) || rest.startsWith(" and ", ignoreCase = true)) -> {
                    cur.toString().trim().takeIf { it.isNotEmpty() }?.let { out += it }
                    cur.clear()
                    i += if (rest.startsWith(" mo ", ignoreCase = true)) 4 else 5
                }
                else -> { cur.append(c); i++ }
            }
        }
        cur.toString().trim().takeIf { it.isNotEmpty() }?.let { out += it }
        return out
    }

    /**
     * Turn "Hos fam: Iannelli Orchards (Corbie Hill), … mo Duxton Nuts (Yanco)." plus leftover
     * sentences into heading + bullet blocks. Returns null if no host-farm list is found.
     */
    fun farmBlocksFromLines(lines: List<String>): List<Block>? {
        if (lines.isEmpty()) return null
        val prefix = Regex("""^(?i)(hos fam|host farms?|ol fam|the farms?|fam)\s*:\s*(.+)$""")
        val idx = lines.indexOfFirst { prefix.matches(it.trim()) }
        if (idx < 0) return null
        val body = prefix.matchEntire(lines[idx].trim())!!.groupValues[2]
        val blocks = ArrayList<Block>()
        for (item in splitFarmList(body)) {
            val m = Regex("""^(.+?)\s*\((.+)\)\s*$""").matchEntire(item)
            if (m != null) {
                blocks += Block("heading", m.groupValues[1].trim(), emptyList(), true)
                val subs = m.groupValues[2].split(',').map { it.trim() }.filter { it.isNotEmpty() }
                if (subs.isNotEmpty()) blocks += Block("bullets", null, subs, false)
            } else {
                blocks += Block("heading", item.trim(), emptyList(), true)
            }
        }
        for ((i, line) in lines.withIndex()) {
            if (i == idx) continue
            val t = line.trim()
            if (t.isEmpty()) continue
            val colon = t.indexOf(':')
            if (colon in 1..40 && isHeadingLabel(t.substring(0, colon))) {
                blocks += Block("heading", t.substring(0, colon).trim(), emptyList(), true)
                val rest = t.substring(colon + 1).trim()
                val items = splitSentences(rest)
                if (items.isNotEmpty()) blocks += Block("bullets", null, items, false)
            } else {
                val items = splitSentences(t)
                if (items.isNotEmpty()) blocks += Block("bullets", null, items, false)
            }
        }
        return blocks.takeIf { it.isNotEmpty() }
    }

    /** "Title: rest" lines (welfare). Support / Sapot becomes a bulleted list (split on ';'). */
    fun welfareBlocksFromLines(lines: List<String>): List<Block> {
        val blocks = ArrayList<Block>()
        for (line in lines) {
            val t = line.trim()
            if (t.isEmpty()) continue
            val colon = t.indexOf(':')
            if (colon in 1..40) {
                val title = t.substring(0, colon).trim()
                val rest = t.substring(colon + 1).trim()
                blocks += Block("heading", title, emptyList(), true)
                if (title.equals("Sapot", ignoreCase = true) || title.equals("Support", ignoreCase = true)) {
                    val items = rest.split(';').map { it.trim().trimEnd('.') }.filter { it.isNotEmpty() }
                    if (items.isNotEmpty()) blocks += Block("bullets", null, items, false)
                    else if (rest.isNotEmpty()) blocks += Block("text", rest, emptyList(), false)
                } else if (rest.isNotEmpty()) {
                    blocks += Block("text", rest, emptyList(), false)
                }
            } else {
                blocks += Block("text", t, emptyList(), false)
            }
        }
        return blocks
    }

    /** If a farm-style list is not found: headings for "Label:" lines, bullets for "- " / indented, else bullet every line. */
    fun bulletOrHeadingBlocks(lines: List<String>): List<Block> {
        if (lines.isEmpty()) return emptyList()
        val hasPrefix = lines.any { it.trim().startsWith("-") || it.trim().startsWith("•") || it.startsWith("  ") || it.startsWith("	") }
        val hasColonHead = lines.any { val s = it.trim(); s.endsWith(":") && s.length in 2..40 }
        if (!hasPrefix && !hasColonHead) {
            return listOf(Block("bullets", null, lines.map { it.trim() }.filter { it.isNotEmpty() }, false))
        }
        val blocks = ArrayList<Block>()
        val bullets = ArrayList<String>()
        fun flush() {
            if (bullets.isNotEmpty()) { blocks += Block("bullets", null, bullets.toList(), false); bullets.clear() }
        }
        for (raw in lines) {
            val t = raw.trim()
            if (t.isEmpty()) continue
            if (t.endsWith(":") && t.length in 2..40 && !t.startsWith("-")) {
                flush()
                blocks += Block("heading", t.trimEnd(':').trim(), emptyList(), true)
            } else if (t.startsWith("-") || t.startsWith("•")) {
                bullets += t.trimStart('-', '•').trim()
            } else if (raw.startsWith(" ") || raw.startsWith("	")) {
                bullets += t
            } else if (t.contains(':') && t.indexOf(':') in 1..40 && isHeadingLabel(t.substring(0, t.indexOf(':')))) {
                flush()
                blocks += Block("heading", t.substring(0, t.indexOf(':')).trim(), emptyList(), true)
                val rest = t.substring(t.indexOf(':') + 1).trim()
                if (rest.isNotEmpty()) bullets += rest
            } else {
                bullets += t
            }
        }
        flush()
        return blocks
    }

    /**
     * True when the text before a colon is a short label (Job, Wok, Lif, Welfea pesen), not a
     * sentence that happens to contain a colon ("Sapos yu wok 30 aoa long wan wik: $965.40").
     */
    fun isHeadingLabel(label: String): Boolean {
        val t = label.trim()
        if (t.isEmpty() || t.length > 40 || t.contains('.') || t.contains(',') || t.contains(';')) return false
        if (t[0] == '$' || t[0].isDigit()) return false
        val words = t.split(Regex("\\s+")).filter { it.isNotEmpty() }
        return words.size in 1..4
    }

    /** Split after . ! ? when a capital letter, $ or digit follows (same idea as luksave_summary.split_sentences). */
    fun splitSentences(text: String): List<String> {
        val t = text.trim()
        if (t.isEmpty()) return emptyList()
        return t.split(Regex("(?<=[.!?])\\s+(?=[A-Z${'$'}0-9])")).map { it.trim() }.filter { it.isNotEmpty() }
    }

    /**
     * Multi-line / multi-sentence section body becomes bullets; heading lines stay headings.
     * Applies to File Bot blocks and to old plain lines_* so Job / Pay Details / accommodation all bullet.
     */
    fun normalizeSectionBlocks(blocks: List<Block>, plainLines: List<String> = emptyList()): List<Block> {
        val src = if (blocks.isNotEmpty()) blocks else plainLinesToSeedBlocks(plainLines)
        if (src.isEmpty()) return emptyList()
        val out = ArrayList<Block>()
        fun addBullets(items: List<String>, bold: Boolean) {
            val clean = items.map { it.trim() }.filter { it.isNotEmpty() }
            if (clean.isEmpty()) return
            val last = out.lastOrNull()
            if (last != null && last.type == "bullets" && last.bold == bold) {
                out[out.lastIndex] = Block("bullets", null, last.items + clean, bold)
            } else {
                out += Block("bullets", null, clean, bold)
            }
        }
        for (b in src) {
            when (b.type) {
                "heading" -> out += b
                "bullets" -> {
                    val items = ArrayList<String>()
                    b.text?.let { items += splitSentences(it).ifEmpty { listOf(it) } }
                    for (item in b.items) items += splitSentences(item).ifEmpty { listOf(item) }
                    addBullets(items, b.bold)
                }
                else -> {
                    val t = b.text.orEmpty().trim()
                    if (t.isEmpty()) continue
                    val colon = t.indexOf(':')
                    if (colon in 1..40 && isHeadingLabel(t.substring(0, colon))) {
                        out += Block("heading", t.substring(0, colon).trim(), emptyList(), true)
                        addBullets(splitSentences(t.substring(colon + 1)), false)
                    } else {
                        addBullets(splitSentences(t), b.bold)
                    }
                }
            }
        }
        return out
    }

    private fun plainLinesToSeedBlocks(lines: List<String>): List<Block> =
        lines.mapNotNull { raw ->
            val t = raw.trim()
            if (t.isEmpty()) null else Block("text", t, emptyList(), false)
        }

    // ------------------------------------------------------------------ cards

    /** Text in the chosen language, or the other language when that one is missing (never invented). */
    private fun pick(bi: String?, en: String?, lang: Lang): String? = if (lang == Lang.BI) (bi ?: en) else (en ?: bi)
    private fun pickList(bi: List<String>, en: List<String>, lang: Lang): List<String> =
        if (lang == Lang.BI) (if (bi.isNotEmpty()) bi else en) else (if (en.isNotEmpty()) en else bi)
    private fun pickBlocks(bi: List<Block>, en: List<Block>, lang: Lang): List<Block> =
        if (lang == Lang.BI) (if (bi.isNotEmpty()) bi else en) else (if (en.isNotEmpty()) en else bi)

    fun hasEnglish(s: Summary): Boolean =
        s.facts.any { it.valueEn != null || it.memoEn != null || it.linesEn.isNotEmpty() } ||
            s.sections.any { it.linesEn.isNotEmpty() || it.titleEn != null || it.blocksEn.isNotEmpty() }

    private fun norm(text: String?): String = text?.lowercase()?.replace(Regex("[^a-z0-9]+"), " ")?.trim().orEmpty()
    private fun titleNorm(sec: Section): String = listOf(norm(sec.titleBi), norm(sec.titleEn)).filter { it.isNotEmpty() }.joinToString(" ")
    private fun titleHas(sec: Section, vararg words: String): Boolean {
        val t = titleNorm(sec)
        return words.any { t.contains(it) }
    }
    private fun isBosSection(sec: Section) = sec.icon == "employer" || titleHas(sec, "bos", "kampani", "employer")
    private fun isDateSection(sec: Section) =
        (sec.icon == "calendar" || sec.icon == "length") ||
            titleHas(sec, "deit", "date", "stat mo en", "how long", "hamas wik", "start and end")
    private fun isConditionsSection(sec: Section) = sec.icon == "conditions" || titleHas(sec, "kondisen", "condition")
    private fun isPlaceSection(sec: Section) = sec.icon == "place" || titleNorm(sec) == "ples" || titleNorm(sec) == "place"
    private fun isPaySection(sec: Section) = sec.icon == "money" || titleNorm(sec) in setOf("pei", "pay", "pei blong yu")

    /**
     * The cards, in order. Employer absorbs Bos/Kampani contacts and a short sponsor/employer memo.
     * Farm absorbs the place fact and shows a map when lat/lon are in the file. Start and end share one card
     * (dates as dd MMM yyyy, plus the rounded length). Date and conditions sections are skipped (dates are on
     * the calendar card; conditions are in the checklist). Place sections are retitled Accommodation / Ples blong slip;
     * pay sections become Pay Details / Ol Ditel blong Pei. Old files that only have lines_* still work.
     */
    fun cards(s: Summary, lang: Lang, nextTitle: String?, nextLine: String?): List<Card> {
        val out = ArrayList<Card>()
        val usedFacts = HashSet<Int>()
        val usedSections = HashSet<Int>()
        fun L(text: String, center: Boolean = false, bold: Boolean = false, large: Boolean = false) =
            ShownLine(text, center, bold, large)
        fun L(texts: List<String>, center: Boolean = false, bold: Boolean = false) =
            texts.map { ShownLine(it, center, bold) }

        fun fact(icon: String): IndexedValue<Fact>? =
            s.facts.withIndex().firstOrNull { it.value.icon == icon && it.index !in usedFacts }

        // 1. Employer + memo + contacts from the Bos/Kampani section
        val emp = fact("employer")
        val bosIdx = s.sections.withIndex().firstOrNull { it.index !in usedSections && isBosSection(it.value) }
        if (emp != null || bosIdx != null) {
            if (emp != null) usedFacts += emp.index
            if (bosIdx != null) usedSections += bosIdx.index
            val f = emp?.value
            val bos = bosIdx?.value
            val title = pick(f?.labelBi, f?.labelEn, lang)
                ?: pick(bos?.titleBi, bos?.titleEn, lang)
                ?: if (lang == Lang.BI) "Bos" else "Employer"
            val big = pick(f?.valueBi, f?.valueEn, lang)
            val lines = ArrayList<ShownLine>()
            val memo = pick(f?.memoBi, f?.memoEn, lang) ?: if (lang == Lang.BI) DEFAULT_EMPLOYER_MEMO_BI else DEFAULT_EMPLOYER_MEMO_EN
            lines += L(memo)
            lines += L(pickList(f?.linesBi.orEmpty(), f?.linesEn.orEmpty(), lang))
            if (bos != null) lines += L(pickList(bos.linesBi, bos.linesEn, lang))
            val blocks = if (bos != null) pickBlocks(bos.blocksBi, bos.blocksEn, lang) else emptyList()
            out += Card("employer", title, big, lines, emptyList(), emptyList(), blocks = blocks)
        }

        // 2. Farm + place fact + map (lat/lon, or a known town name in the place / farm text)
        val farm = fact("farm")
        val placeF = fact("place")
        val farmVal = pick(farm?.value?.valueBi, farm?.value?.valueEn, lang)
        val placeVal = pick(placeF?.value?.valueBi, placeF?.value?.valueEn, lang)
            ?: pick(s.place?.labelBi, s.place?.labelEn, lang)
            ?: s.place?.town
        if (farm != null || placeF != null || s.place != null) {
            if (farm != null) usedFacts += farm.index
            if (placeF != null) usedFacts += placeF.index
            val title = pick(farm?.value?.labelBi, farm?.value?.labelEn, lang)
                ?: if (lang == Lang.BI) "Fam" else "Farm"
            val big = farmVal
            val lines = ArrayList<ShownLine>()
            lines += L(pickList(farm?.value?.linesBi.orEmpty(), farm?.value?.linesEn.orEmpty(), lang))
            if (placeVal != null && (big == null || !placeVal.equals(big, ignoreCase = true))) {
                lines += L(placeVal, center = true)
            }
            lines += L(pickList(placeF?.value?.linesBi.orEmpty(), placeF?.value?.linesEn.orEmpty(), lang), center = true)
            val pin = resolveMap(
                s, placeVal, farmVal,
                pick(placeF?.value?.valueBi, placeF?.value?.valueEn, lang),
                pick(farm?.value?.valueBi, farm?.value?.valueEn, Lang.EN),
                pick(farm?.value?.valueBi, farm?.value?.valueEn, Lang.BI)
            )
            out += Card(
                "farm", title, big, lines, emptyList(), emptyList(),
                mapLat = pin.first, mapLon = pin.second, mapTown = pin.third
            )
        }

        // 3. Start / "-" / End on their own centred lines, then Klosap length centred and bold.
        // Dates come from start_date/end_date or old calendar facts (dd/MM/yyyy or ISO), shown as dd MMM yyyy.
        val calFacts = s.facts.withIndex().filter { it.value.icon == "calendar" && it.index !in usedFacts }
        val lengthFact = fact("length")
        if (calFacts.isNotEmpty() || s.startDate != null || s.endDate != null || lengthFact != null) {
            calFacts.forEach { usedFacts += it.index }
            if (lengthFact != null) usedFacts += lengthFact.index
            fun factDate(i: Int): String? = calFacts.getOrNull(i)?.value?.let { pick(it.valueBi, it.valueEn, lang) }
            val startRaw = s.startDate ?: factDate(0)
            val endRaw = s.endDate ?: factDate(1)
            val startShown = formatDate(startRaw) ?: startRaw
            val endShown = formatDate(endRaw) ?: endRaw
            val title = if (lang == Lang.BI) "Stat mo En" else "Start and end"
            val lines = ArrayList<ShownLine>()
            if (startShown != null) lines += L(startShown, center = true, large = true)
            if (startShown != null && endShown != null) lines += L("-", center = true)
            if (endShown != null) lines += L(endShown, center = true, large = true)
            val length = lengthOf(startRaw, endRaw)?.let { lengthText(it, lang) }
                ?: lengthFact?.value?.let { pick(it.valueBi, it.valueEn, lang) }
            if (length != null) lines += L(length, center = true, bold = true)
            out += Card("calendar", title, null, lines, emptyList(), emptyList())
        }

        // Remaining facts (pay, hours, …)
        val vatu = payVatuLines(s, lang)
        var moneyFactShown = false
        for ((i, f) in s.facts.withIndex()) {
            if (i in usedFacts) continue
            val v = pick(f.valueBi, f.valueEn, lang) ?: continue
            usedFacts += i
            val lines = ArrayList<ShownLine>()
            pick(f.memoBi, f.memoEn, lang)?.let { lines += L(it) }
            lines += L(pickList(f.linesBi, f.linesEn, lang))
            if (f.icon == "money") {
                lines += vatu
                moneyFactShown = true
            }
            out += Card(f.icon, pick(f.labelBi, f.labelEn, lang).orEmpty(), v, lines, emptyList(), emptyList())
        }
        if (!moneyFactShown && vatu.isNotEmpty()) {
            val pay = resolvedPay(s)
            val title = if (lang == Lang.BI) "Pei" else "Pay"
            val big = pay.rate?.let { "${moneyText(it, pay.currency)}/hr" }
            out += Card("money", title, big, vatu, emptyList(), emptyList())
        }

        for ((i, sec) in s.sections.withIndex()) {
            if (i in usedSections) continue
            if (isBosSection(sec) || isDateSection(sec) || isConditionsSection(sec)) continue
            val rawLines = pickList(sec.linesBi, sec.linesEn, lang)
            val rows = sec.rows.mapNotNull { r -> pick(r.bi, r.en, lang)?.let { CardRow(it, r.a, r.b, r.bold) } }
            var blocks = pickBlocks(sec.blocksBi, sec.blocksEn, lang)
            if (blocks.isEmpty() && rawLines.isNotEmpty()) {
                blocks = when {
                    sec.icon == "farm" || titleHas(sec, "fam", "farm") ->
                        farmBlocksFromLines(rawLines) ?: bulletOrHeadingBlocks(rawLines)
                    sec.icon == "phone" || titleHas(sec, "welfea", "welfare", "sapot", "support") ->
                        welfareBlocksFromLines(rawLines)
                    else -> emptyList()
                }
            }
            // General rule: body content (Job, Pay Details, accommodation, leftover text) is bullets, not paragraphs.
            blocks = normalizeSectionBlocks(blocks, rawLines)
            val lines = emptyList<ShownLine>()
            if (lines.isEmpty() && rows.isEmpty() && blocks.isEmpty()) continue
            var title = pick(sec.titleBi, sec.titleEn, lang).orEmpty()
            if (isPlaceSection(sec)) title = if (lang == Lang.BI) "Ples blong slip" else "Accommodation"
            if (isPaySection(sec)) title = if (lang == Lang.BI) "Ol Ditel blong Pei" else "Pay Details"
            // Translation Assistant: EN title "Accommodation", BI "Ples blong slip" (Dan also wrote "Ples blo Silip").
            out += Card(sec.icon, title, null, lines, pickList(sec.colsBi, sec.colsEn, lang), rows, blocks = blocks)
        }
        if (nextTitle != null) out += Card("next", nextTitle, null, listOfNotNull(nextLine).map { ShownLine(it, center = true) }, emptyList(), emptyList(), isNext = true)
        return out
    }

    // ------------------------------------------------------------------ filename (LOO / IEA) and server reply

    /**
     * The file name the worker knows, with URL encoding undone. Navigation uses URLEncoder, which turns spaces into '+',
     * so "Daniel Dempsey TOTC-LEE-MAR27 - LOO.pdf" can arrive as "Daniel+Dempsey+TOTC-LEE-MAR27+-+LOO.pdf".
     */
    fun displayNameOf(filename: String): String {
        val raw = filename.substringAfterLast('/').substringAfterLast('\\')
        return try { java.net.URLDecoder.decode(raw, "UTF-8") } catch (e: Exception) { raw }
    }

    /** True for a Letter of Offer or Individual Employment Agreement. "Daniel Dempsey TOTC-LEE-MAR27 - LOO.pdf" counts. */
    fun isLooOrIea(filename: String): Boolean {
        val n = displayNameOf(filename)
        return Regex("""(?i)(^|[^A-Za-z0-9])(LOO|IEA)([^A-Za-z0-9]|$)""").containsMatchIn(n)
    }

    /** What happened when the app asked the server for the team's summary. */
    sealed class Load {
        object Idle : Load()
        object Loading : Load()
        data class Ready(val summary: Summary) : Load()
        data class None(val reason: Reason) : Load()
        enum class Reason { NO_TEAM_SUMMARY, NOT_ON_SERVER, NO_NETWORK, UNAUTHORISED, SERVER_ERROR, BAD_FILE, NO_TOKEN }

        fun message(lang: Lang): String {
            val bi = lang == Lang.BI
            val n = this as? None ?: return if (bi) "I stap lodim samari…" else "Loading the summary…"
            return when (n.reason) {
                Reason.NO_TEAM_SUMMARY -> if (bi) "I no gat samari blong tim ya yet." else "No summary for this team yet."
                Reason.NOT_ON_SERVER -> if (bi) "Samari i no stap long seva yet." else "The summary is not on the server yet."
                Reason.NO_NETWORK -> if (bi) "Mi no save kasem seva." else "Could not reach the server."
                Reason.UNAUTHORISED -> if (bi) "Mi no faendem samari (problema long saenem insaed)." else "Could not load the summary (sign-in problem)."
                Reason.SERVER_ERROR -> if (bi) "Seva i gat wan problema taem i lodim samari." else "The server had a problem loading the summary."
                Reason.BAD_FILE -> if (bi) "Mi no save ridim fael blong samari." else "The summary file could not be read."
                Reason.NO_TOKEN -> if (bi) "Mi no faendem samari (yu no saenem insaed)." else "Could not load the summary (not signed in)."
            }
        }
    }

    /** Turn an HTTP status + body (or a thrown error) into a Load. Never invents a summary. */
    fun loadFromReply(code: Int, body: String?): Load {
        if (code == 200 || code == 304) {
            val trimmed = body?.trim().orEmpty()
            if (trimmed.isEmpty()) return Load.None(Load.Reason.NO_TEAM_SUMMARY)
            parse(trimmed)?.let { return Load.Ready(it) }
            val foundFalse = trimmed.contains("\"found\"") && Regex("""["']found["']\s*:\s*false""").containsMatchIn(trimmed)
            return Load.None(if (foundFalse) Load.Reason.NO_TEAM_SUMMARY else Load.Reason.BAD_FILE)
        }
        return Load.None(when (code) {
            404 -> Load.Reason.NOT_ON_SERVER
            401, 403 -> Load.Reason.UNAUTHORISED
            else -> Load.Reason.SERVER_ERROR
        })
    }

    fun loadFromError(error: Throwable): Load {
        val name = error.javaClass.name
        val msg = (error.message ?: "").lowercase()
        // Retrofit HttpException when the service returns the body directly (not Response<>).
        val code = try {
            error.javaClass.methods.firstOrNull { it.name == "code" && it.parameterCount == 0 }?.invoke(error) as? Int
        } catch (e: Exception) { null }
        if (code != null) return loadFromReply(code, null)
        val network = name.contains("UnknownHost") || name.contains("SocketTimeout") || name.contains("ConnectException") ||
            name.contains("IOException") || name.contains("HttpException").not() && (msg.contains("unable to resolve") || msg.contains("failed to connect") || msg.contains("timeout") || msg.contains("network"))
        return Load.None(if (network) Load.Reason.NO_NETWORK else Load.Reason.SERVER_ERROR)
    }

    // ------------------------------------------------------------------ tiny JSON reader (org.json is Android-only)

    private class MiniJson(private val s: String) {
        private var i = 0
        fun readAll(): Any? { val v = value(); ws(); if (i != s.length) error("trailing text"); return v }
        private fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        private fun value(): Any? {
            ws()
            if (i >= s.length) error("eof")
            return when (val c = s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> string()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> if (c == '-' || c.isDigit()) num() else error("bad char $c")
            }
        }
        private fun lit(w: String, v: Any?): Any? { if (!s.startsWith(w, i)) error("bad literal"); i += w.length; return v }
        private fun num(): Double { val st = i; while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++; return s.substring(st, i).toDouble() }
        private fun obj(): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>(); i++; ws()
            if (s[i] == '}') { i++; return m }
            while (true) {
                ws(); val k = string(); ws(); if (s[i] != ':') error("colon"); i++
                m[k] = value(); ws()
                if (s[i] == ',') { i++; continue }
                if (s[i] == '}') { i++; return m }
                error("object")
            }
        }
        private fun arr(): List<Any?> {
            val l = ArrayList<Any?>(); i++; ws()
            if (s[i] == ']') { i++; return l }
            while (true) {
                l += value(); ws()
                if (s[i] == ',') { i++; continue }
                if (s[i] == ']') { i++; return l }
                error("array")
            }
        }
        private fun string(): String {
            if (s[i] != '"') error("string"); i++
            val sb = StringBuilder()
            while (true) {
                if (i >= s.length) error("unterminated")
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        when (val e = s[i++]) {
                            'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'r' -> sb.append('\r'); 'b' -> sb.append('\b'); 'f' -> sb.append('\u000c')
                            'u' -> { sb.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                            else -> sb.append(e)
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }
    }
}
