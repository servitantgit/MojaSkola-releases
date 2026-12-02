package pl.mojaszkola.app

import android.os.Bundle
import android.view.autofill.AutofillManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import pl.mojaszkola.app.protocol.LibrusClassResult
import pl.mojaszkola.app.protocol.LibrusLoginRejectedException
import pl.mojaszkola.app.protocol.LibrusSessionNotEstablishedException
import pl.mojaszkola.app.protocol.LibrusProfileResult
import pl.mojaszkola.app.protocol.LibrusGradesResult
import pl.mojaszkola.app.protocol.LibrusGrade
import pl.mojaszkola.app.protocol.LibrusHomework
import pl.mojaszkola.app.protocol.LibrusHomeworkResult
import pl.mojaszkola.app.protocol.LibrusHomeworkRepository
import pl.mojaszkola.app.protocol.LibrusTimetableResult
import pl.mojaszkola.app.protocol.LibrusTimetableWeek
import pl.mojaszkola.app.protocol.SessionRestoreResult
import pl.mojaszkola.app.protocol.isUsableForAccountSwitch
import pl.mojaszkola.app.data.LibrusAccountRegistrySnapshot
import pl.mojaszkola.app.update.AppUpdateCheckResult
import pl.mojaszkola.app.update.AppUpdateContent
import pl.mojaszkola.app.update.AppUpdateDownloadState
import pl.mojaszkola.app.update.AppUpdateManager
import pl.mojaszkola.app.update.AppUpdateRelease

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as MojaSzkolaApplication).appContainer
        val switchPreferences = getSharedPreferences("librus_account_switch", MODE_PRIVATE)
        val appUpdateManager = AppUpdateManager(applicationContext)
        setContent {
            MojaSzkolaApp(
                onRestoreSession = {
                    withContext(Dispatchers.IO) {
                        container.restoreActiveLibrusAccount().second.let { result ->
                            if (container.librusAccountRegistry.snapshot().activeAccountId == null) {
                                container.librusAuthenticationCoordinator.restoreAndValidateSession()
                            } else result
                        }
                    }
                },
                onLogout = {
                    withContext(Dispatchers.IO) {
                        val activeId = container.librusAccountRegistry.snapshot().activeAccountId
                        if (activeId == null) container.logoutLibrus() else container.logoutLibrusAccount(activeId)
                        LibrusAutoRefreshScheduler.schedule(applicationContext, null)
                    }
                },
                onRemoveAccount = { accountId ->
                    withContext(Dispatchers.IO) {
                        container.removeLibrusAccount(accountId)
                        LibrusAutoRefreshScheduler.schedule(
                            applicationContext,
                            container.librusAccountRegistry.snapshot().activeAccountId
                        )
                    }
                },
                onAccountSnapshot = {
                    withContext(Dispatchers.IO) { container.librusAccountRegistry.snapshot() }
                },
                onLoadCachedDashboard = { accountId, weekStart ->
                    withContext(Dispatchers.IO) { container.loadCachedLibrusDashboard(accountId, weekStart) }
                },
                initialRefreshOnAccountSwitch = switchPreferences.getBoolean("refresh_on_switch", false),
                onSetRefreshOnAccountSwitch = { enabled ->
                    switchPreferences.edit().putBoolean("refresh_on_switch", enabled).apply()
                },
                onSelectAccount = { accountId ->
                    withContext(Dispatchers.IO) {
                        container.selectLibrusAccount(accountId).also { result ->
                            if (result.isUsableForAccountSwitch()) {
                                LibrusAutoRefreshScheduler.schedule(applicationContext, accountId)
                            }
                        }
                    }
                },
                onLoadProfile = {
                    withContext(Dispatchers.IO) {
                        val id = container.librusAccountRegistry.snapshot().activeAccountId
                        if (id == null) container.loadLibrusProfile() else {
                            container.loadLibrusProfile(id).also { result ->
                                if (result is LibrusProfileResult.Success) {
                                    result.profile.displayName?.let { container.updateLibrusAccountDisplayName(id, it) }
                                }
                            }
                        }
                    }
                },
                onLoadGrades = {
                    withContext(Dispatchers.IO) {
                        val id = container.librusAccountRegistry.snapshot().activeAccountId
                        if (id == null) container.loadLibrusGrades() else container.loadLibrusGrades(id)
                    }
                },
                onLoadHomework = { teacherSubjects ->
                    withContext(Dispatchers.IO) {
                        val id = container.librusAccountRegistry.snapshot().activeAccountId
                        if (id == null) container.loadLibrusHomework(teacherSubjects) else container.loadLibrusHomework(id, teacherSubjects)
                    }
                },
                onLoadClass = {
                    withContext(Dispatchers.IO) {
                        val id = container.librusAccountRegistry.snapshot().activeAccountId
                        if (id == null) container.loadLibrusClass() else container.loadLibrusClass(id)
                    }
                },
                onLoadTimetable = { weekStart ->
                    withContext(Dispatchers.IO) {
                        val id = container.librusAccountRegistry.snapshot().activeAccountId
                        if (id == null) container.loadLibrusTimetable(weekStart) else container.loadLibrusTimetable(id, weekStart)
                    }
                },
                onDashboardFreshness = { weekStart ->
                    withContext(Dispatchers.IO) {
                        val activeId = container.librusAccountRegistry.snapshot().activeAccountId
                        LibrusAutoRefreshScheduler.schedule(applicationContext, activeId)
                        container.dashboardFreshness(activeId, weekStart)
                    }
                },
                initialAutoRefreshHours = LibrusAutoRefreshScheduler.intervalHours(applicationContext),
                onSetAutoRefreshHours = { hours ->
                    withContext(Dispatchers.IO) {
                        LibrusAutoRefreshScheduler.setIntervalHours(
                            applicationContext, hours, container.librusAccountRegistry.snapshot().activeAccountId
                        )
                    }
                },
                onLogin = { login, password ->
                    withContext(Dispatchers.IO) {
                        container.loginLibrusAccount(login, password).also {
                            LibrusAutoRefreshScheduler.schedule(applicationContext, it)
                        }
                    }
                },
                onCheckAppUpdate = { appUpdateManager.checkForUpdate(BuildConfig.VERSION_NAME) },
                onStartAppUpdateDownload = { release ->
                    withContext(Dispatchers.IO) { appUpdateManager.startDownload(release) }
                },
                onAppUpdateDownloadState = {
                    withContext(Dispatchers.IO) { appUpdateManager.downloadState() }
                },
                onInstallAppUpdate = { appUpdateManager.openInstaller(this@MainActivity) }
            )
        }
    }
}

