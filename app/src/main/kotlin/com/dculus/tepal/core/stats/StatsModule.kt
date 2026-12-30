package com.dculus.tepal.core.stats

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class StatsModule {
    @Binds
    abstract fun consent(controller: ConsentController): StatsConsent
}
