# PatchPrompt

JetBrains IDE plugin prototype for pre-commit review comments on local diffs.

## What It Does

- Adds a hover-triggered plus icon to changed lines in supported side-by-side and unified diff views.
- Opens a small line-anchored comment popup near the selected code change.
- Lets you submit a comment from the popup with `Cmd+Enter` on macOS or `Ctrl+Enter` on other platforms, with an inline hint below the input.
- Collects comments across files in a project-scoped in-memory review session.
- Builds a combined prompt in this format:

```text
Fix these comments:

[src/components/Button.tsx:42 changed] - Rename this variable.
[src/hooks/useUser.ts:18 added] - Handle the loading state explicitly.
[src/api/client.ts:27 deleted] - Keep this branch or replace it with an equivalent guard.
```

- Inserts that prompt into the active integrated terminal session.
- Falls back to copying the prompt to the clipboard if no compatible terminal session is available.
- Clears the stored review comments after a successful terminal insertion.

## Current Scope

- supported diff viewers: `SimpleDiffViewer`, `UnifiedDiffViewer`, and compatible local change-list diff viewers when the IDE exposes changed ranges through the standard text diff APIs
- commentable lines: lines in actual diff changes only, with `added`, `changed`, and `deleted` status carried into stored comments and prompt output
- popup submit shortcut: `Cmd+Enter` on macOS, `Ctrl+Enter` elsewhere
- prompt template setting with `{{listOfComments}}`: application-scoped
- comment persistence: in-memory only for the current IDE session

## Settings

The plugin adds a settings page under `Tools > PatchPrompt`.

Default template:

```text
Fix these comments:

{{listOfComments}}

Return with the report when it is done.
```

Additional setting:

- `Show success confirmation after prompt insertion` is enabled by default and can be turned off either from Settings or directly from the success dialog.

## Development

The project uses:

- Kotlin
- Gradle Kotlin DSL
- IntelliJ Platform Gradle Plugin `2.x`

For local development on this machine, the build can target an installed JetBrains IDE via `LOCAL_IDE_PATH`. The commands below use the local WebStorm installation.

### Test

```bash
env JAVA_HOME=/Users/myroslavpasko/Applications/WebStorm.app/Contents/jbr/Contents/Home \
  LOCAL_IDE_PATH=/Users/myroslavpasko/Applications/WebStorm.app \
  ./gradlew test
```

### Build

```bash
env JAVA_HOME=/Users/myroslavpasko/Applications/WebStorm.app/Contents/jbr/Contents/Home \
  LOCAL_IDE_PATH=/Users/myroslavpasko/Applications/WebStorm.app \
  ./gradlew build
```

If `LOCAL_IDE_PATH` is not set, the Gradle build falls back to a downloaded IntelliJ Platform target.

### Package For The Current IDE

Build an installable plugin ZIP against the IDE you actually want to use:

```bash
env GRADLE_USER_HOME=.gradle-local \
  JAVA_HOME=/Users/myroslavpasko/Applications/WebStorm.app/Contents/jbr/Contents/Home \
  LOCAL_IDE_PATH=/Users/myroslavpasko/Applications/WebStorm.app \
  ./gradlew buildPlugin
```

You can also pass the IDE location as a Gradle property instead of an environment variable:

```bash
env GRADLE_USER_HOME=.gradle-local \
  JAVA_HOME=/Users/myroslavpasko/Applications/WebStorm.app/Contents/jbr/Contents/Home \
  ./gradlew -PlocalIdePath=/Users/myroslavpasko/Applications/WebStorm.app buildPlugin
```

The installable artifact is written to:

```text
build/distributions/patch-prompt-0.1.10.zip
```

Install it in your IDE with `Settings/Preferences > Plugins > gear icon > Install Plugin from Disk...`.

## Tests Included

- prompt generation
- stable prompt ordering
- blank comment filtering
- settings default value
- settings update behavior
- store upsert/remove/discard behavior
- adapter classification for supported vs unsupported diff viewers
- action-surface fallback selection for bottom vs toolbar placement
- popup shortcut text and compact action-panel font sizing
- terminal resolution fallback from selected frontend tabs to generic widget TTY accessors
- prompt settings persistence for the success-confirmation preference

## Known Limitations

- Some local side-by-side diff viewers may still be unsupported if the IDE does not expose changed-line ranges through the text diff APIs used by this plugin.
- Line status in prompts is limited to `added`, `changed`, and `deleted`; the plugin does not persist richer diff identities beyond the current open viewer context.
- Existing comments now stay reachable through a dedicated gutter message marker on changed lines, but the current packaged `main` build still needs manual re-verification in the IDE.
- Terminal insertion now tries the selected frontend terminal tab first, retries through the generic `TerminalWidget` TTY-accessor path when the frontend send path is unavailable, and still falls back to clipboard copy when no compatible active session exists. Active current-IDE terminal flows still need manual re-verification after this compatibility hardening.
- Review comments are not persisted across IDE restarts.
- Prompt submission to the terminal does not auto-send an Enter keystroke; it inserts/pastes the prompt content.

## Future Improvements

- wider local side-by-side diff viewer coverage across the remaining unsupported viewer variants
- stronger persistent comment markers if the current gutter indicator still proves too subtle in real diff views
- improved terminal session compatibility across current JetBrains terminal implementations
- richer diff context for renamed/deleted lines
- project-level review session persistence
- stronger sandbox/manual integration testing for diff UI behavior
