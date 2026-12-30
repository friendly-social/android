package friendly.android

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle.State.STARTED
import androidx.lifecycle.compose.rememberLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import friendly.sdk.CommunityPostRichPayload
import friendly.sdk.UserDetails
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

data class CreatePostDialogUiState(
    val saved: Boolean,
    val isSending: Boolean,
    val usersToMention: List<UserDetails>,
    val private: Boolean,
    val uploadingMedia: Boolean,
)

sealed interface CreatePostDialogEvent {
    data object UserMentionsResult : CreatePostDialogEvent
}

private sealed interface MentionSearchQueryAction {
    data object ShowPopup : MentionSearchQueryAction

    data object HidePopup : MentionSearchQueryAction

    data class FuzzySearch(val query: String) : MentionSearchQueryAction
}

@Composable
fun CreatePostDialog(
    onGoBack: () -> Unit,
    vm: CreatePostDialogViewModel,
    sharedTransitionScope: SharedTransitionScope,
    animatedContentScope: AnimatedContentScope,
    contentPadding: PaddingValues,
    onPostCreated: () -> Unit,
    onImageClick: (Uri) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by vm.state.collectAsState()
    val focusRequester = remember { FocusRequester() }

    val lifecycleOwner = rememberLifecycleOwner()
    var usersToMentionVisible by remember { mutableStateOf(false) }
    val privateToggleVisible = remember(
        vm.richTextFieldState.textState.string,
    ) {
        vm.richTextFieldState.displayedEntities().values.any { it is Mention }
    }

    val pickMedia = rememberLauncherForActivityResult(
        contract = PickVisualMedia(),
        onResult = { uri: Uri? -> uri?.let(vm::onAttachMedia) },
    )

    LaunchedEffect(Unit) {
        snapshotFlow { vm.textState.string }
            .drop(1)
            .collect { vm.onPostTextChange() }
    }

    LaunchedEffect(Unit) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(STARTED) {
            vm.events.collect { event ->
                when (event) {
                    is UserMentionsResult -> usersToMentionVisible = true
                }
            }
        }
        delay(150.milliseconds)
        focusRequester.requestFocus()
    }

//    var unsavedChangesDialog by remember { mutableStateOf(false) }
    var formattingDialog by remember { mutableStateOf(false) }

//    BackHandler(
//        enabled = !state.saved &&
//            CommunityPostRichPayload
//                .validate(vm.textState.string),
//        onBack = { unsavedChangesDialog = true },
//    )

    AnimatedVisibility(
        visible = formattingDialog,
        exit = ExitTransition.None,
    ) {
        FormattingDialog(
            onVisibility = { formattingDialog = it },
        )
    }

