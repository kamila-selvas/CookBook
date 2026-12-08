package com.example.cookbook.ui.contact

data class ContactUiState(
    val name: String = "",
    val nameError: String? = null,
    val email: String = "",
    val emailError: String? = null,
    val subject: String = "",
    val subjectError: String? = null,
    val message: String = "",
    val messageError: String? = null,
    val isSending: Boolean = false,
    val isSuccess: Boolean = false,
    val feedbackMessage: String? = null
)

sealed interface ContactEvent {
    data class LaunchEmailIntent(
        val recipient: String,
        val subject: String,
        val body: String
    ) : ContactEvent
    data class ShowMessage(val message: String) : ContactEvent
}
