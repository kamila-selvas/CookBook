package com.example.cookbook

import android.app.Application
import com.example.cookbook.domain.usecase.InitializeNotificationsUseCase
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class CookBookApplication : Application() {

    @Inject
    lateinit var initializeNotificationsUseCase: InitializeNotificationsUseCase

    override fun onCreate() {
        super.onCreate()
        initializeNotificationsUseCase()
    }
}
