package io.github.danix29.irontier.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.danix29.irontier.BuildConfig
import io.github.danix29.irontier.data.update.InstallListener
import io.github.danix29.irontier.data.update.InstalledApp
import io.github.danix29.irontier.data.update.MlDsaReleaseKey
import io.github.danix29.irontier.data.update.PackageApkInstaller
import io.github.danix29.irontier.data.update.ReleaseSource
import io.github.danix29.irontier.data.update.SelfUpdater
import io.github.danix29.irontier.data.update.UpdatePreferences
import io.github.danix29.irontier.domain.update.AppUpdater
import io.github.danix29.irontier.domain.update.AppVersion
import java.io.File
import java.time.Clock
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import okhttp3.HttpUrl
import okhttp3.OkHttpClient

@Module
@InstallIn(SingletonComponent::class)
internal object UpdateModule {
    @Provides
    @Singleton
    fun updater(
        @ApplicationContext context: Context,
        client: OkHttpClient,
        baseUrl: HttpUrl,
        installer: PackageApkInstaller,
        preferences: UpdatePreferences,
        @ApplicationScope scope: CoroutineScope,
        clock: Clock,
    ): SelfUpdater = SelfUpdater(
        InstalledApp(
            AppVersion(BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME),
            // A debug build can only be replaced by another one, and only a development server has them.
            isUpdatable = !BuildConfig.DEBUG || !baseUrl.isHttps,
        ),
        ReleaseSource(client, baseUrl),
        MlDsaReleaseKey(BuildConfig.RELEASE_KEY),
        installer,
        preferences,
        File(context.cacheDir, "update"),
        scope,
        clock,
    )

    @Provides
    fun appUpdater(updater: SelfUpdater): AppUpdater = updater

    @Provides
    fun installListener(updater: SelfUpdater): InstallListener = updater
}
