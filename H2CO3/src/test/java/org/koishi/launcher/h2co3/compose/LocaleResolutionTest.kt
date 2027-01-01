package org.koishi.launcher.h2co3.compose

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class LocaleResolutionTest {

    @Test
    fun explicitLanguageIndicesMapToExpectedLocales() {
        val system = Locale.FRANCE
        assertEquals(Locale.ENGLISH, H2LocaleState.resolveLocale(1, system))
        assertEquals(Locale.CHINA, H2LocaleState.resolveLocale(2, system))
        assertEquals(Locale("ru"), H2LocaleState.resolveLocale(3, system))
        assertEquals(Locale("pt", "BR"), H2LocaleState.resolveLocale(4, system))
        assertEquals(Locale("fa"), H2LocaleState.resolveLocale(5, system))
    }

    @Test
    fun systemIndexUsesProvidedSystemLocale() {
        val system = Locale.JAPAN
        assertEquals(system, H2LocaleState.resolveLocale(0, system))
    }
}
