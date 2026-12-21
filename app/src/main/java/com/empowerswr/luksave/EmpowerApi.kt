package com.empowerswr.luksave


import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

interface EmpowerApi {
    @POST("api.php/register")
    suspend fun register(@Body request: RegistrationRequest): Response<RegistrationResponse>

    @POST("api.php/login")
    suspend fun login(@Body request: LoginRequest): Response<LoginResponse>

    @GET("api.php/worker")
    suspend fun getWorkerDetails(): WorkerResponse

    @GET("api.php/alerts")
    suspend fun getAlerts(): List<Alert>

    @POST("api.php/checkin")
    suspend fun checkIn(@Body request: CheckInRequest): CheckInResponse

    @POST("api.php/update-fcm-token")
    suspend fun updateFcmToken(
        @Query("workerId") workerId: String,
        @Body token: RequestBody   // Send as plain text
    ): Response<Unit>
    @GET("api.php/history")
    suspend fun getWorkerHistory(@Query("workerId") workerId: String): List<HistoryResponse>

    @POST("api.php/location")
    suspend fun saveLocation(
        @Body request: LocationRequest
    ): LocationResponse

    @POST("user_updates.php/submit_update")  // Adjust path to match your api.php action
    suspend fun submitPendingUpdate(
        @Body pendingData: Map<String, String>  // Flexible: field_key to new_value (string or map for complex like addresses)
    ): WorkerResponse  // Returns refreshed worker with pendingFields added

    // flights.php can answer HTTP 200 with JSON `null` when there is no row. Retrofit 3.0
    // ignores Kotlin `?` on suspend body returns, so these use Response and a nullable body.
    @GET("flights.php/flights")
    suspend fun getFlightDetails(
        @Query("workerId") workerId: String
    ): Response<FlightDetails>

    @GET("flights.php/inbound")
    suspend fun getInboundFlightDetails(
        @Query("workerId") workerId: String
    ): Response<InboundFlightDetails>

    @GET("flights.php/pdb")
    suspend fun getPdbDetails(
        @Query("workerId") workerId: String
    ): Response<PdbDetails>


    @POST("flights.php/update_pdb_status")
    suspend fun updatePdbStatus(
        @Query("workerId") workerId: String
    ): PdbUpdateResponse

    @POST("flights.php/update_flight_status")
    suspend fun updateFlightStatus(
        @Query("workerId") workerId: String
    ): PdbUpdateResponse

    @POST("flights.php/update_pdb_internal_status")
    suspend fun updatePdbInternalStatus(
        @Query("workerId") workerId: String
    ): PdbUpdateResponse

    @GET("information.php/directory")
    suspend fun getDirectory(
        @Query("workerId") workerId: String
    ): List<DirectoryEntry>

    @GET("team.php/teams")
    suspend fun getTeams(
        @Query("workerId") workerId: String,
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0
    ): List<Team>

    @GET("team.php/teams/locations")
    suspend fun getTeamLocations(
        @Query("workerId") workerId: String,
        @Query("teamId") teamId: Int
    ): List<TeamLocation>

    @POST("team.php/teams/feedback")
    suspend fun submitTeamFeedback(@Body body: FeedbackRequest): Response<Unit>

    // Global feedback
    @POST("feedback.php/submit")
    suspend fun submitFeedback(@Body body: FeedbackRequest): Response<Unit>
    @POST("team.php/teams/accept")
    suspend fun acceptApplication(
        @Body body: Map<String, String>
    ): Response<Unit>

    @GET("team.php/teams/notices")
    suspend fun getNotices(
        @Query("workerId") workerId: String
    ): Response<Map<String, String?>>

    @POST("updateContract.php/update_contract_status")
    suspend fun signContract(
        @Query("workerId") workerId: String
    ): SignContractResponse

    @POST("api.php/updateUsername")
    suspend fun updateUsername(
        @Body request: UpdateUsernameRequest
    ): UpdateUsernameResponse

