package com.empowerswr.luksave.ui.whatsnew

/**
 * The "What's new" notes, bundled in the app, one entry per release. Pure Kotlin (no Android classes) so it is tested on a computer.
 *
 * To add notes for a new release: add ONE [WhatsNewRelease] at the end of [WhatsNewNotes.releases] with the
 * release's versionCode (the number in app/build.gradle.kts). Nothing else changes. A build with no entry of its own
 * shows nothing; a worker who skipped a release sees the newest entry between their old and new version.
 *
 * Every string is written in Bislama and English. Bislama is shown first (main language), English under it.
 * The Bislama is a DRAFT for the Translation Assistant to check.
 */
data class Bilingual(val bi: String, val en: String)

/** Which animated picture an item uses (icon in the card, illustration in the walkthrough). */
enum class WhatsNewArt { SIGN, SUMMARY, PHOTO, CONTACT, SURVEY }

data class WhatsNewItem(
    val art: WhatsNewArt,
    val title: Bilingual,
    /** One line for the card. */
    val short: Bilingual,
    /** A few sentences for the walkthrough page. */
    val detail: Bilingual
)

data class WhatsNewRelease(
    val versionCode: Int,
    val versionName: String,
    val nickname: String?,
    val items: List<WhatsNewItem>
) {
    val label: String get() = if (nickname.isNullOrBlank()) versionName else "$versionName · $nickname"
}

object WhatsNewNotes {

    /** Screen text that is not tied to one release. */
    val CARD_TITLE = Bilingual("Samting i nyu", "What's new")
    val LEARN_MORE = Bilingual("Lanem moa", "Learn more")
    val GOT_IT = Bilingual("Okei", "Got it")
    val SKIP = Bilingual("Lusum", "Skip")
    val NEXT = Bilingual("Nekis", "Next")
    val DONE = Bilingual("Finis", "Done")
    val SETTINGS_ROW = Bilingual("Samting i nyu", "What's new")
    val SETTINGS_HINT = Bilingual("Luk ol nyu samting long app ya.", "See what is new in this app.")

