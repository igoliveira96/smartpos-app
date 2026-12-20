package com.igorgoulart.smartpos.ui

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources

/** A message is resolved when displayed, so retained state follows locale changes. */
data class UiText(@param:StringRes val resource: Int, val arguments: List<Any> = emptyList()) {
    fun resolve(resources: Resources): String = resources.getString(resource, *arguments.toTypedArray())

    @Composable
    fun asString(): String = resolve(LocalResources.current)
}
