package com.example.cookbook.data.repository

import com.example.cookbook.data.messaging.CookBookNotificationHelper
import com.example.cookbook.data.messaging.FcmTokenManager
import com.example.cookbook.domain.repository.NotificationRepository
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationRepositoryImpl @Inject constructor(
    private val notificationHelper: CookBookNotificationHelper,
    private val fcmTokenManager: FcmTokenManager
) : NotificationRepository {

    override fun createNotificationChannel() {
        notificationHelper.createNotificationChannel()
    }

    override fun refreshFcmToken() {
        fcmTokenManager.fetchCurrentToken()
    }

    override fun saveFcmToken(token: String) {
        fcmTokenManager.saveToken(token)
    }

    override fun getSavedFcmToken(): String? {
        return fcmTokenManager.getSavedToken()
    }

    override fun observeFcmToken(): StateFlow<String?> {
        return fcmTokenManager.tokenFlow
    }
}
