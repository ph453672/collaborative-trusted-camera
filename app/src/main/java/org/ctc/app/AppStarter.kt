package org.ctc.app


import android.app.Application
import org.ctc.app.auth.TokenWorker
import org.ctc.app.conf.apiKeycloakModule
import org.ctc.app.conf.backendApiModule
import org.ctc.app.conf.sharedPrefsModule
import org.ctc.app.crash.CrashReporter
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class AppStarter : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)

        startKoin {
            androidContext(this@AppStarter)
            modules(sharedPrefsModule, apiKeycloakModule, backendApiModule)
        }

        PermissionGate.register(this)

        TokenWorker.startPeriodicRefreshTokenTask(this)
    }
}
