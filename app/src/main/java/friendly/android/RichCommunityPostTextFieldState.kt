package friendly.android

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.delete
import androidx.compose.foundation.text.input.forEachChangeReversed
import androidx.compose.foundation.text.input.insert
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.TextRange
import friendly.android.RichEntityContent.Image
import friendly.android.RichEntityContent.Mention
import friendly.sdk.FileDescriptor
import friendly.sdk.Nickname
import friendly.sdk.UserDescriptor
import kotlin.code

private const val ImageSlotLines = 12
private const val ImageSlotMarker = "\n"
private const val NonBreakingSpace = "\u00A0"
private const val ZeroWidthSpace = "\u200B"
private const val MaxMentionNicknameLength = 16

sealed interface RichEntityContent {
    data class Mention(val label: String, val userDescriptor: UserDescriptor) :
        RichEntityContent

    data class Image(val model: Any, val fileDescriptor: FileDescriptor) :
        RichEntityContent
}

@Stable
class RichCommunityPostTextFieldState {
    val textState by mutableStateOf(TextFieldState())

    private val entitiesRegistry = mutableMapOf<Int, RichEntityContent>()

    val inputTransformation = InputTransformation {
        changes.forEachChangeReversed { range, _ ->
            for (index in range.min until range.max) {
                if (asCharSequence()[index].code in 0xE000..0xEFFF) {
                    replace(start = index, end = index + 1, ZeroWidthSpace)
                }
            }
        }
    }

    val outputTransformation = OutputTransformation {
        entitiesRegistry.forEach { [entityId, entityContent] ->
            val char = (0xE000 + entityId).toChar()
            val entityCharIndex = asCharSequence().indexOf(char)
            if (entityCharIndex == -1) return@forEach
            replace(
                start = entityCharIndex,
                end = entityCharIndex + 1,
                text = when (entityContent) {
                    is Image -> {
                        entityText(entityContent)
                    }

                    else -> entityText(entityContent)
                },
            )
        }
    }

    sealed interface EntityProjection {
        val range: TextRange

        data class Mention(override val range: TextRange) : EntityProjection

        data class Image(override val range: TextRange, val model: Any) :
            EntityProjection
    }

    private fun entityChar(id: Int): Char = (0xE000 + id).toChar()

    fun projections(): List<EntityProjection> = entitiesRegistry
        .mapNotNull { [entityId, entityContent] ->
            val index = textState.text.indexOf(entityChar(entityId))
            if (index >= 0) index to entityContent else null
        }
        .sortedBy { [index, _] -> index }
        .fold(
            initial = Pair(0, emptyList<EntityProjection>()),
        ) { [delta, accumulatedProjections], [index, entityContent] ->
            val start = index + delta
            val entityContentLength = entityText(entityContent).length
            val end = start + entityContentLength
            val range = TextRange(start, end)
            val projection = when (entityContent) {
                is Image -> EntityProjection.Image(
                    range = range,
                    model = entityContent.model,
                )

                is Mention -> EntityProjection.Mention(range)
            }
            Pair(
                delta + entityContentLength - 1,
                accumulatedProjections + projection,
            )
        }.second

    fun displayedEntities(): Map<Int, RichEntityContent> =
        entitiesRegistry.filter {
            textState.string.contains(entityChar(it.key))
        }

    fun insertMentionToSelection(
        nickname: Nickname,
        userDescriptor: UserDescriptor,
    ) {
        if (!textState.selection.collapsed) return
        val label = mentionLabelFromNickname(nickname)
        val entityContent = Mention(
            label = label,
            userDescriptor = userDescriptor,
        )
        deleteWhatPreceedsSelectionForMention()
        insertEntity(
            index = textState.selection.start,
            content = entityContent,
        )
    }

    private fun deleteWhatPreceedsSelectionForMention() {
        require(textState.selection.collapsed) {
            "Selection must be collapsed"
        }
        val latestAtSignIndex = textState.string.indexOfLast { it == '@' }
        check(latestAtSignIndex != -1) {
            "Text must contain at least one '@' sign"
        }
        val selectionIndex = textState.selection.start
        textState.edit { delete(latestAtSignIndex, selectionIndex) }
    }

    fun appendMentionToEnd(nickname: Nickname, userDescriptor: UserDescriptor) {
        val label = mentionLabelFromNickname(nickname)
        val entityContent = Mention(
            label = label,
            userDescriptor = userDescriptor,
        )
        insertEntity(
            index = textState.string.length,
            content = entityContent,
        )
    }

    fun insertImageToSelection(model: Any, fileDescriptor: FileDescriptor) {
        if (!textState.selection.collapsed) return
        insertEntity(
            index = textState.selection.start,
            content = Image(model, fileDescriptor),
        )
    }

    fun appendImageToEnd(model: Any, fileDescriptor: FileDescriptor) {
        insertEntity(
            index = textState.string.length,
            content = Image(model, fileDescriptor),
        )
    }

    private fun insertEntity(index: Int, content: RichEntityContent) {
        val entityId = (entitiesRegistry.keys.maxOrNull() ?: 0) + 1
        entitiesRegistry[entityId] = content
        val entityChar = (0xE000 + entityId).toChar()
        textState.edit { insert(index, entityChar.toString()) }
    }
}

private fun mentionLabelFromNickname(nickname: Nickname): String {
    val nicknameString = nickname.string.replaceSpacesWithNbsp()
    val nicknameLength = nicknameString.length
    val label = when {
        nicknameLength <= MaxMentionNicknameLength -> buildString {
            append(NonBreakingSpace)
            append('@')
            append(nicknameString)
            append(NonBreakingSpace)
        }

        else -> buildString {
            append(NonBreakingSpace)
            append('@')
            append(nicknameString.take(MaxMentionNicknameLength))
            append('…')
            append(NonBreakingSpace)
        }
    }
    return label
}

private fun entityText(entityContent: RichEntityContent): String =
    when (entityContent) {
        is Image -> ImageSlotMarker.repeat(ImageSlotLines)
        is Mention -> entityContent.label
    }
