package com.myrpasko.commentsplugin.diff

import com.intellij.diff.FrameDiffTool
import com.intellij.diff.contents.EmptyContent
import com.intellij.diff.fragments.LineFragment
import com.intellij.diff.tools.fragmented.UnifiedDiffChange
import com.intellij.diff.tools.fragmented.UnifiedDiffViewer
import com.intellij.diff.tools.util.base.DiffViewerBase
import com.intellij.diff.tools.util.side.OnesideTextDiffViewer
import com.intellij.diff.tools.simple.SimpleDiffChange
import com.intellij.diff.tools.simple.SimpleDiffViewer
import com.intellij.diff.tools.util.side.TwosideTextDiffViewer
import com.intellij.diff.util.Side
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.editor.ex.EditorEx
import com.intellij.openapi.project.Project
import com.intellij.openapi.vcs.changes.actions.diff.lst.LocalChangeListDiffRequest
import com.myrpasko.commentsplugin.util.ProjectPathResolver
import java.lang.reflect.Method
import javax.swing.JComponent

interface DiffViewerAdapter {
    val viewer: FrameDiffTool.DiffViewer
    val filePath: String
    val primaryComponent: JComponent
    val viewerKind: String

    fun collectCommentAnchors(): Set<DiffCommentAnchor>
}

enum class DiffViewerSupportKind {
    SIMPLE,
    REFLECTIVE_TWOSIDE,
    ONESIDE,
    UNIFIED,
    UNSUPPORTED,
}

object DiffViewerAdapterClassifier {
    fun classify(
        viewerClassName: String,
        isSimpleViewer: Boolean,
        isTwosideTextViewer: Boolean,
        isUnifiedViewer: Boolean,
        hasDiffChangesAccessor: Boolean,
    ): DiffViewerSupportKind {
        if (isUnifiedViewer || viewerClassName.contains("UnifiedDiffViewer")) {
            return DiffViewerSupportKind.UNIFIED
        }
        if (isSimpleViewer) {
            return DiffViewerSupportKind.SIMPLE
        }
        if (isTwosideTextViewer && hasDiffChangesAccessor) {
            return DiffViewerSupportKind.REFLECTIVE_TWOSIDE
        }
        return DiffViewerSupportKind.UNSUPPORTED
    }
}

object DiffViewerAdapters {
    private val log = Logger.getInstance(DiffViewerAdapters::class.java)

    fun create(project: Project, viewer: FrameDiffTool.DiffViewer): DiffViewerAdapter? {
        val filePath = when (viewer) {
            is OnesideTextDiffViewer -> resolveOnesideFilePath(project, viewer)
            is TwosideTextDiffViewer -> resolveFilePath(project, viewer, viewer.getContent(Side.RIGHT))
            is UnifiedDiffViewer -> resolveFilePath(project, viewer, viewer.getContent(Side.RIGHT))
            else -> return null
        } ?: return null
        if (viewer is OnesideTextDiffViewer) {
            return createOnesideAdapter(viewer, filePath)
        }
        val hasDiffChangesAccessor = viewer.javaClass.methods.any { method ->
            method.name == "getDiffChanges" && method.parameterCount == 0
        }
        val supportKind = DiffViewerAdapterClassifier.classify(
            viewerClassName = viewer.javaClass.name,
            isSimpleViewer = viewer is SimpleDiffViewer,
            isTwosideTextViewer = viewer is TwosideTextDiffViewer,
            isUnifiedViewer = viewer is UnifiedDiffViewer,
            hasDiffChangesAccessor = hasDiffChangesAccessor,
        )

        return when (supportKind) {
            DiffViewerSupportKind.SIMPLE -> createSimpleAdapter(viewer as SimpleDiffViewer, filePath)
            DiffViewerSupportKind.REFLECTIVE_TWOSIDE -> createReflectiveAdapter(viewer as TwosideTextDiffViewer, filePath)
            DiffViewerSupportKind.ONESIDE -> error("Oneside adapters are created before classification")
            DiffViewerSupportKind.UNIFIED -> createUnifiedAdapter(viewer as UnifiedDiffViewer, filePath)
            DiffViewerSupportKind.UNSUPPORTED -> {
                log.warn("Unsupported diff viewer: ${viewer.javaClass.name}")
                null
            }
        }
    }

