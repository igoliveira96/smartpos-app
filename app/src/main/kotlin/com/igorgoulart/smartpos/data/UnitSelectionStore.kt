package com.igorgoulart.smartpos.data

import android.content.Context
import androidx.core.content.edit

interface UnitSelectionStore {
    fun read(userId: String): String?
    fun write(userId: String, unitId: String?)
}

class LocalUnitSelectionStore(context: Context) : UnitSelectionStore {
    private val preferences = context.getSharedPreferences("unit_selection", Context.MODE_PRIVATE)

    override fun read(userId: String): String? = preferences.getString(userId, null)

    override fun write(userId: String, unitId: String?) {
        preferences.edit { putString(userId, unitId) }
    }
}
