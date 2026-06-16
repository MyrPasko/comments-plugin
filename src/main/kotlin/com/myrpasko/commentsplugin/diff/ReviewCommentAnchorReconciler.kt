package com.myrpasko.commentsplugin.diff

import com.myrpasko.commentsplugin.model.ReviewComment
import com.myrpasko.commentsplugin.model.ReviewCommentLineStatus
import kotlin.math.abs

data class DiffCommentAnchorSnapshot(
    val id: String,
    val filePath: String,
    val lineNumber: Int,
    val lineLabel: String,
    val lineStatus: ReviewCommentLineStatus,
    val side: DiffEditorSide,
    val lineTextPreview: String?,
)

object ReviewCommentAnchorReconciler {
    fun reconcile(
        comments: List<ReviewComment>,
        anchors: List<DiffCommentAnchorSnapshot>,
    ): List<ReviewComment> {
        if (comments.isEmpty() || anchors.isEmpty()) {
            return comments
        }

        val anchorsById = anchors.associateBy(DiffCommentAnchorSnapshot::id)
        val anchorsByFileAndSide = anchors.groupBy { it.filePath to it.side }

        return comments.map { comment ->
            val side = parseSide(comment.id) ?: return@map comment
            val currentAnchor = anchorsById[comment.id]
            val storedPreview = normalizePreview(comment.lineTextPreview)

            if (currentAnchor != null && previewsMatch(storedPreview, currentAnchor.lineTextPreview)) {
                return@map currentAnchor.applyTo(comment)
            }

            val replacement = anchorsByFileAndSide[comment.filePath to side]
                .orEmpty()
                .asSequence()
                .filter { anchor -> previewsMatch(storedPreview, anchor.lineTextPreview) }
                .sortedWith(
                    compareBy<DiffCommentAnchorSnapshot>(
                        { it.lineStatus != comment.lineStatus },
                        { abs(it.lineNumber - comment.lineNumber) },
                        { it.lineNumber },
                    ),
                )
                .firstOrNull()

            when {
                replacement != null -> replacement.applyTo(comment)
                currentAnchor != null -> currentAnchor.applyTo(comment)
                else -> comment
            }
        }
    }

    private fun DiffCommentAnchorSnapshot.applyTo(comment: ReviewComment): ReviewComment {
        return comment.copy(
            id = id,
            lineNumber = lineNumber,
            lineLabel = lineLabel,
            lineTextPreview = normalizePreview(lineTextPreview) ?: comment.lineTextPreview,
        )
    }

    private fun parseSide(anchorId: String): DiffEditorSide? {
        return when {
            anchorId.contains(":LEFT:") -> DiffEditorSide.LEFT
            anchorId.contains(":RIGHT:") -> DiffEditorSide.RIGHT
            else -> null
        }
    }

    private fun previewsMatch(
        storedPreview: String?,
        currentPreview: String?,
    ): Boolean {
        if (storedPreview == null) {
            return true
        }
        return storedPreview == normalizePreview(currentPreview)
    }

    private fun normalizePreview(value: String?): String? {
        return value?.trim()?.takeUnless(String::isEmpty)
    }
}