//    AnimatedVisibility(
//        visible = unsavedChangesDialog,
//        exit = ExitTransition.None,
//    ) {
//        UnsavedChangesDialog(
//            vm = vm,
//            onVisibility = { unsavedChangesDialog = it },
//            onSave = vm::saveDraft,
//            onGoBack = onGoBack,
//        )
//    }

    with(sharedTransitionScope) {
        Surface(
            modifier = modifier
                .fillMaxSize()
                .sharedBounds(
                    sharedContentState = rememberSharedContentState(
                        CreatePostSharedTransitionKey,
                    ),
                    animatedVisibilityScope = animatedContentScope,
                    boundsTransform = { _, _ ->
                        spring(
                            dampingRatio = 0.8f,
                            stiffness = 380f,
                            visibilityThreshold = Rect.VisibilityThreshold,
                        )
                    },
                    resizeMode = RemeasureToBounds,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    clipInOverlayDuringTransition = OverlayClip(
                        RoundedCornerShape(16.dp),
                    ),
                )
                .padding(contentPadding)
                .imePadding()
                .statusBarsPadding(),
        ) {
            ScreenContent(
                usersToMentionVisible = usersToMentionVisible,
                onUsersToMentionVisibility = { usersToMentionVisible = it },
                onCreate = onPostCreated,
                onFormatting = { formattingDialog = true },
                onPrivateToggle = { vm.togglePostPrivacy() },
                privateToggleVisible = privateToggleVisible,
                onTryGoBack = {
                    if (state.saved || vm.textState.text.isBlank()) {
                        onGoBack()
                    } else {
//                        unsavedChangesDialog = true
                    }
                },
                onPickMedia = {
                    val pickRequest = PickVisualMediaRequest(
                        mediaType = PickVisualMedia.ImageOnly,
                    )
                    pickMedia.launch(pickRequest)
                },
                onImageClick = onImageClick,
                state = state,
                vm = vm,
                fieldState = vm.textState,
                focusRequester = focusRequester,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun FormattingDialog(
    onVisibility: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = { onVisibility(false) },
        icon = {
            Icon(
                painter = painterResource(R.drawable.ic_md),
                contentDescription = null,
            )
        },
        title = { Text(stringResource(R.string.formatting)) },
        text = {
            Text(
                stringResource(R.string.formatting_helper_dialog_text),
            )
        },
        confirmButton = {
            TextButton(onClick = { onVisibility(false) }) {
                Text(stringResource(R.string.close_dialog))
            }
        },
        dismissButton = {
            TextButton(onClick = { openGfmSpecInBrowser(context) }) {
                Text(stringResource(R.string.open_gfm_spec))
            }
        },
        modifier = modifier,
    )
}

@Composable
private fun UnsavedChangesDialog(
    vm: CreatePostDialogViewModel,
    onVisibility: (Boolean) -> Unit,
    onGoBack: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AlertDialog(
        onDismissRequest = { onVisibility(false) },
        icon = {
            Icon(
                painter = painterResource(R.drawable.ic_save_outlined),
                contentDescription = null,
            )
        },
        title = { Text(stringResource(R.string.unsaved_post_title)) },
        text = { Text(stringResource(R.string.unsaved_post_text)) },
        confirmButton = {
            TextButton(
                onClick = {
                    onVisibility(false)
                    onSave()
                    onGoBack()
                },
            ) {
                Text(stringResource(R.string.save_draft))
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    onVisibility(false)
                    onGoBack()
                },
            ) {
                if (vm.initialText.isNotBlank()) {
                    Text(stringResource(R.string.keep_saved_draft))
                } else {
                    Text(stringResource(R.string.delete))
                }
            }
        },
        modifier = modifier,
    )
}

@Composable
private fun ScreenContent(
    usersToMentionVisible: Boolean,
    onUsersToMentionVisibility: (Boolean) -> Unit,
    onTryGoBack: () -> Unit,
    onCreate: () -> Unit,
    onFormatting: () -> Unit,
    onPrivateToggle: () -> Unit,
    onPickMedia: () -> Unit,
    onImageClick: (Uri) -> Unit,
    privateToggleVisible: Boolean,
    state: CreatePostDialogUiState,
    vm: CreatePostDialogViewModel,
    fieldState: TextFieldState,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(vm.textState) {
        handleUsersToMentionInlineSearch(
            richState = vm.richTextFieldState,
            vm = vm,
            onUsersToMentionVisibility = onUsersToMentionVisibility,
        )
    }

    Box(
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
            TopBar(
                state = state,
                onTryGoBack = onTryGoBack,
                onCreate = onCreate,
                vm = vm,
            )

            Spacer(Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                PostTextField(
                    richState = vm.richTextFieldState,
                    focusRequester = focusRequester,
                    onImageClick = onImageClick,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )

                AnimatedVisibility(
                    visible = usersToMentionVisible,
                    enter = None,
                    exit = None,
                ) {
                    UsersToMentionPopUp(
                        usersToMention = state.usersToMention,
                        onUserPick = { userDetails ->
                            onUsersToMentionVisibility(false)
                            vm.richTextFieldState.insertMentionToSelection(
                                nickname = userDetails.nickname,
                                userDescriptor = userDetails.descriptor,
                            )
                        },
                        modifier = Modifier.heightIn(max = 200.dp),
                    )
                }
            }

            Spacer(Modifier.height(48.dp))
        }

        Column(
            modifier = Modifier
                .align(BottomCenter),
        ) {
            Toolbar(
                onFormatting = onFormatting,
                onPrivateToggle = onPrivateToggle,
                privateToggleVisible = privateToggleVisible,
                onPickMedia = onPickMedia,
                state = state,
                textFieldState = fieldState,
                modifier = Modifier,
            )
        }
    }
}

