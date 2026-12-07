package com.kaoyan.bell.core.di

import com.kaoyan.bell.core.domain.RescheduleUseCase
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Entry point to resolve dependencies inside manifest-registered receivers.
 *
 * Hilt cannot inject into BroadcastReceivers that the system instantiates from the
 * manifest (`@AndroidEntryPoint` only works for receivers registered with a Context),
 * so on a cold start — exactly the "app was killed" case alarms must survive —
 * the injected fields would be null and the re-arm would silently fail. Resolving via
 * [dagger.hilt.android.EntryPointAccessors] against the @HiltAndroidApp Application
 * works for manifest receivers on cold start.
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface SchedulingEntryPoint {
    fun rescheduleUseCase(): RescheduleUseCase
}
