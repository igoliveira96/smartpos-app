package com.igorgoulart.smartpos

import android.app.Application
import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.os.LocaleList
import java.util.Locale
import androidx.test.runner.AndroidJUnitRunner
import dagger.hilt.android.testing.HiltTestApplication

class HiltTestRunner : AndroidJUnitRunner() {
    override fun newApplication(cl: ClassLoader?, className: String?, context: Context?): Application =
        super.newApplication(cl, HiltTestApplication::class.java.name, context)

    @Suppress("DEPRECATION")
    override fun callActivityOnCreate(activity: Activity, icicle: Bundle?) {
        // Legacy journey assertions use Portuguese. This changes only test-process
        // resources; locale tests supply their own configuration contexts.
        val resources = activity.resources
        val config = Configuration(resources.configuration).apply {
            setLocales(LocaleList(Locale.forLanguageTag("pt-BR")))
        }
        resources.updateConfiguration(config, resources.displayMetrics)
        super.callActivityOnCreate(activity, icicle)
    }
}
