package cn.edu.xyc.campus.walk

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import cn.edu.xyc.campus.data.local.ThemeStore
import cn.edu.xyc.campus.ui.anim.Motion
import cn.edu.xyc.campus.ui.theme.ThemeModeStore
import cn.edu.xyc.campus.walk.survey.SurveyScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Only in :app:assembleWalk. Opens the offline survey, never the production login flow. */
class WalkTestActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LaunchedEffect(Unit) {
                withContext(Dispatchers.IO) {
                    ThemeStore.init(applicationContext)
                    ThemeModeStore.init(applicationContext)
                    Motion.refresh(applicationContext)
                }
            }
            WalkTheme { toggle -> SurveyScreen(toggle) }
        }
    }
}
