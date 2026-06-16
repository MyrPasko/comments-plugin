package com.myrpasko.commentsplugin.terminal

import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.project.Project
import com.intellij.terminal.frontend.toolwindow.TerminalToolWindowTabsManager
import com.intellij.terminal.frontend.view.TerminalView
import com.intellij.terminal.ui.TtyConnectorAccessor
import com.intellij.terminal.ui.TerminalWidget
import com.intellij.ui.content.Content
import org.jetbrains.plugins.terminal.TerminalToolWindowManager
import org.jetbrains.plugins.terminal.ShellTerminalWidget
import org.jetbrains.plugins.terminal.view.TerminalSendTextBuilder
import java.awt.datatransfer.StringSelection
import java.nio.file.Path
import java.time.Instant

sealed interface TerminalInsertionResult {
    data object Inserted : TerminalInsertionResult
    data class CopiedToClipboard(val reason: String) : TerminalInsertionResult
    data class Failed(val reason: String) : TerminalInsertionResult
}

object TerminalPromptInserter {
    fun insert(project: Project, prompt: String): TerminalInsertionResult {
        return try {
            if (writePromptToClaudeTerminal(project, prompt)) {
                TerminalInsertionResult.Inserted
            } else {
                copyToClipboard(
                    "No compatible selected terminal session was found for this project. Prompt copied to clipboard.",
                    prompt,
                )
            }
        } catch (error: Exception) {
            copyToClipboard(error.message ?: "Terminal insertion failed. Prompt copied to clipboard.", prompt)
        }
    }

    private fun writePromptToClaudeTerminal(project: Project, prompt: String): Boolean {
        val target = findNewestClaudeTerminalTarget(project) ?: return false
        return writePromptToCandidates(
            terminalViewBuilder = target.terminalView?.let { terminalView ->
                { terminalView.createSendTextBuilder() }
            },
            ttyConnectorAccessor = target.ttyConnectorAccessor,
            prompt = prompt,
        )
    }

    private fun findNewestClaudeTerminalTarget(project: Project): ClaudeTerminalTarget? {
        val projectBasePath = project.basePath ?: return null
        val manager = TerminalToolWindowManager.getInstance(project)
        val selectedContent = manager.toolWindow?.contentManager?.selectedContent
        val tabsByContent = runCatching {
            TerminalToolWindowTabsManager.getInstance(project)
                .tabs
                .associate { tab -> tab.content to tab.view }
        }.getOrDefault(emptyMap())
        val candidates = manager.toolWindow
            ?.contentManager
            ?.contents
            ?.mapNotNull { content ->
                createClaudeTerminalTarget(
                    content = content,
                    tabsByContent = tabsByContent,
                    isSelected = content == selectedContent,
                )
            }
            .orEmpty()

        return selectNewestClaudeTerminalTarget(
            projectBasePath = projectBasePath,
            candidates = candidates.map { candidate ->
                ClaudeTerminalCandidate(
                    target = candidate,
                    currentDirectory = candidate.currentDirectory,
                    shellProcessId = candidate.shellProcessId,
                    isSelected = candidate.isSelected,
                    canWrite = candidate.terminalView != null || candidate.ttyConnectorAccessor != null,
                )
            },
            processes = snapshotProcesses(),
        )
    }

    internal fun sendPrompt(
        builder: TerminalSendTextBuilder,
        prompt: String,
    ): Boolean {
        builder
            .useBracketedPasteMode()
            .send(prompt)
        return true
    }

    internal fun writePromptToCandidates(
        terminalViewBuilder: (() -> TerminalSendTextBuilder)?,
        ttyConnectorAccessor: TtyConnectorAccessor?,
        prompt: String,
        sendPrompt: (TerminalSendTextBuilder, String) -> Boolean = ::sendPrompt,
        writePrompt: (TtyConnectorAccessor, String) -> Boolean = ::writePrompt,
    ): Boolean {
        val sentFromTerminalView = runCatching {
            terminalViewBuilder?.let { sendPrompt(it(), prompt) } == true
        }.getOrDefault(false)
        if (sentFromTerminalView) {
            return true
        }

        val connectorAccessor = ttyConnectorAccessor ?: return false
        return writePrompt(connectorAccessor, prompt)
    }

    internal fun writePrompt(
        ttyConnectorAccessor: TtyConnectorAccessor,
        prompt: String,
    ): Boolean {
        var wrotePrompt = false
        ttyConnectorAccessor.executeWithTtyConnector { connector ->
            connector.write(prompt)
            wrotePrompt = true
        }
        return wrotePrompt
    }

    private fun copyToClipboard(reason: String, prompt: String): TerminalInsertionResult {
        return try {
            CopyPasteManager.getInstance().setContents(StringSelection(prompt))
            TerminalInsertionResult.CopiedToClipboard(reason)
        } catch (_: Exception) {
            TerminalInsertionResult.Failed(reason)
        }
    }

