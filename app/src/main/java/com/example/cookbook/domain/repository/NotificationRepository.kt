package com.example.cookbook.domain.repository

import kotlinx.coroutines.flow.StateFlow

interface NotificationRepository {
    fun createNotificationChannel()
    fun refreshFcmToken()
    fun saveFcmToken(token: String)
    fun getSavedFcmToken(): String?
    fun observeFcmToken(): StateFlow<String?>
}