    internal fun resolveFilePath(
        project: Project,
        viewer: FrameDiffTool.DiffViewer,
        rightContent: com.intellij.diff.contents.DiffContent,
    ): String? {
        val leftContentPath = if (viewer is TwosideTextDiffViewer) {
            ProjectPathResolver.resolveRelativePath(project, viewer.getContent(Side.LEFT))
        } else {
            null
        }
        val rightContentPath = ProjectPathResolver.resolveRelativePath(project, rightContent)
        val diffRequest = (viewer as? DiffViewerBase)?.request as? LocalChangeListDiffRequest
        return selectResolvedFilePath(
            rightContentPath = rightContentPath,
            leftContentPath = leftContentPath,
            requestVirtualFilePath = ProjectPathResolver.resolveRelativePath(project, diffRequest?.virtualFile?.path),
        )
    }

    internal fun resolveOnesideFilePath(
        project: Project,
        viewer: OnesideTextDiffViewer,
    ): String? {
        val contentPath = ProjectPathResolver.resolveRelativePath(project, viewer.content)
        val diffRequest = (viewer as? DiffViewerBase)?.request as? LocalChangeListDiffRequest
        return selectResolvedFilePath(
            rightContentPath = contentPath,
            leftContentPath = null,
            requestVirtualFilePath = ProjectPathResolver.resolveRelativePath(project, diffRequest?.virtualFile?.path),
        )
    }

    internal fun selectResolvedFilePath(
        rightContentPath: String?,
        leftContentPath: String?,
        requestVirtualFilePath: String?,
    ): String? {
        return rightContentPath ?: leftContentPath ?: requestVirtualFilePath
    }

    internal fun selectOnesideStatus(
        shownContentIndex: Int?,
        leftIsEmpty: Boolean,
        rightIsEmpty: Boolean,
    ): com.myrpasko.commentsplugin.model.ReviewCommentLineStatus? {
        return when {
            shownContentIndex == 0 && rightIsEmpty -> com.myrpasko.commentsplugin.model.ReviewCommentLineStatus.DELETED
            shownContentIndex == 1 && leftIsEmpty -> com.myrpasko.commentsplugin.model.ReviewCommentLineStatus.ADDED
            else -> null
        }
    }

    private fun createSimpleAdapter(viewer: SimpleDiffViewer, filePath: String): DiffViewerAdapter {
        val leftEditor = viewer.getEditor(Side.LEFT)
        val rightEditor = viewer.getEditor(Side.RIGHT)
        return AdapterImpl(
            viewer = viewer,
            filePath = filePath,
            primaryComponent = viewer.component,
            viewerKind = viewer.javaClass.name,
            anchorsProvider = {
                val changes = viewer.getDiffChanges()
                    .asSequence()
                    .filter(SimpleDiffChange::isValid)
                    .toList()

                val rightAnchors = buildCurrentRightAnchors(
                    filePath = filePath,
                    rightEditor = rightEditor,
                    addedLineRanges = changes.mapNotNull { change ->
                        addedLineRange(
                            oldStart = change.fragment.startLine1,
                            oldEnd = change.fragment.endLine1,
                            newStart = change.fragment.startLine2,
                            newEnd = change.fragment.endLine2,
                        )
                    },
                )
                val deletedAnchors = changes.asSequence()
                    .flatMap { change ->
                        buildDeletedLeftAnchors(
                            filePath = filePath,
                            leftEditor = leftEditor,
                            fragment = change.fragment,
                        ).asSequence()
                    }
                (rightAnchors.asSequence() + deletedAnchors).toSet()
            },
        )
    }

    private fun createOnesideAdapter(
        viewer: OnesideTextDiffViewer,
        filePath: String,
    ): DiffViewerAdapter? {
        val diffRequest = (viewer as? DiffViewerBase)?.request as? LocalChangeListDiffRequest ?: return null
        val contents = diffRequest.contents
        val shownContentIndex = contents.indexOfFirst { it === viewer.content }.takeIf { it >= 0 }
        val lineStatus = selectOnesideStatus(
            shownContentIndex = shownContentIndex,
            leftIsEmpty = contents.getOrNull(0) is EmptyContent,
            rightIsEmpty = contents.getOrNull(1) is EmptyContent,
        ) ?: return null
        val side = when (lineStatus) {
            com.myrpasko.commentsplugin.model.ReviewCommentLineStatus.DELETED -> DiffEditorSide.LEFT
            com.myrpasko.commentsplugin.model.ReviewCommentLineStatus.ADDED -> DiffEditorSide.RIGHT
            com.myrpasko.commentsplugin.model.ReviewCommentLineStatus.CHANGED -> DiffEditorSide.RIGHT
        }

        return AdapterImpl(
            viewer = viewer,
            filePath = filePath,
            primaryComponent = viewer.component,
            viewerKind = viewer.javaClass.name,
            anchorsProvider = {
                val editor = viewer.editor
                (0 until editor.document.lineCount)
                    .asSequence()
                    .map { line ->
                        DiffCommentAnchor(
                            id = buildAnchorId(filePath, side, line + 1, line),
                            editor = editor,
                            editorLine = line,
                            filePath = filePath,
                            lineNumber = line + 1,
                            lineStatus = lineStatus,
                        )
                    }
                    .toSet()
            },
        )
    }

