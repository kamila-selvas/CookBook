package com.example.cookbook.domain.usecase

import com.example.cookbook.domain.repository.AuthRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveSessionExpiredUseCase @Inject constructor(
    private val authRepository: AuthRepository
) {
    operator fun invoke(): Flow<Unit> {
        return authRepository.observeSessionExpired()
    }
}
