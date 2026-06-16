package com.myrpasko.commentsplugin.model

enum class ReviewCommentLineStatus(
    val label: String,
) {
    ADDED("added"),
    CHANGED("changed"),
    DELETED("deleted");

    fun formatLineLabel(lineNumber: Int): String = "$lineNumber $label"

    companion object {
        fun fromLineLabel(lineLabel: String): ReviewCommentLineStatus {
            return entries.firstOrNull { status ->
                lineLabel.endsWith(" ${status.label}")
            } ?: CHANGED
        }
    }
}

data class ReviewComment(
    val id: String,
    val filePath: String,
    val lineNumber: Int,
    val lineLabel: String = ReviewCommentLineStatus.CHANGED.formatLineLabel(lineNumber),
    val commentText: String,
    val lineTextPreview: String? = null,
    val viewerKind: String? = null,
) {
    val lineStatus: ReviewCommentLineStatus
        get() = ReviewCommentLineStatus.fromLineLabel(lineLabel)
}
