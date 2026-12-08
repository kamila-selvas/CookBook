package com.example.cookbook

import com.example.cookbook.domain.model.UserSession
import com.example.cookbook.domain.repository.AuthRepository
import com.example.cookbook.domain.usecase.ObserveSessionExpiredUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ObserveSessionExpiredUseCaseTest {

    private class TestAuthRepository : AuthRepository {
        val sessionExpiredFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

        override suspend fun register(nombre: String, correo: String, password: String): Result<String> =
            Result.success("ok")

        override suspend fun login(correo: String, password: String): Result<UserSession> =
            Result.success(UserSession("token"))

        override fun logout() {}
        override fun isLoggedIn(): Boolean = true
        override fun getSession(): UserSession? = null
        override fun observeSessionExpired(): Flow<Unit> = sessionExpiredFlow
    }

    @Test
    fun observeSessionExpiredUseCase_propagatesExpiredEvents() = runTest {
        val repo = TestAuthRepository()
        val useCase = ObserveSessionExpiredUseCase(repo)

        var eventReceived = false
        val job = launch {
            useCase().collect {
                eventReceived = true
            }
        }

        runCurrent()
        repo.sessionExpiredFlow.emit(Unit)
        runCurrent()

        assertEquals(true, eventReceived)
        job.cancel()
    }
}
