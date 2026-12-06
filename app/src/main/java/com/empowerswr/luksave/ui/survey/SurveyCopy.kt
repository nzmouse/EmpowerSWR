package com.empowerswr.luksave.ui.survey

import com.empowerswr.luksave.ui.whatsnew.Bilingual

/** All screen text for the survey feed. Bislama first (main language), English under it. The Bislama is a DRAFT for the Translation Assistant to check. */
object SurveyCopy {
    val TITLE = Bilingual("Yu gat tingting?", "Have your say")
    val NEW_BADGE = Bilingual("Nyu", "New")
    val OPEN = Bilingual("Openem survey", "Open survey")
    val OPEN_AGAIN = Bilingual("Openem bakegen", "Open again")
    val I_DONE = Bilingual("Mi finis", "I've done it")
    val DONE_LABEL = Bilingual("Finis", "Done")
    val SEE_ALL = Bilingual("Luk olgeta survey", "See all surveys")
    val NOTE_ANON = Bilingual(
        "Survey ia i anonymous. Yumi no askem nem blong yu. Yu nidim intanet blong filimap.",
        "This survey is anonymous. We do not ask for your name. You need internet to fill it in."
    )
    val NOTE_NAMED = Bilingual(
        "Survey ia i save askem sam ditel blong yu. Yu nidim intanet blong filimap.",
        "This survey may ask for some of your details. You need internet to fill it in."
    )
    val OFFLINE = Bilingual(
        "Yu no gat intanet naoia. Traem bakegen taem yu gat intanet.",
        "You have no internet right now. Try again when you are online."
    )
    val EMPTY = Bilingual("I no gat survey naoia.", "There are no surveys right now.")
    val SCREEN_TITLE = Bilingual("Ol survey", "Surveys")
    val BACK = Bilingual("Gobak", "Back")
    val REFRESH = Bilingual("Luk bakegen", "Refresh")
    val SETTINGS_ROW = Bilingual("Ol survey", "Surveys")
    val SETTINGS_HINT = Bilingual("Luk ol survey we yu save filimap.", "See the surveys you can answer.")

    fun note(item: SurveyItem): Bilingual = if (item.anonymous) NOTE_ANON else NOTE_NAMED
}