@Composable
private fun MojaSzkolaApp(
    onRestoreSession: suspend () -> SessionRestoreResult,
    onLogout: suspend () -> Unit,
    onRemoveAccount: suspend (String) -> Unit,
    onAccountSnapshot: suspend () -> LibrusAccountRegistrySnapshot,
    onLoadCachedDashboard: suspend (String, String) -> CachedLibrusDashboard,
    initialRefreshOnAccountSwitch: Boolean,
    onSetRefreshOnAccountSwitch: (Boolean) -> Unit,
    onSelectAccount: suspend (String) -> SessionRestoreResult,
    onLoadProfile: suspend () -> LibrusProfileResult,
    onLoadGrades: suspend () -> LibrusGradesResult,
    onLoadHomework: suspend (Map<String, String>) -> LibrusHomeworkResult,
    onLoadClass: suspend () -> LibrusClassResult,
    onLoadTimetable: suspend (String) -> LibrusTimetableResult,
    onDashboardFreshness: suspend (String) -> Map<String, Long?>,
    initialAutoRefreshHours: Int,
    onSetAutoRefreshHours: suspend (Int) -> Unit,
    onLogin: suspend (String, String) -> Unit,
    onCheckAppUpdate: suspend () -> AppUpdateCheckResult,
    onStartAppUpdateDownload: suspend (AppUpdateRelease) -> AppUpdateDownloadState,
    onAppUpdateDownloadState: suspend () -> AppUpdateDownloadState?,
    onInstallAppUpdate: () -> String?
) {
    val autofillManager = LocalContext.current.getSystemService(AutofillManager::class.java)
    var login by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var diagnosticMessage by remember { mutableStateOf<String?>(null) }
    fun reportStatus(message: String) {
        if (listOf("не вдалося", "тимчасово недоступ", "не розпізнати", "завершилася").any { message.contains(it, ignoreCase = true) }) {
            diagnosticMessage = message
        }
    }
    var authenticated by remember { mutableStateOf(false) }
    var dashboardTab by remember { mutableIntStateOf(0) }
    var selectedHomeworkKind by remember { mutableStateOf("homework") }
    var addingAccount by remember { mutableStateOf(false) }
    var accounts by remember { mutableStateOf<List<pl.mojaszkola.app.data.LibrusAccountEntry>>(emptyList()) }
    var activeAccountId by remember { mutableStateOf<String?>(null) }
    var pendingAccountRemoval by remember { mutableStateOf<pl.mojaszkola.app.data.LibrusAccountEntry?>(null) }
    var restoreChecking by remember { mutableStateOf(true) }
    var restoredLocally by remember { mutableStateOf(false) }
    var restoredStatus by remember { mutableStateOf<String?>(null) }
    var profileStatus by remember { mutableStateOf<String?>(null) }
    var profileLoading by remember { mutableStateOf(false) }
    var grades by remember { mutableStateOf<List<LibrusGrade>>(emptyList()) }
    var gradesStatus by remember { mutableStateOf<String?>(null) }
    var gradesLoading by remember { mutableStateOf(false) }
    var homework by remember { mutableStateOf<List<LibrusHomework>>(emptyList()) }
    var homeworkStatus by remember { mutableStateOf<String?>(null) }
    var homeworkLoading by remember { mutableStateOf(false) }
    var classStatus by remember { mutableStateOf<String?>(null) }
    var timetable by remember { mutableStateOf<LibrusTimetableWeek?>(null) }
    var timetableLoading by remember { mutableStateOf(false) }
    var timetableStatus by remember { mutableStateOf<String?>(null) }
    var dashboardFreshness by remember { mutableStateOf<Map<String, Long?>>(emptyMap()) }
    var refreshingAll by remember { mutableStateOf(false) }
    var autoRefreshHours by remember { mutableIntStateOf(initialAutoRefreshHours) }
    var refreshOnAccountSwitch by remember { mutableStateOf(initialRefreshOnAccountSwitch) }
    var appUpdateCheckResult by remember { mutableStateOf<AppUpdateCheckResult?>(null) }
    var appUpdateDownloadState by remember { mutableStateOf<AppUpdateDownloadState?>(null) }
    var appUpdateChecking by remember { mutableStateOf(false) }
    var appUpdateStartingDownload by remember { mutableStateOf(false) }
    var appUpdateInstallMessage by remember { mutableStateOf<String?>(null) }
    val currentWeekStart = remember { LocalDate.now().with(DayOfWeek.MONDAY).toString() }
    var weekStart by remember { mutableStateOf(currentWeekStart) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        try {
            val accountSnapshot = onAccountSnapshot()
            accounts = accountSnapshot.accounts
            activeAccountId = accountSnapshot.activeAccountId
            when (onRestoreSession()) {
                SessionRestoreResult.RestoredAndValidated -> {
                    authenticated = true
                    val profileAuthorized = loadProfile(onLoadProfile, { profileStatus = it; reportStatus(it) }, { profileLoading = it }) {
                        diagnosticMessage = "Запит до Librus повернув HTTP 401 (Unauthorized). Сесія не видаляється автоматично. Перевірте доступ до цього облікового запису."
                    }
                    val refreshedAccountSnapshot = onAccountSnapshot()
                    accounts = refreshedAccountSnapshot.accounts
                    if (profileAuthorized) {
                        val classAuthorized = loadClass(onLoadClass, { profileLoading = it }, { classStatus = it; reportStatus(it) }) {
                            diagnosticMessage = "Запит до Librus повернув HTTP 401 (Unauthorized). Обліковий запис і збережена сесія залишені на пристрої."
                        }
                        if (classAuthorized) loadTimetable(onLoadTimetable, weekStart, { timetableLoading = it }, { timetable = it }, { timetableStatus = it; reportStatus(it) }) {
                            diagnosticMessage = "Запит до Librus повернув HTTP 401 (Unauthorized). Обліковий запис і збережена сесія залишені на пристрої."
                        }
                        if (authenticated) loadGrades(onLoadGrades, { gradesLoading = it }, { grades = it }, { gradesStatus = it; reportStatus(it) }) {
                            diagnosticMessage = "Запит до Librus повернув HTTP 401 (Unauthorized). Обліковий запис і збережена сесія залишені на пристрої."
                        }
                        if (authenticated) loadHomework(onLoadHomework, loadTeacherSubjectsForHomework(onLoadTimetable, currentWeekStart, timetable), { homeworkLoading = it }, { homework = it }, { homeworkStatus = it; reportStatus(it) }) {
                            diagnosticMessage = "Запит до Librus повернув HTTP 401 (Unauthorized). Обліковий запис і збережена сесія залишені на пристрої."
                        }
                    }
                }
                SessionRestoreResult.RestoredLocally -> {
                    authenticated = true
                    restoredLocally = true
                    restoredStatus = "Сесію відновлено локально, серверну перевірку не виконано."
                }
                SessionRestoreResult.SessionValidationUnavailable -> {
                    authenticated = true
                    restoredLocally = true
                    restoredStatus = "Librus тимчасово недоступний. Збережена сесія залишилася на пристрої, але її чинність не підтверджено."
                }
                SessionRestoreResult.SessionValidationUnknown -> {
                    authenticated = true
                    restoredLocally = true
                    restoredStatus = "Відповідь Librus не дозволила підтвердити сесію. Збережені дані не видалено."
                }
                SessionRestoreResult.SessionExpired -> errorMessage = "Сесія Librus завершилася. Увійдіть знову."
                SessionRestoreResult.NoSavedSession -> Unit
                SessionRestoreResult.CatalogUnavailable -> errorMessage =
                    "Не вдалося перевірити збережену сесію: каталог протоколу недоступний."
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            errorMessage = "Не вдалося відновити сесію Librus."
        } finally {
            if (authenticated) dashboardFreshness = onDashboardFreshness(weekStart)
            restoreChecking = false
        }
    }

    LaunchedEffect(dashboardTab) {
        if (dashboardTab == 4) {
            appUpdateDownloadState = onAppUpdateDownloadState()
            if (appUpdateCheckResult == null) {
                appUpdateChecking = true
                try {
                    appUpdateCheckResult = onCheckAppUpdate()
                } finally {
                    appUpdateChecking = false
                }
            }
        }
    }

    LaunchedEffect(dashboardTab, (appUpdateDownloadState as? AppUpdateDownloadState.Downloading)?.id) {
        if (dashboardTab == 4 && appUpdateDownloadState is AppUpdateDownloadState.Downloading) {
            while (true) {
                delay(1000)
                val latest = onAppUpdateDownloadState()
                appUpdateDownloadState = latest
                if (latest !is AppUpdateDownloadState.Downloading) break
            }
        }
    }

    MaterialTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Scaffold(
                bottomBar = {
                    if (!restoreChecking && authenticated) {
                        Column {
                            if (dashboardTab == 3) {
                                HomeworkTypeSwitcher(
                                    items = homework,
                                    selectedKind = selectedHomeworkKind,
                                    onSelected = { selectedHomeworkKind = it }
                                )
                            }
                            DashboardNavigationBar(
                                selectedTab = dashboardTab,
                                onTabSelected = { dashboardTab = it }
                            )
                        }
                    }
                }
            ) { contentPadding ->
            Column(
                Modifier.fillMaxSize().padding(contentPadding).verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("MojaSzkola", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(24.dp))
                if (restoreChecking) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Перевірка збереженої сесії…")
                } else if (authenticated) {
                    if (dashboardTab == 4) {
                    accounts.forEachIndexed { index, account ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                        Button(
                            modifier = Modifier.weight(1f),
                            enabled = !loading && account.accountId != activeAccountId,
                            onClick = {
                                loading = true
                                scope.launch {
                                    try {
                                        val restoreResult = onSelectAccount(account.accountId)
                                        when (restoreResult) {
                                            SessionRestoreResult.RestoredAndValidated,
                                            SessionRestoreResult.SessionValidationUnavailable,
                                            SessionRestoreResult.SessionValidationUnknown,
                                            SessionRestoreResult.RestoredLocally -> {
                                                activeAccountId = account.accountId
                                                restoredLocally = false
                                                restoredStatus = null
                                                profileStatus = null
                                                classStatus = null
                                                timetable = null
                                                timetableStatus = null
                                                grades = emptyList()
                                                gradesStatus = null
                                                homework = emptyList()
                                                homeworkStatus = null
                                                authenticated = true
                                                val refreshedAccountSnapshot = onAccountSnapshot()
                                                accounts = refreshedAccountSnapshot.accounts
                                                activeAccountId = refreshedAccountSnapshot.activeAccountId
                                                if (refreshOnAccountSwitch) {
                                                    val profileAuthorized = loadProfile(onLoadProfile, { profileStatus = it; reportStatus(it) }, { profileLoading = it }) {
                                                        diagnosticMessage = "Librus повернув HTTP 401. Перевірте сесію цього облікового запису."
                                                    }
                                                    if (profileAuthorized) {
                                                        val classAuthorized = loadClass(onLoadClass, { profileLoading = it }, { classStatus = it; reportStatus(it) }) {
                                                            diagnosticMessage = "Librus повернув HTTP 401. Перевірте сесію цього облікового запису."
                                                        }
                                                        if (classAuthorized) loadTimetable(onLoadTimetable, weekStart, { timetableLoading = it }, { timetable = it }, { timetableStatus = it; reportStatus(it) }) {
                                                            diagnosticMessage = "Librus повернув HTTP 401. Перевірте сесію цього облікового запису."
                                                        }
                                                        if (authenticated) loadGrades(onLoadGrades, { gradesLoading = it }, { grades = it }, { gradesStatus = it; reportStatus(it) }) {
                                                            diagnosticMessage = "Librus повернув HTTP 401. Перевірте сесію цього облікового запису."
                                                        }
                                                        if (authenticated) loadHomework(onLoadHomework, loadTeacherSubjectsForHomework(onLoadTimetable, currentWeekStart, timetable), { homeworkLoading = it }, { homework = it }, { homeworkStatus = it; reportStatus(it) }) {
                                                            diagnosticMessage = "Librus повернув HTTP 401. Перевірте сесію цього облікового запису."
                                                        }
                                                    }
                                                } else {
                                                    val cached = onLoadCachedDashboard(account.accountId, weekStart)
                                                    profileStatus = cached.profile?.displayName ?: "Профіль: локальні дані відсутні."
                                                    classStatus = if (cached.classMetadata == null) "Клас: локальні дані відсутні." else "Дані класу з кешу."
                                                    timetable = cached.timetable
                                                    timetableStatus = if (cached.timetable == null) "Розклад цього тижня ще не кешовано." else null
                                                    grades = cached.grades.orEmpty()
                                                    gradesStatus = if (cached.grades == null) "Оцінки ще не кешовано." else null
                                                    homework = cached.homework.orEmpty()
                                                    homeworkStatus = if (cached.homework == null) "Завдання ще не кешовано." else null
                                                    restoredLocally = true
                                                    restoredStatus = "Обліковий запис перемкнено без звернення до Librus. Показано локальний кеш."
                                                }
                                                dashboardFreshness = onDashboardFreshness(weekStart)
                                            }
                                            else -> {
                                                // A registry entry is only an account label; it does not prove a session exists.
                                                when (restoreResult) {
                                                    SessionRestoreResult.NoSavedSession -> {
                                                        errorMessage = "Для цього облікового запису немає збереженої сесії. Увійдіть у нього повторно. Попередній обліковий запис залишиться збереженим."
                                                        addingAccount = true
                                                        authenticated = false
                                                    }
                                                    SessionRestoreResult.SessionExpired -> {
                                                        errorMessage = "Сесія цього облікового запису завершилася. Увійдіть у нього повторно. Попередній обліковий запис залишиться збереженим."
                                                        addingAccount = true
                                                        authenticated = false
                                                    }
                                                    SessionRestoreResult.CatalogUnavailable -> {
                                                        errorMessage = "Не вдалося завантажити каталог Librus для перевірки сесії. Поточний обліковий запис не змінено."
                                                    }
                                                    else -> {
                                                        errorMessage = "Не вдалося відновити сесію цього облікового запису. Поточний обліковий запис не змінено."
                                                    }
                                                }
                                            }
                                        }
                                    } finally {
                                        loading = false
                                    }
                                }
                            }
                        ) {
                            Text((if (account.accountId == activeAccountId) "✓ " else "") +
                                account.displayName.ifBlank { "Обліковий запис ${index + 1}" })
                        }
                        TextButton(
                            enabled = !loading,
                            onClick = { pendingAccountRemoval = account }
                        ) { Text("Видалити") }
                        }
                    }
                    if (accounts.size < 3) {
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { addingAccount = true; authenticated = false; errorMessage = null }
                        ) { Text("Додати дитину") }
                    }
                    }
                    SchoolDashboardContent(
                        restoredStatus = restoredStatus,
                        restoredLocally = restoredLocally,
                        timetable = timetable,
                        timetableLoading = timetableLoading,
                        timetableStatus = timetableStatus,
                        weekStart = weekStart,
                        currentWeekStart = currentWeekStart,
                        grades = grades,
                        gradesLoading = gradesLoading,
                        gradesStatus = gradesStatus,
                        homework = homework,
                        homeworkLoading = homeworkLoading,
                        homeworkStatus = homeworkStatus,
                        profileLoading = profileLoading,
                        profileStatus = profileStatus,
                        classStatus = classStatus,
                        dashboardFreshness = dashboardFreshness,
                        refreshingAll = refreshingAll,
                        autoRefreshHours = autoRefreshHours,
                        refreshOnAccountSwitch = refreshOnAccountSwitch,
                        onRefreshOnAccountSwitchChange = { enabled ->
                            refreshOnAccountSwitch = enabled
                            onSetRefreshOnAccountSwitch(enabled)
                        },
                        onAutoRefreshHoursChange = { hours ->
                            autoRefreshHours = hours
                            scope.launch { onSetAutoRefreshHours(hours) }
                        },
                        onRefreshAll = {
                            if (!refreshingAll) scope.launch {
                                refreshingAll = true
                                try {
                                    val profileAuthorized = loadProfile(onLoadProfile, { profileStatus = it; reportStatus(it) }, { profileLoading = it }) {
                                        diagnosticMessage = "Запит до Librus повернув HTTP 401 (Unauthorized). Обліковий запис і збережена сесія не видаляються автоматично."
                                    }
                                    if (profileAuthorized) {
                                        val classAuthorized = loadClass(onLoadClass, { profileLoading = it }, { classStatus = it; reportStatus(it) }) {
                                            diagnosticMessage = "Запит до Librus повернув HTTP 401 (Unauthorized). Обліковий запис і збережена сесія не видаляються автоматично."
                                        }
                                        if (classAuthorized) {
                                            loadTimetable(onLoadTimetable, weekStart, { timetableLoading = it }, { timetable = it }, { timetableStatus = it; reportStatus(it) }) {
                                                diagnosticMessage = "Запит до Librus повернув HTTP 401 (Unauthorized). Обліковий запис і збережена сесія не видаляються автоматично."
                                            }
                                            loadGrades(onLoadGrades, { gradesLoading = it }, { grades = it }, { gradesStatus = it; reportStatus(it) }) {
                                                diagnosticMessage = "Запит до Librus повернув HTTP 401 (Unauthorized). Обліковий запис і збережена сесія не видаляються автоматично."
                                            }
                                            loadHomework(onLoadHomework, loadTeacherSubjectsForHomework(onLoadTimetable, currentWeekStart, timetable), { homeworkLoading = it }, { homework = it }, { homeworkStatus = it; reportStatus(it) }) {
                                                diagnosticMessage = "Запит до Librus повернув HTTP 401 (Unauthorized). Обліковий запис і збережена сесія не видаляються автоматично."
                                            }
                                        }
                                    }
                                    dashboardFreshness = onDashboardFreshness(weekStart)
                                } finally {
                                    refreshingAll = false
                                }
                            }
                        },
                        selectedTab = dashboardTab,
                        onTabSelected = { dashboardTab = it },
                        childName = accounts.firstOrNull { it.accountId == activeAccountId }?.displayName.orEmpty(),
                        selectedHomeworkKind = selectedHomeworkKind,
                        onWeekChange = { targetWeek ->
                            weekStart = targetWeek
                            timetableStatus = null
                            scope.launch {
                                loadTimetable(onLoadTimetable, targetWeek, { timetableLoading = it },
                                    { timetable = it }, { timetableStatus = it; reportStatus(it) }) {
                                    diagnosticMessage = "Запит до Librus повернув HTTP 401 (Unauthorized). Обліковий запис і збережена сесія не видаляються автоматично."
                                }
                                dashboardFreshness = onDashboardFreshness(targetWeek)
                            }
                        }
                    )
                    if (dashboardTab == 4) {
                        AppUpdateContent(
                            currentVersion = BuildConfig.VERSION_NAME,
                            checkResult = appUpdateCheckResult,
                            downloadState = appUpdateDownloadState,
                            checking = appUpdateChecking,
                            startingDownload = appUpdateStartingDownload,
                            installMessage = appUpdateInstallMessage,
                            onCheck = {
                                if (!appUpdateChecking) scope.launch {
                                    appUpdateChecking = true
                                    appUpdateInstallMessage = null
                                    try {
                                        appUpdateCheckResult = onCheckAppUpdate()
                                        appUpdateDownloadState = onAppUpdateDownloadState()
                                    } finally {
                                        appUpdateChecking = false
                                    }
                                }
                            },
                            onDownload = { release ->
                                if (!appUpdateStartingDownload) scope.launch {
                                    appUpdateStartingDownload = true
                                    appUpdateInstallMessage = null
                                    try {
                                        appUpdateDownloadState = onStartAppUpdateDownload(release)
                                    } finally {
                                        appUpdateStartingDownload = false
                                    }
                                }
                            },
                            onInstall = {
                                appUpdateInstallMessage = onInstallAppUpdate()
                            }
                        )
                    }
                    if (dashboardTab == 4) {
                    Button(onClick = {
                        scope.launch {
                            onLogout()
                            val snapshot = onAccountSnapshot()
                            accounts = snapshot.accounts
                            activeAccountId = snapshot.activeAccountId
                            authenticated = false
                            restoredLocally = false
                            restoredStatus = null
                            profileStatus = null
                            classStatus = null
                            timetable = null
                            timetableStatus = null
                            grades = emptyList()
                            gradesStatus = null
                            homework = emptyList()
                            homeworkStatus = null
                            errorMessage = null
                        }
                    }) { Text("Вийти") }
                    }
                } else {
                    if (addingAccount && activeAccountId != null) {
                        Button(onClick = {
                            scope.launch {
                                loading = true
                                try {
                                    val result = onSelectAccount(activeAccountId!!)
                                    if (result == SessionRestoreResult.RestoredAndValidated ||
                                        result == SessionRestoreResult.SessionValidationUnavailable ||
                                        result == SessionRestoreResult.SessionValidationUnknown ||
                                        result == SessionRestoreResult.RestoredLocally
                                    ) {
                                        authenticated = true
                                        addingAccount = false
                                        errorMessage = null
                                    } else {
                                        errorMessage = "Не вдалося повернутися до попереднього облікового запису."
                                    }
                                } finally { loading = false }
                            }
                        }) { Text("Скасувати додавання") }
                    }
                    OutlinedTextField(
                        value = login,
                        onValueChange = { login = it; errorMessage = null },
                        modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.Username },
                        label = { Text("Логін Librus") },
                        singleLine = true,
                        enabled = !loading && !restoreChecking,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text)
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it; errorMessage = null },
                        modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.Password },
                        label = { Text("Пароль") },
                        singleLine = true,
                        enabled = !loading,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                    errorMessage?.let {
                        Spacer(Modifier.height(12.dp))
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = {
                            if (login.isBlank() || password.isEmpty()) {
                                errorMessage = "Введіть логін і пароль."
                            } else {
                                loading = true
                                errorMessage = null
                                scope.launch {
                                    try {
                                        onLogin(login.trim(), password)
                                        // Ask Android Autofill to save credentials only after successful authentication.
                                        autofillManager?.commit()
                                        val snapshot = onAccountSnapshot()
                                        accounts = snapshot.accounts
                                        activeAccountId = snapshot.activeAccountId
                                        addingAccount = false
                                        authenticated = true
                                        password = ""
                                        val profileAuthorized = loadProfile(onLoadProfile, { profileStatus = it; reportStatus(it) }, { profileLoading = it }) {
                                        diagnosticMessage = "Запит до Librus повернув HTTP 401 (Unauthorized). Обліковий запис і збережена сесія не видаляються автоматично."
                                        }
                                        val refreshedAccountSnapshot = onAccountSnapshot()
                                        accounts = refreshedAccountSnapshot.accounts
                                        if (profileAuthorized) {
                                            val classAuthorized = loadClass(onLoadClass, { profileLoading = it }, { classStatus = it; reportStatus(it) }) {
                                        diagnosticMessage = "Запит до Librus повернув HTTP 401 (Unauthorized). Обліковий запис і збережена сесія не видаляються автоматично."
                                            }
                                            if (classAuthorized) loadTimetable(onLoadTimetable, weekStart, { timetableLoading = it }, { timetable = it }, { timetableStatus = it; reportStatus(it) }) {
                                        diagnosticMessage = "Запит до Librus повернув HTTP 401 (Unauthorized). Обліковий запис і збережена сесія не видаляються автоматично."
                                            }
                                            if (authenticated) loadGrades(onLoadGrades, { gradesLoading = it }, { grades = it }, { gradesStatus = it; reportStatus(it) }) {
                                        diagnosticMessage = "Запит до Librus повернув HTTP 401 (Unauthorized). Обліковий запис і збережена сесія не видаляються автоматично."
                                            }
                                            if (authenticated) loadHomework(onLoadHomework, loadTeacherSubjectsForHomework(onLoadTimetable, currentWeekStart, timetable), { homeworkLoading = it }, { homework = it }, { homeworkStatus = it; reportStatus(it) }) {
                                        diagnosticMessage = "Запит до Librus повернув HTTP 401 (Unauthorized). Обліковий запис і збережена сесія не видаляються автоматично."
                                            }
                                        }
                                        dashboardFreshness = onDashboardFreshness(weekStart)
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (_: LibrusLoginRejectedException) {
                                        errorMessage = "Librus не прийняв логін або пароль. Перевірте облікові дані."
                                        diagnosticMessage = errorMessage
                                    } catch (_: LibrusSessionNotEstablishedException) {
                                        errorMessage = "Не вдалося підтвердити сесію Librus: після входу не отримано повний набір сесійних cookie."
                                        diagnosticMessage = errorMessage
                                    } catch (_: IOException) {
                                        errorMessage = "Помилка мережі під час входу до Librus. Перевірте інтернет або спробуйте пізніше."
                                        diagnosticMessage = errorMessage
                                    } catch (error: Exception) {
                                        errorMessage = "Не вдалося виконати вхід. Перевірте діагностичне повідомлення."
                                        diagnosticMessage = "Неочікувана помилка під час входу. Тип: ${error::class.java.simpleName}. Текст помилки не містить даних відповіді сервера."
                                    } finally {
                                        loading = false
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !loading && !restoreChecking
                    ) {
                        if (loading) CircularProgressIndicator() else Text("Увійти")
                    }
                }
            }
            }
        }
    }
    pendingAccountRemoval?.let { account ->
        AlertDialog(
            onDismissRequest = { pendingAccountRemoval = null },
            title = { Text("Видалити обліковий запис?") },
            text = {
                Text("Буде видалено сесію та локальний кеш цього облікового запису. Інші облікові записи не зміняться.")
            },
            confirmButton = {
                TextButton(
                    enabled = !loading,
                    onClick = {
                        pendingAccountRemoval = null
                        scope.launch {
                            loading = true
                            try {
                                val wasActive = account.accountId == activeAccountId
                                onRemoveAccount(account.accountId)
                                val snapshot = onAccountSnapshot()
                                accounts = snapshot.accounts
                                activeAccountId = snapshot.activeAccountId
                                if (wasActive) {
                                    authenticated = false
                                    restoredLocally = false
                                    restoredStatus = null
                                    profileStatus = null
                                    classStatus = null
                                    timetable = null
                                    timetableStatus = null
                                    grades = emptyList()
                                    gradesStatus = null
                                    homework = emptyList()
                                    homeworkStatus = null
                                    login = ""
                                    password = ""
                                    addingAccount = false

                                    val nextAccountId = snapshot.activeAccountId
                                    if (nextAccountId != null) {
                                        val restoreResult = onSelectAccount(nextAccountId)
                                        if (restoreResult.isUsableForAccountSwitch()) {
                                            authenticated = true
                                            val cached = onLoadCachedDashboard(nextAccountId, weekStart)
                                            profileStatus = cached.profile?.displayName ?: "Профіль: локальні дані відсутні."
                                            classStatus = if (cached.classMetadata == null) "Клас: локальні дані відсутні." else "Дані класу з кешу."
                                            timetable = cached.timetable
                                            timetableStatus = if (cached.timetable == null) "Розклад цього тижня ще не кешовано." else null
                                            grades = cached.grades.orEmpty()
                                            gradesStatus = if (cached.grades == null) "Оцінки ще не кешовано." else null
                                            homework = cached.homework.orEmpty()
                                            homeworkStatus = if (cached.homework == null) "Завдання ще не кешовано." else null
                                            restoredLocally = true
                                            restoredStatus = "Попередній обліковий запис видалено. Відкрито локальні дані наступного."
                                            dashboardFreshness = onDashboardFreshness(weekStart)
                                        } else {
                                            addingAccount = true
                                            errorMessage = "Обліковий запис видалено. Для наступного облікового запису потрібно увійти повторно."
                                        }
                                    }
                                }
                            } finally {
                                loading = false
                            }
                        }
                    }
                ) { Text("Видалити") }
            },
            dismissButton = {
                TextButton(onClick = { pendingAccountRemoval = null }) { Text("Скасувати") }
            }
        )
    }
    diagnosticMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { diagnosticMessage = null },
            title = { Text("Діагностика MojaSzkola") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { diagnosticMessage = null }) { Text("Закрити") }
            }
        )
    }
}


