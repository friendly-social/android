package friendly.android

import android.Manifest.permission.POST_NOTIFICATIONS
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

data class WelcomeScreenOtaState(val isLoadingOta: Boolean, val ota: OtaState?)

@Composable
fun WelcomeScreen(
    onSignIn: () -> Unit,
    onSignUp: () -> Unit,
    onOta: () -> Unit,
    contentPadding: PaddingValues,
    vm: WelcomeScreenViewModel,
    modifier: Modifier = Modifier,
) {
    val otaState by vm.otaState.collectAsState()
    RequestNotificationsPermission()
    Box(
        modifier = modifier
            .padding(contentPadding)
            .fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(32.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.welcome_to_friendly),
                    style = MaterialTheme.typography.headlineMedium,
                )
            }

            Spacer(Modifier.height(32.dp))

            Text(
                text = stringResource(R.string.welcome_screen_title),
            )

            Spacer(Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.welcome_screen_text),
                style = MaterialTheme.typography.bodySmall,
            )

            Spacer(Modifier.height(16.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth(),
            ) {
                TextButton(onClick = onSignIn) {
                    Text(text = stringResource(R.string.sign_in))
                }

                Spacer(Modifier.width(16.dp))

                Button(onClick = onSignUp) {
                    Text(text = stringResource(R.string.sign_up))
                }
            }
        }
        Ota(
            otaState = otaState,
            onOta = onOta,
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun Ota(
    otaState: WelcomeScreenOtaState,
    onOta: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        transitionSpec = {
            fadeIn(tween(300, delayMillis = 300)) togetherWith fadeOut(
                tween(300),
            )
        },
        targetState = otaState.ota,
        modifier = modifier,
    ) { targetState ->
        if (targetState != null) {
            OtaCard(
                otaState = targetState,
                onClick = onOta,
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun RequestNotificationsPermission() {
    val launcher = rememberLauncherForActivityResult(RequestPermission()) {}
    LaunchedEffect(Unit) {
        launcher.launch(POST_NOTIFICATIONS)
    }
}
