package com.empowerswr.luksave.ui.idphoto

/** Bislama-first copy for the ID-photo flow. Drafts for the Translation Assistant to check. */
object IdPhotoCopy {
    const val TITLE_BI = "Foto blong ID"
    const val TITLE_EN = "ID photo"

    const val SUB_BI = "Foto olsem paspot (35 × 45 mm) blong visa NZ, visa Ostrelia, mo paspot Vanuatu."
    const val SUB_EN = "A passport-style photo (35 × 45 mm) for NZ visas, Australian visas, and Vanuatu passports."

    const val START_BI = "Statem"
    const val START_EN = "Start"
    const val BACK_BI = "Bak"
    const val BACK_EN = "Back"
    const val NEXT_BI = "Nekis"
    const val NEXT_EN = "Next"
    const val TAKE_BI = "Tekem foto"
    const val TAKE_EN = "Take photo"
    const val RETAKE_BI = "Tekem bakegen"
    const val RETAKE_EN = "Take again"
    const val SEND_BI = "Sendem long Empower"
    const val SEND_EN = "Send to Empower"
    const val SENDING_BI = "Sendem…"
    const val SENDING_EN = "Sending…"
    const val SWITCH_BI = "Jenis kamera"
    const val SWITCH_EN = "Switch camera"
    const val FRONT_BI = "Fes kamera (yu wan)"
    const val FRONT_EN = "Front camera (selfie)"
    const val BACK_CAM_BI = "Bak kamera — askem narafala man i tekem i moa gud"
    const val BACK_CAM_EN = "Back camera — it's better if someone else takes it"
    const val PERMISSION_BI = "Aotori luksave i mas yusum kamera blong tekem foto blong ID."
    const val PERMISSION_EN = "Luksave needs the camera so you can take an ID photo."
    const val ALLOW_BI = "Aotoraesem kamera"
    const val ALLOW_EN = "Allow camera"
    const val GUIDE_TITLE_BI = "Olsem wanem tekem wan gud foto"
    const val GUIDE_TITLE_EN = "How to take a good photo"
    const val ASK_HELP_BI = "Sapos yu save, askem narafala man i tekem foto long bak kamera. Selfi i had tumas."
    const val ASK_HELP_EN = "If you can, ask someone else to take the photo with the back camera. A selfie is harder to get right."
    const val WARN_SEND_BI = "Samting i no stret yet. Yu save sendem, be Empower i save askem yu blong tekem bakegen."
    const val WARN_SEND_EN = "Some things are not quite right yet. You can still send it, but Empower may ask you to take it again."
    const val ALL_GOOD_BI = "Foto i luk gud. Yu rere blong sendem."
    const val ALL_GOOD_EN = "This photo looks good. You can send it."
    const val SENT_BI = "Foto i go finis long Empower."
    const val SENT_EN = "The photo has been sent to Empower."
    const val FAIL_BI = "Sendem i no wok. Traem bakegen taem net i stret."
    const val FAIL_EN = "The upload did not work. Try again when the internet is OK."
    const val RECENT_BI = "Foto i mas niu — insaed long 6 manis, mo i mas luk olsem yu tedei."
    const val RECENT_EN = "The photo must be recent — taken in the last 6 months, and look like you today."
    const val GLASSES_NOTE_BI = "Tekem aot glas mo hat. (Hat i okei sapos i blong rilijen o dokta, be evri fes i mas so.)"
    const val GLASSES_NOTE_EN = "Take off glasses and hats. (A hat is OK for religious or medical reasons, but your whole face must show.)"

    const val HOME_HINT_BI = "Tekem wan foto olsem paspot (35 × 45 mm) blong visa mo paspot."
    const val HOME_HINT_EN = "Take a passport-style photo (35 × 45 mm) for visas and passports."
    const val HOME_CTA = "Foto blong ID / ID photo"
    const val RETAKE_UPDATE_BI = "Tekem bakegen / apdetem"
    const val RETAKE_UPDATE_EN = "Retake / update"
    const val CHECK_PHOTO_BI = "Jekem foto"
    const val CHECK_PHOTO_EN = "Check photo"
    const val COMPATIBLE_BI = "I stret blong visa mo paspot"
    const val COMPATIBLE_EN = "Meets visa and passport photo rules"

    data class Tip(val good: Boolean, val titleBi: String, val titleEn: String, val art: Art)

    /** Guide cartoon kinds. ONE_FACE was dropped; SIZE and TILT are new Don'ts. */
    enum class Art { NEUTRAL, SMILE, EYES, GLASSES, HAT, LIGHT, SIDE, TILT, BACKGROUND, SIZE, BLUR }

    val tips = listOf(
        Tip(true, "Fes i stret, maot i sarem, ae i open", "Neutral face, mouth closed, eyes open", Art.NEUTRAL),
        Tip(false, "No smol", "Don't smile", Art.SMILE),
        Tip(false, "Ae i mas open", "Eyes must be open", Art.EYES),
        Tip(false, "Tekem aot glas", "Take off glasses", Art.GLASSES),
        Tip(false, "Tekem aot hat (i okei blong rilijen)", "No hat (religious covering OK)", Art.HAT),
        // Bislama is a draft.
        Tip(false, "No sado long fes", "No shadows on your face", Art.LIGHT),
        Tip(false, "Fes i mas stret, no tanem saed", "Head straight, not turned", Art.SIDE),
        // Bislama is a draft.
        Tip(false, "No tiltim hed", "Don't tilt your head", Art.TILT),
        // Caption is the rule; the tile is a Don't (busy backdrop).
        Tip(false, "Plen laet bakgraon", "Plain light background", Art.BACKGROUND),
        // Bislama is a draft.
        Tip(false, "Fes i no tumas smol o tumas bigwan", "Face not too small or too big", Art.SIZE),
        Tip(false, "Foto i mas klia, no blari", "Must be sharp, not blurry", Art.BLUR)
    )
}
