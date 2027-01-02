package friendly.android

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOutCubic
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import friendly.android.FriendlyNavGraph.Home
import friendly.android.HomeNavigationItem.BadgeKind
import friendly.sdk.Authorization

data class HomeNavigationItem(
    val titleResource: Int,
    val selectedIconResource: Int = R.drawable.ic_photo_camera,
    val unselectedIconResource: Int = R.drawable.ic_photo_camera,
    val destination: Home,
    val badge: BadgeKind = BadgeKind.None,
) {
    sealed interface BadgeKind {
        data object None : BadgeKind
        data class TextAccent(val text: String) : BadgeKind
        data object Dot : BadgeKind
    }
}

// todo this looks awkward, i think bottom navbar checker will show bb by
//  default
private val destinationsWithBottomBar = listOf(
    Home.Feed,
)

private fun homeNavigationItems(
    hasNewActivity: Boolean,
): List<HomeNavigationItem> = listOf(
    HomeNavigationItem(
        titleResource = R.string.community,
        selectedIconResource = R.drawable.ic_interests_filled,
        unselectedIconResource = R.drawable.ic_interests_outlined,
        destination = Home.Community,
        badge = BadgeKind.None,
    ),
    HomeNavigationItem(
        titleResource = R.string.activity,
        selectedIconResource = R.drawable.ic_inbox_filled,
        unselectedIconResource = R.drawable.ic_inbox_outlined,
        destination = Home.Activity,
        badge = if (hasNewActivity) Dot else None,
    ),
//    HomeNavigationItem(
//        titleResource = R.string.feed,
//        selectedIconResource = R.drawable.ic_cards_star_filled,
//        unselectedIconResource = R.drawable.ic_cards_star_unfilled,
//        destination = Home.Feed,
//    ),
    HomeNavigationItem(
        titleResource = R.string.network,
        selectedIconResource = R.drawable.ic_group_filled,
        unselectedIconResource = R.drawable.ic_group_unfilled,
        destination = Home.Network,
    ),
//    HomeNavigationItem(
//        titleResource = R.string.chat,
//        selectedIconResource = R.drawable.ic_chat_bubble_filled,
//        unselectedIconResource = R.drawable.ic_chat_bubble_outlined,
//        destination = Home.Chat,
//        badge = BadgeKind.TextAccent("Q4"),
//    ),
    HomeNavigationItem(
        titleResource = R.string.profile,
        selectedIconResource = R.drawable.ic_person_filled,
        unselectedIconResource = R.drawable.ic_person_unfilled,
        destination = Home.SelfProfile,
    ),
)

