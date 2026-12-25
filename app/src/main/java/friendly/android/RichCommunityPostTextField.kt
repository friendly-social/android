package friendly.android

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import friendly.sdk.FileDescriptor
import friendly.sdk.Nickname
import friendly.sdk.UserAccessHash
import friendly.sdk.UserDescriptor
import friendly.sdk.UserId
import kotlinx.coroutines.delay
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds












//private const val IMAGE_SLOT_LINES = 12
//private const val IMAGE_SLOT_MARKER = "\u200B" // zero-width space
//
//sealed interface RichEntityKind {
//    data class Mention(val userDescriptor: UserDescriptor) : RichEntityKind
//
//    data class Image(
////        val fileDescriptor: FileDescriptor,
//        val model: Any,
//    ) : RichEntityKind
//}

//data class Entity(
//    val range: TextRange,
//    val kind: RichEntityKind,
//)

//private fun Entity.isHitBy(
//    originalRange: TextRange,
////): Boolean {
////    val entityRange = this.range
////    return originalRange.start < entityRange.end
////        && originalRange.end > entityRange.start
//}

//private fun List<Entity>.hitBy(change: TextRange): List<Entity> {
//    return filter { entity -> entity.isHitBy(change) }
//}

//private fun List<Entity>.expandToHit(change: TextRange): TextRange {
//    val hit = filter { it.isHitBy(change) }
//    if (hit.isEmpty()) return change
//    return TextRange(
//        min(change.start, hit.minOf { it.range.start }),
//        min(change.start, hit.maxOf { it.range.end }),
//    )
//}

//private fun List<Entity>.snap(position: Int, forward: Boolean): Int {
//    val containing = filter {
//        position > it.range.start && position < it.range.end
//    }
//    if (containing.isEmpty()) return position
//    return if (forward) {
//        containing.maxOf { it.range.end }
//    } else {
//        containing.minOf { it.range.start }
//    }
//}

//private fun List<Entity>.shiftBy(
//    changes: TextFieldBuffer.ChangeList,
//) = map { entity ->
//    var delta = 0
//    for (index in 0 until changes.changeCount) {
//        val originalRange = changes.getOriginalRange(index)
//        if (originalRange.end <= entity.range.start) {
//            delta += changes.getRange(index).length - originalRange.length
//        }
//    }
//    entity.copy(
//        range = TextRange(
//            start = entity.range.start + delta,
//            end = entity.range.end + delta,
//        ),
//    )
//}

//@Stable
//class RichCommunityPostTextFieldState(
//    val text: TextFieldState = TextFieldState(),
//) {
//    var entities by mutableStateOf(emptyList<Entity>())
//        private set
//
//    val inputTransformation = InputTransformation {
//        if (changes.changeCount == 0) {
//            selection = calculateNewSelection(
//                entities = entities,
//                originalRange = originalSelection,
//                current = selection,
//            )
//            return@InputTransformation
//        }
//
//
//        val changeIndices = 0 until changes.changeCount
//        val originals = changeIndices.map { index ->
//            changes.getOriginalRange(index)
//        }
//        val span = TextRange(
//            originals.minOf { it.start },
//            originals.maxOf { it.end },
//        )
//        val expanded = entities.expandToHit(span)
//        val hit = entities.filter { it.isHitBy(expanded) }
//
//        if (hit.isEmpty()) {
//            entities = entities.shiftBy(changes)
//            selection = calculateNewSelection(
//                entities = entities,
//                originalRange = originalSelection,
//                current = selection,
//            )
//            return@InputTransformation
//        }
//
//        val replacement = if (changes.changeCount == 1) {
//            val range = changes.getRange(0)
//            asCharSequence().subSequence(range.start, range.end).toString()
//        } else {
//            ""
//        }
//
//        revertAllChanges()
//        replace(expanded.start, expanded.end, replacement)
//
//        entities = entities.filterNot { it in hit }.shiftBy(changes)
//        selection = TextRange(expanded.start + replacement.length)
//    }
//
//    fun insertMention(
//        descriptor: UserDescriptor,
//        nickname: Nickname,
//    ) {
//        val allowedLength = 16
//        val filler = "\u00A0"
//        val label = when {
//            nickname.string.length <= allowedLength -> "$filler@${nickname.string}$filler"
//            else -> "$filler@${nickname.string.take(allowedLength)}…$filler"
//        }
//        text.edit {
//            val start = selection.min
//            insert(start, label)
//            val newRange = TextRange(
//                start = start,
//                end = start + label.length,
//            )
//            val kind = RichEntityKind.Mention(descriptor)
//            entities = entities.shiftBy(changes) + Entity(newRange, kind)
//        }
//    }
//
//
//    fun insertImage(
////        descriptor: FileDescriptor,
//        model: Any,
//    ) {
////        val id = nextImageId++
//
//        text.edit {
//            val replaced = TextRange(selection.min, selection.max)
//            val start = replaced.start
//            val currentText = asCharSequence()
//
//            // Start the image on its own line when the cursor follows text.
//            val prefix =
//                if (start > 0 && currentText[start - 1] != '\n') "\n" else ""
//
//            val placeholder =
//                IMAGE_SLOT_MARKER + "\n".repeat(IMAGE_SLOT_LINES)
//            val insertedText = prefix + placeholder
//
//            replace(replaced.start, replaced.end, insertedText)
//
//            val imageEntity = Entity(
//                range = TextRange(
//                    start = start + prefix.length,
//                    end = start + insertedText.length,
//                ),
//                kind = RichEntityKind.Image(
////                    id = id,
////                    fileDescriptor = descriptor,
//                    model = model,
////                    model = model,
//                ),
//            )
//
//            entities = entities
//                .filterNot { it.isHitBy(replaced) }
//                .shiftBy(changes) + imageEntity
//
//            selection = TextRange(start + insertedText.length)
//        }
//    }
//}

