package pl.mojaszkola.app

import org.junit.Assert.assertEquals
import org.junit.Test

class SyncDiagnosticCatalogTest {
    @Test
    fun sessionExpiryExplainsThatLocalDataIsPreserved() {
        val diagnostic = SyncDiagnosticCatalog.create("Дитина", "Оцінки", SyncDiagnosticCodes.SESSION_EXPIRED)
        assertEquals("002", diagnostic.code)
        assertEquals("Оцінки", diagnostic.module)
        assert(diagnostic.message.contains("Локальні дані не видалено"))
        assert(diagnostic.technicalDetails.contains("/Me"))
    }

    @Test
    fun unavailableAndUnknownHaveDifferentStableCodes() {
        val unavailable = SyncDiagnosticCatalog.create("Дитина", "Розклад", SyncDiagnosticCodes.TEMPORARILY_UNAVAILABLE)
        val unknown = SyncDiagnosticCatalog.create("Дитина", "Розклад", SyncDiagnosticCodes.INVALID_RESPONSE)
        assertEquals("006", unavailable.code)
        assertEquals("007", unknown.code)
        assert(unavailable.technicalDetails.contains("Unavailable"))
        assert(unknown.technicalDetails.contains("Unknown"))
    }

    @Test
    fun httpSpecificCodesAreStable() {
        assertEquals("003", SyncDiagnosticCatalog.create("", "", SyncDiagnosticCodes.ACCESS_FORBIDDEN).code)
        assertEquals("004", SyncDiagnosticCatalog.create("", "", SyncDiagnosticCodes.RATE_LIMITED).code)
        assertEquals("005", SyncDiagnosticCatalog.create("", "", SyncDiagnosticCodes.LIBRUS_SERVER_ERROR).code)
    }
}
