package com.igorgoulart.smartpos

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.igorgoulart.smartpos.data.EncryptedSessionStore
import com.igorgoulart.smartpos.data.Session
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class EncryptedSessionStoreTest {
    @Test
    fun sessionSurvivesStoreRecreationAndLogoutRemovesEncryptedFile() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = EncryptedSessionStore(context, "encrypted-store-test")
        val saved = Session("test@example.com", "secret-access-token", "secret-refresh-token", 2_000_000_000_000, 2_100_000_000_000)
        try {
            store.write(saved)
            val encrypted = File(context.noBackupFilesDir, "encrypted-store-test.enc").readBytes().decodeToString()
            assertFalse(encrypted.contains(saved.accessToken))
            assertFalse(encrypted.contains(saved.refreshToken))
            assertEquals(saved, EncryptedSessionStore(context, "encrypted-store-test").read())
            store.clear()
            assertNull(EncryptedSessionStore(context, "encrypted-store-test").read())
        } finally {
            store.clear()
        }
    }
}