private suspend fun loadTeacherSubjectsForHomework(
    onLoadTimetable: suspend (String) -> LibrusTimetableResult,
    currentWeekStart: String,
    displayedWeek: LibrusTimetableWeek?
): Map<String, String> {
    suspend fun loadWeekOrNull(weekStart: String): LibrusTimetableWeek? = try {
        (onLoadTimetable(weekStart) as? LibrusTimetableResult.Success)?.week
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }
    val currentWeek = if (displayedWeek?.weekStart == currentWeekStart) displayedWeek
        else loadWeekOrNull(currentWeekStart)
    val nextWeekStart = LocalDate.parse(currentWeekStart).plusWeeks(1).toString()
    val nextWeek = loadWeekOrNull(nextWeekStart)
    return LibrusHomeworkRepository.teacherSubjectMap(listOfNotNull(currentWeek, nextWeek))
}

private suspend fun loadProfile(
    onLoadProfile: suspend () -> LibrusProfileResult,
    onStatus: (String) -> Unit,
    onLoading: (Boolean) -> Unit,
    onUnauthorized: () -> Unit
): Boolean {
    onLoading(true)
    try {
        val result = onLoadProfile()
        val authorized = result != LibrusProfileResult.Unauthorized
        onStatus(
            when (result) {
                is LibrusProfileResult.Success -> result.profile.displayName ?: "Профіль Librus отримано."
                LibrusProfileResult.Unauthorized -> {
                    onUnauthorized()
                    "Сесія Librus завершилася. Потрібно увійти знову."
                }
                LibrusProfileResult.Unavailable -> "Не вдалося завантажити профіль: Librus тимчасово недоступний."
                LibrusProfileResult.Unknown -> "Не вдалося розпізнати відповідь профілю Librus."
            }
        )
        return authorized
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        onStatus("Не вдалося завантажити профіль Librus.")
        return true
    } finally {
        onLoading(false)
    }
}