    @POST("api.php/update-medical")  // or whatever path your backend uses
    suspend fun updateMedical(
        @Query("workerId") workerId: String,
        @Query("medical") medicalDate: String? = "",
        @Query("emed") emedStatus: String
    ): Response<Map<String, String?>>

    @POST("api.php/save_nid")
    suspend fun saveNID(
        @Query("workerId") workerId: String,
        @Query("nid") nid: String
    ): ApiResponse

    @FormUrlEncoded
    @POST("api.php/verify_for_reset")
    suspend fun verifyForReset(
        @Field("type") type: String,      // "passport" or "nid"
        @Field("value") value: String,
        @Field("answer") answer: String
    ): Response<VerifyResetResponse>

    @POST("api.php/reset_pin")
    suspend fun resetPin(
        @Query("workerId") workerId: String,
        @Query("new_pin") newPin: String,
        @Query("reset_token") resetToken: String
    ): Response<ApiResponse>

    @POST("api.php/save_nid_and_secret")
    suspend fun saveNIDAndSecret(
        @Query("workerId") workerId: String,
        @Query("nid") nid: String,
        @Query("secretAnswer") secretAnswer: String
    ): ApiResponse

    @GET("api.php/app_version")
    suspend fun checkAppVersion(): AppVersionResponse

    @POST("api.php/update_nid_expiry")
    suspend fun updateNIDExpiry(
        @Query("workerId") workerId: String,
        @Query("expiryDate") expiryDate: String
    ): ApiResponse

    @POST("api.php/update_nid_and_expiry")
    suspend fun updateNIDAndExpiry(
        @Query("workerId") workerId: String,
        @Query("nid") nid: String,
        @Query("expiryDate") expiryDate: String
    ): ApiResponse

    @POST("api.php/update_nid_expiry_only")
    suspend fun updateNIDExpiryOnly(
        @Query("workerId") workerId: String,
        @Query("expiryDate") expiryDate: String
    ): ApiResponse

    @GET("api.php/required_tasks")
    suspend fun getRequiredTasks(@Query("scheme") scheme: String): RequiredTasksResponse

    @POST("proxy/places-nearby.php")   // or whatever endpoint you create on your PHP server
    suspend fun searchNearbyPlacesProxy(@Body request: NearbySearchRequest): Response<GooglePlacesResponse>

    @POST("api.php/notification-read")
    suspend fun reportNotificationRead(
        @Query("workerId") workerId: String,
        @Query("notificationId") notificationId: String
    ): Response<Unit>

    @POST("update_emedical_date.php")
    suspend fun updateEmedicalDate(
        @Query("workerId") workerId: String,
        @Query("action") action: String,
        @Query("date") date: String,
        @Query("time") time: String
    ): Response<EmedicalDateResponse>

    @GET("get_clinics.php")
    suspend fun getClinics(@Query("preferred") preferred: String): ClinicListResponse


}

interface ChatApi {
    @GET("chat.php")
    suspend fun me(
        @Query("p") p: String = "/me"
    ): ChatUser
    @GET("chat.php")
    suspend fun threads(
        @Query("p") p: String = "/threads"
    ): List<ChatThread>
    @POST("chat.php")
    suspend fun createThread(
        @Query("p") p: String = "/threads",
        @Body body: CreateThreadRequest
    ): ChatThread
    @GET("chat.php")
    suspend fun messages(
        @Query("p") p: String,
        @Query("before") before: Long? = null
    ): List<ChatMessage>
    @POST("chat.php")
    suspend fun sendMessage(
        @Query("p") p: String,
        @Body body: SendMessageRequest
    ): ChatMessage
    @GET("chat.php")
    suspend fun poll(
        @Query("p") p: String,
        @Query("after") after: Long = 0
    ): ChatPollResponse
    @POST("chat.php")
    suspend fun react(
        @Query("p") p: String,
        @Body body: ReactionRequest
    ): List<ChatReaction>
}