    private fun createClaudeTerminalTarget(
        content: Content,
        tabsByContent: Map<Content, TerminalView>,
        isSelected: Boolean,
    ): ClaudeTerminalTarget? {
        val terminalView = tabsByContent[content]
        val widget = resolveTerminalWidget(content)
        if (terminalView == null && widget == null) {
            return null
        }
        val shellWidget = runCatching {
            widget?.let(ShellTerminalWidget::asShellJediTermWidget)
        }.getOrNull()

        return ClaudeTerminalTarget(
            terminalView = terminalView,
            ttyConnectorAccessor = widget?.ttyConnectorAccessor,
            currentDirectory = runCatching { terminalView?.getCurrentDirectory() }
                .getOrNull()
                ?.takeUnless { it.isBlank() }
                ?: shellWidget?.currentDirectory?.takeUnless { it.isBlank() },
            shellProcessId = shellWidget?.processTtyConnector?.process?.pid(),
            isSelected = isSelected,
        )
    }

    private fun resolveTerminalWidget(content: Content): TerminalWidget? {
        return TerminalToolWindowManager.findWidgetByContent(content)
            ?: TerminalToolWindowManager.getWidgetByContent(content)?.asNewWidget()
    }

    private fun snapshotProcesses(): List<ProcessSnapshot> {
        return ProcessHandle.allProcesses()
            .map { processHandle ->
                val info = processHandle.info()
                ProcessSnapshot(
                    pid = processHandle.pid(),
                    parentPid = processHandle.parent().map(ProcessHandle::pid).orElse(null),
                    startInstant = info.startInstant().orElse(null),
                    command = info.command().orElse(null),
                    commandLine = info.commandLine().orElse(null),
                )
            }
            .toList()
    }

    internal fun <T> selectNewestClaudeTerminalTarget(
        projectBasePath: String,
        candidates: Collection<ClaudeTerminalCandidate<T>>,
        processes: Collection<ProcessSnapshot>,
    ): T? {
        val normalizedProjectPath = normalizePath(projectBasePath) ?: return null
        val processesByParent = processes.groupBy { it.parentPid }
        val projectCandidates = candidates.filter { candidate ->
            candidate.currentDirectory?.let { isPathInProject(it, normalizedProjectPath) } == true
        }
        val selectedCandidates = projectCandidates.filter(ClaudeTerminalCandidate<T>::isSelected)

        val selectedWriteTarget = selectedCandidates.firstOrNull(ClaudeTerminalCandidate<T>::canWrite)
        if (selectedWriteTarget != null) {
            return selectedWriteTarget.target
        }
        if (selectedCandidates.isNotEmpty()) {
            return null
        }

        return projectCandidates.asSequence()
            .filter { candidate -> candidate.shellProcessId != null }
            .flatMap { candidate ->
                descendantProcesses(candidate.shellProcessId!!, processesByParent)
                    .filter(::isClaudeProcess)
                    .map { process ->
                        ClaudeTerminalMatch(candidate.target, process)
                    }
            }
            .maxWithOrNull(
                compareBy<ClaudeTerminalMatch<T>>(
                    { it.process.startInstant ?: Instant.EPOCH },
                    { it.process.pid },
                ),
            )
            ?.target
    }

    internal fun isClaudeProcess(process: ProcessSnapshot): Boolean {
        return matchesClaudeCommand(process.command) || matchesClaudeCommand(process.commandLine)
    }

    private fun matchesClaudeCommand(value: String?): Boolean {
        if (value.isNullOrBlank()) {
            return false
        }
        return CLAUDE_COMMAND_PATTERN.containsMatchIn(value)
    }

    private fun descendantProcesses(
        rootPid: Long,
        processesByParent: Map<Long?, List<ProcessSnapshot>>,
    ): Sequence<ProcessSnapshot> = sequence {
        val queue = ArrayDeque<Long>()
        val visited = mutableSetOf<Long>()

        queue += rootPid
        visited += rootPid

        while (queue.isNotEmpty()) {
            val parentPid = queue.removeFirst()
            for (child in processesByParent[parentPid].orEmpty()) {
                if (!visited.add(child.pid)) {
                    continue
                }
                yield(child)
                queue += child.pid
            }
        }
    }

    private fun isPathInProject(
        candidatePath: String,
        normalizedProjectPath: Path,
    ): Boolean {
        val normalizedCandidatePath = normalizePath(candidatePath) ?: return false
        return normalizedCandidatePath.startsWith(normalizedProjectPath)
    }

    private fun normalizePath(path: String): Path? {
        return runCatching {
            Path.of(path).toRealPath()
        }.recoverCatching {
            Path.of(path).toAbsolutePath().normalize()
        }.getOrNull()
    }

    private val CLAUDE_COMMAND_PATTERN = Regex(
        pattern = """(^|[\\/\s])claude(?:\.(?:cmd|exe|bat))?(\s|$)""",
        option = RegexOption.IGNORE_CASE,
    )

    internal data class ClaudeTerminalCandidate<T>(
        val target: T,
        val currentDirectory: String?,
        val shellProcessId: Long?,
        val isSelected: Boolean = false,
        val canWrite: Boolean = true,
    )

    internal data class ProcessSnapshot(
        val pid: Long,
        val parentPid: Long?,
        val startInstant: Instant?,
        val command: String?,
        val commandLine: String?,
    )

    private data class ClaudeTerminalTarget(
        val terminalView: TerminalView?,
        val ttyConnectorAccessor: TtyConnectorAccessor?,
        val currentDirectory: String?,
        val shellProcessId: Long?,
        val isSelected: Boolean,
    )

    private data class ClaudeTerminalMatch<T>(
        val target: T,
        val process: ProcessSnapshot,
    )
}
