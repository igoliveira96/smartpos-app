package com.igorgoulart.smartpos.data

interface UnitSelectionStore {
    fun read(userId: String): String?
    fun write(userId: String, unitId: String?)
}
