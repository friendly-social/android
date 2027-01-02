package friendly.android

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import friendly.query.QueryState
import friendly.sdk.CommunityPostDescriptor
import friendly.sdk.CommunityPostDetails
import friendly.sdk.CommunityPostReply
import friendly.sdk.CommunityPostRichPayload
import kotlinx.coroutines.launch

sealed interface SharingState {
    data object None : SharingState
    data object Shared : SharingState
    data object Sharing : SharingState
}

data class CommunityPostScreenUiState(
    val isReplySending: Boolean = false,
    val sharingState: SharingState = None,
)

private val quickReactions = listOf(
    "❤\uFE0F",
    "\uD83D\uDC4D",
    "\uD83D\uDE01",
    "✅",
    "\uD83C\uDF89",
    "\uD83D\uDCAF",
    "\uD83D\uDE4F",
    "\uD83D\uDE07",
    "\uD83D\uDC85",
    "\uD83E\uDD7A",
    "\uD83D\uDC40",
)

@Composable
fun CommunityPostScreen(
    vm: CommunityPostScreenViewModel,
    sharedTransitionScope: SharedTransitionScope,
    animatedContentScope: AnimatedContentScope,
    contentPadding: PaddingValues,
    onPostClick: (CommunityPostDescriptor) -> Unit,
    onBack: (refreshFeed: Boolean) -> Unit,
    onImageClick: (String) -> Unit,
    onMaximizeReplyFieldClick: (CommunityPostDescriptor) -> Unit,
    modifier: Modifier = Modifier,
) {
    val postDetails = vm.query.data.collectAsState()

    val state by vm.state.collectAsState()

    when (val item = postDetails.value.item) {
        null -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            ) {
                ContainedLoadingIndicator()
            }
        }

        else -> {
            Content(
                state = state,
                post = item,
                postState = postDetails.value,
                onPostClick = onPostClick,
                onBack = onBack,
                onImageClick = onImageClick,
                sharedTransitionScope = sharedTransitionScope,
                animatedContentScope = animatedContentScope,
                onMaximizeReplyFieldClick = {
                    onMaximizeReplyFieldClick(item.details.descriptor)
                },
                vm = vm,
                modifier = modifier
                    .fillMaxSize()
                    .padding(contentPadding),
            )
        }
    }
}

