package com.empowerswr.luksave.ui.pdf

/**
 * Plain-words title + 1–2 sentence explanation for a condition or deduction, so the worker does not have to read the PDF.
 * Bislama is the main language (English is a toggle). A missing value is never invented.
 *
 * Looked up in this order:
 *  1. the team's summary.json `conditions` map (File Bot; can include the amount)
 *  2. the PDF field tooltip, when it is a real sentence (not just a short label)
 *  3. the built-in dictionary for standard field names, or the pattern `accept_<name>_is_sponsor` → "<Name> is your visa sponsor"
 *  4. the field's own label
 *
 * English and Bislama here are DRAFTS for the Translation Assistant to check. They follow the wording of the
 * letter of acceptance on the test LOOs (TOTC-LEE-MAR27, TOTC-BAR-NOV26, CON-LAG-JAN27) and the SSCO IEA;
 * employer-specific names and dollar amounts stay out of the built-in text and go in summary.json when known.
 */
object ContractExplanations {

    data class Copy(val titleBi: String?, val titleEn: String?, val textBi: String?, val textEn: String?, val amount: String? = null)
    data class Shown(val title: String, val text: String?, val amount: String?)

    fun shown(name: String, label: String?, tooltip: String?, lang: ContractSummary.Lang, fromSummary: Copy?): Shown {
        val short = fieldKey(name)
        val dict = DICT[short] ?: sponsorCopy(short)
        val title = pick(fromSummary?.titleBi, fromSummary?.titleEn, dict?.titleBi, dict?.titleEn, lang)
            ?: tidyLabel(label, short)
        val amount = fromSummary?.amount?.trim()?.takeIf { it.isNotEmpty() }
        val text = pick(fromSummary?.textBi, fromSummary?.textEn, dict?.textBi, dict?.textEn, lang)
            ?: tooltipText(tooltip, title, short)
            ?: tidyLabel(label, short).takeIf { it.isNotBlank() && !it.equals(title, ignoreCase = true) }
        return Shown(title, text, amount)
    }

    fun fieldKey(name: String): String = name.substringAfterLast('.').trim().lowercase()

    /** "Daniel Dempsey TOTC-LEE-MAR27 - LOO.pdf" (and the same name after URLEncoder, with + for spaces) is an LOO. */
    // (filename helpers live on ContractSummary)

    private fun pick(biA: String?, enA: String?, biB: String?, enB: String?, lang: ContractSummary.Lang): String? {
        val bi = biA ?: biB
        val en = enA ?: enB
        return if (lang == ContractSummary.Lang.BI) (bi ?: en) else (en ?: bi)
    }

    /** Use the tooltip only when it reads as an explanation, not a short duplicate of the title or field name. */
    private fun tooltipText(tooltip: String?, title: String, short: String): String? {
        val t = tooltip?.replace(Regex("""\(\s*optional\s*\)""", RegexOption.IGNORE_CASE), " ")
            ?.replace('_', ' ')?.replace(Regex("\\s+"), " ")?.trim() ?: return null
        if (t.length < 24) return null
        if (t.equals(title, ignoreCase = true)) return null
        val tidied = short.replace('_', ' ')
        if (t.equals(tidied, ignoreCase = true)) return null
        return t
    }

    private fun tidyLabel(label: String?, short: String): String {
        var t = (label ?: "").trim()
        t = t.replace(Regex("""\(\s*optional\s*\)""", RegexOption.IGNORE_CASE), " ")
        t = t.replace(Regex("""^\s*(I agree|Deduction|Choice)\s*:\s*""", RegexOption.IGNORE_CASE), "")
        t = t.replace(Regex("""^\s*choice[_ ]""", RegexOption.IGNORE_CASE), "")
        t = t.replace('_', ' ').replace('-', ' ')
        t = t.replace(Regex("""\s+"""), " ").trim().trim('-', ':', ' ')
        if (t.isNotEmpty()) return t.replaceFirstChar { it.uppercase() }
        return short.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }

    /** accept_kyshan_is_sponsor / accept_connect_is_sponsor → "Kyshan is your visa sponsor." */
    fun sponsorCopy(short: String): Copy? {
        val m = Regex("""^accept_(.+)_is_sponsor$""").find(short) ?: return null
        val who = m.groupValues[1].replace('_', ' ').split(' ').filter { it.isNotEmpty() }
            .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
        if (who.isEmpty()) return null
        return Copy(
            "Sponsa blong yu", "Your sponsor",
            "$who i sponsa blong visa blong yu.",
            "$who is your visa sponsor."
        )
    }

