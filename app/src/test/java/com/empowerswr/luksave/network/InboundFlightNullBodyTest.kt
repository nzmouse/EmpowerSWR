package com.empowerswr.luksave.network

import com.empowerswr.luksave.EmpowerApi
import com.empowerswr.luksave.InboundFlightDetails
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Retrofit 3.0 + Gson: HTTP 200 with body `null` (what flights.php/inbound sends when the
 * worker has no return flight). Suspend methods that return a body type directly, including
 * Kotlin `T?`, throw because Retrofit still treats the body as non-null. `Response<T>` does not.
 */
class InboundFlightNullBodyTest {

    private lateinit var server: MockWebServer
    private lateinit var api: EmpowerApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = Retrofit.Builder()
            .baseUrl(server.url("/api/"))
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(EmpowerApi::class.java)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun nullableSuspendReturnStillThrowsOnHttp200NullBody() = runBlocking {
        server.enqueue(jsonBody("null"))
        val nullableApi = Retrofit.Builder()
            .baseUrl(server.url("/api/"))
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(NullableInboundApi::class.java)
        try {
            nullableApi.getInboundFlightDetails("W1")
            fail("Retrofit 3.0 ignores Kotlin ? on suspend returns and should reject a null body")
        } catch (e: KotlinNullPointerException) {
            assertTrue(
                e.message.orEmpty().contains("was null but response body type was declared as non-null")
            )
        }
    }

    @Test
    fun inboundHttp200NullBodyIsNoInboundFlight() = runBlocking {
        server.enqueue(jsonBody("null"))
        val response = api.getInboundFlightDetails("W1")
        assertTrue(response.isSuccessful)
        assertEquals(200, response.code())
        assertNull(response.body())
        assertEquals("/api/flights.php/inbound?workerId=W1", server.takeRequest().path)
    }

    @Test
    fun inboundHttp200ObjectParsesFlight() = runBlocking {
        server.enqueue(
            jsonBody(
                """{"flightNo":"NZ123","flight":"NZ123","arrivalDate":"2026-12-21 10:00:00","flightFrom":"BNE"}"""
            )
        )
        val body = api.getInboundFlightDetails("W1").body()
        assertNotNull(body)
        assertEquals("NZ123", body!!.flightNo)
        assertEquals("BNE", body.flightFrom)
    }

    @Test
    fun inboundHttp404IsUnsuccessful() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(404)
                .addHeader("Content-Type", "application/json")
                .setBody("""{"error":"not found"}""")
        )
        val response = api.getInboundFlightDetails("W1")
        assertFalse(response.isSuccessful)
        assertEquals(404, response.code())
        assertNull(response.body())
    }

    @Test
    fun flightsAndPdbHttp200NullBodyDoNotThrow() = runBlocking {
        server.enqueue(jsonBody("null"))
        val flights = api.getFlightDetails("W1")
        assertTrue(flights.isSuccessful)
        assertNull(flights.body())

        server.enqueue(jsonBody("null"))
        val pdb = api.getPdbDetails("W1")
        assertTrue(pdb.isSuccessful)
        assertNull(pdb.body())
    }

    @Test
    fun flightsHttp404KeepsErrorBodyForExistingNoFlightHandling() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(404)
                .addHeader("Content-Type", "application/json")
                .setBody("""{"error":"No flight details found"}""")
        )
        val response = api.getFlightDetails("W1")
        assertFalse(response.isSuccessful)
        assertEquals(404, response.code())
        assertEquals("""{"error":"No flight details found"}""", response.errorBody()?.string())
    }

    @Test
    fun responseWrappedBodyAcceptsHttp200Null() = runBlocking {
        server.enqueue(jsonBody("null"))
        val responseApi = Retrofit.Builder()
            .baseUrl(server.url("/api/"))
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ResponseInboundApi::class.java)
        val response: Response<InboundFlightDetails> = responseApi.getInboundFlightDetails("W1")
        assertTrue(response.isSuccessful)
        assertNull(response.body())
    }

    private fun jsonBody(body: String) =
        MockResponse()
            .setResponseCode(200)
            .addHeader("Content-Type", "application/json")
            .setBody(body)

    private interface NullableInboundApi {
        @GET("flights.php/inbound")
        suspend fun getInboundFlightDetails(
            @Query("workerId") workerId: String
        ): InboundFlightDetails?
    }

    private interface ResponseInboundApi {
        @GET("flights.php/inbound")
        suspend fun getInboundFlightDetails(
            @Query("workerId") workerId: String
        ): Response<InboundFlightDetails>
    }
}