@Composable
private fun Content(
    state: CommunityPostScreenUiState,
    post: CommunityPost,
    postState: QueryState<CommunityPost>,
    onPostClick: (CommunityPostDescriptor) -> Unit,
    onBack: (refreshFeed: Boolean) -> Unit,
    onImageClick: (String) -> Unit,
    onMaximizeReplyFieldClick: () -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedContentScope: AnimatedContentScope,
    vm: CommunityPostScreenViewModel,
    modifier: Modifier = Modifier,
) {
    val topAppBarBehavior = TopAppBarDefaults
        .enterAlwaysScrollBehavior()

    val lazyColumnState = rememberLazyListState(
        initialFirstVisibleItemIndex = post.upstream.size + 1,
    )

    val pullToRefreshState = rememberPullToRefreshState()

    val isRefreshing = remember(postState.fetch) {
        postState.fetch is Refreshing
    }
    val isLoading = remember(postState.fetch) {
        postState.fetch is Loading
    }

    val postCreatedByUser by vm.postCreatedByUser.collectAsState()

    var deletePostDialogVisible by remember { mutableStateOf(false) }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        state = pullToRefreshState,
        onRefresh = vm.query::refresh,
        indicator = {
            PullToRefreshDefaults.LoadingIndicator(
                modifier = Modifier
                    .safeDrawingPadding()
                    .align(Alignment.TopCenter),
                isRefreshing = isRefreshing,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                state = pullToRefreshState,
            )
        },
        modifier = modifier
            .fillMaxSize(),
    ) {
        CommunityPostScreenScaffold(
            lazyColumnState = lazyColumnState,
            isLoading = isLoading,
            topAppBarBehavior = topAppBarBehavior,
            state = state,
            post = post,
            onPostClick = onPostClick,
            onBack = onBack,
            onImageClick = onImageClick,
            sharedTransitionScope = sharedTransitionScope,
            animatedContentScope = animatedContentScope,
            onMaximizeReplyFieldClick = onMaximizeReplyFieldClick,
            deletePostDialogVisible = deletePostDialogVisible,
            onDeletePostDialogVisible = {
                deletePostDialogVisible = it
            },
            onDeletePostSuccess = {
                deletePostDialogVisible = false
                onBack(true)
            },
            postCreatedByUser = postCreatedByUser,
            vm = vm,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun CommunityPostScreenScaffold(
    isLoading: Boolean,
    lazyColumnState: LazyListState,
    topAppBarBehavior: TopAppBarScrollBehavior,
    state: CommunityPostScreenUiState,
    post: CommunityPost,
    onPostClick: (CommunityPostDescriptor) -> Unit,
    onBack: (Boolean) -> Unit,
    onImageClick: (String) -> Unit,
    onMaximizeReplyFieldClick: () -> Unit,
    deletePostDialogVisible: Boolean,
    onDeletePostDialogVisible: (Boolean) -> Unit,
    onDeletePostSuccess: () -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedContentScope: AnimatedContentScope,
    postCreatedByUser: Boolean,
    vm: CommunityPostScreenViewModel,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                post = post,
                onBack = onBack,
                showDeletePostDialog = { onDeletePostDialogVisible(true) },
                postCreatedByUser = postCreatedByUser,
                scrollBehavior = topAppBarBehavior,
                modifier = Modifier,
            )
        },
        modifier = modifier,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            ScaffoldContent(
                lazyColumnState = lazyColumnState,
                post = post,
                onPostClick = onPostClick,
                onImageClick = onImageClick,
                vm = vm,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
                    .nestedScroll(topAppBarBehavior.nestedScrollConnection),
            )

            DeletePostDialogVisible(
                visible = deletePostDialogVisible,
                onDismiss = { onDeletePostDialogVisible(false) },
                onDeletePostSuccess = onDeletePostSuccess,
                vm = vm,
            )

            AnimatedVisibility(
                visible = isLoading,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            with(sharedTransitionScope) {
                Column(
                    modifier = Modifier
                        .align(BottomCenter)
                        .sharedBounds(
                            sharedContentState = rememberSharedContentState(
                                CreatePostSharedTransitionKey,
                            ),
                            animatedVisibilityScope = animatedContentScope,
                            boundsTransform = { _, _ ->
                                spring(
                                    dampingRatio = 0.8f,
                                    stiffness = 380f,
                                    visibilityThreshold =
                                    Rect.VisibilityThreshold,
                                )
                            },
                            resizeMode = RemeasureToBounds,
                            enter = fadeIn(),
                            exit = fadeOut(
                                tween(
                                    90,
                                    easing = LinearEasing,
                                ),
                            ),
                        )
                        .imePadding(),
                ) {
                    ActionsBar(
                        isRoot = post.upstream.isEmpty(),
                        state = state,
                        onShare = {
                            when (state.sharingState) {
                                None -> vm.share()
                                Shared -> vm.unshare()
                                Sharing -> Unit
                            }
                        },
                        onQuickReaction = vm::sendQuickReaction,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    CommunityPostReplyField(
                        fieldState = vm.replyPostTextState,
                        onSendClick = vm::sendReply,
                        onMaximizeClick = onMaximizeReplyFieldClick,
                        isSending = state.isReplySending,
                        textValid = CommunityPostRichPayload
                            .validate(vm.replyPostTextState.string),
                        modifier = Modifier
                            .padding(8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionsBar(
    isRoot: Boolean,
    state: CommunityPostScreenUiState,
    onQuickReaction: (String) -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.horizontalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.width(4.dp))
        if (isRoot) {
            ShareButton(
                state = state,
                onShare = onShare,
                modifier = Modifier,
            )
        }
        for (reaction in quickReactions) {
            OutlinedButton(
                shape = ButtonDefaults.squareShape,
                onClick = { onQuickReaction(reaction) },
                contentPadding = ButtonDefaults.ContentPadding.takeVertical(),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    disabledContainerColor =
                    MaterialTheme.colorScheme.surfaceDim,
                ),
                enabled = !state.isReplySending,
            ) {
                Text(reaction)
            }
        }

        Spacer(Modifier.width(4.dp))
    }
}

@Composable
private fun ShareButton(
    state: CommunityPostScreenUiState,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        shape = ButtonDefaults.squareShape,
        contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
        colors = when (state.sharingState) {
            Shared -> {
                ButtonDefaults.filledTonalButtonColors()
            }

            None, Sharing -> {
                ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                )
            }
        },
        onClick = onShare,
        modifier = modifier,
    ) {
        when (state.sharingState) {
            None -> {
                Icon(
                    painter = painterResource(R.drawable.ic_repeat),
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.IconSize),
                )
            }

            Shared -> {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.IconSize),
                )
            }

            Sharing -> {
                LoadingIndicator(
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(ButtonDefaults.IconSize),
                )
            }
        }
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(text = stringResource(R.string.share))
    }
}