private suspend fun handleUsersToMentionInlineSearch(
    richState: RichCommunityPostTextFieldState,
    vm: CreatePostDialogViewModel,
    onUsersToMentionVisibility: (Boolean) -> Unit,
) {
    snapshotFlow {
        val state = richState.textState

        if (!state.selection.collapsed) return@snapshotFlow HidePopup

        val selectionPosition = state.selection.start
        val prefix = state.text.subSequence(0, state.selection.start)
        val lastAtSignIndex = prefix.indexOfLast { it == '@' }

        if (lastAtSignIndex == -1) return@snapshotFlow HidePopup

        val possibleSearchQuery = state.text
            .substring(
                startIndex = lastAtSignIndex,
                endIndex = selectionPosition,
            )

        val possibleSearchQueryValid = possibleSearchQuery
            .drop(1)
            .all {
                val validCharacter = it != '@' && it != ' ' && it != '\n'
                val isNotEntityCharacter = it.code !in 0xE000..0xEFFF
                validCharacter && isNotEntityCharacter
            }

        when (possibleSearchQuery.length) {
            1 -> MentionSearchQueryAction.ShowPopup

            else -> if (possibleSearchQueryValid) {
                MentionSearchQueryAction.FuzzySearch(possibleSearchQuery)
            } else {
                MentionSearchQueryAction.HidePopup
            }
        }
    }.collect { action: MentionSearchQueryAction ->
        when (action) {
            is FuzzySearch -> {
                vm.onSearchUsers(action.query.drop(1))
                onUsersToMentionVisibility(true)
            }

            is HidePopup -> {
                onUsersToMentionVisibility(false)
            }

            is ShowPopup -> {
                vm.onSearchAllUsers()
                onUsersToMentionVisibility(true)
            }
        }
    }
}

@Composable
private fun UsersToMentionPopUp(
    usersToMention: List<UserDetails>,
    onUserPick: (UserDetails) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
    ) {
        items(usersToMention) { userDetails ->
            ListItem(onClick = { onUserPick(userDetails) }) {
                Text("@${userDetails.nickname.string}")
            }
        }
    }
}

@Composable
private fun TopBar(
    onTryGoBack: () -> Unit,
    onCreate: () -> Unit,
    state: CreatePostDialogUiState,
    vm: CreatePostDialogViewModel,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.padding(horizontal = 8.dp),
    ) {
        IconButton(
            onClick = onTryGoBack,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_close),
                contentDescription = null,
            )
        }
        Spacer(Modifier.weight(1f))
        // TODO: introduce drafts support back with entities support
//        OutlinedButton(
//            onClick = vm::saveDraft,
//            enabled = !state.saved &&
//                CommunityPostRichPayload.validate(vm.postTextState.string),
//            contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
//        ) {
//            Icon(
//                painter = painterResource(R.drawable.ic_save_outlined),
//                contentDescription = null,
//                modifier = Modifier.size(
//                    ButtonDefaults.IconSize,
//                ),
//            )
//            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
//            Text(stringResource(R.string.save_draft))
//        }
//        Spacer(Modifier.width(8.dp))
        Button(
            onClick = { vm.create(onCreate) },
            enabled = CommunityPostRichPayload
                .validate(vm.textState.string),
            contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
        ) {
            if (state.isSending) {
                LoadingIndicator(
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(ButtonDefaults.IconSize),
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_send),
                    contentDescription = null,
                    modifier = Modifier.size(
                        ButtonDefaults.IconSize,
                    ),
                )
            }
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(R.string.post))
        }
    }
}

@Composable
private fun PostTextField(
    richState: RichCommunityPostTextFieldState,
    focusRequester: FocusRequester,
    onImageClick: (Uri) -> Unit,
    modifier: Modifier = Modifier,
) {
    RichCommunityPostTextField(
        state = richState,
        onImageClick = onImageClick,
        modifier = modifier.focusRequester(focusRequester),
    )
}