private suspend fun loadClass(
    onLoadClass: suspend () -> LibrusClassResult,
    onLoading: (Boolean) -> Unit,
    onStatus: (String) -> Unit,
    onUnauthorized: () -> Unit
): Boolean {
    onLoading(true)
    try {
        val result = onLoadClass()
        if (result == LibrusClassResult.Unauthorized) onUnauthorized()
        onStatus(
            when (result) {
                is LibrusClassResult.Success -> "Метадані класу Librus отримано."
                LibrusClassResult.Unauthorized -> "Сесія Librus завершилася. Потрібно увійти знову."
                LibrusClassResult.Unavailable -> "Дані класу тимчасово недоступні."
                LibrusClassResult.Unknown -> "Не вдалося розпізнати відповідь із даними класу."
            }
        )
        return result != LibrusClassResult.Unauthorized
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        onStatus("Не вдалося завантажити дані класу Librus.")
        return true
    } finally {
        onLoading(false)
    }
}

private suspend fun loadGrades(
    onLoadGrades: suspend () -> LibrusGradesResult,
    onLoading: (Boolean) -> Unit,
    onGrades: (List<LibrusGrade>) -> Unit,
    onStatus: (String) -> Unit,
    onUnauthorized: () -> Unit
) {
    onLoading(true)
    try {
        when (val result = onLoadGrades()) {
            is LibrusGradesResult.Success -> {
                onGrades(result.grades)
                onStatus(if (result.grades.isEmpty()) "Оцінок не знайдено." else "")
            }
            LibrusGradesResult.Unauthorized -> {
                onUnauthorized()
                onGrades(emptyList())
                onStatus("Сесія Librus завершилася. Потрібно увійти знову.")
            }
            LibrusGradesResult.Unavailable -> onStatus("Оцінки тимчасово недоступні.")
            LibrusGradesResult.Unknown -> onStatus("Не вдалося розпізнати відповідь з оцінками Librus.")
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        onStatus("Не вдалося завантажити оцінки Librus.")
    } finally {
        onLoading(false)
    }
}

private suspend fun loadHomework(
    onLoadHomework: suspend (Map<String, String>) -> LibrusHomeworkResult,
    teacherSubjects: Map<String, String>,
    onLoading: (Boolean) -> Unit,
    onHomework: (List<LibrusHomework>) -> Unit,
    onStatus: (String) -> Unit,
    onUnauthorized: () -> Unit
) {
    onLoading(true)
    try {
        when (val result = onLoadHomework(teacherSubjects)) {
            is LibrusHomeworkResult.Success -> {
                onHomework(result.items)
                onStatus(if (result.items.isEmpty()) "Домашніх завдань і контрольних не знайдено." else "")
            }
            LibrusHomeworkResult.Unauthorized -> {
                onUnauthorized()
                onHomework(emptyList())
                onStatus("Сесія Librus завершилася. Потрібно увійти знову.")
            }
            LibrusHomeworkResult.Unavailable -> onStatus("Домашні завдання тимчасово недоступні.")
            LibrusHomeworkResult.Unknown -> onStatus("Не вдалося розпізнати відповідь із домашніми завданнями Librus.")
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        onStatus("Не вдалося завантажити домашні завдання Librus.")
    } finally {
        onLoading(false)
    }
}

private suspend fun loadTimetable(
    onLoadTimetable: suspend (String) -> LibrusTimetableResult,
    weekStart: String,
    onLoading: (Boolean) -> Unit,
    onWeek: (LibrusTimetableWeek?) -> Unit,
    onStatus: (String) -> Unit,
    onUnauthorized: () -> Unit
) {
    onLoading(true)
    try {
        when (val result = onLoadTimetable(weekStart)) {
            is LibrusTimetableResult.Success -> {
                onWeek(result.week)
                onStatus(if (result.week.days.isEmpty()) "На цей тиждень уроків не знайдено." else "")
            }
            LibrusTimetableResult.Unauthorized -> {
                onUnauthorized()
                onWeek(null)
                onStatus("Сесія Librus завершилася. Потрібно увійти знову.")
            }
            LibrusTimetableResult.Unavailable -> onStatus("Розклад тимчасово недоступний.")
            LibrusTimetableResult.Unknown -> onStatus("Не вдалося розпізнати відповідь із розкладом Librus.")
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        onStatus("Не вдалося завантажити розклад Librus.")
    } finally {
        onLoading(false)
    }
}