    /** Oldest first. Add new releases at the end. */
    val releases: List<WhatsNewRelease> = listOf(
        WhatsNewRelease(
            versionCode = 14,
            versionName = "4.1",
            nickname = "Fish",
            items = listOf(
                WhatsNewItem(
                    art = WhatsNewArt.SIGN,
                    title = Bilingual("Sainem ol fom insaed long app", "Sign your forms in the app"),
                    short = Bilingual(
                        "Open fom, tikim ol bokis, mo droem saen blong yu wetem finga.",
                        "Open a form, tick the boxes and draw your signature with your finger."
                    ),
                    detail = Bilingual(
                        "Go long Documents, mo presem wan fom we i stap anda long \"To Sign\". " +
                            "Tikim ol bokis, droem saen blong yu, mo presem Save. " +
                            "Fom i go long Empower otomatik, mo bambae yu save lukluk kopi we yu sainem finis.",
                        "Go to Documents and tap a form under \"To Sign\". Tick the boxes, draw your signature and tap Save. " +
                            "The form is sent to Empower for you, and you can open your signed copy later."
                    )
                ),
                WhatsNewItem(
                    art = WhatsNewArt.SUMMARY,
                    title = Bilingual("Samari blong kontrak long Bislama", "Contract summary in Bislama"),
                    short = Bilingual(
                        "Ridim kontrak blong yu long smol kad, bifo yu sainem.",
                        "Read your contract as short cards before you sign."
                    ),
                    detail = Bilingual(
                        "Taem yu open wan kontrak, wan samari i save soem hu i bos blong yu, ples blong wok long wan map, " +
                            "ol dei, aoa mo pei. Ol kondisen i gat simpol toktok tu. Yu save jenisim i go long Inglis.",
                        "When you open a contract, a summary can show your employer, the workplace on a map, the dates, hours and pay. " +
                            "Each condition also has a plain-words explanation. You can switch it to English."
                    )
                ),
                WhatsNewItem(
                    art = WhatsNewArt.PHOTO,
                    title = Bilingual("Foto blong ID blong visa mo paspot", "ID photo for visas and passports"),
                    short = Bilingual(
                        "Tekem foto olsem paspot long fon blong yu. App i jekem foto blong yu.",
                        "Take a passport-style photo on your phone. The app checks it for you."
                    ),
                    detail = Bilingual(
                        "Presem \"Foto blong ID\" long Home. App i soem ol piksa blong gud foto mo nogud foto, " +
                            "mo afta i jekem fes, saes, laet, bakgraon, mo i no blari. " +
                            "Taem foto i luk gud, sendem i go long Empower. Foto ya i blong visa blong NZ mo Ostrelia, mo paspot blong Vanuatu.",
                        "Tap \"ID photo\" on Home. The app shows pictures of good and bad photos, then checks your face, size, light, " +
                            "background and sharpness. When the photo looks good, send it to Empower. " +
                            "It is used for NZ and Australian visas and Vanuatu passports."
                    )
                ),
                WhatsNewItem(
                    art = WhatsNewArt.CONTACT,
                    title = Bilingual("Moa rod blong kontaktem yu", "More ways to contact you"),
                    short = Bilingual(
                        "Putum WhatsApp, IMO, Facebook mo Messenger blong yu.",
                        "Add your WhatsApp, IMO, Facebook and Messenger."
                    ),
                    detail = Bilingual(
                        "Long Profile, jenisim kontak blong yu. Putum ol namba mo nem blong yu, " +
                            "mo presem \"Yusum namba blong fon ya\" blong putum namba blong fon kwik. " +
                            "Ol jenis i go long Empower blong jekem.",
                        "On your Profile, edit your contact details. Add your numbers and names, and tap \"Use this phone's number\" " +
                            "to fill in the number quickly. Changes go to Empower to be checked."
                    )
                ),
                WhatsNewItem(
                    art = WhatsNewArt.SURVEY,
                    title = Bilingual("Yu gat tingting? Talem long ol survey", "Have your say in surveys"),
                    short = Bilingual(
                        "Ansarem ol survey long Home mo talem tingting blong yu.",
                        "Answer surveys from Home and tell us what you think."
                    ),
                    detail = Bilingual(
                        "Taem i gat wan nyu survey, wan kad \"Yu gat tingting?\" i soemap long Home. " +
                            "Presem \"Openem survey\" blong ansarem long Bislama. Sam survey oli no askem nem blong yu. " +
                            "Taem yu finis, presem \"Mi finis\". Yu save luk olgeta survey long Settings.",
                        "When there is a new survey, a \"Have your say\" card shows on Home. " +
                            "Tap \"Open survey\" to answer it in Bislama. Some surveys do not ask your name. " +
                            "When you are done, tap \"I've done it\". You can see all surveys in Settings."
                    )
                )
            )
        )
    )

    /** The newest release with notes whose code is above [lastSeen] and not above [current], or null. */
    fun newerThan(lastSeen: Int, current: Int): WhatsNewRelease? =
        releases.filter { it.versionCode > lastSeen && it.versionCode <= current }.maxByOrNull { it.versionCode }

    /** For the Settings row: notes for this build, else the newest older entry, else the newest entry. */
    fun forCurrent(current: Int): WhatsNewRelease? =
        releases.filter { it.versionCode <= current }.maxByOrNull { it.versionCode } ?: releases.maxByOrNull { it.versionCode }

    fun byCode(code: Int): WhatsNewRelease? = releases.firstOrNull { it.versionCode == code }
}

/** Decides whether the card shows. Pure, so it is tested on a computer. */
object WhatsNewGate {

    data class Decision(
        /** Notes to show now, or null. */
        val show: WhatsNewRelease?,
        /** Save this code silently right now (fresh install), or null. */
        val saveNow: Int?
    )

    /**
     * @param lastSeen the stored versionCode, 0 when nothing is stored
     * @param current this build's versionCode
     * @param freshInstall true when the app was installed new (never updated from an older build)
     *
     * Nothing stored and a fresh install: save the current code and show nothing.
     * Nothing stored but the app was UPDATED (an older build without this feature): show the notes, because the worker has not seen them.
     * Stored lower than current: show the newest notes in between. Stored equal or higher: nothing.
     */
    fun decide(lastSeen: Int, current: Int, freshInstall: Boolean): Decision {
        if (lastSeen <= 0 && freshInstall) return Decision(show = null, saveNow = current)
        if (lastSeen >= current) return Decision(show = null, saveNow = null)
        return Decision(show = WhatsNewNotes.newerThan(lastSeen, current), saveNow = null)
    }
}
