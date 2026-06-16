@file:Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")

package com.myrpasko.commentsplugin.terminal

import com.intellij.terminal.ui.TtyConnectorAccessor
import com.jediterm.terminal.Questioner
import com.jediterm.terminal.TtyConnector
import org.jetbrains.plugins.terminal.view.TerminalSendTextBuilder
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TerminalPromptInserterTest {
    @Test
    fun `writePromptToCandidates prefers selected terminal view when it sends successfully`() {
        val builder = RecordingSendTextBuilder()
        val accessor = TtyConnectorAccessor().apply {
            ttyConnector = RecordingTtyConnector()
        }
        var widgetWriteCalls = 0

        val inserted = TerminalPromptInserter.writePromptToCandidates(
            terminalViewBuilder = { builder },
            ttyConnectorAccessor = accessor,
            prompt = "Fix these comments:",
            writePrompt = { _, _ ->
                widgetWriteCalls += 1
                true
            },
        )

        assertTrue(inserted)
        assertEquals("Fix these comments:", builder.sentText)
        assertEquals(0, widgetWriteCalls)
    }

    @Test
    fun `writePromptToCandidates falls back to tty accessor when terminal view send returns false`() {
        val accessor = TtyConnectorAccessor().apply {
            ttyConnector = RecordingTtyConnector()
        }
        var widgetWriteCalls = 0

        val inserted = TerminalPromptInserter.writePromptToCandidates(
            terminalViewBuilder = { RecordingSendTextBuilder() },
            ttyConnectorAccessor = accessor,
            prompt = "Fix these comments:",
            sendPrompt = { _, _ -> false },
            writePrompt = { resolvedAccessor, prompt ->
                widgetWriteCalls += 1
                TerminalPromptInserter.writePrompt(resolvedAccessor, prompt)
            },
        )

        assertTrue(inserted)
        assertEquals(1, widgetWriteCalls)
    }

    @Test
    fun `writePromptToCandidates falls back to tty accessor when terminal view builder throws`() {
        val connector = RecordingTtyConnector()
        val accessor = TtyConnectorAccessor().apply {
            ttyConnector = connector
        }

        val inserted = TerminalPromptInserter.writePromptToCandidates(
            terminalViewBuilder = { error("frontend terminal unavailable") },
            ttyConnectorAccessor = accessor,
            prompt = "Fix these comments:",
        )

        assertTrue(inserted)
        assertEquals(listOf("Fix these comments:"), connector.writes)
    }

    @Test
    fun `writePromptToCandidates returns false when no terminal candidates are available`() {
        val inserted = TerminalPromptInserter.writePromptToCandidates(
            terminalViewBuilder = null,
            ttyConnectorAccessor = null,
            prompt = "Fix these comments:",
        )

        assertFalse(inserted)
    }

    @Test
    fun `selectNewestClaudeTerminalTarget prefers the newest claude process in the project`() {
        assertEquals(
            "newest",
            TerminalPromptInserter.selectNewestClaudeTerminalTarget(
                projectBasePath = "/repo",
                candidates = listOf(
                    TerminalPromptInserter.ClaudeTerminalCandidate(
                        target = "old",
                        currentDirectory = "/repo",
                        shellProcessId = 100L,
                    ),
                    TerminalPromptInserter.ClaudeTerminalCandidate(
                        target = "newest",
                        currentDirectory = "/repo/packages/app",
                        shellProcessId = 200L,
                    ),
                    TerminalPromptInserter.ClaudeTerminalCandidate(
                        target = "other-project",
                        currentDirectory = "/other",
                        shellProcessId = 300L,
                    ),
                ),
                processes = listOf(
                    process(pid = 100L, parentPid = null, command = "zsh"),
                    process(
                        pid = 101L,
                        parentPid = 100L,
                        command = "/opt/homebrew/bin/claude",
                        commandLine = "/opt/homebrew/bin/claude",
                        startInstant = Instant.parse("2026-06-15T09:00:00Z"),
                    ),
                    process(pid = 200L, parentPid = null, command = "zsh"),
                    process(
                        pid = 201L,
                        parentPid = 200L,
                        command = "/opt/homebrew/bin/claude",
                        commandLine = "/opt/homebrew/bin/claude --dangerously-skip-permissions",
                        startInstant = Instant.parse("2026-06-15T10:00:00Z"),
                    ),
                    process(pid = 300L, parentPid = null, command = "zsh"),
                    process(
                        pid = 301L,
                        parentPid = 300L,
                        command = "/opt/homebrew/bin/claude",
                        commandLine = "/opt/homebrew/bin/claude",
                        startInstant = Instant.parse("2026-06-15T11:00:00Z"),
                    ),
                ),
            ),
        )
    }

    @Test
    fun `selectNewestClaudeTerminalTarget prefers the selected terminal in the project`() {
        assertEquals(
            "selected",
            TerminalPromptInserter.selectNewestClaudeTerminalTarget(
                projectBasePath = "/repo",
                candidates = listOf(
                    TerminalPromptInserter.ClaudeTerminalCandidate(
                        target = "selected",
                        currentDirectory = "/repo",
                        shellProcessId = null,
                        isSelected = true,
                        canWrite = true,
                    ),
                    TerminalPromptInserter.ClaudeTerminalCandidate(
                        target = "background",
                        currentDirectory = "/repo",
                        shellProcessId = 200L,
                    ),
                ),
                processes = listOf(
                    process(pid = 200L, parentPid = null, command = "zsh"),
                    process(
                        pid = 201L,
                        parentPid = 200L,
                        command = "/opt/homebrew/bin/claude",
                        commandLine = "/opt/homebrew/bin/claude",
                        startInstant = Instant.parse("2026-06-15T10:00:00Z"),
                    ),
                ),
            ),
        )
    }

    @Test
    fun `selectNewestClaudeTerminalTarget does not fall through to a background terminal when selected target is unresolved`() {
        assertNull(
            TerminalPromptInserter.selectNewestClaudeTerminalTarget(
                projectBasePath = "/repo",
                candidates = listOf(
                    TerminalPromptInserter.ClaudeTerminalCandidate(
                        target = "selected",
                        currentDirectory = "/repo",
                        shellProcessId = null,
                        isSelected = true,
                        canWrite = false,
                    ),
                    TerminalPromptInserter.ClaudeTerminalCandidate(
                        target = "background",
                        currentDirectory = "/repo",
                        shellProcessId = 200L,
                    ),
                ),
                processes = listOf(
                    process(pid = 200L, parentPid = null, command = "zsh"),
                    process(
                        pid = 201L,
                        parentPid = 200L,
                        command = "/opt/homebrew/bin/claude",
                        commandLine = "/opt/homebrew/bin/claude",
                        startInstant = Instant.parse("2026-06-15T10:00:00Z"),
                    ),
                ),
            ),
        )
    }

    @Test
    fun `selectNewestClaudeTerminalTarget ignores non claude agent processes`() {
        assertNull(
            TerminalPromptInserter.selectNewestClaudeTerminalTarget(
                projectBasePath = "/repo",
                candidates = listOf(
                    TerminalPromptInserter.ClaudeTerminalCandidate(
                        target = "current-project",
                        currentDirectory = "/repo",
                        shellProcessId = 100L,
                    ),
                ),
                processes = listOf(
                    process(pid = 100L, parentPid = null, command = "zsh"),
                    process(
                        pid = 101L,
                        parentPid = 100L,
                        command = "npm",
                        commandLine = "npm exec @zed-industries/claude-agent-acp@0.22.2",
                        startInstant = Instant.parse("2026-06-15T10:00:00Z"),
                    ),
                ),
            ),
        )
    }

    @Test
    fun `selectNewestClaudeTerminalTarget ignores terminals outside the project`() {
        assertNull(
            TerminalPromptInserter.selectNewestClaudeTerminalTarget(
                projectBasePath = "/repo",
                candidates = listOf(
                    TerminalPromptInserter.ClaudeTerminalCandidate(
                        target = "outside-project",
                        currentDirectory = "/other",
                        shellProcessId = 100L,
                    ),
                ),
                processes = listOf(
                    process(pid = 100L, parentPid = null, command = "zsh"),
                    process(
                        pid = 101L,
                        parentPid = 100L,
                        command = "/opt/homebrew/bin/claude",
                        commandLine = "/opt/homebrew/bin/claude",
                        startInstant = Instant.parse("2026-06-15T10:00:00Z"),
                    ),
                ),
            ),
        )
    }

    @Test
    fun `isClaudeProcess matches claude executable names only`() {
        assertTrue(
            TerminalPromptInserter.isClaudeProcess(
                process(
                    pid = 1L,
                    parentPid = null,
                    command = "/opt/homebrew/bin/claude",
                    commandLine = "/opt/homebrew/bin/claude --print",
                ),
            ),
        )
        assertFalse(
            TerminalPromptInserter.isClaudeProcess(
                process(
                    pid = 2L,
                    parentPid = null,
                    command = "npm",
                    commandLine = "npm exec @zed-industries/claude-agent-acp@0.22.2",
                ),
            ),
        )
    }

    @Test
    fun `writePrompt writes exact prompt through tty connector accessor`() {
        val accessor = TtyConnectorAccessor()
        val connector = RecordingTtyConnector()
        accessor.ttyConnector = connector
        val prompt = "Fix these comments:\n[src/App.tsx:8] - Rename this variable."

        val wrotePrompt = TerminalPromptInserter.writePrompt(accessor, prompt)

        assertTrue(wrotePrompt)
        assertEquals(listOf(prompt), connector.writes)
    }

    @Test
    fun `writePrompt returns false when tty connector is unavailable`() {
        val accessor = TtyConnectorAccessor()

        val wrotePrompt = TerminalPromptInserter.writePrompt(accessor, "ignored")

        assertFalse(wrotePrompt)
    }

    @Test
    fun `sendPrompt uses bracketed paste mode before sending`() {
        val builder = RecordingSendTextBuilder()

        val sent = TerminalPromptInserter.sendPrompt(builder, "Fix these comments:")

        assertTrue(sent)
        assertTrue(builder.usedBracketedPasteMode)
        assertEquals("Fix these comments:", builder.sentText)
    }

    private class RecordingTtyConnector : TtyConnector {
        val writes = mutableListOf<String>()

        override fun read(buf: CharArray?, offset: Int, length: Int): Int = -1

        override fun write(bytes: ByteArray?) = Unit

        override fun write(string: String?) {
            if (string != null) {
                writes += string
            }
        }

        override fun isConnected(): Boolean = true

        override fun waitFor(): Int = 0

        override fun ready(): Boolean = true

        override fun getName(): String = "recording"

        override fun close() = Unit

        override fun init(questioner: Questioner?): Boolean = true
    }

    private class RecordingSendTextBuilder : TerminalSendTextBuilder {
        var usedBracketedPasteMode = false
        var sentText: String? = null

        override fun shouldExecute(): TerminalSendTextBuilder = this

        override fun useBracketedPasteMode(): TerminalSendTextBuilder {
            usedBracketedPasteMode = true
            return this
        }

        override fun send(text: String) {
            sentText = text
        }
    }

    private fun process(
        pid: Long,
        parentPid: Long?,
        command: String,
        commandLine: String = command,
        startInstant: Instant? = null,
    ): TerminalPromptInserter.ProcessSnapshot {
        return TerminalPromptInserter.ProcessSnapshot(
            pid = pid,
            parentPid = parentPid,
            startInstant = startInstant,
            command = command,
            commandLine = commandLine,
        )
    }
}
