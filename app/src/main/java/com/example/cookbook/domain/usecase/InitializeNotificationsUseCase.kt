package com.example.cookbook.domain.usecase

import com.example.cookbook.domain.repository.NotificationRepository
import javax.inject.Inject

class InitializeNotificationsUseCase @Inject constructor(
    private val notificationRepository: NotificationRepository
) {
    operator fun invoke() {
        notificationRepository.createNotificationChannel()
        notificationRepository.refreshFcmToken()
    }
}
