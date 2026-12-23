package off.kys.backtalk.presentation.activity

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import off.kys.backtalk.R
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.domain.use_case.SaveSharedContent
import off.kys.backtalk.share.ShareIntentParser
import off.kys.backtalk.util.WorkScheduler
import off.kys.backtalk.util.toast
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Headless share target: saves text and images shared from other apps directly to the journal.
 */
class ShareTargetActivity : ComponentActivity(), KoinComponent {

    private val saveSharedContent: SaveSharedContent by inject()
    private val preferences: BacktalkPreferences by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            finish()
            return
        }
        val content = ShareIntentParser.parse(intent)
        if (content == null) {
            finish()
            return
        }
        lifecycleScope.launch {
            saveSharedContent(content)
                .onSuccess { savedCount ->
                    if (savedCount > 0) {
                        WorkScheduler.scheduleReminders(
                            this@ShareTargetActivity,
                            preferences,
                            forceReplace = true
                        )
                        toast(R.string.share_target_saved)
                    }
                }
                .onFailure {
                    toast(R.string.share_target_failed)
                }
            finish()
        }
    }
}
