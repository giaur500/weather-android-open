package emsoft.weather.core.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CustomBackendIdsTest {

    @Test
    fun `builds normalized versioned custom ids without colliding with built-ins`() {
        val v1 = CustomBackendIds.create("OpenMeteo", "1.0.0")
        val v2 = CustomBackendIds.create("openmeteo", "1.1.0")

        assertEquals(BackendId("custom:openmeteo@1.0.0"), v1)
        assertEquals(BackendId("custom:openmeteo@1.1.0"), v2)
        assertTrue(CustomBackendIds.isCustom(v1))
        assertFalse(CustomBackendIds.isCustom(BackendId("openmeteo")))
        assertFalse(v1 == v2)
    }

    @Test
    fun `rejects unsafe or empty manifest id and version segments`() {
        assertFailsWith<IllegalArgumentException> { CustomBackendIds.create("", "1.0.0") }
        assertFailsWith<IllegalArgumentException> { CustomBackendIds.create("../evil", "1.0.0") }
        assertFailsWith<IllegalArgumentException> { CustomBackendIds.create("openmeteo", "1.0/2") }
        assertFailsWith<IllegalArgumentException> { CustomBackendIds.create("open meteo", "1.0.0") }
    }
}
