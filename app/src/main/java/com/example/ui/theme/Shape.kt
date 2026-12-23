package com.example.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

// Material 3 Expressive generous geometry constants
object EwShapes {
    val Pill = CircleShape
    val Panel = RoundedCornerShape(32.dp)
    val Sheet = RoundedCornerShape(32.dp)
    val Card = RoundedCornerShape(20.dp)
    val Chip = RoundedCornerShape(16.dp)
}

val EugeneWShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(32.dp),
    extraLarge = RoundedCornerShape(32.dp),
)