    // ---- built-in dictionary (standard field names) ---------------------------------------------

    private fun e(titleBi: String, titleEn: String, textBi: String, textEn: String) =
        Copy(titleBi, titleEn, textBi, textEn)

    internal val DICT: Map<String, Copy> = mapOf(
        "accept_visa_subject_to_approval" to e(
            "Aprove blong visa", "Visa approval",
            "Ofa ya i dipen long aprove blong Temporary Work (International Relations) Visa (subclass 403) long PALM stream.",
            "This offer is subject to the approval of a Temporary Work (International Relations) Visa (subclass 403) in the PALM stream."
        ),
        "accept_multiyear_visa_not_guaranteed_work" to e(
            "Multi-yia visa", "Multi-year visa",
            "Sapos oli givim yu wan multi-yia visa, hem i no minim se oli garantim wok long Australia long fiuja.",
            "If you are granted a multi-year visa, that does not mean you are guaranteed work in Australia in the future."
        ),
        "accept_seasonal_up_to_9_months" to e(
            "Kasem 9 manis", "Up to 9 months",
            "Yu save wok long wan kontrak blong sot-taem wok kasem 9 manis.",
            "You can be employed in a contract of short-term work for up to 9 months."
        ),
        "accept_cannot_work_for_anyone_else" to e(
            "Wok nomo long sponsa", "Work only for your sponsor",
            "Taem yu wok long sponsa blong visa blong yu, yu no save wok long narafala man o kampani long Australia.",
            "While you are employed by your visa sponsor, you cannot work for anyone else in Australia."
        ),
        "accept_employment_ends_with_visa" to e(
            "Wok i finis wetem visa", "Work ends with your visa",
            "Wok blong yu i finis taem visa i finis o oli kansel, even sapos oli kolem wok ya permanent mo ongoing. Hem ia from raet blong yu blong wok long Australia i finis taem yu no gat valid visa.",
            "Your employment will end when your visa expires or is cancelled, even if the job is described as permanent and ongoing. This is because your right to work in Australia ends when you no longer have a valid visa."
        ),
        "accept_must_return_before_visa_expires" to e(
            "Go bak hom bifo visa i finis", "Return home before your visa ends",
            "Yu mas go bak long kantri blong yu bifo visa i finis.",
            "You must return to your home country before your visa expires."
        ),
        "accept_hours_as_stated" to e(
            "Aoas blong wok", "Hours of work",
            "Oli bae givim yu aoas blong wok olsem we seksin blong minimum aoas i talem long ofa blong wok.",
            "You will be offered hours of work as stated in the minimum hours of work section of your offer of employment."
        ),
        "accept_level2_after_3_months" to e(
            "Level 2 pei afta 3 manis", "Level 2 pay after 3 months",
            "Yu bae go long Level 2 pei afta 3 manis eksperiens long woka.",
            "You will advance to the Level 2 pay rate after 3 months of experience in the industry."
        ),
        "accept_employment_could_end_early" to e(
            "Wok i save finis eli", "Work could end early",
            "Wok blong yu i save finis eli. Notis period i save aplae anda long Fair Work Act 2009 mo eni Fair Work Instrument we i aplae.",
            "Your employment could end early. Notice periods may apply under the Fair Work Act 2009 and any applicable Fair Work Instrument."
        ),
        "accept_time_off_in_lieu" to e(
            "Taem-of long ples blong ovataem pei", "Time off instead of overtime pay",
            "Yu save agri long raeting blong tekem taem-of long ples blong pei blong evri ovataem we yu wok long kontrak ya.",
            "You may agree in writing to taking time off instead of being paid for overtime you work under this agreement."
        ),
        "accept_agree_to_ticked_deductions" to e(
            "Agri long ol dedaksen we i tik", "Agree to the ticked deductions",
            "Yu andastandem mo yu agri long ol dedaksen we i gat tik long tebol blong dedaksen.",
            "You understand and agree to the deductions that are ticked in the deductions table."
        ),
        "accept_deduction_changes_in_writing" to e(
            "Jenis mas stap long raeting", "Changes must be in writing",
            "Eni jenis long dedaksen bambae oli tokbaot wetem yu. Sapos yu agri, hem i mas stap long raeting taem yu sainem wan niu leta blong akceptens.",
            "Any change to deductions will be discussed with you. If you agree, it will be in writing by signing a new letter of acceptance."
        ),
        "accept_may_need_to_repay_another_way" to e(
            "Pembak long narafala rod", "Paying another way",
            "Sapos yu no wantem oli tekem dedaksen long pei blong yu, yu save nidim blong pembak vatu long narafala rod.",
            "If you do not want the deductions taken from your pay, you may need to pay the money back another way."
        ),
        "accept_upfront_over_less_than_12_weeks" to e(
            "Pembak kwik, aninit long 12 wik", "Faster repayment",
            "Sapos yu wantem ol fes dedaksen i kamaot long pei long taem we i sot moa long 12 wik, yu mas askem long raeting. Hem i save jenisim hamas pei yu tekem afta takis mo dedaksen.",
            "If you want the initial up-front deductions taken over less than 12 weeks, you must request this in writing. It may change the amount of pay you receive after tax and deductions."
        ),
        "accept_entitled_to_copy" to e(
            "Kopi blong ofa", "A copy of your offer",
            "Yu gat raet blong kasem wan kopi blong ofa blong wok.",
            "You are entitled to receive a copy of the offer of employment."
        ),
        "accept_drug_and_alcohol_rules" to e(
            "Rul blong drug mo alkohol", "Drug and alcohol rules",
            "Yu mas folem rul blong Drug mo Alkohol blong organizesen mo kam long wok long wan gudfala stet. Bos i save mekem random tes; sapos yu feil, oli sendem yu bak hom mo oli no save givim yu wok gen long PALM scheme wetem bos ya.",
            "You must respect the organisation's Drug and Alcohol rules and present yourself to work in a fit state. The employer may do random drug and alcohol testing; if you fail a test you will be sent home and will no longer be considered for the PALM scheme with that employer."
        ),
        "accept_performance_management_policy" to e(
            "Polisi blong wok mo kod blong kondakt", "Performance and code of conduct",
            "Yu andastandem mo yu agri long polisi blong performance management mo kod blong kondakt.",
            "You understand and agree to the performance management policy and the code of conduct."
        ),
        // Connect Group LOO (CON-LAG-JAN27)
        "accept_privacy_disclosure" to e(
            "Privacy – givim infomesen", "Privacy disclosure",
            "Yu givim oraet long bos blong givim o tekem infomesen abaot wok blong yu long ol stret institusen, blong folem ol loa taem yu wok long Australia.",
            "You authorise the employer to disclose or acquire information about your employment to or from the appropriate institutions, so it can carry out its statutory obligations while you work in Australia."
        ),
        "accept_alcohol_and_drug_policy" to e(
            "Polisi blong alkohol mo drug", "Alcohol and drug policy",
            "Haos i wan drae ples: no alkohol o drug i mas kam insaed, o yu dring o usum long haos o long saet blong kliyen. Yu mas no gat alkohol o drug we i no preskraeb long bodi taem yu kam long wok.",
            "The accommodation is a dry place: no alcohol or drugs may be brought in or consumed there or at the client's site. You must not have alcohol or unprescribed drugs in your body when you present for work."
        ),
        "accept_fine_and_toll_policy" to e(
            "Faen mo tol", "Fines and tolls",
            "Yu mas pem eni faen o tol we yu kasem, olsem faen we polis o kaonsel i givim.",
            "You agree that you must pay any fines or tolls you incur, such as those issued by state police or councils."
        ),
        "accept_no_preexisting_conditions" to e(
            "I no gat olfala so o injuri", "No pre-existing conditions",
            "Yu talem se yu no gat olfala so o injuri we i save stopper yu blong mekem wok we ofa ya i talem.",
            "You declare that you have no pre-existing conditions or injuries that would affect your ability to do the work set out in this offer of employment."
        ),
        "accept_alternate_work_sites" to e(
            "Narafala ples blong wok", "Other work sites",
            "Oli save askem yu blong wok long narafala saet blong same hos emplea. Oli bae arranjem stret haos mo trak blong muv i go long ples ya.",
            "You may also be required to work at an alternate site for this host employer. Suitable accommodation and transport will be arranged for the move."
        ),
        "accept_statutory_changes" to e(
            "Jenis we loa i mekem", "Statutory changes",
            "Bos bae talem yu long raeting sapos loa i jenisim pei, dedaksen o raet blong yu, mo bae oli folem loa blong wok blong mekem jenis ya.",
            "The employer will notify you in writing of any statutory changes to your pay, deductions or entitlements, and will action those changes in accordance with workplace laws."
        ),
        // SSCO IEA
        "accept_terms_explained" to e(
            "Ol tem oli eksplenem finis", "Terms have been explained",
            "Yu konfem se yu bin ridim, mo oli bin eksplenem, ol tem mo kondisen blong wok long agriemen ya, kasem we yu satisfe.",
            "You confirm you have read, and have had explained to your satisfaction, the terms and conditions of employment in this agreement."
        ),
        "accept_receipt_and_instructions" to e(
            "Yu kasem agriemen mo bae folem instrokson", "Receipt and instructions",
            "Yu aknolejem se yu kasem agriemen ya, mo yu bae wok olsem Seasonal Solutions Cooperative Limited (SSCO) we i emplea blong yu, mo Cooperative Member blong olgeta, i instriktem yu.",
            "You acknowledge receipt of this agreement and will carry out your employment as instructed by Seasonal Solutions Cooperative Limited (SSCO), who employs you, and their Cooperative Member."
        ),
        "accept_right_to_seek_advice" to e(
            "Raet blong askem advices", "Right to seek advice",
            "Yu gat raet blong askem advices long agriemen ya, mo oli bin givim yu stret taem blong mekem hemia bifo yu saenem.",
            "You have the right to seek advice on this agreement, and you confirm you have been given reasonable time to do so before entering into it."
        ),
        "accept_bound_by_agreement_and_rse_rules" to e(
            "Agriemen mo ol rul blong RSE", "Bound by the agreement and RSE rules",
            "Yu agri blong folem agriemen ya mo ol rul blong RSE we oli tikim long RSE visa blong yu, mo ol regulasen we i aplae taem yu stap long Niu Zilan.",
            "You agree to be bound by this agreement and the rules of RSE as they relate to your RSE visa and the applicable regulations while you are in New Zealand."
        ),
        "accept_tenancy_agreement" to e(
            "Agriemen blong haos", "Tenancy agreement",
            "Yu kasem kopi blong Tenancy Agreement blong yu; oli bin eksplenem long yu, mo yu agri blong folem ol tem blong hem.",
            "You have received a copy of your Tenancy Agreement, have had it explained to you, and agree to comply with its terms."
        ),
        "accept_loan_agreement" to e(
            "Agriemen blong loan", "Loan agreement",
            "Yu bin ridim mo oli bin eksplenem ol tem blong loan agriemen we SSCO i lendem mane long yu from oli pem sam ekspens long nem blong yu. Wok blong yu i dipen long saenem Loan Agreement mo pruf se yu setemap wan automatik pemen.",
            "You have read and had explained the loan agreement under which SSCO will lend you money by paying certain expenses on your behalf. Your employment is conditional on entering into the Loan Agreement and providing proof that you have set up an automatic payment."
        ),
        "accept_code_of_conduct_kava_drug_alcohol" to e(
            "Kod blong kondakt, kava, drug mo alkohol", "Code of conduct, kava, drug and alcohol",
            "Yu kasem kopi blong Code of Conduct, Kava Policy, mo Drug and Alcohol Policy. Oli bin eksplenem long yu, mo yu agri blong folem ol tem blong olgeta.",
            "You have received a copy of the Code of Conduct, Kava Policy, and Drug and Alcohol Policy. You have had them explained to you and agree to comply with their terms."
        ),
        // Deductions (amounts come from summary.json when File Bot knows them)
        "deduct_international_and_domestic_airfare" to e(
            "Plen tiket (intenasonal mo domestik)", "International and domestic airfare",
            "Kost blong plen tiket (intenasonal mo domestik) i kamaot long pei blong yu long taem we tebol blong dedaksen i talem.",
            "The cost of your international and domestic airfare is taken from your pay over the period in the deductions table."
        ),
        "deduct_international_airfare" to e(
            "Plen tiket (intenasonal)", "International airfare",
            "Kost blong intenasonal plen tiket (mo transfa, sapos i stap) i kamaot long pei blong yu long taem we tebol blong dedaksen i talem.",
            "The cost of your international airfare (and transfers, if listed) is taken from your pay over the period in the deductions table."
        ),
        "deduct_visa" to e(
            "Visa", "Visa",
            "Kost blong visa i kamaot long pei blong yu long taem we tebol blong dedaksen i talem.",
            "The cost of your visa is taken from your pay over the period in the deductions table."
        ),
        "deduct_cash_advance" to e(
            "Kaes advans", "Cash advance",
            "Wan kaes advans o loan we oli givim yu, oli tekem bak long pei blong yu long taem we tebol blong dedaksen i talem.",
            "A cash advance or loan paid to you is taken back from your pay over the period in the deductions table."
        ),
        "choice_cash_advance" to e(
            "Kaes advans (jis blong yu)", "Cash advance (your choice)",
            "Wan kaes advans o loan we oli givim yu, oli tekem bak long pei blong yu long taem we tebol blong dedaksen i talem. Yu decidem Yes o No.",
            "A cash advance or loan paid to you is taken back from your pay over the period in the deductions table. You choose Yes or No."
        ),
        "deduct_accommodation_week_in_advance" to e(
            "Haos wan wik advans", "Accommodation week in advance",
            "Kost blong haos long wan wik i kamaot long pei blong yu long advans, long taem we tebol blong dedaksen i talem.",
            "One week's accommodation is taken from your pay in advance, over the period in the deductions table."
        ),
        "deduct_transport_week_in_advance" to e(
            "Trak wan wik advans", "Transport week in advance",
            "Kost blong trak long wan wik i kamaot long pei blong yu long advans, long taem we tebol blong dedaksen i talem.",
            "One week's transport is taken from your pay in advance, over the period in the deductions table."
        ),
        "deduct_arrival_accommodation" to e(
            "Haos taem yu kasem", "Accommodation when you arrive",
            "Kost blong haos taem yu kasem (long wan naet, sapos i nidim). Sapos yumitu sherim rum, oli splitem stret kost long evri wokman.",
            "The cost of accommodation when you arrive (per night, if required). If the room is shared, the actual cost is split evenly between the workers."
        ),
        "deduct_arrival_food_allowance" to e(
            "Kakae taem yu kasem", "Food when you arrive",
            "Allawans blong kakae taem yu kasem, sapos i nidim, i kamaot long pei blong yu.",
            "A food allowance when you arrive, if required, is taken from your pay."
        ),
        "deduct_departure_accommodation" to e(
            "Haos taem yu go bak", "Accommodation when you go home",
            "Kost blong haos taem yu livim (long wan naet, sapos i nidim). Sapos yumitu sherim rum, oli splitem stret kost long evri wokman.",
            "The cost of accommodation when you leave (per night, if required). If the room is shared, the actual cost is split evenly between the workers."
        ),
        "deduct_departure_food_allowance" to e(
            "Kakae taem yu go bak", "Food when you go home",
            "Allawans blong kakae taem yu livim, sapos i nidim, i kamaot long pei blong yu.",
            "A food allowance when you leave, if required, is taken from your pay."
        ),
        "deduct_accommodation" to e(
            "Haos (evri wik)", "Accommodation (ongoing)",
            "Kost blong haos i kamaot long pei blong yu long evri wik, long taem we yu stap wok.",
            "Ongoing accommodation cost is taken from your pay for the duration of the placement."
        ),
        "deduct_health_insurance" to e(
            "Helt insurens", "Health insurance",
            "Helt insurens i kamaot long pei blong yu long taem we yu stap wok.",
            "Health insurance is taken from your pay for the duration of the placement."
        ),
        "deduct_transport" to e(
            "Trak (evri wik)", "Transport",
            "Kost blong trak i kamaot long pei blong yu long taem we yu stap wok.",
            "Transport is taken from your pay for the duration of the placement."
        ),
        "deduct_overnight_accommodation_transfers" to e(
            "Haos long transfa (wan naet)", "Overnight accommodation for transfers",
            "Kost blong haos long wan naet taem oli transfa yu, i kamaot long pei blong yu long taem we tebol blong dedaksen i talem.",
            "The cost of overnight accommodation during transfers is taken from your pay over the period in the deductions table."
        ),
        "deduct_meals_during_transfers" to e(
            "Kakae long transfa", "Meals during transfers",
            "Kost blong kakae taem oli transfa yu i kamaot long pei blong yu long taem we tebol blong dedaksen i talem.",
            "The cost of meals during transfers is taken from your pay over the period in the deductions table."
        ),
        "deduct_police_clearance" to e(
            "Polis kliarens", "Police clearance",
            "Kost blong polis kliarens, sapos i gat wan, i kamaot long pei blong yu long taem we tebol blong dedaksen i talem.",
            "The cost of a police clearance, if there is one, is taken from your pay over the period in the deductions table."
        )
    )
}