    private fun createReflectiveAdapter(
        viewer: TwosideTextDiffViewer,
        filePath: String,
    ): DiffViewerAdapter? {
        val leftEditor = viewer.getEditor(Side.LEFT)
        val rightEditor = viewer.getEditor(Side.RIGHT)
        val diffChangesMethod = findMethod(viewer.javaClass, "getDiffChanges") ?: return null

        return AdapterImpl(
            viewer = viewer,
            filePath = filePath,
            primaryComponent = viewer.component,
            viewerKind = viewer.javaClass.name,
            anchorsProvider = {
                collectReflectiveAnchors(
                    viewer = viewer,
                    diffChangesMethod = diffChangesMethod,
                    filePath = filePath,
                    leftEditor = leftEditor,
                    rightEditor = rightEditor,
                )
            },
        )
    }

    private fun createUnifiedAdapter(
        viewer: UnifiedDiffViewer,
        filePath: String,
    ): DiffViewerAdapter {
        val editor = viewer.editor
        return AdapterImpl(
            viewer = viewer,
            filePath = filePath,
            primaryComponent = viewer.component,
            viewerKind = viewer.javaClass.name,
            anchorsProvider = {
                viewer.getDiffChanges().orEmpty()
                    .asSequence()
                    .flatMap { change ->
                        buildUnifiedAnchors(
                            filePath = filePath,
                            editor = editor,
                            change = change,
                        ).asSequence()
                    }
                    .toSet()
            },
        )
    }

    private fun collectReflectiveAnchors(
        viewer: TwosideTextDiffViewer,
        diffChangesMethod: Method,
        filePath: String,
        leftEditor: EditorEx,
        rightEditor: EditorEx,
    ): Set<DiffCommentAnchor> {
        val changeList = diffChangesMethod.invoke(viewer) as? Iterable<*> ?: return emptySet()
        val firstChange = changeList.firstOrNull() ?: return emptySet()
        val accessors = ReflectiveChangeAccessors.from(firstChange) ?: return emptySet()
        val changes = changeList
            .asSequence()
            .filterNotNull()
            .filter(accessors::isValid)
            .toList()

        val rightAnchors = buildCurrentRightAnchors(
            filePath = filePath,
            rightEditor = rightEditor,
            addedLineRanges = changes.mapNotNull { change ->
                addedLineRange(
                    oldStart = accessors.getStartLine(change, Side.LEFT),
                    oldEnd = accessors.getEndLine(change, Side.LEFT),
                    newStart = accessors.getStartLine(change, Side.RIGHT),
                    newEnd = accessors.getEndLine(change, Side.RIGHT),
                )
            },
        )

        val deletedAnchors = changes
            .asSequence()
            .flatMap { change ->
                DiffCommentAnchorPlanner.planDeletedLeftSide(
                    oldStart = accessors.getStartLine(change, Side.LEFT),
                    oldEnd = accessors.getEndLine(change, Side.LEFT),
                    oldEditorStart = accessors.getStartLine(change, Side.LEFT),
                    newStart = accessors.getStartLine(change, Side.RIGHT),
                    newEnd = accessors.getEndLine(change, Side.RIGHT),
                )
                    .asSequence()
                    .map { plan ->
                        plan.toAnchor(
                            filePath = filePath,
                            leftEditor = leftEditor,
                            rightEditor = rightEditor,
                        )
                    }
            }
        return (rightAnchors.asSequence() + deletedAnchors).toSet()
    }

    private fun buildCurrentRightAnchors(
        filePath: String,
        rightEditor: EditorEx,
        addedLineRanges: List<IntRange>,
    ): List<DiffCommentAnchor> {
        return DiffCommentAnchorPlanner.planCurrentRightSide(
            documentLineCount = rightEditor.document.lineCount,
            addedLineRanges = addedLineRanges,
        ).map { plan ->
            plan.toAnchor(
                filePath = filePath,
                leftEditor = rightEditor,
                rightEditor = rightEditor,
            )
        }
    }

