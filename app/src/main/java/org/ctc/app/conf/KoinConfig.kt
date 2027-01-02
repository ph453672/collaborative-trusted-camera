package org.ctc.app.conf

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.GsonBuilder
import com.google.gson.JsonDeserializer
import com.google.gson.annotations.SerializedName
import org.ctc.app.api.AggregatorApi
import org.ctc.app.api.CAApi
import org.ctc.app.api.CoordinatorApi
import org.ctc.app.api.VerifierApi
import org.ctc.app.auth.AuthManager
import org.ctc.app.auth.ITokenStorage
import org.ctc.app.auth.SharedPreferencesTokenStorage
import org.ctc.app.auth.TokenRefresher
import org.ctc.app.ble.listener.BleGroupScanListener
import org.ctc.app.ble.listener.BleProofRequestListener
import org.ctc.app.ble.scanner.BleScanner
import org.ctc.app.ble.scanner.BleScannerConfigurator
import org.ctc.app.camera.CameraManager
import org.ctc.app.conf.KeycloakConfig.baseUrl
import org.ctc.app.crypto.CryptoManager
import org.ctc.app.location.LocationManager
import org.ctc.app.locationproof.LocationProofStatusStore
import org.ctc.app.proofer.ProofScheduler
import org.ctc.app.proofer.Proofer
import org.ctc.app.scene.SceneManager
import org.ctc.app.socket.NoDelaySocketFactory
import org.ctc.app.socket.WebSocketClient
import org.ctc.app.socket.packets.TimeSyncRequestHandler
import org.ctc.app.socket.packets.TriggerHandler
import org.ctc.app.socket.packets.WitnessHandler
import org.ctc.app.ui.group.GroupManager
import org.ctc.app.witness.ProofRequestManager
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.logging.HttpLoggingInterceptor
import org.koin.core.qualifier.named
import org.koin.dsl.module
import retrofit2.Call
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.POST
import java.time.OffsetDateTime
import java.util.concurrent.TimeUnit

val sharedPrefsModule = module {
    fun prefs(context: Context): SharedPreferences {
        return context.getSharedPreferences("collaborative_camera", Context.MODE_PRIVATE)!!
    }
    single { prefs(get()) }
    single<ITokenStorage> { SharedPreferencesTokenStorage(get(), get()) }

    single { BleScanner(get()) }
    single {
        BleScannerConfigurator(
            scanner = get(),
            listeners = listOf(
                BleGroupScanListener(get()),
                BleProofRequestListener(get())
            )
        )
    }

    single { LocationProofStatusStore() }
    single { TokenRefresher(get(), get()) }
    single { AuthManager(get(), get(), get()) }
    single { CryptoManager(get(), get(), get()) }
    single { LocationManager(get()) }
    single { CameraManager(get(), get(), get(), get(), get(), get(), get()) }
    single { GroupManager(get(), get()) }
    single { Proofer(get(), get(), get(), get(), get(), get(), get()) }
    single { ProofRequestManager(get(), get(), get(), get()) }
    single { ProofScheduler(get()) }
    single { SceneManager(get(), get()) }
}

val apiKeycloakModule = module {
    single {
        GsonBuilder()
            .registerTypeAdapter(
                OffsetDateTime::class.java,
                JsonDeserializer { json, _, _ -> OffsetDateTime.parse(json.asString) }
            )
            .create()
    }
    single {
        val interceptor = HttpLoggingInterceptor { mess -> println(mess) }
            .setLevel(HttpLoggingInterceptor.Level.BASIC)

        val okHttpClient = OkHttpClient()
            .newBuilder()
            .addInterceptor(interceptor)
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl("$baseUrl/")
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create(get()))
            .build()

        retrofit.create(IKeycloakRest::class.java)
    }
}

