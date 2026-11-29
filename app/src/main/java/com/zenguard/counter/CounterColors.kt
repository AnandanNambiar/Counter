package com.zenguard.counter

import androidx.compose.ui.graphics.Color

val counterPalette = listOf(
    Color(0xFFE57373), // red
    Color(0xFFFFB74D), // orange
    Color(0xFFFFD54F), // yellow
    Color(0xFF81C784), // green
    Color(0xFF4DB6AC), // teal
    Color(0xFF64B5F6), // blue
    Color(0xFF9575CD), // purple
    Color(0xFFF06292)  // pink
)

fun counterColor(index: Int): Color = counterPalette[index.mod(counterPalette.size)]