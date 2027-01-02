package cn.edu.xyc.campus.ui.study

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import cn.edu.xyc.campus.R
import cn.edu.xyc.campus.ui.theme.isAppDarkTheme

/** Orbit 原图含主题描边、填色和光晕，不能用 Icon 的单色 tint。 */
internal enum class StudyArt(@DrawableRes val light: Int, @DrawableRes val dark: Int) {
    BOOK(R.drawable.app_study, R.drawable.app_study_dark),
    WEEK(R.drawable.app_zongce, R.drawable.app_zongce_dark),
    TIMER(R.drawable.study_timer, R.drawable.study_timer_dark),
    GOAL(R.drawable.study_goal, R.drawable.study_goal_dark),
    CALENDAR(R.drawable.study_calendar, R.drawable.study_calendar_dark),
    ELAPSED(R.drawable.study_elapsed, R.drawable.study_elapsed_dark),
    STREAK(R.drawable.study_streak, R.drawable.study_streak_dark),
    HISTORY(R.drawable.study_history, R.drawable.study_history_dark),
    DONE(R.drawable.study_done, R.drawable.study_done_dark),
    PAUSE(R.drawable.study_pause, R.drawable.study_pause_dark),
    SETTINGS(R.drawable.study_settings, R.drawable.study_settings_dark),
    BACK(R.drawable.study_back, R.drawable.study_back_dark),
    CLOSE(R.drawable.study_close, R.drawable.study_close_dark),
    DELETE(R.drawable.study_delete, R.drawable.study_delete_dark),
    ADD(R.drawable.study_add, R.drawable.study_add_dark),
    EDIT(R.drawable.study_edit, R.drawable.study_edit_dark),
}

@Composable
internal fun StudyIcon(art: StudyArt, modifier: Modifier, description: String? = null) {
    Image(painterResource(if (isAppDarkTheme()) art.dark else art.light), description, modifier)
}
