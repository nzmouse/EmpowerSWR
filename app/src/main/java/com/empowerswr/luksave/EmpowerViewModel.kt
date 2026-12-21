package com.empowerswr.luksave

import android.app.Application
import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.maps.model.LatLng
import com.google.gson.JsonParseException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import retrofit2.HttpException
import retrofit2.Response
import retrofit2.Retrofit
import com.empowerswr.luksave.ui.contact.ContactForm
import retrofit2.converter.gson.GsonConverterFactory
import timber.log.Timber
import java.net.UnknownHostException
import okhttp3.OkHttpClient
import com.empowerswr.luksave.network.ApiMessages
import com.empowerswr.luksave.network.AuthSession
import com.empowerswr.luksave.network.BearerAuthInterceptor
import com.empowerswr.luksave.network.nougroLoggingInterceptor
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.*
import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.ContextCompat.getSystemService
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.tasks.await
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

class EmpowerViewModel(application: Application) : AndroidViewModel(application) {
    private val _token = mutableStateOf<String?>(null)
    val token: State<String?> = _token

    private val _loginError = mutableStateOf<String?>(null)
    val loginError: State<String?> = _loginError

    private val _workerDetails = mutableStateOf<WorkerResponse?>(null)
    val workerDetails: State<WorkerResponse?> = _workerDetails

    private val _history = mutableStateOf<List<HistoryResponse>>(emptyList())
    val history: State<List<HistoryResponse>> = _history

    private val _alerts = mutableStateOf<List<Alert>>(emptyList())
    val alerts: State<List<Alert>> = _alerts

    private val _checkInSuccess = mutableStateOf<Boolean?>(null)
    val checkInSuccess: State<Boolean?> = _checkInSuccess

    private val _checkInError = mutableStateOf<String?>(null)
    val checkInError: State<String?> = _checkInError

    private val _contractSuccess = mutableStateOf<Boolean?>(null)
    val contractSuccess: State<Boolean?> = _contractSuccess

    private val _contractError = mutableStateOf<String?>(null)
    val contractError: State<String?> = _contractError

    private val _flightError = mutableStateOf<String?>(null)
    val flightError: State<String?> = _flightError

    private val _notifications = mutableStateOf<List<Notification>>(emptyList())
    val notifications: State<List<Notification>> = _notifications

    private val _notificationFromIntent = mutableStateOf(Pair<String?, String?>(null, null))
    val notificationFromIntent: State<Pair<String?, String?>> = _notificationFromIntent

    private val _pendingFields = mutableStateOf<Set<String>>(emptySet())
    val pendingFields: State<Set<String>> = _pendingFields

    private val _flightDetails = mutableStateOf<FlightDetails?>(null)
    val flightDetails: State<FlightDetails?> = _flightDetails

    private val _inboundFlightDetails = mutableStateOf<InboundFlightDetails?>(null)
    val inboundFlightDetails: State<InboundFlightDetails?> = _inboundFlightDetails

    private val _pdbDetails = mutableStateOf<PdbDetails?>(null)
    val pdbDetails: State<PdbDetails?> = _pdbDetails

    private val _internalPdbDetails = mutableStateOf<PdbDetails?>(null)

    private val _directoryEntries = MutableStateFlow<List<DirectoryEntry>>(emptyList())
    val directoryEntries: StateFlow<List<DirectoryEntry>> = _directoryEntries.asStateFlow()

    private val _pdbError = mutableStateOf<String?>(null)
    val pdbError: State<String?> = _pdbError

    private val _teamEntries = MutableStateFlow<List<Team>>(emptyList())
    val teamEntries: StateFlow<List<Team>> = _teamEntries.asStateFlow()

    private val _teamLocations = MutableStateFlow<Map<Int, List<TeamLocation>>>(emptyMap())
    val teamLocations: StateFlow<Map<Int, List<TeamLocation>>> = _teamLocations.asStateFlow()

    private val _notices = MutableStateFlow<String?>(null)
    val notices: StateFlow<String?> = _notices.asStateFlow()

    private val logging = nougroLoggingInterceptor()
    private val client = OkHttpClient.Builder()
        .addInterceptor(BearerAuthInterceptor())
        .addInterceptor(logging)
        .build()

    private val retrofit = Retrofit.Builder()
        .baseUrl("https://db.nougro.com/api/")
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
    private val api = retrofit.create(EmpowerApi::class.java)

