package com.habitvault.app.presentation

import androidx.compose.ui.graphics.Color
import com.habitvault.app.presentation.common.contrastingContentColor
import com.habitvault.app.presentation.theme.TealPrimaryDark
import com.habitvault.app.presentation.theme.TealPrimaryLight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ContrastAndAccessibilityTest {

    @Test
    fun contrastingContentColorUsesDarkInkOnPastelDarkThemeAccentsAndWhiteOnDarkAccents() {
        // Light pastel dark-theme accents (including #8CD5C6) must never get white text/icons.
        val darkPastelTealInk = contrastingContentColor(TealPrimaryDark)
        assertNotEquals(Color.White, darkPastelTealInk)
        assertEquals(Color(0xFF101816), darkPastelTealInk)

        val darkPastelAmberInk = contrastingContentColor(Color(0xFFFFC15E))
        assertNotEquals(Color.White, darkPastelAmberInk)

        // Deep light-theme accents should receive crisp white text/icons.
        assertEquals(Color.White, contrastingContentColor(TealPrimaryLight))
        assertEquals(Color.White, contrastingContentColor(Color(0xFF1A5FB4)))
    }
}