@Composable
fun FriendlyApp(
    appVm: AppViewModel,
    viewModelFactory: FriendlyViewModelFactory,
    authorization: Authorization?,
    hasFirstFriend: Boolean,
    notificationDestination: NotificationDestinationExtra?,
    hasNewActivity: Boolean,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = currentBackStackEntry?.destination

    val currentDestinationHasPictureViewerRoute =
        currentDestination?.hasRoute(Home.PictureViewerDialog::class) == true
    val destinationForBottomBar = if (currentDestinationHasPictureViewerRoute) {
        navController.previousBackStackEntry?.destination
    } else {
        currentDestination
    }

    val bottomBarVisible = destinationForBottomBar
        ?.hierarchy
        ?.any { destination ->
            val hasHomeTabRoute = homeNavigationItems(hasNewActivity)
                .any { item -> destination.hasRoute(item.destination::class) }
            val hasOtherBottomBarRoute = destinationsWithBottomBar
                .any { item -> destination.hasRoute(item::class) }
            hasHomeTabRoute || hasOtherBottomBarRoute
        }
        ?: false

    val navigationBarsPadding = WindowInsets.navigationBars.asPaddingValues()

    val hazeState = rememberHazeState()

    FriendlyTheme {
        val backgroundColor = MaterialTheme.colorScheme.background

        Box(
            modifier = Modifier.fillMaxSize(),
        ) {
            Scaffold(
                bottomBar = {
                    AnimatedVisibility(
                        visible = bottomBarVisible,
                        enter = slideInVertically(
                            initialOffsetY = { it },
                            animationSpec = tween(300, easing = EaseInOutCubic),
                        ),
                        exit = slideOutVertically(
                            targetOffsetY = { it },
                            animationSpec = tween(300, easing = EaseInOutCubic),
                        ),
                    ) {
                        BottomNavigationBar(
                            navController = navController,
                            navigationItems =
                            homeNavigationItems(hasNewActivity),
                        )
                    }
                },
                modifier = modifier
                    .fillMaxSize()
                    .hazeSource(hazeState),
                contentWindowInsets = WindowInsets.navigationBars,
            ) { innerPadding: PaddingValues ->
                FriendlyNavGraph(
                    appVm = appVm,
                    navController = navController,
                    viewModelFactory = viewModelFactory,
                    authorization = authorization,
                    hasFirstFriend = hasFirstFriend,
                    notificationDestination = notificationDestination,
                    contentPadding = { destination ->
                        when (destination) {
                            is Home.EditProfile ->
                                innerPadding
                                    .dropBottom()
                                    .plusBottom(navigationBarsPadding)

                            is Home.CreatePostDialog ->
                                innerPadding
                                    .dropBottom()
                                    .plusBottom(navigationBarsPadding)

                            is Home.CommunityPost ->
                                innerPadding
                                    .dropBottom()
                                    .plusBottom(navigationBarsPadding)

                            is Home.PictureViewerDialog -> PaddingValues(0.dp)

                            else -> innerPadding
                        }
                    },
                    modifier = Modifier.consumeWindowInsets(innerPadding),
                )
            }
            StatusBarBlurBox(hazeState, backgroundColor)
        }
    }
}

@Composable
private fun BoxScope.StatusBarBlurBox(
    hazeState: HazeState,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
) {
    val statusBarHeight = WindowInsets.statusBars
        .asPaddingValues()
        .calculateTopPadding()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(statusBarHeight * 0.8f)
            .hazeBlur(
                input = HazeInput.Sources(hazeState),
                style = HazeBlurStyle {
                    blurEnabled(true)
                    noiseFactor(0f)
                    fallbackColorEffect(HazeColorEffect.tint(backgroundColor))
                    progressive(
                        HazeProgressive.verticalGradient(
                            startIntensity = 0.7f,
                            endIntensity = 0f,
                        ),
                    )
                },
            )
            .align(TopCenter),
    )
}

@Composable
fun BottomNavigationBar(
    navController: NavHostController,
    navigationItems: List<HomeNavigationItem>,
    modifier: Modifier = Modifier,
) {
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = currentBackStackEntry?.destination
    val currentDestinationHierarchy = currentDestination?.hierarchy

    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier,
    ) {
        for (item in navigationItems) {
            val selected = currentDestinationHierarchy.isSelected(item)
            NavigationBarItem(
                selected = selected,
                onClick = {
                    navController.switchHomeTab(item.destination)
                },
                label = {
                    Text(
                        text = stringResource(item.titleResource),
                        fontWeight = if (selected) {
                            FontWeight.Bold
                        } else {
                            FontWeight.Normal
                        },
                    )
                },
                icon = {
                    IconWithBadge(item, selected)
                },
                modifier = Modifier,
            )
        }
    }
}

@Composable
private fun IconWithBadge(item: HomeNavigationItem, selected: Boolean) {
    BadgedBox(
        badge = {
            when (item.badge) {
                is None -> Unit
                is Dot -> Badge()
                is TextAccent -> TextDestinationBadge(selected, item.badge)
            }
        },
    ) {
        Icon(
            painter = if (selected) {
                painterResource(item.selectedIconResource)
            } else {
                painterResource(item.unselectedIconResource)
            },
            contentDescription = null,
        )
    }
}

@Composable
private fun TextDestinationBadge(
    selected: Boolean,
    badge: BadgeKind.TextAccent,
) {
    if (selected) {
        Badge(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Text(badge.text)
        }
    } else {
        Badge(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Text(badge.text)
        }
    }
}

private fun Sequence<NavDestination>?.isSelected(
    item: HomeNavigationItem,
): Boolean = this?.any { destination ->
    destination.hasRoute(item.destination::class)
} ?: false
