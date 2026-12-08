package com.example.cookbook.domain.usecase

import com.example.cookbook.domain.repository.NotificationRepository
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

class GetFcmTokenUseCase @Inject constructor(
    private val notificationRepository: NotificationRepository
) {
    operator fun invoke(): String? = notificationRepository.getSavedFcmToken()

    fun observe(): StateFlow<String?> = notificationRepository.observeFcmToken()
}