val backendApiModule = module {
    single(named("backendClient")) {
        val logger = HttpLoggingInterceptor { mess -> println(mess) }
            .setLevel(HttpLoggingInterceptor.Level.BASIC)

        OkHttpClient()
            .newBuilder()
            .addInterceptor(logger)
            .addInterceptor { chain -> chain.proceed(chain.request().withToken(get<TokenRefresher>().usableToken())) }
            .authenticator { _, response ->
                val rejected = response.request.header(AUTHORIZATION)?.removePrefix(BEARER)
                if (rejected == null || response.priorResponse != null) null
                else get<TokenRefresher>().replacementFor(rejected)?.let(response.request::withToken)
            }
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .pingInterval(10, TimeUnit.SECONDS)
            .build()
    }
    single<VerifierApi> {
        Retrofit.Builder()
            .baseUrl("${ApiClientConfig.apiUrl}/")
            .client(get(named("backendClient")))
            .addConverterFactory(GsonConverterFactory.create(get()))
            .build()
            .create(VerifierApi::class.java)
    }
    single<CAApi> {
        Retrofit.Builder()
            .baseUrl("${ApiClientConfig.apiUrl}/")
            .client(get(named("backendClient")))
            .addConverterFactory(GsonConverterFactory.create(get()))
            .build()
            .create(CAApi::class.java)
    }
    single<AggregatorApi> {
        Retrofit.Builder()
            .baseUrl("${ApiClientConfig.apiUrl}/")
            .client(get(named("backendClient")))
            .addConverterFactory(GsonConverterFactory.create(get()))
            .build()
            .create(AggregatorApi::class.java)
    }
    single<CoordinatorApi> {
        Retrofit.Builder()
            .baseUrl("${ApiClientConfig.apiUrl}/")
            .client(get(named("backendClient")))
            .addConverterFactory(GsonConverterFactory.create(get()))
            .build()
            .create(CoordinatorApi::class.java)
    }
    single<WebSocketClient> {
        val client = get<OkHttpClient>(named("backendClient")).newBuilder()
            .socketFactory(NoDelaySocketFactory)
            .pingInterval(15, TimeUnit.SECONDS)
            .build()
        val wsUrl = ApiClientConfig.wsUrl
        val socketClient = WebSocketClient(client, wsUrl)

        val strategies = listOf(
            TriggerHandler(get()),
            TimeSyncRequestHandler(send = { json -> socketClient.send(json) }),
            WitnessHandler(get<ProofRequestManager>().apply { setSender(socketClient::send) }, get())
        )
        socketClient.setStrategies(strategies)

        socketClient
    }
}

private const val AUTHORIZATION = "Authorization"
private const val BEARER = "Bearer "

private fun Request.withToken(token: String?): Request =
    if (token == null) this else newBuilder().header(AUTHORIZATION, BEARER + token).build()

interface IKeycloakRest {
    @POST("token")
    @FormUrlEncoded
    suspend fun grantNewAccessToken(
        @Field("code") code: String,
        @Field("client_id") clientId: String,
        @Field("redirect_uri") uri: String,
        @Field("code_verifier") codeVerifier: String,
        @Field("grant_type") grantType: String = "authorization_code"
    ): KeycloakToken

    @POST("token")
    @FormUrlEncoded
    fun refreshAccessToken(
        @Field("refresh_token") refreshToken: String,
        @Field("client_id") clientId: String,
        @Field("grant_type") grantType: String = "refresh_token"
    ): Call<KeycloakToken>

    @POST("logout")
    @FormUrlEncoded
    suspend fun logout(
        @Field("client_id") clientId: String,
        @Field("refresh_token") refreshToken: String
    )
}

data class KeycloakToken(
    @SerializedName("access_token") val accessToken: String? = null,
    @SerializedName("expires_in") val expiresIn: Long? = null,
    @SerializedName("refresh_expires_in") val refreshExpiresIn: Long? = null,
    @SerializedName("refresh_token") val refreshToken: String? = null,
    @SerializedName("expires_at") val expiresAt: Long? = null,
    @SerializedName("refresh_expires_at") val refreshExpiresAt: Long? = null
)