@Composable
private fun Toolbar(
    textFieldState: TextFieldState,
    state: CreatePostDialogUiState,
    onFormatting: () -> Unit,
    onPrivateToggle: () -> Unit,
    onPickMedia: () -> Unit,
    privateToggleVisible: Boolean,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current

    Column(
        modifier = modifier,
    ) {
        HorizontalDivider()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    vertical = 8.dp,
                )
                .horizontalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onFormatting,
                colors = ButtonDefaults.elevatedButtonColors(),
                contentPadding = ButtonDefaults.ExtraSmallContentPadding,
                modifier = Modifier
                    .height(
                        ButtonDefaults.ExtraSmallContainerHeight,
                    ),
            ) {
                Icon(
                    painterResource(R.drawable.ic_help),
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.ExtraSmallIconSize),
                )
                Spacer(Modifier.width(ButtonDefaults.ExtraSmallIconSpacing))
                Text(stringResource(R.string.formatting))
            }
            Spacer(Modifier.width(4.dp))
            if (privateToggleVisible) {
                val buttonColors = when (state.private) {
                    true -> ButtonDefaults.buttonColors()
                    false -> ButtonDefaults.elevatedButtonColors()
                }
                val buttonIcon = when (state.private) {
                    true -> painterResource(R.drawable.ic_lock_filled)
                    false -> painterResource(R.drawable.ic_lock_outlined)
                }
                val buttonText = when (state.private) {
                    true -> stringResource(R.string.make_public)
                    false -> stringResource(R.string.make_private)
                }
                Button(
                    onClick = onPrivateToggle,
                    colors = buttonColors,
                    contentPadding = ButtonDefaults.ExtraSmallContentPadding,
                    modifier = Modifier
                        .height(ButtonDefaults.ExtraSmallContainerHeight),
                ) {
                    Icon(
                        painter = buttonIcon,
                        contentDescription = null,
                        modifier = Modifier.size(
                            ButtonDefaults.ExtraSmallIconSize,
                        ),
                    )
                    Spacer(Modifier.width(ButtonDefaults.ExtraSmallIconSpacing))
                    Text(buttonText)
                }
                Spacer(Modifier.width(4.dp))
            }
            Spacer(Modifier.width(4.dp))
            Button(
                onClick = onPickMedia,
                colors = ButtonDefaults.elevatedButtonColors(),
                enabled = !state.uploadingMedia,
                contentPadding = ButtonDefaults.ExtraSmallContentPadding,
                modifier = Modifier
                    .height(ButtonDefaults.ExtraSmallContainerHeight),
            ) {
                when (state.uploadingMedia) {
                    true -> {
                        LoadingIndicator(
                            modifier = Modifier.size(ButtonDefaults.IconSize),
                        )
                    }

                    false -> {
                        Icon(
                            painterResource(R.drawable.ic_photo_camera),
                            contentDescription = null,
                            modifier = Modifier
                                .size(ButtonDefaults.ExtraSmallIconSize),
                        )
                    }
                }
                Spacer(Modifier.width(ButtonDefaults.ExtraSmallIconSpacing))
                Text(stringResource(R.string.attach_media))
            }
            Spacer(Modifier.width(4.dp))
            Button(
                onClick = {
                    copyToClipboardIn(
                        scope = scope,
                        text = textFieldState.text.toString(),
                        clipboardManager = clipboard,
                    )
                },
                colors = ButtonDefaults.elevatedButtonColors(),
                contentPadding = ButtonDefaults.ExtraSmallContentPadding,
                modifier = Modifier
                    .height(
                        ButtonDefaults.ExtraSmallContainerHeight,
                    ),
            ) {
                Icon(
                    painterResource(R.drawable.ic_copy),
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.ExtraSmallIconSize),
                )
                Spacer(Modifier.width(ButtonDefaults.ExtraSmallIconSpacing))
                Text(stringResource(R.string.copy_all))
            }
            Spacer(Modifier.width(4.dp))
            Button(
                onClick = {
                    // TODO
                },
                colors = ButtonDefaults.elevatedButtonColors(),
                enabled = false,
                contentPadding = ButtonDefaults.ExtraSmallContentPadding,
                modifier = Modifier
                    .height(
                        ButtonDefaults.ExtraSmallContainerHeight,
                    ),
            ) {
                Icon(
                    painterResource(R.drawable.ic_md),
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.ExtraSmallIconSize),
                )
                Spacer(Modifier.width(ButtonDefaults.ExtraSmallIconSpacing))
                Text(stringResource(R.string.preview) + " (WIP)")
            }
            Spacer(Modifier.width(8.dp))
        }
    }
}

private fun copyToClipboardIn(
    scope: CoroutineScope,
    text: String,
    clipboardManager: Clipboard,
) {
    scope.launch {
        val entry = ClipEntry(
            clipData = ClipData.newPlainText("draft text", text),
        )
        clipboardManager.setClipEntry(entry)
    }
}

private fun openGfmSpecInBrowser(context: Context) {
    val intent = Intent(
        Intent.ACTION_VIEW,
        "https://github.github.com/gfm/".toUri(),
    )
    context.startActivity(intent)
}
