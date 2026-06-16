package com.myrpasko.commentsplugin.settings

import kotlin.test.Test
import kotlin.test.assertEquals

class PromptSettingsServiceTest {
    @Test
    fun `default prefix is set`() {
        val service = PromptSettingsService()

        assertEquals(PromptSettingsService.DEFAULT_PROMPT_TEMPLATE, service.promptTemplate)
    }

    @Test
    fun `success popup is shown by default`() {
        val service = PromptSettingsService()

        assertEquals(true, service.showSuccessPopup)
    }

    @Test
    fun `custom template is stored`() {
        val service = PromptSettingsService()

        service.promptTemplate = "Review these:\n\n{{listOfComments}}\n\nDone."

        assertEquals("Review these:\n\n{{listOfComments}}\n\nDone.", service.promptTemplate)
    }

    @Test
    fun `blank template resets to default`() {
        val service = PromptSettingsService()

        service.promptTemplate = "   "

        assertEquals(PromptSettingsService.DEFAULT_PROMPT_TEMPLATE, service.promptTemplate)
    }

    @Test
    fun `template without placeholder appends the placeholder safely`() {
        val service = PromptSettingsService()

        service.promptTemplate = "Review these comments."

        assertEquals(
            "Review these comments.\n\n{{listOfComments}}",
            service.promptTemplate,
        )
    }

    @Test
    fun `success popup preference is stored`() {
        val service = PromptSettingsService()

        service.showSuccessPopup = false

        assertEquals(false, service.showSuccessPopup)
    }
}
