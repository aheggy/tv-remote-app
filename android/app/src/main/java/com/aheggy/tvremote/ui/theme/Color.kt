package com.aheggy.tvremote.ui.theme

import androidx.compose.ui.graphics.Color

val Purple80 = Color(0xFFD0BCFF)
val PurpleGrey80 = Color(0xFFCCC2DC)
val Pink80 = Color(0xFFEFB8C8)

val Purple40 = Color(0xFF6650a4)
val PurpleGrey40 = Color(0xFF625b71)
val Pink40 = Color(0xFF7D5260)
// The remote's own colors: dark background, dark gray keys, white icons, red only for Power.
// Everything is always at full brightness, also when no TV is connected (Final design v2).
object RemoteColors {
    val Background = Color(0xFF121214)
    val Key = Color(0xFF2A2A2E)        // every normal button
    val KeyLight = Color(0xFF3A3A40)   // the OK button, a bit lighter so it stands out
    val Icon = Color.White             // every icon and every word on a button
    val StatusText = Color(0xFFB0B0B8) // only the status line under the TV name is gray
    val Power = Color(0xFFE53935)
    val Connected = Color(0xFF43A047)
    val Disconnected = Color(0xFFE53935)
    // The four color buttons (A B C D)
    val Red = Color(0xFFE53935)
    val Green = Color(0xFF43A047)
    val Yellow = Color(0xFFFDD835)
    val Blue = Color(0xFF1E88E5)
}
