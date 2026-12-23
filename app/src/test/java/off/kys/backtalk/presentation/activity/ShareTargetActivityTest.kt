package off.kys.backtalk.presentation.activity

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.Runs
import io.mockk.unmockkObject
import io.mockk.verify
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.domain.model.SharedContent
import off.kys.backtalk.domain.use_case.SaveSharedContent
import off.kys.backtalk.util.WorkScheduler
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ShareTargetActivityTest {

    private val saveSharedContent: SaveSharedContent = mockk()
    private val preferences: BacktalkPreferences = mockk(relaxed = true)

    @Before
    fun setup() {
        mockkObject(WorkScheduler)
        every { WorkScheduler.scheduleReminders(any(), any(), any()) } just Runs
        startKoin {
            modules(
                module {
                    single { saveSharedContent }
                    single { preferences }
                }
            )
        }
        ShadowToast.reset()
    }

    @After
    fun tearDown() {
        stopKoin()
        unmockkObject(WorkScheduler)
    }

    private fun shareIntent(text: String): Intent =
        Intent(
            ApplicationProvider.getApplicationContext(),
            ShareTargetActivity::class.java
        ).apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }

    @Test
    fun `shared text is saved and the activity finishes with confirmation`() {
        coEvery { saveSharedContent(any()) } returns Result.success(1)

        val activity = Robolectric.buildActivity(ShareTargetActivity::class.java, shareIntent("hello"))
            .create()
            .get()

        coVerify { saveSharedContent(SharedContent("hello", emptyList())) }
        verify { WorkScheduler.scheduleReminders(activity, preferences, forceReplace = true) }
        assertTrue(activity.isFinishing)
        assertEquals("Saved to Backtalk", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `failed save shows an error and the activity finishes`() {
        coEvery { saveSharedContent(any()) } returns Result.failure(IOException("disk full"))

        val activity = Robolectric.buildActivity(ShareTargetActivity::class.java, shareIntent("hello"))
            .create()
            .get()

        assertTrue(activity.isFinishing)
        assertEquals("Could not save shared content", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `non share intent finishes without saving`() {
        val intent = Intent(
            ApplicationProvider.getApplicationContext(),
            ShareTargetActivity::class.java
        )

        val activity = Robolectric.buildActivity(ShareTargetActivity::class.java, intent)
            .create()
            .get()

        coVerify(exactly = 0) { saveSharedContent(any()) }
        assertTrue(activity.isFinishing)
    }
}
