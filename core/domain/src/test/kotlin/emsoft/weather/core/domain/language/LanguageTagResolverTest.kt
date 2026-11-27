package emsoft.weather.core.domain.language

import kotlin.test.Test
import kotlin.test.assertEquals

class LanguageTagResolverTest {
    @Test
    fun `language with region is joined and normalized`() {
        assertEquals("pl-PL", LanguageTagResolver.resolve("pl", "PL"))
        assertEquals("en-GB", LanguageTagResolver.resolve("EN", "gb"))
    }

    @Test
    fun `language without region gets its default region`() {
        assertEquals("pl-PL", LanguageTagResolver.resolve("pl", ""))
        assertEquals("en-US", LanguageTagResolver.resolve("en", null))
        assertEquals("cs-CZ", LanguageTagResolver.resolve("cs", " "))
    }

    @Test
    fun `unknown language repeats its code as region`() {
        assertEquals("xx-XX", LanguageTagResolver.resolve("xx", null))
    }

    @Test
    fun `missing language falls back to English`() {
        assertEquals("en-US", LanguageTagResolver.resolve(null, "PL"))
        assertEquals("en-US", LanguageTagResolver.resolve("", ""))
    }
}
