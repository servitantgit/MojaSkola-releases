package pl.mojaszkola.app

data class SyncDiagnostic(
    val accountLabel: String,
    val module: String,
    val code: String,
    val title: String,
    val message: String,
    val technicalDetails: String
)

object SyncDiagnosticCodes {
    const val EMPTY_RESPONSE = "001"
    const val SESSION_EXPIRED = "002"
    const val ACCESS_FORBIDDEN = "003"
    const val RATE_LIMITED = "004"
    const val LIBRUS_SERVER_ERROR = "005"
    const val TEMPORARILY_UNAVAILABLE = "006"
    const val INVALID_RESPONSE = "007"
    const val PARTIAL_SYNC = "008"
    const val LOCAL_STORAGE_ERROR = "009"
    const val INTERNAL_ERROR = "010"
}

object SyncDiagnosticCatalog {
    fun create(accountLabel: String, module: String, code: String, detail: String? = null): SyncDiagnostic {
        val entry = when (code) {
            SyncDiagnosticCodes.EMPTY_RESPONSE -> Triple("Порожня відповідь Librus", "Librus не передав очікуваних даних.", "EMPTY_RESPONSE")
            SyncDiagnosticCodes.SESSION_EXPIRED -> Triple("Потрібна повторна авторизація", "Сесію підтверджено як завершену. Локальні дані не видалено.", "AUTH_SESSION_EXPIRED; перевірка /Me підтвердила завершення сесії")
            SyncDiagnosticCodes.ACCESS_FORBIDDEN -> Triple("Librus відмовив у доступі", "Сервер повернув заборону доступу до цього розділу.", "HTTP 403")
            SyncDiagnosticCodes.RATE_LIMITED -> Triple("Забагато запитів до Librus", "Спробуйте синхронізацію пізніше.", "HTTP 429")
            SyncDiagnosticCodes.LIBRUS_SERVER_ERROR -> Triple("Помилка сервера Librus", "Сервер Librus тимчасово не може обробити запит.", "HTTP 5xx")
            SyncDiagnosticCodes.TEMPORARILY_UNAVAILABLE -> Triple("Не вдалося отримати дані", "Мережа або сервіс тимчасово недоступні. Збережені дані залишаються доступними.", "Репозиторій повернув Unavailable; точний HTTP-статус поточний шар даних не передає.")
            SyncDiagnosticCodes.INVALID_RESPONSE -> Triple("Не вдалося обробити відповідь", "Відповідь Librus має невідомий або непідтримуваний формат.", "Репозиторій повернув Unknown; тіло відповіді та персональні дані не записуються.")
            SyncDiagnosticCodes.PARTIAL_SYNC -> Triple("Оновлено не всі дані", "Частина розділів оновилася, частина залишилася з локального кешу.", "PARTIAL_SYNC")
            SyncDiagnosticCodes.LOCAL_STORAGE_ERROR -> Triple("Помилка локального сховища", "Не вдалося зберегти отримані дані на цьому пристрої.", "LOCAL_STORAGE_ERROR")
            else -> Triple("Внутрішня помилка MojaSzkola", "Застосунок не зміг завершити операцію синхронізації.", "INTERNAL_ERROR")
        }
        return SyncDiagnostic(accountLabel, module, code, entry.first, entry.second, detail?.let { "${entry.third}; $it" } ?: entry.third)
    }
}


internal fun clearSyncDiagnosticsForAccount(
    diagnostics: List<SyncDiagnostic>,
    accountLabel: String
): List<SyncDiagnostic> = diagnostics.filterNot { it.accountLabel == accountLabel }
