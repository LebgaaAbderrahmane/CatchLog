package com.lebgaa.catchlog

import android.app.Application
import android.content.Context
import androidx.annotation.VisibleForTesting

class CatchLogApplication : Application() {
    val container: AppContainer
        get() = AppGraphProvider.container(this)
}

/**
 * Single app graph provider. Tests replace the factory before launching an Activity
 * so screens and ViewModels use deterministic fakes without changing Activities.
 */
object AppGraphProvider {
    private val defaultFactory: (Context) -> AppContainer = { DefaultAppContainer(it) }

    private var factory: (Context) -> AppContainer = defaultFactory
    private var cached: AppContainer? = null

    @Synchronized
    fun container(context: Context): AppContainer {
        cached?.let { return it }
        val created = factory(context.applicationContext)
        cached = created
        return created
    }

    @VisibleForTesting
    @Synchronized
    fun installForTests(factory: (Context) -> AppContainer) {
        this.factory = factory
        cached = null
    }

    @VisibleForTesting
    @Synchronized
    fun reset() {
        factory = defaultFactory
        cached = null
    }
}