@Composable
fun DeletePostDialogVisible(
    visible: Boolean,
    onDismiss: () -> Unit,
    onDeletePostSuccess: () -> Unit,
    vm: CommunityPostScreenViewModel,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandIn(),
        exit = ExitTransition.None,
    ) {
        AlertDialog(
            icon = {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = null,
                )
            },
            title = { Text(stringResource(R.string.delete_post)) },
            text = { Text(stringResource(R.string.delete_post_text)) },
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(
                    onClick = {
                        onDismiss()
                        vm.deletePost(onDeletePostSuccess)
                    },
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun ScaffoldContent(
    lazyColumnState: LazyListState,
    post: CommunityPost,
    onPostClick: (CommunityPostDescriptor) -> Unit,
    onImageClick: (String) -> Unit,
    vm: CommunityPostScreenViewModel,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        state = lazyColumnState,
        modifier = modifier,
    ) {
        item { Spacer(Modifier.height(8.dp)) }

        itemsIndexed(
            items = post.upstream,
            key = { _, item -> item.id.long },
        ) { index, upstream ->
            UpstreamPost(
                index = index,
                count = post.upstream.size,
                upstream = upstream,
                onClick = onPostClick,
                onImageClick = onImageClick,
                vm = vm,
                modifier = Modifier.fillMaxWidth(),
            )
            HorizontalDivider()
        }

        item {
            when (val details = post.details) {
                is CommunityPostDetails.Deleted -> {
                    CommunityPostScreenMainPostDeleted(
                        post = details,
                        modifier = Modifier,
                    )
                }

                is CommunityPostDetails.Plain -> {
                    CommunityPostScreenMainPostContent(
                        isRoot = post.upstream.isEmpty(),
                        post = details,
                        onImageClick = onImageClick,
                        vm = vm,
                    )
                }
            }
        }

        item {
            Spacer(Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.replies),
                style = MaterialTheme.typography.headlineMedium,
            )

            Spacer(Modifier.height(16.dp))
        }

        itemsIndexed(
            items = post.replies.data,
            key = { _, item -> item.listKey() },
        ) { _, reply ->
            ReplyPost(
                reply = reply,
                onClick = onPostClick,
                vm = vm,
                onImageClick = onImageClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            )
        }

        item { Spacer(Modifier.fillParentMaxHeight(0.6f)) }
    }
}

private fun CommunityPostReply.listKey(): Long {
    val reply = this
    return when (reply) {
        is CommunityPostReply.Single -> reply.post.id.long
        is CommunityPostReply.Thread -> reply.thread.last().id.long
    }
}

