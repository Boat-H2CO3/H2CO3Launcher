package org.koishi.launcher.h2co3.compose

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class LocaleResolutionTest {

    @Test
    fun explicitLanguageIndicesMapToExpectedLocales() {
        val system = Locale.FRANCE
        assertEquals(Locale.ENGLISH, H2CO3LocaleState.resolveLocale(1, system))
        assertEquals(Locale.CHINA, H2CO3LocaleState.resolveLocale(2, system))
        assertEquals(Locale("ru"), H2CO3LocaleState.resolveLocale(3, system))
        assertEquals(Locale("pt", "BR"), H2CO3LocaleState.resolveLocale(4, system))
        assertEquals(Locale("fa"), H2CO3LocaleState.resolveLocale(5, system))
    }

    @Test
    fun systemIndexUsesProvidedSystemLocale() {
        val system = Locale.JAPAN
        assertEquals(system, H2CO3LocaleState.resolveLocale(0, system))
    }
}
