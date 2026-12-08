package friendly.android

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.insert
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import friendly.sdk.FileDescriptor
import friendly.sdk.Nickname
import friendly.sdk.UserAccessHash
import friendly.sdk.UserDescriptor
import friendly.sdk.UserId
import kotlinx.coroutines.delay
import kotlin.math.min
import kotlin.time.Duration.Companion.milliseconds

sealed interface RichEntityKind {
    data class Mention(val userDescriptor: UserDescriptor) : RichEntityKind
    data class Image(val fileDescriptor: FileDescriptor) : RichEntityKind
}

data class Entity(
    val range: TextRange,
    val kind: RichEntityKind,
)

private fun Entity.isHitBy(
    originalRange: TextRange,
): Boolean {
    val entityRange = this.range
    return originalRange.start < entityRange.end
        && originalRange.end > entityRange.start
}

private fun List<Entity>.hitBy(change: TextRange): List<Entity> {
    return filter { entity -> entity.isHitBy(change) }
}

private fun List<Entity>.expandToHit(change: TextRange): TextRange {
    val hit = filter { it.isHitBy(change) }
    if (hit.isEmpty()) return change
    return TextRange(
        min(change.start, hit.minOf { it.range.start }),
        min(change.start, hit.maxOf { it.range.end }),
    )
}

private fun List<Entity>.snap(position: Int, forward: Boolean): Int {
    val containing = filter {
        position > it.range.start && position < it.range.end
    }
    if (containing.isEmpty()) return position
    return if (forward) {
        containing.maxOf { it.range.end }
    } else {
        containing.minOf { it.range.start }
    }
}

private fun List<Entity>.shiftBy(
    changes: TextFieldBuffer.ChangeList,
) = map { entity ->
    var delta = 0
    for (index in 0 until changes.changeCount) {
        val originalRange = changes.getOriginalRange(index)
        if (originalRange.end <= entity.range.start) {
            delta += changes.getRange(index).length - originalRange.length
        }
    }
    entity.copy(
        range = TextRange(
            start = entity.range.start + delta,
            end = entity.range.end + delta,
        ),
    )
}

@Stable
class RichCommunityPostTextFieldState(
    val text: TextFieldState = TextFieldState(),
) {
    var entities by mutableStateOf(emptyList<Entity>())
        private set

    val inputTransformation = InputTransformation {
        if (changes.changeCount == 0) {
            selection = calculateNewSelection(
                entities = entities,
                originalRange = originalSelection,
                current = selection,
            )
            return@InputTransformation
        }


        val changeIndices = 0 until changes.changeCount
        val originals = changeIndices.map { index ->
            changes.getOriginalRange(index)
        }
        val span = TextRange(
            originals.minOf { it.start },
            originals.maxOf { it.end },
        )
        val expanded = entities.expandToHit(span)
        val hit = entities.filter { it.isHitBy(expanded) }

        if (hit.isEmpty()) {
            entities = entities.shiftBy(changes)
            selection = calculateNewSelection(
                entities = entities,
                originalRange = originalSelection,
                current = selection,
            )
            return@InputTransformation
        }

        val replacement = if (changes.changeCount == 1) {
            val range = changes.getRange(0)
            asCharSequence().subSequence(range.start, range.end).toString()
        } else {
            ""
        }

        revertAllChanges()
        replace(expanded.start, expanded.end, replacement)

        entities = entities.filterNot { it in hit }.shiftBy(changes)
        selection = TextRange(expanded.start + replacement.length)
    }

    fun insertMention(
        descriptor: UserDescriptor,
        nickname: Nickname,
    ) {
        val allowedLength = 16
        val filler = "\u00A0"
        val label = when {
            nickname.string.length <= allowedLength -> "$filler@${nickname.string}$filler"
            else -> "$filler@${nickname.string.take(allowedLength)}…$filler"
        }
        text.edit {
            val start = selection.min
            insert(start, label)
            val newRange = TextRange(
                start = start,
                end = start + label.length,
            )
            val kind = RichEntityKind.Mention(descriptor)
            entities = entities.shiftBy(changes) + Entity(newRange, kind)
        }
    }

    fun insertImage(
        descriptor: FileDescriptor,
    ) {
        text.edit { }
    }
}

private fun calculateNewSelection(
    entities: List<Entity>,
    originalRange: TextRange,
    current: TextRange,
): TextRange {
    if (current.collapsed) {
        val position = current.start

        val backward = entities.snap(position, false)
        val forward = entities.snap(position, true)

        if (backward == position) return current

        val step = position - originalRange.end

        val doForward = when (step) {
            1 -> true
            -1 -> false
            else -> forward - position <= position - backward
        }
        return TextRange(if (doForward) forward else backward)
    }
    val low = entities.snap(current.min, forward = false)
    val high = entities.snap(current.max, forward = true)
    return if (current.start <= current.end) {
        TextRange(low, high)
    } else {
        TextRange(high, low)
    }
}

@Composable
fun RichCommunityPostTextField(
    state: RichCommunityPostTextFieldState,
    modifier: Modifier = Modifier,
) {
    val textState = state.text
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val mentionBackgroundColor = MaterialTheme.colorScheme.errorContainer
    val mentionBorderColor = MaterialTheme.colorScheme.error

    LaunchedEffect(Unit) {
        state.text.edit { insert(0, "hi world, ") }
        repeat(5) {
            delay(100.milliseconds)
            val userDescriptor = UserDescriptor(
                id = UserId(1337L),
                accessHash = UserAccessHash.orThrow("A".repeat(256)),
            )
            val nickname = Nickname.orThrow("difhel")
            state.insertMention(userDescriptor, nickname)
            state.text.edit { insert(state.text.text.length, ", ") }
        }
    }

    val scrollState = rememberScrollState()

    BasicTextField(
        state = textState,
        scrollState = scrollState,
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 18.sp,
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
        inputTransformation = state.inputTransformation,
        onTextLayout = { getResult -> layout = getResult() },
        decorator = { innerTextField ->
            if (state.text.text.isEmpty()) {
                Text(
                    text = stringResource(
                        R.string.create_post_text_field_placeholder,
                    ),
                    fontSize = 18.sp,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Box(
                modifier = Modifier.drawBehind(
                    onDraw = {
                        val layout = layout ?: return@drawBehind

                        clipRect {
                            translate(top = -scrollState.value.toFloat()) {
                                for (entity in state.entities) {
                                    if (entity.range.end > textState.text.length) {
                                        continue
                                    }

                                    when (entity.kind) {
                                        is Image -> TODO()

                                        is Mention -> drawMention(
                                            layout = layout,
                                            range = entity.range,
                                            backgroundColor = mentionBackgroundColor,
                                            borderColor = mentionBorderColor,
                                        )
                                    }
                                }
                            }
                        }
                    },
                ),
            ) {
                innerTextField()
            }
        },
        modifier = modifier,
    )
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
            right = layout.getBoundingBox(end - 1).right,
            bottom = layout.getLineBottom(line),
        ).inflate(0.dp.toPx())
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
