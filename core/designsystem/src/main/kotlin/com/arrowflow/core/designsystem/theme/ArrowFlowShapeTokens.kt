package com.arrowflow.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Shape

/**
 * ArrowFlow shape tokens aligned with Design System Short §2.2 and UI Alignment §4:
 * pill (`999.dp`), small (`8.dp`), medium (`16.dp`), card (`24.dp`), popup (`28.dp`).
 */
@Immutable
public data class ArrowFlowShapeTokens(
    public val pillButton: Shape = RoundedCornerShape(GameTokens.Radius.pill),
    public val card: Shape = RoundedCornerShape(GameTokens.Radius.lg),
    public val cardLarge: Shape = RoundedCornerShape(GameTokens.Radius.lg),
    public val sheet: Shape = RoundedCornerShape(topStart = GameTokens.Radius.popup, topEnd = GameTokens.Radius.popup),
    public val dialog: Shape = RoundedCornerShape(GameTokens.Radius.popup),
    public val boardPanel: Shape = RoundedCornerShape(GameTokens.Radius.lg),
    public val chip: Shape = RoundedCornerShape(GameTokens.Radius.sm),
)

public val ArrowFlowShapeDefaults: ArrowFlowShapeTokens = ArrowFlowShapeTokens()

public val ArrowFlowShapes: Shapes =
    Shapes(
        extraSmall = RoundedCornerShape(GameTokens.Radius.sm),
        small = RoundedCornerShape(GameTokens.Radius.pill),
        medium = RoundedCornerShape(GameTokens.Radius.md),
        large = RoundedCornerShape(GameTokens.Radius.lg),
        extraLarge = RoundedCornerShape(GameTokens.Radius.popup),
    )
