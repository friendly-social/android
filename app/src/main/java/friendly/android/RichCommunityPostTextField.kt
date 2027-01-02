package friendly.android

import android.net.Uri
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun RichCommunityPostTextField(
    state: RichCommunityPostTextFieldState,
    onImageClick: (Uri) -> Unit,
    modifier: Modifier = Modifier,
) {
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
                onImageClick = onImageClick,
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
    onImageClick: (Uri) -> Unit,
) {
    val textState = state.textState
    val mentionColor = MaterialTheme.colorScheme.primaryContainer
    val projections = remember(textState.text) { state.projections() }
    val mentionPillPadding = 4.dp
    Box(
        modifier = Modifier
            .padding(mentionPillPadding)
            .drawBehind(
                onDraw = {
                    val layout = textLayout() ?: return@drawBehind
                    val mentionPillPaddingPx = mentionPillPadding.toPx()
                    clipRect(
                        top = -mentionPillPaddingPx,
                        left = -mentionPillPaddingPx,
                        right = size.width + mentionPillPaddingPx,
                        bottom = size.height + mentionPillPaddingPx,
                    ) {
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
                                        backgroundColor = mentionColor,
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
                onClick = onImageClick,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun DrawScope.drawMention(
    layout: TextLayoutResult,
    range: TextRange,
    backgroundColor: Color,
) {
    if (range.collapsed) return

    val firstLine = layout.getLineForOffset(range.start)
    val lastLine = layout.getLineForOffset(range.end - 1)

    for (line in firstLine..lastLine) {
        val start = maxOf(range.start, layout.getLineStart(line))
        val end = minOf(range.end, layout.getLineEnd(line))

        if (start >= end) continue

        val horizontalMargin = 1.dp.toPx()
        val bounds = Rect(
            left = layout.getBoundingBox(start).left + horizontalMargin,
            right = layout.getBoundingBox(end - 1).right - horizontalMargin,
            top = layout.getLineTop(line),
            bottom = layout.getLineBottom(line),
        ).inflate((0.5).dp.toPx())
        val corner = CornerRadius(8.dp.toPx())
        drawRoundRect(
            color = backgroundColor,
            topLeft = bounds.topLeft,
            size = bounds.size,
            cornerRadius = corner,
        )
    }
}

@Composable
private fun ImageAttachmentOverlay(
    model: Any,
    range: TextRange,
    textLayout: () -> TextLayoutResult?,
    scrollState: ScrollState,
    onClick: (Uri) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(4.dp)

    Box(
        modifier
            .attachmentLayout(range, textLayout, scrollState)
            .clip(shape)
            .clickable(
                onClick = { if (model is Uri) onClick(model) },
            ),
    ) {
        SquareAsyncImage(
            model = model,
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