    private fun buildDeletedLeftAnchors(
        filePath: String,
        leftEditor: EditorEx,
        fragment: LineFragment,
    ): Set<DiffCommentAnchor> {
        return DiffCommentAnchorPlanner.planDeletedLeftSide(
            oldStart = fragment.startLine1,
            oldEnd = fragment.endLine1,
            oldEditorStart = fragment.startLine1,
            newStart = fragment.startLine2,
            newEnd = fragment.endLine2,
        )
            .asSequence()
            .map { plan ->
                plan.toAnchor(
                    filePath = filePath,
                    leftEditor = leftEditor,
                    rightEditor = leftEditor,
                )
            }
            .toSet()
    }

    private fun addedLineRange(
        oldStart: Int,
        oldEnd: Int,
        newStart: Int,
        newEnd: Int,
    ): IntRange? {
        return if (oldStart == oldEnd && newStart != newEnd) {
            newStart until newEnd
        } else {
            null
        }
    }

    private fun buildUnifiedAnchors(
        filePath: String,
        editor: EditorEx,
        change: UnifiedDiffChange,
    ): Set<DiffCommentAnchor> {
        val fragment = change.lineFragment
        return DiffCommentAnchorPlanner.planChange(
            oldStart = fragment.startLine1,
            oldEnd = fragment.endLine1,
            oldEditorStart = change.deletedRange.start,
            newStart = fragment.startLine2,
            newEnd = fragment.endLine2,
            newEditorStart = change.insertedRange.start,
        )
            .asSequence()
            .map { plan ->
                plan.toAnchor(
                    filePath = filePath,
                    leftEditor = editor,
                    rightEditor = editor,
                )
            }
            .toSet()
    }

    private fun DiffCommentAnchorPlan.toAnchor(
        filePath: String,
        leftEditor: EditorEx,
        rightEditor: EditorEx,
    ): DiffCommentAnchor {
        val editor = when (side) {
            DiffEditorSide.LEFT -> leftEditor
            DiffEditorSide.RIGHT -> rightEditor
        }
        return DiffCommentAnchor(
            id = buildAnchorId(filePath, side, lineNumber, editorLine),
            editor = editor,
            editorLine = editorLine,
            filePath = filePath,
            lineNumber = lineNumber,
            lineStatus = lineStatus,
            lineLabel = lineLabel,
        )
    }

    private fun buildAnchorId(
        filePath: String,
        side: DiffEditorSide,
        lineNumber: Int,
        editorLine: Int,
    ): String {
        return "$filePath:${side.name}:$lineNumber:$editorLine"
    }

    private fun findMethod(type: Class<*>, name: String): Method? {
        var current: Class<*>? = type
        while (current != null) {
            current.declaredMethods.firstOrNull { method ->
                method.name == name && method.parameterCount == 0
            }?.let { method ->
                method.isAccessible = true
                return method
            }
            current = current.superclass
        }
        return null
    }

    private data class AdapterImpl(
        override val viewer: FrameDiffTool.DiffViewer,
        override val filePath: String,
        override val primaryComponent: JComponent,
        override val viewerKind: String,
        private val anchorsProvider: () -> Set<DiffCommentAnchor>,
    ) : DiffViewerAdapter {
        override fun collectCommentAnchors(): Set<DiffCommentAnchor> = anchorsProvider()
    }

    private data class ReflectiveChangeAccessors(
        private val isValidMethod: Method?,
        private val getStartLineMethod: Method,
        private val getEndLineMethod: Method,
    ) {
        fun isValid(change: Any): Boolean {
            return (isValidMethod?.invoke(change) as? Boolean) ?: true
        }

        fun getStartLine(change: Any, side: Side): Int {
            return getStartLineMethod.invoke(change, side) as Int
        }

        fun getEndLine(change: Any, side: Side): Int {
            return getEndLineMethod.invoke(change, side) as Int
        }

        companion object {
            fun from(change: Any?): ReflectiveChangeAccessors? {
                if (change == null) {
                    return null
                }

                val type = change.javaClass
                val start = findSideMethod(type, "getStartLine") ?: return null
                val end = findSideMethod(type, "getEndLine") ?: return null
                val isValid = type.methods.firstOrNull { method ->
                    method.name == "isValid" && method.parameterCount == 0
                }
                isValid?.isAccessible = true

                return ReflectiveChangeAccessors(
                    isValidMethod = isValid,
                    getStartLineMethod = start,
                    getEndLineMethod = end,
                )
            }

            private fun findSideMethod(type: Class<*>, name: String): Method? {
                return type.methods.firstOrNull { method ->
                    method.name == name &&
                        method.parameterCount == 1 &&
                        method.parameterTypes.singleOrNull() == Side::class.java
                }?.apply {
                    isAccessible = true
                }
            }
        }
    }
}
