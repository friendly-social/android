package friendly.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.room.Room
import androidx.work.WorkManager
import friendly.sdk.FriendlyClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.logging.ANDROID
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val context = this
        val client = FriendlyClient.production(
            HttpClient(CIO) {
                install(Logging) {
                    logger = Logger.ANDROID
                    level = LogLevel.HEADERS
                }
            },
        )
        val authStorage = AuthStorage(context)
        FirebaseKit.onAppCreate(context, client, authStorage)
        val localeRepository = LocaleRepository(context.applicationContext)
        val selfProfileStorage = SelfProfileStorage(context)
        val postDraftStorage = PostDraftStorage(context)

        val database = Room
            .databaseBuilder<FriendlyDatabase>(
                context = applicationContext,
                name = "friendly-cache",
            )
            .fallbackToDestructiveMigration(true)
            .build()

        val apkInstaller = ApkInstaller(this.applicationContext)
        val workManager = WorkManager.getInstance(applicationContext)
        val appSource = extractAppSource().also {
            println("ExtractedAppSource: $it")
        }
        val viewModelFactory = FriendlyViewModelFactory(
            unlinkEmailUseCase = UnlinkEmailUseCase(
                emailClient = client.email,
                selfProfileStorage = selfProfileStorage,
                authStorage = authStorage,
            ),
            linkEmailUseCase = LinkEmailUseCase(
                localeRepository = localeRepository,
                emailClient = client.email,
                authStorage = authStorage,
            ),
            confirmCodeUseCase = ConfirmCodeUseCase(
                authStorage = authStorage,
                selfProfileStorage = selfProfileStorage,
                emailClient = client.email,
            ),
            registerUseCase = RegisterUseCase(
                client = client,
                authStorage = authStorage,
                profileStorage = selfProfileStorage,
            ),
            avatarPreuploadUseCase = AvatarPreuploadUseCase(
                client = client,
                context = context,
            ),
            avatarUploadUseCase = AvatarUploadUseCase(
                client = client,
                authStorage = authStorage,
                context = context,
            ),
            imageUploadUseCase = ImageUploadUseCase(
                client = client,
                authStorage = authStorage,
                context = context,
            ),
            sendAuthCodeUseCase = SendEmailAuthVerificationCodeUseCase(
                localeRepository = localeRepository,
                authClient = client.auth,
            ),
            confirmLoginCodeUseCase = ConfirmLoginCodeUseCase(
                authClient = client.auth,
            ),
            signInUseCase = SignInUseCase(
                authStorage = authStorage,
                selfProfileStorage = selfProfileStorage,
                usersClient = client.users,
            ),
            addFriendUseCase = AddFriendUseCase(
                friendsClient = client.friends,
                authStorage = authStorage,
                selfProfileStorage = selfProfileStorage,
            ),
            createPostUseCase = CreatePostUseCase(
                client = client.community,
                authStorage = authStorage,
            ),
            authStorage = authStorage,
            selfProfileStorage = selfProfileStorage,
            postDraftStorage = postDraftStorage,
            client = client,
            database = database,
            workManager = workManager,
            apkInstaller = apkInstaller,
            otaClient = OtaClient(
                appSource = appSource,
                workManager = workManager,
                ktorClient = HttpClient(CIO) {
                    install(ContentNegotiation) {
                        json(json = Json { ignoreUnknownKeys = true })
                    }
                    install(Logging) {
                        logger = Logger.ANDROID
                        level = LogLevel.HEADERS
                    }
                },
                apkInstaller = apkInstaller,
                context = this.applicationContext,
            ),
            appSource = appSource,
        )

        val authorization = authStorage.getAuthOrNull()
        val hasFirstFriend = selfProfileStorage.getHasFirstFriend()

        val notificationDestination = intent.extras
            ?.getString(NotificationDestinationExtra.ExtrasKey)
            ?.let(NotificationDestinationExtra::ofRaw)

        setContent {
            val appViewModel = viewModel<AppViewModel>(
                factory = viewModelFactory,
            )
            val hasNewActivity by appViewModel.hasNewActivity
                .collectAsStateWithLifecycle()

            FriendlyApp(
                appVm = appViewModel,
                viewModelFactory = viewModelFactory,
                authorization = authorization,
                hasFirstFriend = hasFirstFriend,
                notificationDestination = notificationDestination,
                hasNewActivity = hasNewActivity,
            )
        }
    }

    private fun extractAppSource(): OtaAppSource {
        val ota: String = BuildConfig.OTA
        val buildNumber: Int? = BuildConfig.BUILD_NUMBER
        val commit: String? = BuildConfig.COMMIT
        val version: String? = BuildConfig.VERSION
        return when (ota) {
            "nightly" -> {
                OtaAppSource.Nightly(
                    commit = commit
                        ?.let(::CommitHash)
                        ?: return None,
                    buildNumber = buildNumber
                        ?.let(BuildNumber::orThrow)
                        ?: return None,
                )
            }

            "stable" -> {
                OtaAppSource.StableRelease(
                    version = version
                        ?.let(::FriendlyVersion)
                        ?: return None,
                    buildNumber = buildNumber
                        ?.let(BuildNumber::orThrow)
                        ?: return None,
                )
            }

            else -> None
        }
    }
}
