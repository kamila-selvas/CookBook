package com.example.cookbook.ui.contact

import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cookbook.data.local.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ContactViewModel @Inject constructor(
    private val sessionManager: SessionManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ContactUiState(
            name = sessionManager.getUserName().orEmpty(),
            email = sessionManager.getUserEmail().orEmpty()
        )
    )
    val uiState: StateFlow<ContactUiState> = _uiState.asStateFlow()

    private val _events = Channel<ContactEvent>(Channel.BUFFERED)
    val events: Flow<ContactEvent> = _events.receiveAsFlow()

    fun onNameChange(newName: String) {
        _uiState.update { it.copy(name = newName, nameError = null) }
    }

    fun onEmailChange(newEmail: String) {
        _uiState.update { it.copy(email = newEmail, emailError = null) }
    }

    fun onSubjectChange(newSubject: String) {
        _uiState.update { it.copy(subject = newSubject, subjectError = null) }
    }

    fun onMessageChange(newMessage: String) {
        _uiState.update { it.copy(message = newMessage, messageError = null) }
    }

    fun submit() {
        val current = _uiState.value
        val nameTrimmed = current.name.trim()
        val emailTrimmed = current.email.trim()
        val subjectTrimmed = current.subject.trim()
        val messageTrimmed = current.message.trim()

        var hasError = false
        var nameErr: String? = null
        var emailErr: String? = null
        var subjectErr: String? = null
        var messageErr: String? = null

        if (nameTrimmed.isEmpty()) {
            nameErr = "El nombre es obligatorio"
            hasError = true
        } else if (nameTrimmed.length < 2) {
            nameErr = "El nombre debe tener al menos 2 caracteres"
            hasError = true
        }

        if (emailTrimmed.isEmpty()) {
            emailErr = "El correo electrónico es obligatorio"
            hasError = true
        } else if (!Patterns.EMAIL_ADDRESS.matcher(emailTrimmed).matches()) {
            emailErr = "Ingresa un correo electrónico válido"
            hasError = true
        }

        if (subjectTrimmed.isEmpty()) {
            subjectErr = "El asunto es obligatorio"
            hasError = true
        } else if (subjectTrimmed.length < 3) {
            subjectErr = "El asunto debe tener al menos 3 caracteres"
            hasError = true
        }

        if (messageTrimmed.isEmpty()) {
            messageErr = "El mensaje es obligatorio"
            hasError = true
        } else if (messageTrimmed.length < 10) {
            messageErr = "El mensaje debe contener al menos 10 caracteres"
            hasError = true
        }

        if (hasError) {
            _uiState.update {
                it.copy(
                    nameError = nameErr,
                    emailError = emailErr,
                    subjectError = subjectErr,
                    messageError = messageErr
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSending = true) }

            val bodyText = buildString {
                appendLine("Mensaje de contacto de CookBook:")
                appendLine("De: $nameTrimmed <$emailTrimmed>")
                appendLine("Asunto: $subjectTrimmed")
                appendLine()
                appendLine("Mensaje:")
                appendLine(messageTrimmed)
            }

            _uiState.update {
                it.copy(
                    isSending = false,
                    isSuccess = true,
                    feedbackMessage = "Preparando cliente de correo para enviar..."
                )
            }

            _events.send(
                ContactEvent.LaunchEmailIntent(
                    recipient = "soporte@cookbook.app",
                    subject = "[CookBook Soporte] $subjectTrimmed",
                    body = bodyText
                )
            )
        }
    }
}
