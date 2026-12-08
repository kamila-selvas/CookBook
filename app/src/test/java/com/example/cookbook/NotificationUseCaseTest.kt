package com.example.cookbook

import com.example.cookbook.domain.repository.NotificationRepository
import com.example.cookbook.domain.usecase.GetFcmTokenUseCase
import com.example.cookbook.domain.usecase.InitializeNotificationsUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationUseCaseTest {

    private class FakeNotificationRepository : NotificationRepository {
        var channelCreated = false
        var tokenRefreshed = false
        private val _token = MutableStateFlow<String?>(null)

        override fun createNotificationChannel() {
            channelCreated = true
        }

        override fun refreshFcmToken() {
            tokenRefreshed = true
        }

        override fun saveFcmToken(token: String) {
            _token.value = token
        }

        override fun getSavedFcmToken(): String? = _token.value

        override fun observeFcmToken(): StateFlow<String?> = _token
    }

    @Test
    fun initializeNotifications_createsChannelAndRefreshesToken() {
        val fakeRepo = FakeNotificationRepository()
        val useCase = InitializeNotificationsUseCase(fakeRepo)

        useCase()

        assertTrue(fakeRepo.channelCreated)
        assertTrue(fakeRepo.tokenRefreshed)
    }

    @Test
    fun getFcmToken_returnsLatestSavedToken() {
        val fakeRepo = FakeNotificationRepository()
        val useCase = GetFcmTokenUseCase(fakeRepo)

        fakeRepo.saveFcmToken("fcm-token-123")

        assertEquals("fcm-token-123", useCase())
        assertEquals("fcm-token-123", useCase.observe().value)
    }
}
