package com.myrpasko.commentsplugin.diff

import kotlin.test.Test
import kotlin.test.assertEquals

class DiffViewerAdapterClassifierTest {
    @Test
    fun `selects simple adapter for simple diff viewer`() {
        assertEquals(
            DiffViewerSupportKind.SIMPLE,
            DiffViewerAdapterClassifier.classify(
                viewerClassName = "com.intellij.diff.tools.simple.SimpleDiffViewer",
                isSimpleViewer = true,
                isTwosideTextViewer = true,
                isUnifiedViewer = false,
                hasDiffChangesAccessor = true,
            ),
        )
    }

    @Test
    fun `selects reflective adapter for supported non-simple twoside viewer`() {
        assertEquals(
            DiffViewerSupportKind.REFLECTIVE_TWOSIDE,
            DiffViewerAdapterClassifier.classify(
                viewerClassName = "com.jetbrains.python.diff.CommitChangesViewer",
                isSimpleViewer = false,
                isTwosideTextViewer = true,
                isUnifiedViewer = false,
                hasDiffChangesAccessor = true,
            ),
        )
    }

    @Test
    fun `selects unified adapter for unified diff viewers`() {
        assertEquals(
            DiffViewerSupportKind.UNIFIED,
            DiffViewerAdapterClassifier.classify(
                viewerClassName = "com.intellij.diff.tools.fragmented.UnifiedDiffViewer",
                isSimpleViewer = false,
                isTwosideTextViewer = false,
                isUnifiedViewer = true,
                hasDiffChangesAccessor = false,
            ),
        )
    }

    @Test
    fun `rejects twoside viewers without changed ranges access`() {
        assertEquals(
            DiffViewerSupportKind.UNSUPPORTED,
            DiffViewerAdapterClassifier.classify(
                viewerClassName = "com.jetbrains.python.diff.SomeUnsupportedViewer",
                isSimpleViewer = false,
                isTwosideTextViewer = true,
                isUnifiedViewer = false,
                hasDiffChangesAccessor = false,
            ),
        )
    }

    @Test
    fun `selectResolvedFilePath prefers right content path when available`() {
        assertEquals(
            "src/new-file.kt",
            DiffViewerAdapters.selectResolvedFilePath(
                rightContentPath = "src/new-file.kt",
                leftContentPath = "src/old-file.kt",
                requestVirtualFilePath = "fallback/new-file.kt",
            ),
        )
    }

    @Test
    fun `selectResolvedFilePath falls back to left content path for deleted files`() {
        assertEquals(
            "src/deleted-file.kt",
            DiffViewerAdapters.selectResolvedFilePath(
                rightContentPath = null,
                leftContentPath = "src/deleted-file.kt",
                requestVirtualFilePath = "fallback/deleted-file.kt",
            ),
        )
    }

    @Test
    fun `selectResolvedFilePath falls back to request virtual file path when content paths are missing`() {
        assertEquals(
            "src/new-file.kt",
            DiffViewerAdapters.selectResolvedFilePath(
                rightContentPath = null,
                leftContentPath = null,
                requestVirtualFilePath = "src/new-file.kt",
            ),
        )
    }

    @Test
    fun `selectOnesideStatus marks visible right content with empty left side as added`() {
        assertEquals(
            com.myrpasko.commentsplugin.model.ReviewCommentLineStatus.ADDED,
            DiffViewerAdapters.selectOnesideStatus(
                shownContentIndex = 1,
                leftIsEmpty = true,
                rightIsEmpty = false,
            ),
        )
    }

    @Test
    fun `selectOnesideStatus marks visible left content with empty right side as deleted`() {
        assertEquals(
            com.myrpasko.commentsplugin.model.ReviewCommentLineStatus.DELETED,
            DiffViewerAdapters.selectOnesideStatus(
                shownContentIndex = 0,
                leftIsEmpty = false,
                rightIsEmpty = true,
            ),
        )
    }
}
