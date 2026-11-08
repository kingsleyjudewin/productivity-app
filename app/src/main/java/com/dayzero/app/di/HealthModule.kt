package com.dayzero.app.di

import com.dayzero.app.data.repo.ListenerRebinder
import com.dayzero.app.data.repo.MonitorControl
import com.dayzero.app.domain.health.HealthStore
import com.dayzero.app.health.AndroidListenerRebinder
import com.dayzero.app.health.SharedPrefsHealthStore
import com.dayzero.app.monitor.MonitorController
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class HealthModule {
    @Binds @Singleton abstract fun healthStore(impl: SharedPrefsHealthStore): HealthStore
    @Binds @Singleton abstract fun monitorControl(impl: MonitorController): MonitorControl
    @Binds @Singleton abstract fun listenerRebinder(impl: AndroidListenerRebinder): ListenerRebinder
}