    // AI chat client
    private val chatClient = client.newBuilder()
        .addInterceptor { chain ->
            val token = _token.value.orEmpty()
            chain.proceed(
                chain.request().newBuilder()
                    .header("Authorization", "Bearer $token")
                    .header("Accept", "application/json")
                    .build()
            )
        }
        .build()
    private val chatRetrofit = Retrofit.Builder()
        .baseUrl("https://chat.db.empowerswr.com/")
        .client(chatClient)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
    private val chatApi = chatRetrofit.create(ChatApi::class.java)

    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()
    private val _chatThreadId = MutableStateFlow<Long?>(null)
    val chatThreadId: StateFlow<Long?> = _chatThreadId.asStateFlow()
    private val _chatThreads = MutableStateFlow<List<ChatThread>>(emptyList())
    val chatThreads: StateFlow<List<ChatThread>> = _chatThreads.asStateFlow()
    private val _chatListReady = MutableStateFlow(false)
    val chatListReady: StateFlow<Boolean> = _chatListReady.asStateFlow()
    private val _chatTyping = MutableStateFlow(false)
    val chatTyping: StateFlow<Boolean> = _chatTyping.asStateFlow()
    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()
    private var chatPollJob: Job? = null
    fun loadChat(context: Context) {
        viewModelScope.launch {
            try {
                // Load the inbox list only. Do not auto-open the first thread:
                // after rooms were added, first() is often a room, which hid Empower Assistant.
                _chatThreads.value = chatApi.threads()
                _chatError.value = null
                _chatListReady.value = true
                val openId = _chatThreadId.value
                if (openId != null) {
                    _chatMessages.value = chatApi.messages("/threads/$openId/messages")
                    markChatRead(context)
                    startChatPolling()
                }
            } catch (e: Exception) {
                Timber.e(e, "Chat load failed")
                _chatListReady.value = true
                _chatError.value = "Chat failed: ${e.message}"
            }
        }
    }
    fun openChatThread(context: Context, threadId: Long) {
        viewModelScope.launch {
            try {
                stopChatPolling()
                _chatThreadId.value = threadId
                _chatMessages.value = emptyList()
                _chatTyping.value = false
                _chatError.value = null
                _chatMessages.value = chatApi.messages("/threads/$threadId/messages")
                markChatRead(context)
                startChatPolling()
            } catch (e: Exception) {
                Timber.e(e, "Chat open failed")
                _chatError.value = "Chat failed: ${e.message}"
            }
        }
    }
    fun closeChatThread(context: Context) {
        markChatRead(context)
        stopChatPolling()
        _chatThreadId.value = null
        _chatMessages.value = emptyList()
        _chatTyping.value = false
        _chatError.value = null
        loadChat(context)
    }
    fun sendChatMessage(text: String) {
        val body = text.trim()
        val threadId = _chatThreadId.value ?: return
        if (body.isEmpty()) return
        viewModelScope.launch {
            try {
                val sent = chatApi.sendMessage(
                    "/threads/$threadId/messages",
                    SendMessageRequest(body)
                )
                _chatMessages.value = mergeMessages(_chatMessages.value, listOf(sent))
                _chatError.value = null
            } catch (e: HttpException) {
                Timber.e(e, "Chat send failed")
                _chatError.value = httpErrorMessage(e) ?: "Could not send: ${e.message}"
            } catch (e: Exception) {
                Timber.e(e, "Chat send failed")
                _chatError.value = "Could not send: ${e.message}"
            }
        }
    }
    private fun httpErrorMessage(e: HttpException): String? {
        return try {
            val raw = e.response()?.errorBody()?.string().orEmpty()
            val msg = JSONObject(raw).optString("message")
            msg.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }
    fun startChatPolling() {
        if (chatPollJob?.isActive == true) return
        chatPollJob = viewModelScope.launch {
            while (isActive) {
                pollChat()
                delay(2500)
            }
        }
    }
    fun stopChatPolling() {
        chatPollJob?.cancel()
        chatPollJob = null
    }
    private suspend fun pollChat() {
        val threadId = _chatThreadId.value ?: return
        try {
            val after = _chatMessages.value.lastOrNull()?.id ?: 0L
            val result = chatApi.poll("/threads/$threadId/poll", after = after)
            if (result.messages.isNotEmpty()) {
                _chatMessages.value = mergeMessages(_chatMessages.value, result.messages)
            }
            _chatTyping.value = result.typing
        } catch (e: Exception) {
            Timber.e(e, "Chat poll failed")
        }
    }
    private fun mergeMessages(
        existing: List<ChatMessage>,
        incoming: List<ChatMessage>
    ): List<ChatMessage> {
        return (existing + incoming).distinctBy { it.id }.sortedBy { it.id }
    }

    private val _chatHasUnread = MutableStateFlow(false)
    val chatHasUnread: StateFlow<Boolean> = _chatHasUnread.asStateFlow()
    fun checkChatUnread(context: Context) {
        viewModelScope.launch {
            try {
                val lastSeen = PrefsHelper.getChatLastSeen(context)
                val threads = chatApi.threads()
                var unread = false
                for (thread in threads) {
                    if (thread.updated_at <= lastSeen) continue
                    val msgs = chatApi.messages("/threads/${thread.id}/messages")
                    val last = msgs.lastOrNull()
                    if (last != null && last.sender != "user" && last.created_at > lastSeen) {
                        unread = true
                        break
                    }
                }
                _chatHasUnread.value = unread
            } catch (e: Exception) {
                Timber.e(e, "Chat unread check failed")
            }
        }
    }
    fun markChatRead(context: Context) {
        val latest = _chatMessages.value.maxOfOrNull { it.created_at } ?: return
        PrefsHelper.saveChatLastSeen(context, latest)
        _chatHasUnread.value = false
    }
    // end chat functions and classes

    private val _showUsernamePrompt = mutableStateOf(false)
    val showUsernamePrompt: State<Boolean> get() = _showUsernamePrompt

    private val _loginComplete = mutableStateOf(false)
    val loginComplete: State<Boolean> get() = _loginComplete


    init {
        AuthSession.onUnauthorized = { handleUnauthorized() }
        val savedToken = PrefsHelper.getToken(getApplication())
        val savedTokenExpiry = PrefsHelper.getTokenExpiry(getApplication())
        if (savedToken != null && savedTokenExpiry != null) {
            val currentTime = System.currentTimeMillis() / 1000
            if (savedTokenExpiry > currentTime && isValidJwt(savedToken)) {
                _token.value = savedToken
                AuthSession.token = savedToken
                viewModelScope.launch {
                    fetchWorkerDetails(getApplication())
                    fetchHistory(getApplication())
                    fetchAlerts(getApplication())
                }
            } else {
                PrefsHelper.clearToken(getApplication())
                _token.value = null
                AuthSession.token = null
            }
        } else {
            AuthSession.token = savedToken?.takeIf { isValidJwt(it) }
        }

        viewModelScope.launch {
            NotificationHandler.notificationFlow.collect { incoming ->
                enqueuePushNotification(incoming.title, incoming.body, incoming.messageId)
            }
        }
    }

    private fun isValidJwt(token: String): Boolean {
        return token.split(".").size == 3
    }
    fun Context.findActivity(): Activity {
        var currentContext = this
        while (currentContext is ContextWrapper) {
            if (currentContext is Activity) return currentContext
            currentContext = currentContext.baseContext
        }
        throw IllegalStateException("No Activity found in context")
    }
    fun register(
        passport: String,
        surname: String,
        username: String,
        pin: String,
        context: Context
    ) {
        viewModelScope.launch {
            try {
                val request = RegistrationRequest(passport, surname, username, pin)
                val response: Response<RegistrationResponse> = api.register(request)
                val errorBody = response.errorBody()?.string()
                if (response.isSuccessful) {
                    response.body()?.let { tokenResponse ->
                        _token.value = tokenResponse.token
                        AuthSession.token = tokenResponse.token
                        PrefsHelper.saveWorkerId(context, tokenResponse.workerId)
                        PrefsHelper.saveToken(context, tokenResponse.token, tokenResponse.expiry)
                        PrefsHelper.setRegistered(context, true)
                        fetchWorkerDetails(context)
                        fetchHistory(context)
                        fetchAlerts(context)
                    }
                } else {
                    val errorMessage = errorBody?.let {
                        try {
                            val jsonObject = JSONObject(it)
                            jsonObject.optString("error", "Registration failed: Unknown error")
                        } catch (_: Exception) {
                            "Registration failed: Invalid server response"
                        }
                    } ?: "Registration failed: HTTP ${response.code()}"
                    _loginError.value = errorMessage
                    Timber.e("Registration failed: HTTP ${response.code()}")
                }
            } catch (e: JsonParseException) {
                Timber.e(e, "JSON parsing error during registration")
                _loginError.value = "Registration failed: Invalid server response"
            } catch (e: HttpException) {
                Timber.e(e, "HTTP error during registration")
                _loginError.value = "Registration failed: HTTP ${e.code()}"
            } catch (e: UnknownHostException) {
                Timber.e(e, "Network error during registration")
                _loginError.value = "Registration failed: Unable to connect to server"
            } catch (e: Exception) {
                Timber.e(e, "Unexpected error during registration")
                _loginError.value = "Registration failed: ${e.message}"
            }
        }
    }

    fun login(workerIdOrUsername: String, pin: String, context: Context) {
        viewModelScope.launch {
            try {
                val request = LoginRequest(
                    workerIdOrUsername,
                    pin,
                    installedVersion(context)
                )
                val response = api.login(request)
                if (!response.isSuccessful) {
                    val serverMessage = ApiMessages.fromJson(response.errorBody()?.string())
                    _loginError.value = serverMessage
                        ?: if (response.code() == 401) "Username o PIN i rong"
                        else "Login failed: HTTP ${response.code()}"
                    return@launch
                }
                val loginResponse = response.body()
                if (loginResponse == null || !isValidJwt(loginResponse.token)) {
                    throw IllegalStateException("Invalid JWT token received")
                }
                if (loginResponse.workerId.isNullOrEmpty()) {
                    Timber.e("Login: No workerId in response")
                    throw IllegalStateException("No workerId in login response")
                }
                _token.value = loginResponse.token
                AuthSession.token = loginResponse.token
                PrefsHelper.saveWorkerId(context, loginResponse.workerId)
                PrefsHelper.saveToken(context, loginResponse.token, loginResponse.expiry)
                PrefsHelper.saveUsername(context, loginResponse.username)
                _showUsernamePrompt.value = loginResponse.username.isNullOrEmpty()
                Timber.d("Login: workerId=${loginResponse.workerId}, username=${loginResponse.username}, prompt=${_showUsernamePrompt.value}")
                _loginError.value = null
                fetchWorkerDetails(context)
                fetchHistory(context)
                fetchAlerts(context)
            } catch (e: UnknownHostException) {
                Timber.e(e, "Network error during login")
                _loginError.value = "Login failed: Unable to connect to server"
            } catch (e: Exception) {
                Timber.e(e, "Unexpected error during login")
                _loginError.value = "Login failed: ${e.message}"
            }
        }
    }

    fun updateFcmToken(fcmToken: String, context: Context) {
        viewModelScope.launch {
            val workerId = PrefsHelper.getWorkerId(context) ?: run {
                Timber.e("No workerId available for updating FCM token")

                return@launch

            }
            if (fcmToken.isBlank()) {
                Timber.e("Skipping empty FCM token update")
                return@launch
            }
            if (PrefsHelper.getFcmToken(context) == fcmToken) {
                Timber.i("FCM token unchanged for workerId=$workerId; skip upload")
                return@launch
            }
            val tokenBody = fcmToken.toRequestBody("text/plain".toMediaType())
            try {
                api.updateFcmToken(workerId, tokenBody)
                PrefsHelper.saveFcmToken(context, fcmToken)
                Timber.i("FCM token updated for workerId=$workerId")
            } catch (e: Exception) {
                Timber.e(e, "Failed to update FCM token")
            }
        }
    }

    fun setToken(token: String?, context: Context) {
        if (token != null && isValidJwt(token)) {
            _token.value = token
            AuthSession.token = token
            val expiry = (System.currentTimeMillis() / 1000) + 24 * 60 * 60 // 24 hours
            PrefsHelper.saveToken(context, token, expiry)
            fetchWorkerDetails(context)
            fetchHistory(context)
            fetchAlerts(context)
        } else {
            PrefsHelper.clearToken(context)
            _token.value = null
            AuthSession.token = null
            _workerDetails.value = null
            _history.value = emptyList()
            _alerts.value = emptyList()
        }
    }

    fun setNotificationFromIntent(title: String?, body: String?) {
        _notificationFromIntent.value = title to body
        enqueuePushNotification(title, body)
    }

    fun enqueuePushNotification(title: String?, body: String?, messageId: String? = null) {
        val resolvedTitle = title?.trim().orEmpty()
        val resolvedBody = body?.trim().orEmpty()
        if (resolvedTitle.isEmpty() && resolvedBody.isEmpty()) return
        val displayTitle = resolvedTitle.ifEmpty { PushNotificationPayload.DEFAULT_TITLE }
        val displayBody = resolvedBody.ifEmpty { PushNotificationPayload.DEFAULT_BODY }
        if (_notifications.value.any { it.title == displayTitle && it.body == displayBody }) {
            Timber.i("Dropping in-app notification already queued")
            return
        }
        if (!PushNotificationDeduper.inApp.shouldAccept(messageId, displayTitle, displayBody)) {
            Timber.i("Dropping duplicate in-app notification")
            return
        }
        _notifications.value = _notifications.value + Notification(displayTitle, displayBody)
    }

    fun removeNotification(notification: Notification) {
        _notifications.value = _notifications.value.toMutableList().apply { remove(notification) }
    }

    fun fetchWorkerDetails(context: Context?, onError: ((Throwable?) -> Unit)? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val workerId = PrefsHelper.getWorkerId(context) ?: run {
                Timber.e("No workerId available for fetching worker details")
                onError?.invoke(IllegalStateException("No workerId available"))
                return@launch
            }
            try {
                _token.value ?: throw IllegalStateException("No token available")
                val response = api.getWorkerDetails()
                withContext(Dispatchers.Main) {
                    _workerDetails.value = response
                    PrefsHelper.saveWorkerDetails(context, response.firstName, response.surname)
                    onError?.invoke(null)
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to fetch worker details")
                withContext(Dispatchers.Main) {
                    onError?.invoke(e)
                    if (e.message?.contains("Invalid JWT") == true) {
                        logout(context)
                    }
                }
            }
        }
    }

    fun fetchHistory(context: Context, onError: ((Throwable) -> Unit)? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val workerId = PrefsHelper.getWorkerId(context) ?: run {
                Timber.e("No workerId available for fetching history")
                onError?.invoke(IllegalStateException("No workerId available"))
                return@launch
            }
            try {
                val response = api.getWorkerHistory(workerId)
                withContext(Dispatchers.Main) {
                    _history.value = response
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to fetch history")
                withContext(Dispatchers.Main) {
                    _history.value = emptyList()
                    onError?.invoke(e)
                }
            }
        }
    }

    fun fetchAlerts(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _token.value ?: throw IllegalStateException("No token available")
                val response = api.getAlerts()
                withContext(Dispatchers.Main) {
                    _alerts.value = response
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to fetch alerts")
                withContext(Dispatchers.Main) {
                    _alerts.value = emptyList()
                    if (e.message?.contains("Invalid JWT") == true) {
                        logout(context)
                    }
                }
            }
        }
    }

