package com.empowerswr.luksave.ui.contact

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.empowerswr.luksave.ui.screens.findEmpowerActivity
import com.google.android.gms.auth.api.identity.GetPhoneNumberHintIntentRequest
import com.google.android.gms.auth.api.identity.Identity
import timber.log.Timber

/**
 * Phone Number Hint (Google Identity Services): the phone shows its own SIM numbers, the worker taps one.
 * No permission is needed. If Google Play services is missing or the worker cancels, [onUnavailable] or
 * nothing happens and the worker types the number instead. Returns a function that starts the hint.
 */
@Composable
fun rememberPhoneHint(onNumber: (String) -> Unit, onUnavailable: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        try {
            val activity = context.findEmpowerActivity() ?: return@rememberLauncherForActivityResult
            val number = Identity.getSignInClient(activity).getPhoneNumberFromIntent(result.data)
            if (!number.isNullOrBlank()) onNumber(number)
        } catch (e: Exception) {
            // Cancelled by the worker or no number returned: nothing to do, they can type it.
            Timber.d(e, "Phone Number Hint returned nothing")
        }
    }
    return start@{
        val activity = context.findEmpowerActivity()
        if (activity == null) {
            onUnavailable()
            return@start
        }
        try {
            Identity.getSignInClient(activity)
                .getPhoneNumberHintIntent(GetPhoneNumberHintIntentRequest.builder().build())
                .addOnSuccessListener { pendingIntent ->
                    try {
                        launcher.launch(IntentSenderRequest.Builder(pendingIntent).build())
                    } catch (e: Exception) {
                        Timber.w(e, "Could not launch Phone Number Hint")
                        onUnavailable()
                    }
                }
                .addOnFailureListener { e ->
                    Timber.w(e, "Phone Number Hint failed")
                    onUnavailable()
                }
        } catch (e: Exception) {
            Timber.w(e, "Phone Number Hint not available")
            onUnavailable()
        }
    }
}
