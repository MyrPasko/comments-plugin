package com.myrpasko.commentsplugin.diff

import com.myrpasko.commentsplugin.model.ReviewCommentLineStatus
import kotlin.test.Test
import kotlin.test.assertEquals

class DiffCommentAnchorPlannerTest {
    @Test
    fun `plans added line anchors on the right side`() {
        assertEquals(
            listOf(
                DiffCommentAnchorPlan(
                    side = DiffEditorSide.RIGHT,
                    editorLine = 4,
                    lineNumber = 5,
                    lineStatus = ReviewCommentLineStatus.ADDED,
                ),
                DiffCommentAnchorPlan(
                    side = DiffEditorSide.RIGHT,
                    editorLine = 5,
                    lineNumber = 6,
                    lineStatus = ReviewCommentLineStatus.ADDED,
                ),
            ),
            DiffCommentAnchorPlanner.planChange(
                oldStart = 4,
                oldEnd = 4,
                oldEditorStart = 4,
                newStart = 4,
                newEnd = 6,
                newEditorStart = 4,
            ),
        )
    }

    @Test
    fun `plans deleted line anchors on the left side`() {
        assertEquals(
            listOf(
                DiffCommentAnchorPlan(
                    side = DiffEditorSide.LEFT,
                    editorLine = 2,
                    lineNumber = 3,
                    lineStatus = ReviewCommentLineStatus.DELETED,
                ),
                DiffCommentAnchorPlan(
                    side = DiffEditorSide.LEFT,
                    editorLine = 3,
                    lineNumber = 4,
                    lineStatus = ReviewCommentLineStatus.DELETED,
                ),
            ),
            DiffCommentAnchorPlanner.planChange(
                oldStart = 2,
                oldEnd = 4,
                oldEditorStart = 2,
                newStart = 2,
                newEnd = 2,
                newEditorStart = 2,
            ),
        )
    }

    @Test
    fun `plans changed line anchors on both sides`() {
        assertEquals(
            listOf(
                DiffCommentAnchorPlan(
                    side = DiffEditorSide.LEFT,
                    editorLine = 10,
                    lineNumber = 11,
                    lineStatus = ReviewCommentLineStatus.CHANGED,
                ),
                DiffCommentAnchorPlan(
                    side = DiffEditorSide.LEFT,
                    editorLine = 11,
                    lineNumber = 12,
                    lineStatus = ReviewCommentLineStatus.CHANGED,
                ),
                DiffCommentAnchorPlan(
                    side = DiffEditorSide.RIGHT,
                    editorLine = 20,
                    lineNumber = 31,
                    lineStatus = ReviewCommentLineStatus.CHANGED,
                ),
            ),
            DiffCommentAnchorPlanner.planChange(
                oldStart = 10,
                oldEnd = 12,
                oldEditorStart = 10,
                newStart = 30,
                newEnd = 31,
                newEditorStart = 20,
            ),
        )
    }
}
