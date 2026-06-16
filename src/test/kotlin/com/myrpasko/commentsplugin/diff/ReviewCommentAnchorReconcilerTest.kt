package com.myrpasko.commentsplugin.diff

import com.myrpasko.commentsplugin.model.ReviewComment
import com.myrpasko.commentsplugin.model.ReviewCommentLineStatus
import kotlin.test.Test
import kotlin.test.assertEquals

class ReviewCommentAnchorReconcilerTest {
    @Test
    fun `moves comment to matching line preview when rediff shifts line numbers`() {
        val reconciled = ReviewCommentAnchorReconciler.reconcile(
            comments = listOf(
                ReviewComment(
                    id = "src/App.kt:RIGHT:100:99",
                    filePath = "src/App.kt",
                    lineNumber = 100,
                    lineLabel = ReviewCommentLineStatus.CHANGED.formatLineLabel(100),
                    commentText = "Keep this branch explicit.",
                    lineTextPreview = "return computeValue(input)",
                ),
            ),
            anchors = listOf(
                DiffCommentAnchorSnapshot(
                    id = "src/App.kt:RIGHT:100:99",
                    filePath = "src/App.kt",
                    lineNumber = 100,
                    lineLabel = ReviewCommentLineStatus.CHANGED.formatLineLabel(100),
                    lineStatus = ReviewCommentLineStatus.CHANGED,
                    side = DiffEditorSide.RIGHT,
                    lineTextPreview = "if (isReady) {",
                ),
                DiffCommentAnchorSnapshot(
                    id = "src/App.kt:RIGHT:101:100",
                    filePath = "src/App.kt",
                    lineNumber = 101,
                    lineLabel = ReviewCommentLineStatus.CHANGED.formatLineLabel(101),
                    lineStatus = ReviewCommentLineStatus.CHANGED,
                    side = DiffEditorSide.RIGHT,
                    lineTextPreview = "return computeValue(input)",
                ),
            ),
        )

        assertEquals("src/App.kt:RIGHT:101:100", reconciled.single().id)
        assertEquals(101, reconciled.single().lineNumber)
        assertEquals("101 changed", reconciled.single().lineLabel)
    }

    @Test
    fun `keeps current anchor when the preview still matches`() {
        val comment = ReviewComment(
            id = "src/App.kt:RIGHT:42:41",
            filePath = "src/App.kt",
            lineNumber = 42,
            lineLabel = ReviewCommentLineStatus.CHANGED.formatLineLabel(42),
            commentText = "Tighten the name.",
            lineTextPreview = "const result = buildResult()",
        )

        val reconciled = ReviewCommentAnchorReconciler.reconcile(
            comments = listOf(comment),
            anchors = listOf(
                DiffCommentAnchorSnapshot(
                    id = comment.id,
                    filePath = comment.filePath,
                    lineNumber = comment.lineNumber,
                    lineLabel = comment.lineLabel,
                    lineStatus = ReviewCommentLineStatus.CHANGED,
                    side = DiffEditorSide.RIGHT,
                    lineTextPreview = "const result = buildResult()",
                ),
            ),
        )

        assertEquals(comment, reconciled.single())
    }
}
