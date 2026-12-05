package com.empowerswr.luksave.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.navigation.NavHostController
import com.empowerswr.luksave.EmpowerViewModel
import com.empowerswr.luksave.ui.contact.ContactCopy
import com.empowerswr.luksave.ui.contact.ContactForm
import com.empowerswr.luksave.ui.contact.ContactNumbers
import com.empowerswr.luksave.ui.contact.rememberPhoneHint
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditContactScreen(viewModel: EmpowerViewModel, navController: NavHostController) {
    val workerDetails by viewModel.workerDetails
    var primaryPhone by remember { mutableStateOf(workerDetails?.phone ?: "") }
    var secondaryPhone by remember { mutableStateOf(workerDetails?.phone2 ?: "") }
    var aunzPhone by remember { mutableStateOf(workerDetails?.aunzPhone ?: "") }
    var email by remember { mutableStateOf(workerDetails?.email ?: "") }
    var whatsapp by remember { mutableStateOf(workerDetails?.whatsappNo ?: "") }
    var imo by remember { mutableStateOf(workerDetails?.imoNo ?: "") }
    var facebook by remember { mutableStateOf(workerDetails?.socialFB ?: "") }
    var messenger by remember { mutableStateOf(workerDetails?.socialMessenger ?: "") }
    // "Same as my phone" starts on when the saved WhatsApp / IMO number already equals the primary phone.
    var sameWhatsapp by remember { mutableStateOf(ContactNumbers.sameNumber(workerDetails?.whatsappNo, workerDetails?.phone)) }
    var sameImo by remember { mutableStateOf(ContactNumbers.sameNumber(workerDetails?.imoNo, workerDetails?.phone)) }
    var isSaving by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()
    val context = LocalContext.current

    val startHint = rememberPhoneHint(
        onNumber = { primaryPhone = ContactNumbers.fromHint(it) },
        onUnavailable = { coroutineScope.launch { snackbarHostState.showSnackbar(ContactCopy.HINT_FAILED) } }
    )

    val effectiveWhatsapp = if (sameWhatsapp) primaryPhone else whatsapp
    val effectiveImo = if (sameImo) primaryPhone else imo
    val phoneKeyboard = KeyboardOptions(keyboardType = KeyboardType.Phone)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(ContactCopy.TITLE) },
                navigationIcon = {
                    IconButton(onClick = {
                        focusManager.clearFocus()
                        navController.popBackStack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .verticalScroll(scrollState)
                    .imePadding(),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.Top
            ) {
                Text(ContactCopy.PRIMARY, style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = primaryPhone,
                    onValueChange = { primaryPhone = it.take(ContactNumbers.MAX_PHONE) },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = phoneKeyboard,
                    singleLine = true,
                    label = { Text(ContactCopy.PRIMARY) }
                )
                TextButton(onClick = { startHint() }) { Text(ContactCopy.USE_PHONE_HINT) }

                Spacer(modifier = Modifier.height(4.dp))
                Text(ContactCopy.SECONDARY, style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = secondaryPhone,
                    onValueChange = { secondaryPhone = it.take(ContactNumbers.MAX_PHONE) },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = phoneKeyboard,
                    singleLine = true,
                    label = { Text(ContactCopy.SECONDARY) }
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(ContactCopy.AUNZ, style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = aunzPhone,
                    onValueChange = { aunzPhone = it.take(ContactNumbers.MAX_PHONE) },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = phoneKeyboard,
                    singleLine = true,
                    label = { Text(ContactCopy.AUNZ) }
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(ContactCopy.EMAIL, style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = email,
                    onValueChange = { email = it.take(ContactNumbers.MAX_EMAIL) },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    label = { Text(ContactCopy.EMAIL) }
                )

                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    ContactCopy.SOCIAL_TITLE,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(12.dp))

                // WhatsApp
                Text(ContactCopy.WHATSAPP, style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = sameWhatsapp, onCheckedChange = { sameWhatsapp = it })
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(ContactCopy.SAME_PHONE, style = MaterialTheme.typography.bodyMedium)
                }
                TextField(
                    value = effectiveWhatsapp,
                    onValueChange = { whatsapp = it.take(ContactNumbers.MAX_PHONE) },
                    enabled = !sameWhatsapp,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = phoneKeyboard,
                    singleLine = true,
                    label = { Text(ContactCopy.WHATSAPP) }
                )
                val waUrl = ContactNumbers.waUrl(effectiveWhatsapp)
                TextButton(
                    enabled = waUrl != null,
                    onClick = {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, waUrl!!.toUri()))
                        } catch (e: ActivityNotFoundException) {
                            coroutineScope.launch { snackbarHostState.showSnackbar(ContactCopy.WA_OPEN_FAILED) }
                        }
                    }
                ) { Text(ContactCopy.OPEN_WA) }
                if (ContactNumbers.needsCountryCode(effectiveWhatsapp)) {
                    Text(
                        ContactCopy.WA_NEEDS_CODE,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                // IMO
                Spacer(modifier = Modifier.height(12.dp))
                Text(ContactCopy.IMO, style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = sameImo, onCheckedChange = { sameImo = it })
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(ContactCopy.SAME_PHONE, style = MaterialTheme.typography.bodyMedium)
                }
                TextField(
                    value = effectiveImo,
                    onValueChange = { imo = it.take(ContactNumbers.MAX_PHONE) },
                    enabled = !sameImo,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = phoneKeyboard,
                    singleLine = true,
                    label = { Text(ContactCopy.IMO) }
                )

                // Facebook and Messenger
                Spacer(modifier = Modifier.height(16.dp))
                Text(ContactCopy.FACEBOOK, style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = facebook,
                    onValueChange = { facebook = it.take(ContactNumbers.MAX_SOCIAL) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(ContactCopy.FACEBOOK) }
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(ContactCopy.MESSENGER, style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = messenger,
                    onValueChange = { messenger = it.take(ContactNumbers.MAX_SOCIAL) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(ContactCopy.MESSENGER) }
                )

                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = {
                        focusManager.clearFocus()
                        val form = ContactForm.build(
                            phone = primaryPhone, phone2 = secondaryPhone, aunzPhone = aunzPhone, email = email,
                            whatsappNo = effectiveWhatsapp, imoNo = effectiveImo, facebook = facebook, messenger = messenger
                        )
                        val problem = when {
                            form.phone.isBlank() -> ContactCopy.PRIMARY_REQUIRED
                            !ContactNumbers.isPlausiblePhone(form.phone) -> ContactCopy.PHONE_BAD
                            form.phone2.isNotBlank() && !ContactNumbers.isPlausiblePhone(form.phone2) -> ContactCopy.PHONE_BAD
                            form.aunzPhone.isNotBlank() && !ContactNumbers.isPlausiblePhone(form.aunzPhone) -> ContactCopy.PHONE_BAD
                            form.whatsappNo.isNotBlank() && !ContactNumbers.isPlausiblePhone(form.whatsappNo) -> ContactCopy.PHONE_BAD
                            form.imoNo.isNotBlank() && !ContactNumbers.isPlausiblePhone(form.imoNo) -> ContactCopy.PHONE_BAD
                            form.email.isNotBlank() && !ContactNumbers.isValidEmail(form.email) -> ContactCopy.EMAIL_BAD
                            else -> null
                        }
                        if (problem != null) {
                            coroutineScope.launch { snackbarHostState.showSnackbar(problem) }
                        } else {
                            isSaving = true
                            viewModel.updateContactInfo(form, context) { success, error, stillPending ->
                                coroutineScope.launch {
                                    isSaving = false
                                    if (success) {
                                        snackbarHostState.showSnackbar(
                                            if (stillPending) ContactCopy.SUBMITTED else ContactCopy.SAVED
                                        )
                                        navController.previousBackStackEntry?.savedStateHandle?.set("refresh_profile", true)
                                        navController.popBackStack()
                                    } else {
                                        snackbarHostState.showSnackbar(error ?: ContactCopy.FAILED)
                                    }
                                }
                            }
                        }
                    },
                    enabled = !isSaving
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        }
                        Text(ContactCopy.SAVE)
                    }
                }
            }
        }
    }
}
