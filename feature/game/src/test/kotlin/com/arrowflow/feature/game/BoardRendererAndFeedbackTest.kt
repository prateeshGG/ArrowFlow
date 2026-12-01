package com.arrowflow.feature.game

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.core.app.ApplicationProvider
import com.arrowflow.core.designsystem.component.ArrowBoardDirection
import com.arrowflow.core.designsystem.component.ArrowBoardUiModel
import com.arrowflow.core.designsystem.component.ArrowRenderCell
import com.arrowflow.core.designsystem.component.ArrowRenderModel
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.ColorblindMode
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BoardRendererAndFeedbackTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun composeCanvasBoardRendererRendersDenseBoardWithMinimap() {
        val board =
            ArrowBoardUiModel(
                width = 17,
                height = 17,
                arrows =
                    listOf(
                        ArrowRenderModel(
                            id = 1,
                            cells = listOf(ArrowRenderCell(0, 0), ArrowRenderCell(1, 0)),
                            headDir = ArrowBoardDirection.RIGHT,
                            colorIndex = 0,
                        ),
                    ),
            )

        composeRule.setContent {
            ArrowFlowTheme {
                ComposeCanvasBoardRenderer().Render(
                    board = board,
                    colorblindMode = ColorblindMode.DEFAULT,
                    escapingProgress = emptyMap(),
                    bumpedArrowId = null,
                    onArrowTap = {},
                    modifier = Modifier,
                )
            }
        }

        composeRule.onNodeWithContentDescription("Puzzle board with 1 arrows left").assertIsDisplayed()
    }

    @Test
    fun androidGameFeedbackDeclaresVibratePermissionAndRunsSafely() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val packageInfo =
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_PERMISSIONS,
            )
        assertThat(packageInfo.requestedPermissions?.toList()).contains(Manifest.permission.VIBRATE)

        val feedback = AndroidGameFeedback(context)
        feedback.playSlide(soundEnabled = false, hapticsEnabled = true)
        feedback.playBump(soundEnabled = false, hapticsEnabled = true)
        feedback.playWin(soundEnabled = false, hapticsEnabled = true)
    }
}
