package friendly.android

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.work.WorkManager
import friendly.sdk.FriendlyClient
import kotlin.reflect.KClass

class FriendlyViewModelFactory(
    private val linkEmailUseCase: LinkEmailUseCase,
    private val unlinkEmailUseCase: UnlinkEmailUseCase,
    private val registerUseCase: RegisterUseCase,
    private val avatarPreuploadUseCase: AvatarPreuploadUseCase,
    private val avatarUploadUseCase: AvatarUploadUseCase,
    private val imageUploadUseCase: ImageUploadUseCase,
    private val confirmCodeUseCase: ConfirmCodeUseCase,
    private val sendAuthCodeUseCase: SendEmailAuthVerificationCodeUseCase,
    private val signInUseCase: SignInUseCase,
    private val confirmLoginCodeUseCase: ConfirmLoginCodeUseCase,
    private val addFriendUseCase: AddFriendUseCase,
    private val authStorage: AuthStorage,
    private val selfProfileStorage: SelfProfileStorage,
    private val createPostUseCase: CreatePostUseCase,
    private val postDraftStorage: PostDraftStorage,
    private val client: FriendlyClient,
    private val database: FriendlyDatabase,
    private val workManager: WorkManager,
    private val apkInstaller: ApkInstaller,
    private val otaClient: OtaClient,
    private val appSource: OtaAppSource,
) : ViewModelProvider.Factory {

    // todo refactor this thing
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(
        modelClass: KClass<T>,
        extras: CreationExtras,
    ): T {
        if (modelClass == RegisterScreenViewModel::class) {
            return RegisterScreenViewModel(
                register = registerUseCase,
                uploadAvatar = avatarPreuploadUseCase,
            ) as T
        }
        if (modelClass == ProfileScreenViewModel::class) {
            return ProfileScreenViewModel(
                authStorage = authStorage,
                filesClient = client.files,
                usersClient = client.users,
                friendsClient = client.friends,
            ) as T
        }
        val isSelfProfileVm = modelClass == SelfProfileScreenViewModel::class
        if (isSelfProfileVm) {
            return SelfProfileScreenViewModel(
                authStorage = authStorage,
                client = client,
                db = database,
                logout = LogoutUseCase(
                    authStorage = authStorage,
                    selfProfileStorage = selfProfileStorage,
                    db = database,
                ),
                otaClient = otaClient,
            ) as T
        }
        val isEditProfileVm = modelClass == EditProfileScreenViewModel::class
        if (isEditProfileVm) {
            val savedStateHandle = extras.createSavedStateHandle()
            return EditProfileScreenViewModel(
                filesClient = client.files,
                savedStateHandle = savedStateHandle,
                edit = EditProfileUseCase(
                    authStorage = authStorage,
                    client = client.users,
                    selfProfileStorage = selfProfileStorage,
                ),
                link = linkEmailUseCase,
                unlink = unlinkEmailUseCase,
                uploadAvatar = avatarUploadUseCase,
            ) as T
        }
        if (modelClass == NetworkScreenViewModel::class) {
            return NetworkScreenViewModel(
                client = client,
                authStorage = authStorage,
                addFriendUseCase = addFriendUseCase,
            ) as T
        }
        if (modelClass == ConfirmEmailCodeSheetViewModel::class) {
            val savedStateHandle = extras.createSavedStateHandle()
            return ConfirmEmailCodeSheetViewModel(
                savedStateHandle = savedStateHandle,
                confirm = confirmCodeUseCase,
            ) as T
        }
        val isShareProfileVm = modelClass == ShareProfileScreenViewModel::class
        if (isShareProfileVm) {
            return ShareProfileScreenViewModel(
                authStorage = authStorage,
                client = client,
            ) as T
        }
        if (modelClass == FeedScreenViewModel::class) {
            return FeedScreenViewModel(
                like = SendFriendshipRequestUseCase(
                    friendsClient = client.friends,
                    authStorage = authStorage,
                ),
                dislike = DeclineFriendshipUseCase(
                    friendsClient = client.friends,
                    authStorage = authStorage,
                ),
                loadFeedQueue = LoadFeedQueueUseCase(
                    feedClient = client.feed,
                    authStorage = authStorage,
                ),
                filesClient = client.files,
            ) as T
        }
        if (modelClass == SignInScreenViewModel::class) {
            return SignInScreenViewModel(
                sendCode = sendAuthCodeUseCase,
                signIn = signInUseCase,
            ) as T
        }
        if (modelClass == VerifyEmailAuthCodeSheetViewModel::class) {
            val savedStateHandle = extras.createSavedStateHandle()
            return VerifyEmailAuthCodeSheetViewModel(
                savedStateHandle = savedStateHandle,
                login = confirmLoginCodeUseCase,
            ) as T
        }
        val isAddFriendByTokenVm =
            modelClass == AddFriendByTokenScreenViewModel::class
        if (isAddFriendByTokenVm) {
            return AddFriendByTokenScreenViewModel(
                addFriend = addFriendUseCase,
            ) as T
        }
        if (modelClass == NoFriendsBlockingScreenViewModel::class) {
            return NoFriendsBlockingScreenViewModel(addFriendUseCase) as T
        }
        if (modelClass == CommunityScreenViewModel::class) {
            return CommunityScreenViewModel(client, authStorage, database) as T
        }
        if (modelClass == CommunityPostScreenViewModel::class) {
            val savedStateHandle = extras.createSavedStateHandle()
            return CommunityPostScreenViewModel(
                createPostUseCase = createPostUseCase,
                savedStateHandle = savedStateHandle,
                client = client,
                authStorage = authStorage,
                db = database,
            ) as T
        }
        if (modelClass == EditInterestsDialogViewModel::class) {
            val savedStateHandle = extras.createSavedStateHandle()
            return EditInterestsDialogViewModel(savedStateHandle) as T
        }
        if (modelClass == ActivityScreenViewModel::class) {
            return ActivityScreenViewModel(
                authStorage = authStorage,
                client = client,
                db = database,
            ) as T
        }
        if (modelClass == CreatePostDialogViewModel::class) {
            val savedStateHandle = extras.createSavedStateHandle()
            return CreatePostDialogViewModel(
                savedStateHandle = savedStateHandle,
                create = createPostUseCase,
                draft = postDraftStorage,
                db = database,
                authStorage = authStorage,
                networkClient = client.network,
                filesClient = client.files,
                uploadImage = imageUploadUseCase,
            ) as T
        }
        if (modelClass == OtaScreenViewModel::class) {
            return OtaScreenViewModel(
                appSource = appSource,
                workManager = workManager,
                otaClient = otaClient,
            ) as T
        }
        if (modelClass == WelcomeScreenViewModel::class) {
            return WelcomeScreenViewModel(
                otaClient = otaClient,
            ) as T
        }
        if (modelClass == AppViewModel::class) {
            return AppViewModel(
                client = client,
                authStorage = authStorage,
            ) as T
        }
        error("unknown viewmodel class")
    }
}
