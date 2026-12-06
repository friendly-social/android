package friendly.android

import android.content.ClipData
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

fun Modifier.holdToCopy(
    label: String = "",
    string: String,
    clipboardManager: Clipboard,
    scope: CoroutineScope,
): Modifier = this then Modifier
    .pointerInput(Unit) {
        detectTapGestures(
            onLongPress = {
                scope.launch {
                    val entry = ClipEntry(ClipData.newPlainText(label, string))
                    clipboardManager.setClipEntry(entry)
                }
            },
        )
    }
