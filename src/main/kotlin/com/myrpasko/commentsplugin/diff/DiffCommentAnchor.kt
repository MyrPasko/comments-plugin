package com.myrpasko.commentsplugin.diff

import com.intellij.openapi.editor.ex.EditorEx
import com.myrpasko.commentsplugin.model.ReviewCommentLineStatus

data class DiffCommentAnchor(
    val id: String,
    val editor: EditorEx,
    val editorLine: Int,
    val filePath: String,
    val lineNumber: Int,
    val lineStatus: ReviewCommentLineStatus,
    val lineLabel: String = lineStatus.formatLineLabel(lineNumber),
)

enum class DiffEditorSide {
    LEFT,
    RIGHT,
}

data class DiffCommentAnchorPlan(
    val side: DiffEditorSide,
    val editorLine: Int,
    val lineNumber: Int,
    val lineStatus: ReviewCommentLineStatus,
    val lineLabel: String = lineStatus.formatLineLabel(lineNumber),
)

object DiffCommentAnchorPlanner {
    fun planCurrentRightSide(
        documentLineCount: Int,
        addedLineRanges: List<IntRange>,
    ): List<DiffCommentAnchorPlan> {
        return (0 until documentLineCount).map { line ->
            val status = if (addedLineRanges.any { line in it }) {
                ReviewCommentLineStatus.ADDED
            } else {
                ReviewCommentLineStatus.CHANGED
            }
            DiffCommentAnchorPlan(
                side = DiffEditorSide.RIGHT,
                editorLine = line,
                lineNumber = line + 1,
                lineStatus = status,
            )
        }
    }

    fun planDeletedLeftSide(
        oldStart: Int,
        oldEnd: Int,
        oldEditorStart: Int,
        newStart: Int,
        newEnd: Int,
    ): List<DiffCommentAnchorPlan> {
        if (newStart != newEnd) {
            return emptyList()
        }

        return (oldStart until oldEnd).map { line ->
            val lineOffset = line - oldStart
            val lineNumber = line + 1
            DiffCommentAnchorPlan(
                side = DiffEditorSide.LEFT,
                editorLine = oldEditorStart + lineOffset,
                lineNumber = lineNumber,
                lineStatus = ReviewCommentLineStatus.DELETED,
            )
        }
    }

    fun planChange(
        oldStart: Int,
        oldEnd: Int,
        oldEditorStart: Int,
        newStart: Int,
        newEnd: Int,
        newEditorStart: Int,
    ): List<DiffCommentAnchorPlan> {
        val plans = mutableListOf<DiffCommentAnchorPlan>()
        val oldLineCount = oldEnd - oldStart
        val newLineCount = newEnd - newStart
        val oldStatus = when {
            oldLineCount == 0 -> null
            newLineCount == 0 -> ReviewCommentLineStatus.DELETED
            else -> ReviewCommentLineStatus.CHANGED
        }
        val newStatus = when {
            newLineCount == 0 -> null
            oldLineCount == 0 -> ReviewCommentLineStatus.ADDED
            else -> ReviewCommentLineStatus.CHANGED
        }

        for (line in oldStart until oldEnd) {
            val status = oldStatus ?: continue
            val lineOffset = line - oldStart
            val lineNumber = line + 1
            plans += DiffCommentAnchorPlan(
                side = DiffEditorSide.LEFT,
                editorLine = oldEditorStart + lineOffset,
                lineNumber = lineNumber,
                lineStatus = status,
            )
        }

        for (line in newStart until newEnd) {
            val status = newStatus ?: continue
            val lineOffset = line - newStart
            val lineNumber = line + 1
            plans += DiffCommentAnchorPlan(
                side = DiffEditorSide.RIGHT,
                editorLine = newEditorStart + lineOffset,
                lineNumber = lineNumber,
                lineStatus = status,
            )
        }

        return plans
    }
}