    fun removeAlert(alert: Alert) {
        _alerts.value = _alerts.value.toMutableList().apply { remove(alert) }
    }

    fun checkIn(phone: String, context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!phone.matches(Regex("^\\d{7,15}$"))) {
                    throw IllegalArgumentException("Phone number must be 7-15 digits")
                }
                _token.value ?: throw IllegalStateException("No token available")
                val workerId = PrefsHelper.getWorkerId(context)
                    ?: throw IllegalStateException("No workerId available")
                val response = api.checkIn(CheckInRequest(phone, workerId))
                _checkInSuccess.value = response.success
                _checkInError.value = response.message
                    ?: if (response.success) "Check-in successful" else "Check-in failed"
                if (response.success) {
                    fetchWorkerDetails(context)
                }
            } catch (e: Exception) {
                val errorMessage = when (e) {
                    is HttpException -> "HTTP ${e.code()}: ${e.message()}"
                    else -> e.message ?: "Unknown error"
                }
                _checkInError.value = "Check-in failed: $errorMessage"
                _checkInSuccess.value = false
                Timber.e(e, "Check-in failed")
                if (errorMessage.contains("Invalid JWT")) {
                    logout(context)
                }
            }
        }
    }
    fun signContract(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _token.value ?: throw IllegalStateException("No token available")
                val workerId = PrefsHelper.getWorkerId(context)
                    ?: throw IllegalStateException("No workerId available")
                val response = api.signContract(workerId)
                _contractSuccess.value = response.success
                _contractError.value = response.message
                    ?: if (response.success) "Plis bae yu traem kam saen lo wik ia" else "Contract signing failed"
                if (response.success) {
                    fetchWorkerDetails(context)
                }
            } catch (e: Exception) {
                val errorMessage = when (e) {
                    is HttpException -> "HTTP ${e.code()}: ${e.message()}"
                    else -> e.message ?: "Unknown error"
                }
                _contractError.value = "Contract signing failed: $errorMessage"
                _contractSuccess.value = false
                Timber.e(e, "Contract signing failed: $errorMessage")
                if (errorMessage.contains("Invalid JWT")) {
                    logout(context)
                }
            }
        }
    }
    fun saveLocation(context: Context, latitude: Double, longitude: Double, action: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val workerId = PrefsHelper.getWorkerId(context) ?: run {
                Timber.e("No workerId available for saving location")
                return@launch
            }
            try {
                _token.value ?: throw IllegalStateException("No token available")
                val response =
                    api.saveLocation(LocationRequest(workerId, latitude, longitude, action))
                if (!response.success) {
                    Timber.e("Failed to save location: ${response.message}")
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to save location")
            }
        }
    }

    fun clearCheckInState() {
        _checkInSuccess.value = null
        _checkInError.value = null
    }

    private fun handleUnauthorized() {
        if (_token.value == null && AuthSession.token == null) return
        logout(getApplication(), sessionExpired = true)
    }

    fun logout(context: Context?, sessionExpired: Boolean = false) {
        _token.value = null
        AuthSession.token = null
        _loginError.value = if (sessionExpired) "Plis login bakegen." else null
        _workerDetails.value = null
        _history.value = emptyList()
        _alerts.value = emptyList()
        _notifications.value = emptyList()
        _notificationFromIntent.value = null to null
        _checkInSuccess.value = null
        _checkInError.value = null
        _pendingFields.value = emptySet()
        _flightDetails.value = null
        _pdbDetails.value = null
        _pdbError.value = null
        _directoryEntries.value = emptyList()
        _teamEntries.value = emptyList()
        _teamLocations.value = emptyMap()
        _notices.value = null
        _showUsernamePrompt.value = false
        PrefsHelper.clearPrefs(context)
    }

    fun updatePreferredName(
        newName: String,
        context: Context,
        callback: (Boolean, String?) -> Unit
    ) {
        val workerId =
            PrefsHelper.getWorkerId(context) ?: return callback(false, "No workerId available")
        val currentToken = _token.value ?: return callback(false, "No token available")
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val response = api.submitPendingUpdate(
                    pendingData = mapOf(
                        "worker_id" to workerId,
                        "field_key" to "prefName",
                        "new_value" to newName
                    )
                )
                withContext(Dispatchers.Main) {
                    _workerDetails.value = response
                    _pendingFields.value = response.pendingFields?.toSet() ?: emptySet()
                    callback(true, null)
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to update preferred name")
                withContext(Dispatchers.Main) {
                    callback(false, e.message)
                }
            }
        }
    }

    /**
     * Saves the contact details. The server writes them straight to the worker record (V4.0 server), so there
     * is no review lock any more. callback(success, error, stillPending): stillPending is true only if an
     * older server still answers with "contacts" in pendingFields (it queued the change for staff review).
     */
    fun updateContactInfo(
        form: ContactForm,
        context: Context,
        callback: (Boolean, String?, Boolean) -> Unit
    ) {
        val workerId =
            PrefsHelper.getWorkerId(context) ?: return callback(false, "No workerId available", false)
        val currentToken = _token.value ?: return callback(false, "No token available", false)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val response = api.submitPendingUpdate(
                    pendingData = mapOf(
                        "worker_id" to workerId,
                        "field_key" to "contacts",
                        "new_value" to form.toJsonString()
                    )
                )
                withContext(Dispatchers.Main) {
                    _workerDetails.value = response
                    val pending = response.pendingFields?.toSet() ?: _pendingFields.value
                    _pendingFields.value = pending - "contacts"
                    callback(true, null, pending.contains("contacts"))
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to update contact info")
                withContext(Dispatchers.Main) {
                    callback(false, e.message, false)
                }
            }
        }
    }

    fun updatePassportDetails(
        firstName: String,
        surname: String,
        ppno: String,
        birthplace: String,
        ppexpiry: String,
        birthProvince: String,
        context: Context,
        callback: (Boolean, String?) -> Unit
    ) {
        val workerId =
            PrefsHelper.getWorkerId(context) ?: return callback(false, "No workerId available")
        val currentToken = _token.value ?: return callback(false, "No token available")
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val passportData = buildString {
                    append("{\"ppno\":\"$ppno\",\"birthplace\":\"$birthplace\",\"ppexpiry\":\"$ppexpiry\",\"birthProvince\":\"$birthProvince\"")
                    if (firstName.isNotBlank()) append(",\"firstName\":\"$firstName\"")
                    if (surname.isNotBlank()) append(",\"surname\":\"$surname\"")
                    append("}")
                }
                val response = api.submitPendingUpdate(
                    pendingData = mapOf(
                        "worker_id" to workerId,
                        "field_key" to "passport",
                        "new_value" to passportData
                    )
                )
                withContext(Dispatchers.Main) {
                    _workerDetails.value = response
                    _pendingFields.value = _pendingFields.value + "passport"
                    callback(true, null)
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to update passport details")
                withContext(Dispatchers.Main) {
                    callback(false, e.message)
                }
            }
        }
    }


    // Update fetchFlightDetails
    fun fetchFlightDetails(context: Context, onError: (Throwable?) -> Unit) {
        val workerId = PrefsHelper.getWorkerId(context) ?: run {
            _flightError.value = "No workerId available"
            Timber.e("No workerId available for fetching flight details")
            onError(IllegalStateException("No workerId available"))
            return
        }
        val currentToken = _token.value ?: run {
            _flightError.value = "Authentication error. Please log in again."
            Timber.e("No token available for fetching flight details")
            onError(IllegalStateException("No token available"))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val httpResponse = api.getFlightDetails(workerId)
                if (!httpResponse.isSuccessful) {
                    throw HttpException(httpResponse)
                }
                val response = httpResponse.body()
                withContext(Dispatchers.Main) {
                    _flightDetails.value = response
                    _flightError.value = null
                    onError(null)
                }
            } catch (e: HttpException) {
                Timber.e(e, "Failed to fetch flight details")
                withContext(Dispatchers.Main) {
                    val errorMessage = when (e.code()) {
                        404 -> {
                            try {
                                val errorBody = e.response()?.errorBody()?.string()
                                val errorJson = errorBody?.let { JSONObject(it) }
                                if (errorJson?.optString("error") == "No flight details found") {
                                    "No flights scheduled at this time. Please check back later."
                                } else {
                                    "No flight details available."
                                }
                            } catch (jsonException: Exception) {
                                "No flights scheduled at this time. Please check back later."
                            }
                        }

                        else -> "Failed to load flight details: ${e.message()}"
                    }
                    _flightDetails.value = null
                    _flightError.value = errorMessage
                    onError(e)
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to fetch flight details")
                withContext(Dispatchers.Main) {
                    _flightError.value = when (e) {
                        is UnknownHostException -> "Network error. Please check your connection and try again."
                        else -> "Failed to load flight details: ${e.message ?: "Unknown error"}"
                    }
                    _flightDetails.value = null
                    onError(e)
                }
            }
        }
    }
    // Update fetchInboundFlightDetails
    fun fetchInboundFlightDetails(
        context: Context,
        callback: ((Exception?) -> Unit)? = null
    ) {
        viewModelScope.launch {
            try {
                val workerId = PrefsHelper.getWorkerId(context)
                val currentToken = _token.value ?: run {
                    _inboundFlightDetails.value = null  // ✅ FIXED
                    callback?.invoke(Exception("No token available"))
                    return@launch
                }

                if (workerId == null ) {  // ✅ Now SAFE
                    _inboundFlightDetails.value = null
                    callback?.invoke(Exception("No worker ID or token available"))
                    return@launch
                }

                val httpResponse = api.getInboundFlightDetails(workerId)
                if (!httpResponse.isSuccessful) {
                    throw HttpException(httpResponse)
                }
                // HTTP 200 with JSON null means the worker has no inbound flight yet.
                _inboundFlightDetails.value = httpResponse.body()
                callback?.invoke(null)

            } catch (e: Exception) {
                Timber.tag("EmpowerViewModel").e(e, "Error fetching inbound flight details")
                _inboundFlightDetails.value = null
                callback?.invoke(e)
            }
        }
    }
    // Update fetchPdbDetails
    fun fetchPdbDetails(context: Context, onError: (Throwable?) -> Unit) {
        val workerId = PrefsHelper.getWorkerId(context) ?: run {
            _pdbError.value = "No workerId available"
            Timber.e("No workerId available for fetching PDB details")
            onError(IllegalStateException("No workerId available"))
            return
        }
        val currentToken = _token.value ?: run {
            _pdbError.value = "Authentication error. Please log in again."
            Timber.e("No token available for fetching PDB details")
            onError(IllegalStateException("No token available"))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val httpResponse = api.getPdbDetails(workerId)
                if (!httpResponse.isSuccessful) {
                    throw HttpException(httpResponse)
                }
                val response = httpResponse.body()
                withContext(Dispatchers.Main) {
                    if (response == null || (response.startDate == null && response.endDate == null && response.pdbLocationLong == null)) {
                        _pdbDetails.value = null
                        _pdbError.value =
                            "No pre-departure details available at this time. Please check back later."
                        onError(Throwable("No pre-departure details available"))
                    } else {
                        _pdbDetails.value = response
                        _pdbError.value = null
                        onError(null)
                    }
                }
            } catch (e: HttpException) {
                Timber.e(e, "Failed to fetch PDB details")
                withContext(Dispatchers.Main) {
                    val errorMessage = when (e.code()) {
                        401 -> "Authentication error. Please log in again."
                        else -> "Failed to load pre-departure details: ${e.message()}"
                    }
                    _pdbDetails.value = null
                    _pdbError.value = errorMessage
                    onError(e)
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to fetch PDB details")
                withContext(Dispatchers.Main) {
                    _pdbError.value = when (e) {
                        is UnknownHostException -> "Network error. Please check your connection and try again."
                        else -> "Failed to load pre-departure details: ${e.message ?: "Unknown error"}"
                    }
                    _pdbDetails.value = null
                    onError(e)
                }
            }
        }
    }

    // Update updatePdbStatus
    fun updatePdbStatus(context: Context, onResult: (Boolean, String?) -> Unit) {
        val workerId = PrefsHelper.getWorkerId(context) ?: run {
            Timber.e("No workerId available for updating PDB status")
            onResult(false, "No workerId available")
            return
        }
        val currentToken = _token.value ?: run {
            Timber.e("No token available for updating PDB status")
            onResult(false, "No token available")
            return
        }
        viewModelScope.launch {
            try {
                val response = api.updatePdbStatus(workerId)
                withContext(Dispatchers.Main) {
                    if (response.success) {
                        fetchPdbDetails(context) { error ->
                            if (error != null) {
                                onResult(false, "Failed to refresh PDB details: ${error.message}")
                            } else {
                                _pdbDetails.value = _pdbDetails.value?.copy(pdbStatus = "App OK")
                                onResult(true, response.message)
                            }
                        }
                    } else {
                        onResult(false, response.message ?: "Failed to update PDB status")
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to update PDB status")
                withContext(Dispatchers.Main) {
                    onResult(false, e.message)
                }
            }
        }
    }

    // Update updatePdbInternalStatus
    fun updatePdbInternalStatus(context: Context, onResult: (Boolean, String?) -> Unit) {
        val workerId = PrefsHelper.getWorkerId(context) ?: run {
            Timber.e("No workerId available for updating internal PDB status")
            onResult(false, "No workerId available")
            return
        }
        val currentToken = _token.value ?: run {
            Timber.e("No token available for updating internal PDB status")
            onResult(false, "No token available")
            return
        }
        viewModelScope.launch {
            try {
                val response = api.updatePdbInternalStatus(workerId)
                withContext(Dispatchers.Main) {
                    if (response.success) {
                        fetchPdbDetails(context) { error ->
                            if (error != null) {
                                onResult(false, "Failed to refresh PDB details: ${error.message}")
                            } else {
                                _pdbDetails.value =
                                    _pdbDetails.value?.copy(internalPdbStatus = "App OK")
                                onResult(true, response.message)
                            }
                        }
                    } else {
                        onResult(false, response.message ?: "Failed to update internal PDB status")
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to update internal PDB status")
                withContext(Dispatchers.Main) {
                    onResult(false, e.message)
                }
            }
        }
    }

    // Update updateFlightStatus
    fun updateFlightStatus(context: Context, onResult: (Boolean, String?) -> Unit) {
        val workerId = PrefsHelper.getWorkerId(context) ?: run {
            Timber.e("No workerId available for updating flight status")
            onResult(false, "No workerId available")
            return
        }
        val currentToken = _token.value ?: run {
            Timber.e("No token available for updating flight status")
            onResult(false, "No token available")
            return
        }
        viewModelScope.launch {
            try {
                val response = api.updateFlightStatus(workerId)
                withContext(Dispatchers.Main) {
                    if (response.success) {
                        fetchFlightDetails(context) { error ->
                            if (error != null) {
                                onResult(
                                    false,
                                    "Failed to refresh flight details: ${error.message}"
                                )
                            } else {
                                onResult(true, response.message)
                            }
                        }
                    } else {
                        onResult(false, response.message)
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to update flight status")
                withContext(Dispatchers.Main) {
                    onResult(false, e.message)
                }
            }
        }
    }

    // Update fetchDirectory
    fun fetchDirectory(context: Context) {
        val workerId = PrefsHelper.getWorkerId(context) ?: run {
            Timber.e("No workerId available for fetching directory")
            return
        }
        val token = _token.value ?: run {
            Timber.e("No token available for fetching directory")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val entries = api.getDirectory(workerId)
                withContext(Dispatchers.Main) {
                    _directoryEntries.value = entries
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to fetch directory")
                withContext(Dispatchers.Main) {
                    _directoryEntries.value = emptyList()
                    if (e is HttpException && e.message?.contains("Invalid JWT") == true) {
                        logout(context)
                    }
                }
            }
        }
    }

    // Update fetchTeams
    fun fetchTeams(context: Context, limit: Int = 50, offset: Int = 0) {
        val workerId = PrefsHelper.getWorkerId(context) ?: run {
            Timber.e("No workerId available for fetching teams")
            return
        }
        val token = _token.value ?: run {
            Timber.e("No token available for fetching teams")
            return
        }
        viewModelScope.launch {
            try {
                val teams = api.getTeams(workerId, limit, offset)
                withContext(Dispatchers.Main) {
                    _teamEntries.value =
                        teams.filter { it.teamName != null && it.teamName.isNotEmpty() }
                    _teamEntries.value.forEach { team ->
                        fetchTeamLocations(workerId, team.teamId)
                    }
                }
            } catch (e: HttpException) {
                Timber.e(e, "Failed to fetch teams")
            } catch (e: JsonParseException) {
                Timber.e(e, "Failed to parse teams response")
            } catch (e: Exception) {
                Timber.e(e, "Failed to fetch teams")
            }
        }
    }

    // Update fetchTeamLocations
    private fun fetchTeamLocations(workerId: String, teamId: Int) {
        viewModelScope.launch {
            try {
                val locations = api.getTeamLocations(workerId, teamId)
                withContext(Dispatchers.Main) {
                    _teamLocations.value = _teamLocations.value.toMutableMap().apply {
                        put(teamId, locations)
                    }
                }
            } catch (e: HttpException) {
                Timber.e(e, "Failed to fetch locations for team $teamId")
            } catch (e: JsonParseException) {
                Timber.e(e, "Failed to parse locations response for team $teamId")
            } catch (e: Exception) {
                Timber.e(e, "Failed to fetch locations for team $teamId")
            }
        }
    }

    // Update submitFeedback
    suspend fun submitFeedback(
        context: Context,
        teamId: Int,
        feedbackText: String,
        screen: String?
    ) {
        val workerId = PrefsHelper.getWorkerId(context)
            ?: throw IllegalArgumentException("No workerId available")
        val token = _token.value ?: throw IllegalStateException("No token available")
        if (workerId.isBlank()) {
            Timber.w("Worker ID is blank")
            throw IllegalArgumentException("Worker ID cannot be blank")
        }
        val trimmedFeedback = feedbackText.trim()
        if (trimmedFeedback.isEmpty()) {
            Timber.w("Feedback text is empty after trimming")
            throw IllegalArgumentException("Feedback text cannot be empty")
        }
        val body = FeedbackRequest(
            workerId = workerId,
            teamId = if (teamId == 0) null else teamId,
            feedbackText = trimmedFeedback,
            screen = screen
        )
        Timber.d(
            "Submitting feedback to %s: %s",
            if (teamId > 0) "team.php/teams/feedback" else "feedback.php/submit",
            body
        )
        val response = if (teamId > 0) {
            api.submitTeamFeedback(body)
        } else {
            api.submitFeedback(body)
        }
        if (!response.isSuccessful) {
            Timber.e(
                "Feedback submission failed with code %d: %s",
                response.code(),
                response.errorBody()?.string()
            )
            throw HttpException(response)
        }
    }

    // Update acceptApplication
    suspend fun acceptApplication(context: Context) {
        val workerId = PrefsHelper.getWorkerId(context)
            ?: throw IllegalArgumentException("No workerId available")
        val token = _token.value ?: throw IllegalStateException("No token available")
        val body = mapOf("workerId" to workerId)
        val response = api.acceptApplication(body)
        if (!response.isSuccessful) {
            throw HttpException(response)
        }
    }

    // Update fetchNotices
    suspend fun fetchNotices(context: Context) {
        val workerId = PrefsHelper.getWorkerId(context) ?: run {
            Timber.e("No workerId available for fetching notices")
            _notices.value = null
            return
        }
        val token = _token.value ?: run {
            Timber.e("No token available for fetching notices")
            _notices.value = null
            return
        }
        try {
            val response = api.getNotices(workerId)
            if (response.isSuccessful) {
                val body = response.body()
                withContext(Dispatchers.Main) {
                    _notices.value = body?.get("notices")
                }
            } else {
                Timber.e("Failed to fetch notices: HTTP ${response.code()}")
                throw HttpException(response)
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to fetch notices")
            withContext(Dispatchers.Main) {
                _notices.value = null
            }
        }
    }

    fun updateUsername(username: String, context: Context, onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val workerId = PrefsHelper.getWorkerId(context)
                if (workerId.isNullOrEmpty()) {
                    Timber.e("UpdateUsername: No workerId in SharedPreferences")
                    onError("Session expired. Please log in again.")
                    return@launch
                }
                val token = PrefsHelper.getToken(context)
                if (token.isNullOrEmpty()) {
                    Timber.e("UpdateUsername: No token in SharedPreferences")
                    onError("Session expired. Please log in again.")
                    return@launch
                }
                Timber.d("UpdateUsername: Calling API with workerId=$workerId, username=$username")
                val request = UpdateUsernameRequest(workerId, username)
                val response = api.updateUsername(request)
                if (response.success) {
                    PrefsHelper.saveUsername(context, username)
                    _showUsernamePrompt.value = false
                    Timber.d("UpdateUsername: Success for workerId=$workerId, username=$username")
                    onSuccess()
                } else {
                    Timber.e("UpdateUsername: Failed with message: ${response.message}")
                    onError(response.message ?: "Failed to update username")
                }
            } catch (e: HttpException) {
                Timber.e(e, "UpdateUsername: HTTP error ${e.code()}: ${e.message}")
                if (e.code() == 401) {
                    onError("Unauthorized: Invalid or expired session. Please log in again.")
                } else {
                    onError("Server error: ${e.code()}. Please try again.")
                }
            } catch (e: Exception) {
                Timber.e(e, "UpdateUsername: Unexpected error")
                onError("Failed to update username: ${e.message}")
            }
        }
    }
    fun resetUsernamePrompt() {
        _showUsernamePrompt.value = false
        Timber.d("ResetUsernamePrompt: Cleared showUsernamePrompt")
    }
    fun markMedicalDone(context: Context) {
        val workerId = PrefsHelper.getWorkerId(context) ?: run {
            Timber.e("markMedicalDone: No workerId found")
            return
        }

        // Vanuatu local date (Pacific/Efate timezone)
        val vanuatuZone = ZoneId.of("Pacific/Efate")
        val todayVanuatu = LocalDate.now(vanuatuZone).toString()

        viewModelScope.launch {
            try {
                val response = api.updateMedical(
                    workerId = workerId,
                    medicalDate = todayVanuatu,      // sends to ?medical=2026-04-04
                    emedStatus = "App-Clinic"          // sends to ?emed=App-Clinic
                )

                if (response.isSuccessful) {
                    Timber.d("Medical update successful")
                    // Refresh the HomeScreen data
                    fetchWorkerDetails(context) { error ->
                        error?.let { Timber.w("Refresh after medical update failed: $it") }
                    }
                } else {
                    Timber.e("Medical update failed with code: ${response.code()}")
                }
            } catch (e: Exception) {
                Timber.e(e, "Exception during medical update call")
            }
        }
    }
    fun acknowledgeGoingToMedical(context: Context, workerId: String) {
        if (workerId.isBlank()) {
            Toast.makeText(context, "Worker ID missing", Toast.LENGTH_SHORT).show()
            return
        }

        viewModelScope.launch {
            try {
                Log.d("MEDICAL_UPDATE", "=== ACKNOWLEDGE START === workerId: $workerId")

                val response = api.updateMedical(
                    workerId = workerId,
                    medicalDate = "",
                    emedStatus = "App-Going"
                )

                Log.d("MEDICAL_UPDATE", "Response code: ${response.code()}")
                Log.d("MEDICAL_UPDATE", "isSuccessful: ${response.isSuccessful}")

                if (response.isSuccessful) {
                    val body = response.body()
                    Log.d("MEDICAL_UPDATE", "Success body: $body")
                    fetchWorkerDetails(context) { error ->
                        error?.let { Timber.w("Refresh after medical update failed: $it") }
                    }
                    Toast.makeText(context, "Status updated to App-Going", Toast.LENGTH_SHORT).show()
                } else {
                    val errorBody = response.errorBody()?.string() ?: "No error body"
                    Log.e("MEDICAL_UPDATE", "ERROR ${response.code()}: $errorBody")
                    Toast.makeText(context, "Update failed: ${response.code()} - ${errorBody.take(100)}", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                Log.e("MEDICAL_UPDATE", "Exception during acknowledge", e)
                Toast.makeText(context, "Connection error: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
    // ====================== NID & RESET FUNCTIONS ======================

    // Save / Update National ID (called from HomeScreen NID card)
    fun updateWorkerNID(nid: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            try {
                val workerId = PrefsHelper.getWorkerId(getApplication<Application>().applicationContext)
                if (workerId.isNullOrEmpty()) {
                    onResult(false, "Session i expaea. Plis traem login bakegen.")
                    return@launch
                }

                // Call exactly like your other query-based endpoints
                val response = api.saveNID(workerId, nid)

                if (response.success) {
                    fetchWorkerDetails(getApplication<Application>().applicationContext) { error ->
                        error?.let { Timber.e(it, "Refresh after NID save failed") }
                    }
                    onResult(true, response.message ?: "National ID i savem finis")
                } else {
                    onResult(false, response.message ?: "Mi no save sevem National ID")
                }
            } catch (e: Exception) {
                Timber.e(e, "updateWorkerNID failed")
                onResult(false, "Netwok error. Plis jekem koneksen.")
            }
        }
    }
    // Update NID + Mother's name (secret answer) - called from HomeScreen card
    fun updateWorkerNIDAndSecret(
        workerId: String,
        nid: String,
        motherName: String,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val response = api.saveNIDAndSecret(
                    workerId = workerId,
                    nid = nid,
                    secretAnswer = motherName.trim()     // send the plain text
                )

                if (response.success) {
                    fetchWorkerDetails(getApplication<Application>().applicationContext) { error ->
                        error?.let { Timber.e(it, "Refresh after save failed") }
                    }
                    onResult(true, response.message ?: "National ID mo nem blong mama i save finis")
                } else {
                    onResult(false, response.message ?: "Failed to save")
                }
            } catch (e: Exception) {
                Timber.e(e, "updateWorkerNIDAndSecret failed")
                onResult(false, "Network error. Please check your connection.")
            }
        }
    }
    // Verify Passport or NID for reset
    fun verifyForReset(
        type: String,
        value: String,
        answer: String,
        onResult: (Boolean, Int?, String?, String?, String?) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val response = api.verifyForReset(type, value, answer)
                if (!response.isSuccessful) {
                    val serverMessage = ApiMessages.fromJson(response.errorBody()?.string())
                    onResult(false, null, null, null, serverMessage ?: "Invalid details. Please try again.")
                    return@launch
                }
                val body = response.body()
                if (body?.success == true && body.worker_id != null && !body.resetToken.isNullOrBlank()) {
                    onResult(true, body.worker_id, body.username, body.resetToken, null)
                } else {
                    onResult(false, null, null, null, body?.message ?: "Invalid details. Please try again.")
                }
            } catch (e: Exception) {
                Timber.e(e, "verifyForReset failed")
                onResult(false, null, null, null, "Network error. Please try again.")
            }
        }
    }

    // Reset PIN
    fun resetPin(workerId: Int, newPin: String, resetToken: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            try {
                val response = api.resetPin(workerId.toString(), newPin, resetToken)
                if (!response.isSuccessful) {
                    val serverMessage = ApiMessages.fromJson(response.errorBody()?.string())
                    onResult(false, serverMessage ?: "Failed to reset PIN")
                    return@launch
                }
                val body = response.body()
                val success = body?.success == true
                onResult(
                    success,
                    body?.message ?: if (success) "PIN i reset finis" else "Failed to reset PIN"
                )
            } catch (e: Exception) {
                Timber.e(e, "resetPin failed")
                onResult(false, "Network error. Please try again.")
            }
        }
    }
    // Ask the server for the latest and minimum app versions (null when the server cannot be reached).
    suspend fun fetchAppVersionInfo(): AppVersionResponse? {
        return try {
            val response = api.checkAppVersion()
            if (response.success) response else null
        } catch (e: Exception) {
            Timber.e(e, "Version check failed")
            null
        }
    }
    private fun installedVersion(context: Context): String {
        return try {
            context.packageManager
                .getPackageInfo(context.packageName, 0)
                .versionName
                ?.take(10)
                ?: ""
        } catch (_: Exception) {
            ""
        }
    }
    // Update National ID Expiry Date
    fun updateNIDExpiry(workerId: String, expiryDate: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            try {
                val response = api.updateNIDExpiry(workerId, expiryDate)

                if (response.success) {
                    // Refresh worker details so the card updates
                    fetchWorkerDetails(getApplication<Application>().applicationContext) { error ->
                        error?.let { Timber.e(it, "Refresh after NID expiry update failed") }
                    }
                    onResult(true, response.message ?: "NID Expiry i save finis")
                } else {
                    onResult(false, response.message ?: "Failed to save expiry date")
                }
            } catch (e: Exception) {
                Timber.e(e, "updateNIDExpiry failed")
                onResult(false, "Network error. Please check your connection.")
            }
        }
        // Update NID + Expiry Date


    }
    // Save NID number + Expiry (when NID is missing)
    fun updateNIDAndExpiry(workerId: String, nid: String, expiryDate: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            try {
                val response = api.updateNIDAndExpiry(workerId, nid, expiryDate)

                if (response.success) {
                    fetchWorkerDetails(getApplication<Application>().applicationContext) { error ->
                        error?.let { Timber.e(it, "Refresh after NID+expiry failed") }
                    }
                    onResult(true, response.message ?: "National ID mo expiry i save finis")
                } else {
                    onResult(false, response.message ?: "Failed to save")
                }
            } catch (e: Exception) {
                Timber.e(e, "updateNIDAndExpiry failed")
                onResult(false, "Network error. Please check your connection.")
            }
        }
    }

    // Update only Expiry Date (when NID already exists)
    fun updateNIDExpiryOnly(workerId: String, expiryDate: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            try {
                val response = api.updateNIDExpiryOnly(workerId, expiryDate)

                if (response.success) {
                    fetchWorkerDetails(getApplication<Application>().applicationContext) { error ->
                        error?.let { Timber.e(it, "Refresh after expiry update failed") }
                    }
                    onResult(true, response.message ?: "NID Expiry i update finis")
                } else {
                    onResult(false, response.message ?: "Failed to update expiry")
                }
            } catch (e: Exception) {
                Timber.e(e, "updateNIDExpiryOnly failed")
                onResult(false, "Network error. Please check your connection.")
            }
        }
    }
    fun loadRequiredTasks(scheme: String, onResult: (List<String>) -> Unit) {
        viewModelScope.launch {
            try {
                val response = api.getRequiredTasks(scheme)
                if (response.success) {
                    onResult(response.tasks)
                } else {
                    onResult(emptyList())
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to load required tasks")
                onResult(emptyList())
            }
        }
    }
    // ====================== NEW: NEARBY SERVICES FOR INFORMATIONSCREEN ======================

    // Current worker location (used by InformationScreen Nearby section)
    private val _currentLocation = MutableStateFlow<LatLng?>(null)
    val currentLocation: StateFlow<LatLng?> = _currentLocation.asStateFlow()

    // Refresh location - reuses your existing saveLocation pattern + FusedLocationProvider
    // Call this from InformationScreen Refresh button or on screen load
    // Temporary hard-coded version for testing Nearby Services
    // Real location version for InformationScreen (Nearby Services)
    // Clean real location version - no Ayr fallback
    fun refreshCurrentLocation(context: Context) {
        viewModelScope.launch {
            try {
                if (ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) != PackageManager.PERMISSION_GRANTED) {

                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Location permission is required for nearby services.", Toast.LENGTH_LONG).show()
                    }
                    return@launch
                }

                val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)
                val location: Location? = fusedLocationClient.lastLocation.await()

                if (location != null) {
                    val latLng = LatLng(location.latitude, location.longitude)
                    _currentLocation.value = latLng

                    // Save to backend like "Find Me"
                    saveLocation(context, location.latitude, location.longitude, "nearby_services")

                    Timber.i("📍 Real location obtained: ${location.latitude}, ${location.longitude}")

                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Finding nearby services near you...", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Could not get your current location. Please try again.", Toast.LENGTH_SHORT).show()
                    }
                    Timber.w("No location returned from FusedLocationProvider")
                }

            } catch (e: Exception) {
                Timber.e(e, "Failed to refresh location for Nearby Services")
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Location error. Please check GPS and try again.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun useTestAyrLocation(context: Context) {
        val ayrLatLng = LatLng(-19.57, 147.40)
        _currentLocation.value = ayrLatLng
        Timber.i("✅ Using test Ayr location (real GPS not available)")
        Toast.makeText(context, "Using test location (Ayr, QLD)", Toast.LENGTH_SHORT).show()
    }
    // Fetch nearby banks, churches, supermarkets, Western Union (25km radius)
    suspend fun fetchNearbyServices(
        lat: Double,
        lng: Double,
        radiusKm: Int = 25
    ): List<NearbyPlace> {
        return try {
            val radiusMeters = (radiusKm * 1000).toDouble()

            val request = NearbySearchRequest(
                includedTypes = listOf(
                    "bank",
                    "supermarket",
                    "grocery_store",
                    "store",           // Kmart, Big W, etc.
                    "gas_station",     // petrol stations
                    "restaurant",      // fast food only
                    "hospital",
                    "doctor",
                    "pharmacy",
                    "church"
                ),
                maxResultCount = 20,
                locationRestriction = LocationRestriction(
                    circle = Circle(
                        center = Center(lat, lng),
                        radius = radiusMeters
                    )
                )
            )

            Timber.i("🔄 Calling proxy for strict nearby services → lat=$lat, lng=$lng")

            val httpResponse = api.searchNearbyPlacesProxy(request)
            if (!httpResponse.isSuccessful) {
                val serverMessage = ApiMessages.fromJson(httpResponse.errorBody()?.string())
                throw IllegalStateException(serverMessage ?: "Could not load nearby services")
            }
            val response = httpResponse.body()
            if (response?.success == false) {
                throw IllegalStateException(response.message ?: "Could not load nearby services")
            }

            val places = response?.places ?: emptyList()

            places.mapNotNull { place ->
                val name = place.displayName?.text ?: return@mapNotNull null
                val placeLat = place.location?.latitude ?: return@mapNotNull null
                val placeLng = place.location?.longitude ?: return@mapNotNull null

                val distanceKm = calculateHaversineDistance(lat, lng, placeLat, placeLng)

                val types = place.types ?: emptyList()
                val nameLower = name.lowercase()

                // === STRICT FILTER: Block any pub, bar, hotel, tavern, club ===
                if (nameLower.contains("hotel") ||
                    nameLower.contains("pub") ||
                    nameLower.contains("bar") ||
                    nameLower.contains("tavern") ||
                    nameLower.contains("club") ||
                    nameLower.contains("liquor") ||
                    nameLower.contains("bottle shop") ||
                    types.any { it.contains("night_club", ignoreCase = true) || it.contains("bar", ignoreCase = true) }) {
                    Timber.d("Filtered out potential pub/hotel: $name")
                    return@mapNotNull null
                }

                val friendlyType = when {
                    nameLower.contains("western union") -> "Western Union"
                    types.any { it.contains("supermarket", ignoreCase = true) || it.contains("grocery", ignoreCase = true) } -> "Supermarket"
                    types.contains("bank") -> "Bank"
                    types.any { it.contains("hospital", ignoreCase = true) || it.contains("doctor", ignoreCase = true) || it.contains("pharmacy", ignoreCase = true) } -> "Medical"
                    types.contains("gas_station") -> "Petrol Station"
                    types.any { it.contains("restaurant", ignoreCase = true) } -> "Fast Food"
                    types.any { it.contains("store", ignoreCase = true) || it.contains("shopping", ignoreCase = true) } -> "Retail"
                    types.contains("church") -> "Church"
                    else -> "Service"
                }

                NearbyPlace(
                    name = name,
                    type = friendlyType,
                    address = place.formattedAddress ?: "Address unavailable",
                    phone = place.internationalPhoneNumber,
                    distanceKm = distanceKm,
                    latLng = LatLng(placeLat, placeLng)
                )
            }.sortedBy { it.distanceKm }

        } catch (e: Exception) {
            Timber.e(e, "Failed to fetch nearby services from proxy")
            throw e
        }
    }

    // Haversine distance helper (km)
    private fun calculateHaversineDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthRadius = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadius * c
    }

    fun updateEmedicalDate(
        context: Context,
        workerId: String,
        action: String,
        date: String,
        time: String
    ) {
        viewModelScope.launch {
            try {
                val response = api.updateEmedicalDate(workerId, action, date, time)
                val body = response.body()
                val failed = !response.isSuccessful || body?.success == false
                if (!failed) {
                    fetchWorkerDetails(context) { error ->
                        error?.let { Timber.w("Refresh after emedical date failed: $it") }
                    }
                } else {
                    val serverMessage = body?.message
                        ?: ApiMessages.fromJson(response.errorBody()?.string())
                    Timber.e("updateEmedicalDate failed: ${response.code()}")
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            context,
                            serverMessage ?: "Medical status i no save jenis long app",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "updateEmedicalDate failed")
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        context,
                        e.message ?: "Medical status i no save jenis long app",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    fun loadClinics(preferred: String, onResult: (List<MedicalClinic>) -> Unit) {
        viewModelScope.launch {
            try {
                val response = api.getClinics(preferred)
                val clinics = response.clinics.map {
                    MedicalClinic(
                        name = it.clinicName.orEmpty(),
                        difficulty = it.clinicDifficulty.orEmpty(),
                        cost = (it.clinicCost ?: 0).toString(),
                        assessTime = it.clinicTime.orEmpty(),
                        location = it.clinicLocationLong.orEmpty(),
                        lat = it.clinicLat?.toDoubleOrNull() ?: 0.0,
                        lng = it.clinicLong?.toDoubleOrNull() ?: 0.0,
                        preferred = it.preferred.orEmpty()
                    )
                }
                onResult(clinics)
            } catch (e: Exception) {
                Timber.e(e, "Failed to load clinics")
                onResult(emptyList())
            }
        }
    }

}


