package com.valency.octoprobe

import android.app.Application
import com.valency.octoprobe.state.AppSettings

/** 进程入口：尽早拿到 Application context，供设置与数据快照使用。 */
class OctoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppSettings.init(this)
    }
}