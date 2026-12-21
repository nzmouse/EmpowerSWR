package com.empowerswr.luksave.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BearerAuthInterceptorTest {
    @Test
    fun loginAndForgotPinPathsAreNotTreatedAsSessionExpiry() {
        assertTrue(BearerAuthInterceptor.isUnauthenticatedAuthPath("/api/api.php/login"))
        assertTrue(BearerAuthInterceptor.isUnauthenticatedAuthPath("/api/api.php/register"))
        assertTrue(BearerAuthInterceptor.isUnauthenticatedAuthPath("/api/api.php/verify_for_reset"))
        assertTrue(BearerAuthInterceptor.isUnauthenticatedAuthPath("/api/api.php/reset_pin"))
        assertTrue(BearerAuthInterceptor.isUnauthenticatedAuthPath("/api/api.php/app_version"))
    }

    @Test
    fun authenticatedApiPathsTriggerSessionExpiryOn401() {
        assertFalse(BearerAuthInterceptor.isUnauthenticatedAuthPath("/api/api.php/worker"))
        assertFalse(BearerAuthInterceptor.isUnauthenticatedAuthPath("/api/flights.php/flights"))
        assertFalse(BearerAuthInterceptor.isUnauthenticatedAuthPath("/api/update_emedical_date.php"))
        assertFalse(BearerAuthInterceptor.isUnauthenticatedAuthPath("/api/proxy/places-nearby.php"))
        assertFalse(BearerAuthInterceptor.isUnauthenticatedAuthPath("/api/uploads.php"))
    }
}
