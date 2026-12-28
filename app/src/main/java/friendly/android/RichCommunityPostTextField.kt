package friendly.android

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.insert
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import friendly.sdk.FileAccessHash
import friendly.sdk.FileDescriptor
import friendly.sdk.FileId
import friendly.sdk.Nickname
import friendly.sdk.UserAccessHash
import friendly.sdk.UserDescriptor
import friendly.sdk.UserId
import kotlin.math.roundToInt

@Composable
fun RichCommunityPostTextField(
    state: RichCommunityPostTextFieldState,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) {
        val userDescriptor = UserDescriptor(
            id = UserId(1337L),
            accessHash = UserAccessHash.orThrow("A".repeat(256)),
        )
        state.appendMentionToEnd(
            nickname = Nickname.orThrow("demndevel"),
            userDescriptor = userDescriptor,
        )
        state.textState.edit { insert(length, "\n\nhi\n") }
        state.appendImageToEnd(
            fileDescriptor = FileDescriptor(
                FileId(123L),
                FileAccessHash.orThrow(
                    "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                ),
            ),
            model = "https://avatars.githubusercontent.com/u/206518167",
        )
    }

    val scrollState = rememberScrollState()

    var textLayout by remember {
        mutableStateOf<() -> TextLayoutResult?>({ null })
    }

    BasicTextField(
        state = state.textState,
        inputTransformation = state.inputTransformation,
        outputTransformation = state.outputTransformation,
        onTextLayout = { getResult -> textLayout = getResult },
        scrollState = scrollState,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 18.sp,
        ),
        decorator = { innerTextField ->
            TextFieldDecorator(
                state = state,
                scrollState = scrollState,
                textLayout = textLayout,
                innerField = innerTextField,
            )
        },
        modifier = modifier,
    )
}

@Composable
private fun TextFieldDecorator(
    state: RichCommunityPostTextFieldState,
    scrollState: ScrollState,
    textLayout: () -> TextLayoutResult?,
    innerField: @Composable () -> Unit,
) {
    val textState = state.textState
    val mentionBackgroundColor = MaterialTheme.colorScheme.errorContainer
    val mentionBorderColor = MaterialTheme.colorScheme.error

    val projections = remember(textState.text) { state.projections() }

    Box(
        modifier = Modifier
            .drawBehind(
                onDraw = {
                    val layout = textLayout() ?: return@drawBehind

                    clipRect {
                        translate(top = -scrollState.value.toFloat()) {
                            for (projection in projections) {
                                if (projection.range.end >
                                    layout.layoutInput.text.length
                                ) {
                                    continue
                                }

                                when (projection) {
                                    is Mention -> drawMention(
                                        layout = layout,
                                        range = projection.range,
                                        backgroundColor =
                                        mentionBackgroundColor,
                                        borderColor = mentionBorderColor,
                                    )

                                    is Image -> Unit
                                }
                            }
                        }
                    }
                },
            )
            .clipToBounds(),
    ) {
        if (state.textState.text.isEmpty()) {
            Text(
                text = stringResource(
                    R.string.create_post_text_field_placeholder,
                ),
                fontSize = 18.sp,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        innerField()

        for (projection in projections) {
            if (projection !is Image) continue
            ImageAttachmentOverlay(
                model = projection.model,
                range = projection.range,
                textLayout = textLayout,
                scrollState = scrollState,
                onClick = { /* … */ },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun DrawScope.drawMention(
    layout: TextLayoutResult,
    range: TextRange,
    backgroundColor: Color,
    borderColor: Color,
) {
    if (range.collapsed) return

    val firstLine = layout.getLineForOffset(range.start)
    val lastLine = layout.getLineForOffset(range.end - 1)

    for (line in firstLine..lastLine) {
        val start = maxOf(range.start, layout.getLineStart(line))
        val end = minOf(range.end, layout.getLineEnd(line))

        if (start >= end) continue

        val bounds = Rect(
            left = layout.getBoundingBox(start).left,
            top = layout.getLineTop(line),
            bottom = layout.getLineBottom(line),
            right = layout.getBoundingBox(end - 1).right,
        ).inflate((0.5).dp.toPx())
        val corner = CornerRadius(8.dp.toPx())
        drawRoundRect(
            color = backgroundColor,
            topLeft = bounds.topLeft,
            size = bounds.size,
            cornerRadius = corner,
        )
        drawRoundRect(
            color = borderColor,
            topLeft = bounds.topLeft,
            size = bounds.size,
            cornerRadius = corner,
            style = Stroke(1.dp.toPx()),
        )
    }
}

@Composable
private fun ImageAttachmentOverlay(
    model: Any,
    range: TextRange,
    textLayout: () -> TextLayoutResult?,
    scrollState: ScrollState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(4.dp)

    Box(
        modifier
            .attachmentLayout(range, textLayout, scrollState)
            .clip(shape)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary,
                shape = shape,
            )
            .clickable(onClick = onClick),
    ) {
        // TODO: use proper cropping mechanism, with blurring out the box frameworks
        AsyncImage(
            model = model,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private fun Modifier.attachmentLayout(
    range: TextRange,
    textLayout: () -> TextLayoutResult?,
    scrollState: ScrollState,
): Modifier = layout { measurable, constraints ->
    val width = constraints.maxWidth
    val height = constraints.maxHeight

    val bounds = textLayout()?.attachmentBounds(range)
        ?: return@layout layout(width, height) {}

    val placeable = measurable.measure(
        Constraints.fixed(width, bounds.height),
    )

    layout(width, height) {
        placeable.place(
            x = 0,
            y = bounds.top - scrollState.value,
        )
    }
}

private data class AttachmentBounds(val top: Int, val height: Int)

private fun TextLayoutResult.attachmentBounds(
    range: TextRange,
): AttachmentBounds? {
    if (range.start < 0 ||
        range.start >= range.end ||
        range.end > layoutInput.text.length
    ) {
        return null
    }

    val firstLine = getLineForOffset(range.start) + 1
    val lastLine = getLineForOffset(range.end - 1)

    if (firstLine > lastLine) return null

    val top = getLineTop(firstLine).roundToInt()
    val bottom = getLineBottom(lastLine).roundToInt()

    return AttachmentBounds(
        top = top,
        height = bottom - top,
    )
}
