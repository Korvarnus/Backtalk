package off.kys.backtalk.presentation.activity

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ShareTargetManifestTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `share intents resolve to the share target activity`() {
        val intents = listOf(
            Intent(Intent.ACTION_SEND).apply { type = "text/plain" },
            Intent(Intent.ACTION_SEND).apply { type = "image/jpeg" },
            Intent(Intent.ACTION_SEND_MULTIPLE).apply { type = "image/*" }
        )

        intents.forEach { intent ->
            val resolved = context.packageManager.resolveActivity(
                intent,
                PackageManager.MATCH_DEFAULT_ONLY
            )
            assertEquals(
                ShareTargetActivity::class.java.name,
                resolved?.activityInfo?.name
            )
        }
    }

}
