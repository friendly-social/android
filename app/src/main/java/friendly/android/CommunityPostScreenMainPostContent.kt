package friendly.android

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import friendly.sdk.CommunityPostDetails
import friendly.sdk.FileDescriptor
import friendly.sdk.UserDetails

@Composable
fun CommunityPostScreenMainPostContent(
    isRoot: Boolean,
    post: CommunityPostDetails.Plain,
    vm: CommunityPostScreenViewModel,
    modifier: Modifier = Modifier,
    onImageClick: (String) -> Unit,
) {
    Column(
        modifier = modifier,
    ) {
        when (isRoot) {
            true -> {
                RootPost(
                    post = post,
                    fileUri = vm::fileUri,
                    onImageClick = onImageClick,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            false -> {
                SegmentedListItemPost(
                    post = post,
                    fileUri = vm::fileUri,
                    onImageClick = onImageClick,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
fun SegmentedListItemPost(
    post: CommunityPostDetails.Plain,
    fileUri: (FileDescriptor) -> Uri,
    onImageClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    SegmentedListItem(
        shapes = endingListItemShape(),
        colors = ListItemDefaults.segmentedColors(
            containerColor =
            MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .padding(
                    horizontal = 4.dp,
                    vertical = 4.dp,
                )
                .fillMaxSize(),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth(),
            ) {
                UserAvatar(
                    nickname = post.owner.nickname,
                    userId = post.owner.id,
                    uri = post.owner.avatar?.let(fileUri),
                    style = UserAvatarStyle.Small,
                )
                Spacer(Modifier.width(4.dp))
                Column {
                    Text(
                        text = post.owner.nickname.string,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Spacer(Modifier.height(4.dp))
                    RelativeTimestampText(
                        instant = post.instant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            BoxWithConstraints(
                modifier = modifier
                    .fillMaxWidth(),
            ) {
                val imageWidth = maxWidth
                FriendlyCommunityPostRichMarkdown(
                    richPayload = post.rich,
                    imageWidth = imageWidth,
                    onImageClick = onImageClick,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun RootPost(
    post: CommunityPostDetails.Plain,
    fileUri: (FileDescriptor) -> Uri,
    onImageClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
    ) {
        Spacer(Modifier.height(8.dp))

        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier,
        ) {
            UserAvatar(
                nickname = post.owner.nickname,
                userId = post.owner.id,
                uri = post.owner.avatar?.let(fileUri),
                style = UserAvatarStyle.Medium,
            )

            Spacer(Modifier.width(8.dp))

            Column {
                if (post.sharedBy.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.via),
                            style = MaterialTheme.typography.labelSmall,
                        )
                        Spacer(Modifier.width(8.dp))
                        ForwardingPreviews(
                            fileUri = fileUri,
                            users = post.sharedBy,
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                }

                Text(
                    text = post.owner.nickname.string,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )

                Spacer(Modifier.height(4.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    RelativeTimestampText(
                        instant = post.instant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    if (post.private) {
                        Spacer(Modifier.width(4.dp))
                        Text("·")
                        Spacer(Modifier.width(4.dp))
                        PrivatePostLabel()
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth(),
        ) {
            val imageWidth = maxWidth
            FriendlyCommunityPostRichMarkdown(
                richPayload = post.rich,
                imageWidth = imageWidth,
                onImageClick = onImageClick,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun PrivatePostLabel(modifier: Modifier = Modifier) {
    Row(modifier = modifier) {
        Text(
            text = stringResource(R.string.private_post),
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            painter = painterResource(
                R.drawable.ic_lock_outlined,
            ),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun ForwardingPreviews(
    users: List<UserDetails>,
    fileUri: (FileDescriptor) -> Uri,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(
            space = (-4).dp,
            alignment = Alignment.CenterHorizontally,
        ),
        modifier = modifier,
    ) {
        for (user in users) {
            UserAvatar(
                userId = user.id,
                nickname = user.nickname,
                uri = user.avatar?.let(fileUri),
                style = UserAvatarStyle(
                    20.dp,
                    noAvatarSize = 15.dp,
                ),
            )
        }
    }
}
