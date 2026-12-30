package friendly.android

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale.Companion.Crop
import androidx.compose.ui.layout.ContentScale.Companion.Fit
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

@Composable
fun SquareAsyncImage(model: Any, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clipToBounds(),
    ) {
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = Crop,
            modifier = Modifier
                .matchParentSize()
                .blur(24.dp),
        )
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = Fit,
            modifier = Modifier
                .matchParentSize(),
        )
    }
}
