package dev.cairn.agent.shared.vault

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SafVaultGatewayTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun `sans vault choisi ou sans permission persistee, l'erreur est typee`() = runTest {
        val none = SafVaultGateway(context) { null }
        assertTrue(runCatching { none.listNotes() }.exceptionOrNull() is VaultNotConfigured)

        val revoked = SafVaultGateway(context) { Uri.parse("content://provider/tree/vault") }
        assertTrue(runCatching { revoked.fileNames(INBOX) }.exceptionOrNull() is VaultPermissionLost)
    }
}
