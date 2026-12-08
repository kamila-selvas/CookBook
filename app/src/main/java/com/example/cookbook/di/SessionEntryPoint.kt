package com.example.cookbook.di

import com.example.cookbook.domain.usecase.ObserveSessionExpiredUseCase
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface SessionEntryPoint {
    fun observeSessionExpiredUseCase(): ObserveSessionExpiredUseCase
}
