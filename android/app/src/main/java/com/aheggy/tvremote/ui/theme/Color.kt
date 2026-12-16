package com.aheggy.tvremote.ui.theme

import androidx.compose.ui.graphics.Color

val Purple80 = Color(0xFFD0BCFF)
val PurpleGrey80 = Color(0xFFCCC2DC)
val Pink80 = Color(0xFFEFB8C8)

val Purple40 = Color(0xFF6650a4)
val PurpleGrey40 = Color(0xFF625b71)
val Pink40 = Color(0xFF7D5260)
// The remote's own colors: dark background, dark gray keys, white icons, red only for Power.
object RemoteColors {
    val Background = Color(0xFF101012)
    val Key = Color(0xFF2B2B30)        // every normal button
    val KeyLight = Color(0xFF3A3A41)   // the OK button, a bit lighter so it stands out
    val Icon = Color.White
    val Power = Color(0xFFE53935)
    val Connected = Color(0xFF43A047)
    val Disconnected = Color(0xFFE53935)
    // The four color buttons (A B C D)
    val Red = Color(0xFFE53935)
    val Green = Color(0xFF43A047)
    val Yellow = Color(0xFFFDD835)
    val Blue = Color(0xFF1E88E5)
}