//private fun calculateNewSelection(
//    entities: List<Entity>,
//    originalRange: TextRange,
//    current: TextRange,
//): TextRange {
//    if (current.collapsed) {
//        val position = current.start
//
//        val backward = entities.snap(position, false)
//        val forward = entities.snap(position, true)
//
//        if (backward == position) return current
//
//        val step = position - originalRange.end
//
//        val doForward = when (step) {
//            1 -> true
//            -1 -> false
//            else -> forward - position <= position - backward
//        }
//        return TextRange(if (doForward) forward else backward)
//    }
//    val low = entities.snap(current.min, forward = false)
//    val high = entities.snap(current.max, forward = true)
//    return if (current.start <= current.end) {
//        TextRange(low, high)
//    } else {
//        TextRange(high, low)
//    }
//}

//@Composable
//fun RichCommunityPostTextField(
//    state: RichCommunityPostTextFieldState,
//    modifier: Modifier = Modifier,
//) {
//    val textState = state.text
//    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
//    val mentionBackgroundColor = MaterialTheme.colorScheme.errorContainer
//    val mentionBorderColor = MaterialTheme.colorScheme.error
//
//    LaunchedEffect(Unit) {
//        state.text.edit { insert(0, "hi world, ") }
//        repeat(5) {
//            delay(100.milliseconds)
//            val userDescriptor = UserDescriptor(
//                id = UserId(1337L),
//                accessHash = UserAccessHash.orThrow("A".repeat(256)),
//            )
//            val nickname = Nickname.orThrow("yourname")
//            state.insertMention(userDescriptor, nickname)
//            state.text.edit { insert(state.text.text.length, ", ") }
//        }
//
//        state.text.edit { insert(state.text.text.length, "so guys") }
//        state.text.edit { insert(state.text.text.length, "bunny…") }
//        state.text.edit { insert(state.text.text.length, "stay tuned") }
//        state.text.edit { insert(state.text.text.length, "") }
//        state.insertImage(
////            descriptor = FileDescriptor(),
//            model = "https://avatars.githubusercontent.com/u/206518167",
//        )
//        state.text.edit { insert(state.text.text.length, "") }
//        state.text.edit { insert(state.text.text.length, "stay tuned") }
//        state.insertImage(
////            descriptor = FileDescriptor(),
//            model = "https://avatars.githubusercontent.com/u/69032700",
//        )
//        state.text.edit { insert(state.text.text.length, "") }
//        state.text.edit { insert(state.text.text.length, "and that was me lol") }
//    }
//
//    val scrollState = rememberScrollState()
//
//    BasicTextField(
//        state = textState,
//        scrollState = scrollState,
//        textStyle = MaterialTheme.typography.bodyLarge.copy(
//            color = MaterialTheme.colorScheme.onBackground,
//            fontSize = 18.sp,
//        ),
//        cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
//        inputTransformation = state.inputTransformation,
//        onTextLayout = { getResult -> layout = getResult() },
//        decorator = { innerTextField ->
//            if (state.text.text.isEmpty()) {
//                Text(
//                    text = stringResource(
//                        R.string.create_post_text_field_placeholder,
//                    ),
//                    fontSize = 18.sp,
//                    style = MaterialTheme.typography.bodyLarge,
//                    color = MaterialTheme.colorScheme.onSurfaceVariant,
//                )
//            }
//
//            Box(
//                modifier = Modifier
//                    .clipToBounds()
//                    .drawBehind {
//                        val textLayout = layout ?: return@drawBehind
//
//                        clipRect {
//                            translate(top = -scrollState.value.toFloat()) {
//                                for (entity in state.entities) {
//                                    if (entity.range.end > textState.text.length) continue
//
//                                    when (entity.kind) {
//                                        is RichEntityKind.Image -> Unit // composable overlay below
//
//                                        is RichEntityKind.Mention -> drawMention(
//                                            layout = textLayout,
//                                            range = entity.range,
//                                            backgroundColor = mentionBackgroundColor,
//                                            borderColor = mentionBorderColor,
//                                        )
//                                    }
//                                }
//                            }
//                        }
//                    },
//            ) {
//                innerTextField()
//
//                val textLayout = layout
//                val density = LocalDensity.current
//
//                if (textLayout != null) {
//                    for (entity in state.entities) {
//                        val image = entity.kind as? RichEntityKind.Image ?: continue
//                        if (entity.range.end > textState.text.length) continue
//
//                        // The entity starts at the zero-width marker line and spans
//                        // the newlines that reserve the image's height.
//                        val firstLine = textLayout.getLineForOffset(entity.range.start)
//                        val lastLine = textLayout.getLineForOffset(entity.range.end - 1)
//                        val topPx = textLayout.getLineTop(firstLine)
//                        val bottomPx = textLayout.getLineBottom(lastLine)
//                        val imageHeight = with(density) {
//                            (bottomPx - topPx).toDp()
//                        }
//
//                        ImageAttachmentOverlay(
//                            model = image.model,
//                            selected = false,
//                            onSelect = { /*state.selectImage(image.id) */ },
//                            onDelete = { /*state.deleteImage(entity) */},
//                            modifier = Modifier
//                                .offset {
//                                    IntOffset(
//                                        x = 0,
//                                        y = (topPx - scrollState.value).roundToInt(),
//                                    )
//                                }
//                                .fillMaxWidth()
//                                .height(imageHeight),
//                        )
//                    }
//                }
//            }
//
////            Box(
////                modifier = Modifier.drawBehind(
////                    onDraw = {
////                        val layout = layout ?: return@drawBehind
////
////                        clipRect {
////                            translate(top = -scrollState.value.toFloat()) {
////                                for (entity in state.entities) {
////                                    if (entity.range.end > textState.text.length) {
////                                        continue
////                                    }
////
////                                    when (entity.kind) {
////                                        is Image -> TODO()
////
////                                        is Mention -> drawMention(
////                                            layout = layout,
////                                            range = entity.range,
////                                            backgroundColor = mentionBackgroundColor,
////                                            borderColor = mentionBorderColor,
////                                        )
////                                    }
////                                }
////                            }
////                        }
////                    },
////                ),
////            ) {
////                innerTextField()
////            }
//        },
//        modifier = modifier,
//    )
//}
//
//private fun DrawScope.drawMention(
//    layout: TextLayoutResult,
//    range: TextRange,
//    backgroundColor: Color,
//    borderColor: Color,
//) {
//    if (range.collapsed) return
//
//    val firstLine = layout.getLineForOffset(range.start)
//    val lastLine = layout.getLineForOffset(range.end - 1)
//
//    for (line in firstLine..lastLine) {
//        val start = maxOf(range.start, layout.getLineStart(line))
//        val end = minOf(range.end, layout.getLineEnd(line))
//        if (start >= end) continue
//        val bounds = Rect(
//            left = layout.getBoundingBox(start).left,
//            top = layout.getLineTop(line),
//            right = layout.getBoundingBox(end - 1).right,
//            bottom = layout.getLineBottom(line),
//        ).inflate(0.dp.toPx())
//        val corner = CornerRadius(8.dp.toPx())
//        drawRoundRect(
//            color = backgroundColor,
//            topLeft = bounds.topLeft,
//            size = bounds.size,
//            cornerRadius = corner,
//        )
//        drawRoundRect(
//            color = borderColor,
//            topLeft = bounds.topLeft,
//            size = bounds.size,
//            cornerRadius = corner,
//            style = Stroke(1.dp.toPx()),
//        )
//    }
//}
//
//@Composable
//private fun ImageAttachmentOverlay(
//    model: Any,
//    selected: Boolean,
//    onSelect: () -> Unit,
//    onDelete: () -> Unit,
//    modifier: Modifier = Modifier,
//) {
//    val shape = RoundedCornerShape(12.dp)
//
//    Box(
//        modifier
//            .clip(shape)
//            .border(
//                width = if (selected) 2.dp else 0.dp,
//                color = MaterialTheme.colorScheme.primary,
//                shape = shape,
//            )
//            .clickable(onClick = onSelect),
//    ) {
//        AsyncImage(
//            model = model,
//            contentDescription = "Attached image",
//            contentScale = ContentScale.Crop,
//            modifier = Modifier.fillMaxSize(),
//        )
//
//        if (selected) {
//            Text(
//                text = "Remove",
//                modifier = Modifier
//                    .align(Alignment.TopEnd)
//                    .clickable(onClick = onDelete)
//                    .padding(8.dp),
//                color = MaterialTheme.colorScheme.onSurface,
//            )
//        }
//    }
//}
