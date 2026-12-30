package app.hued.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes

// What Material's own components (menus, dialogs, sheets) round their corners to: the same scale
// the app's components use, from HuedRadius.
val HuedShapes = Shapes(
    extraSmall = RoundedCornerShape(HuedRadius.small),
    small = RoundedCornerShape(HuedRadius.small),
    medium = RoundedCornerShape(HuedRadius.medium),
    large = RoundedCornerShape(HuedRadius.medium),
    extraLarge = RoundedCornerShape(HuedRadius.large),
)