@Composable
private fun TopAppBar(
    post: CommunityPost,
    onBack: (refreshFeed: Boolean) -> Unit,
    scrollBehavior: TopAppBarScrollBehavior,
    showDeletePostDialog: () -> Unit,
    postCreatedByUser: Boolean,
    modifier: Modifier = Modifier,
) {
    var dropdownMenuExpanded by remember { mutableStateOf(false) }
    TopAppBar(
        navigationIcon = {
            IconButton(
                onClick = { onBack(false) },
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = null,
                )
            }
        },
        title = { Text(stringResource(R.string.post)) },
        actions = {
            Box {
                IconButton(
                    onClick = { dropdownMenuExpanded = true },
                    shape = IconButtonDefaults.mediumSquareShape,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_more_vert),
                        contentDescription = null,
                    )
                }
                PostActionsDropdownMenu(
                    post = post,
                    expanded = dropdownMenuExpanded,
                    showDeletePostDialog = showDeletePostDialog,
                    postCreatedByUser = postCreatedByUser,
                    onDismissRequest = { dropdownMenuExpanded = false },
                )
            }
        },
        scrollBehavior = scrollBehavior,
        modifier = modifier,
    )
}

@Composable
private fun PostActionsDropdownMenu(
    post: CommunityPost,
    expanded: Boolean,
    postCreatedByUser: Boolean,
    onDismissRequest: () -> Unit,
    showDeletePostDialog: () -> Unit,
) {
    val clipboardManager = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val sendIntent = remember(post) {
        Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, formWebLink(post))
            type = "text/plain"
        }
    }
    val shareIntent = Intent.createChooser(sendIntent, null)
    val context = LocalContext.current

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        containerColor = MenuDefaults.groupStandardContainerColor,
        shape = MenuDefaults.standaloneGroupShape,
    ) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.copy_raw_markdown)) },
            shape = MenuDefaults.itemShape(1, 4).shape,
            trailingContent = {
                Icon(
                    painter = painterResource(R.drawable.ic_md_copy),
                    contentDescription = null,
                )
            },
            onClick = {
                scope.launch {
                    if (post.details is CommunityPostDetails.Plain) {
                        copyRawMarkdown(clipboardManager, post.details)
                    }
                }
                onDismissRequest()
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.open_in_web)) },
            trailingContent = {
                Icon(
                    painter = painterResource(R.drawable.ic_open_in),
                    contentDescription = null,
                )
            },
            shape = MenuDefaults.itemShape(2, 4).shape,
            onClick = {
                openInBrowser(post, context)
                onDismissRequest()
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.copy_link)) },
            trailingContent = {
                Icon(
                    painter = painterResource(R.drawable.ic_link),
                    contentDescription = null,
                )
            },
            shape = MenuDefaults.itemShape(2, 4).shape,
            onClick = {
                scope.launch { copyWebLink(clipboardManager, post) }
                onDismissRequest()
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.share_link)) },
            trailingContent = {
                Icon(
                    painter = painterResource(R.drawable.ic_share),
                    contentDescription = null,
                )
            },
            shape = MenuDefaults.itemShape(3, 4).shape,
            onClick = {
                context.startActivity(shareIntent)
                onDismissRequest()
            },
        )
        if (postCreatedByUser) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.delete_post)) },
                trailingContent = {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = null,
                    )
                },
                shape = MenuDefaults.itemShape(2, 4).shape,
                onClick = {
                    showDeletePostDialog()
                    onDismissRequest()
                },
            )
        }
    }
}

private suspend fun copyRawMarkdown(
    clipboardManager: Clipboard,
    details: CommunityPostDetails.Plain,
) {
    clipboardManager.setClipEntry(
        label = "post raw markdown",
        content = details.rich.markdown, // TODO: entities support
    )
}

private fun openInBrowser(post: CommunityPost, context: Context) {
    val intent = Intent(
        Intent.ACTION_VIEW,
        formWebLink(post).toUri(),
    )
    context.startActivity(intent)
}

private suspend fun copyWebLink(
    clipboardManager: Clipboard,
    post: CommunityPost,
) {
    clipboardManager.setClipEntry(
        label = "post web link",
        content = formWebLink(post),
    )
}

private suspend fun Clipboard.setClipEntry(label: String, content: String) {
    val entry = ClipEntry(
        ClipData.newPlainText(label, content),
    )
    this.setClipEntry(entry)
}

private fun formWebLink(post: CommunityPost): String =
    "https://web.getfriend.ly/community/${post.details.id.long}/replies"
