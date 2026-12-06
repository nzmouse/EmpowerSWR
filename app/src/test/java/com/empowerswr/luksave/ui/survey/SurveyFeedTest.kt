package com.empowerswr.luksave.ui.survey

import okhttp3.CookieJar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class SurveyFeedTest {

    private val tlmb = "416c45da-6660-4700-ad69-cf610fa962fe"
    private val now = Instant.parse("2026-12-06T02:00:00Z").toEpochMilli()

    private fun item(
        id: String = tlmb, audience: String = "all", starts: String? = null, ends: String? = null, anonymous: Boolean = true
    ) = SurveyItem(id, "Title", "Taetol", "Blurb", "Blurb bi", anonymous, audience, starts, ends, null)

    // ---- audience ----
    @Test fun allMatchesEveryone() {
        assertTrue(SurveyAudience.matches("all", null, emptySet()))
        assertTrue(SurveyAudience.matches("ALL", "palm", setOf(1)))
        assertTrue(SurveyAudience.matches("", null, emptySet())) // blank = server default "all"
        assertTrue(SurveyAudience.matches(null, null, emptySet()))
    }

    @Test fun schemeSurveysNeedAKnownScheme() {
        assertTrue(SurveyAudience.matches("palm", "palm", emptySet()))
        assertFalse(SurveyAudience.matches("palm", "rse", emptySet()))
        assertFalse(SurveyAudience.matches("palm", null, emptySet()))
        assertTrue(SurveyAudience.matches("rse", "rse", emptySet()))
        assertFalse(SurveyAudience.matches("rse", null, emptySet()))
        assertTrue(SurveyAudience.matches("palm,rse", "rse", emptySet()))
    }

    @Test fun teamSurveysNeedAKnownTeam() {
        assertTrue(SurveyAudience.matches("team:12", null, setOf(12)))
        assertFalse(SurveyAudience.matches("team:12", null, emptySet()))
        assertFalse(SurveyAudience.matches("team:12", "palm", setOf(13)))
        assertTrue(SurveyAudience.matches("team:12,15", null, setOf(15)))
        assertTrue(SurveyAudience.matches("team:12 team:15", null, setOf(15)))
        assertFalse(SurveyAudience.matches("team:12,15", null, setOf(16)))
        assertFalse(SurveyAudience.matches("team:abc", null, setOf(1)))
    }

    @Test fun mixedAudienceMatchesAnyPart() {
        assertTrue(SurveyAudience.matches("rse team:12", "palm", setOf(12)))
        assertTrue(SurveyAudience.matches("rse team:12", "rse", emptySet()))
        assertFalse(SurveyAudience.matches("rse team:12", "palm", setOf(3)))
    }

    @Test fun unknownWorkerSeesOnlyAll() {
        val items = listOf(item("a1234567", "all"), item("b1234567", "palm"), item("c1234567", "rse"), item("d1234567", "team:5"))
        val v = SurveyLogic.visible(items, scheme = null, teamIds = emptySet(), nowMs = now)
        assertEquals(listOf("a1234567"), v.map { it.id })
    }

    @Test fun schemeFromCountryMirrorsHome() {
        assertEquals("rse", SurveyAudience.schemeFromCountry("NZ"))
        assertEquals("rse", SurveyAudience.schemeFromCountry(" new zealand "))
        assertEquals("palm", SurveyAudience.schemeFromCountry("Australia"))
        assertEquals("palm", SurveyAudience.schemeFromCountry("AU"))
        assertEquals("palm", SurveyAudience.schemeFromCountry("PALM"))
        assertNull(SurveyAudience.schemeFromCountry(""))
        assertNull(SurveyAudience.schemeFromCountry(null))
        assertNull(SurveyAudience.schemeFromCountry("Fiji"))
    }

    // ---- dates ----
    @Test fun datesAreChecked() {
        assertTrue(SurveyLogic.isInDate(item(starts = "2026-12-01T00:00:00Z", ends = "2026-12-31T00:00:00Z"), now))
        assertFalse(SurveyLogic.isInDate(item(starts = "2026-12-07T00:00:00Z"), now))
        assertFalse(SurveyLogic.isInDate(item(ends = "2026-12-05T00:00:00Z"), now))
        assertTrue(SurveyLogic.isInDate(item(starts = null, ends = null), now))
        assertTrue(SurveyLogic.isInDate(item(starts = "not a date", ends = ""), now)) // unreadable = no limit
    }

    // ---- seen / done ----
    @Test fun newPendingAndDone() {
        val a = item("aaaaaaaa"); val b = item("bbbbbbbb")
        val vis = listOf(a, b)
        assertEquals(2, SurveyLogic.newCount(vis, emptySet(), emptySet()))
        assertEquals(1, SurveyLogic.newCount(vis, setOf("aaaaaaaa"), emptySet())) // opened = no longer new
        assertEquals(0, SurveyLogic.newCount(vis, setOf("aaaaaaaa", "bbbbbbbb"), emptySet()))
        assertEquals(listOf("bbbbbbbb"), SurveyLogic.pending(vis, setOf("aaaaaaaa")).map { it.id })
        assertFalse(SurveyLogic.isNew("aaaaaaaa", emptySet(), setOf("aaaaaaaa"))) // done is never new
        assertEquals(0, SurveyLogic.pending(vis, setOf("aaaaaaaa", "bbbbbbbb")).size)
    }

    // ---- parsing ----
    @Test fun parsesAnExampleResponse() {
        val body = """{"version":1,"generated_at":"2026-12-06T02:00:00Z","surveys":[
          {"id":"$tlmb","title_en":"Temporary Labour Migration Bill Survey","title_bi":"Temporari Leba Migresen Bill Sevei",
           "blurb_en":"Tell VAC what you think.","blurb_bi":"Talem VAC wanem tingting blong yu.",
           "anonymous":true,"audience":"all","starts_at":"2026-12-01T00:00:00Z","ends_at":null,"thank_you_url":null}]}"""
        val items = SurveyFeedParser.parse(body)!!
        assertEquals(1, items.size)
        val s = items[0]
        assertEquals(tlmb, s.id)
        assertTrue(s.anonymous)
        assertEquals("all", s.audience)
        assertNull(s.endsAt)
        assertEquals("https://survey.empowerswr.com/?id=$tlmb&lang=bi", SurveyUrls.openUrl(s.id))
    }

    @Test fun anonymousMeansClearlyTrue() {
        fun anon(v: String) = SurveyFeedParser.parse("""{"surveys":[{"id":"aaaaaaaa","title_en":"T","anonymous":$v}]}""")!![0].anonymous
        assertTrue(anon("true")); assertTrue(anon("1")); assertTrue(anon("\"1\""))
        assertFalse(anon("false")); assertFalse(anon("0")); assertFalse(anon("null")); assertFalse(anon("\"yes please\""))
        // missing key
        assertFalse(SurveyFeedParser.parse("""{"surveys":[{"id":"aaaaaaaa","title_en":"T"}]}""")!![0].anonymous)
    }

    @Test fun badRowsAndBodiesAreRejected() {
        assertNull(SurveyFeedParser.parse("not json"))
        assertNull(SurveyFeedParser.parse("[]"))
        assertNull(SurveyFeedParser.parse("""{"nope":1}"""))
        val items = SurveyFeedParser.parse("""{"surveys":[
            {"id":"../evil?x=1","title_en":"bad id"},
            {"title_en":"no id"},
            {"id":"aaaaaaaa"},
            {"id":"bbbbbbbb","title_bi":"only bislama"}]}""")!!
        assertEquals(listOf("bbbbbbbb"), items.map { it.id })
        assertEquals("only bislama", items[0].titleEn)
        assertEquals("all", items[0].audience)
    }

    // ---- anonymity guards ----
    @Test fun openUrlHasOnlyIdAndLang() {
        val url = SurveyUrls.openUrl(tlmb, "bi")
        assertEquals("https://survey.empowerswr.com/?id=$tlmb&lang=bi", url)
        assertEquals("https://survey.empowerswr.com/?id=$tlmb&lang=en", SurveyUrls.openUrl(tlmb, "en"))
        assertEquals("https://survey.empowerswr.com/?id=$tlmb&lang=bi", SurveyUrls.openUrl(tlmb, "evil&token=x"))
        assertFalse(url.contains("token") || url.contains("worker") || url.contains("device"))
    }

    @Test fun badIdsCannotMakeAnAddress() {
        for (bad in listOf("", "a", "../x", "id=1&token=2", "a b c d e f g h", "https://evil.example/")) {
            assertFalse(bad, SurveyUrls.isValidId(bad))
        }
        assertTrue(SurveyUrls.isValidId(tlmb))
    }

    @Test fun feedClientHasNoInterceptorsAndNoCookies() {
        val c = SurveyFeed.buildClient()
        assertTrue("no app interceptor (no JWT)", c.interceptors.isEmpty())
        assertTrue("no network interceptor", c.networkInterceptors.isEmpty())
        assertTrue("no cookies", c.cookieJar === CookieJar.NO_COOKIES)
        assertNotNull(SurveyFeed.FEED_URL)
        assertTrue(SurveyFeed.FEED_URL.startsWith("https://survey.empowerswr.com/"))
    }
}
