package pl.mojaszkola.app

import android.os.Bundle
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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
import pl.mojaszkola.app.protocol.LibrusTimetableResult
import pl.mojaszkola.app.protocol.LibrusTimetableWeek
import pl.mojaszkola.app.protocol.SessionRestoreResult
import pl.mojaszkola.app.data.LibrusAccountRegistrySnapshot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as MojaSzkolaApplication).appContainer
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
                        if (activeId == null) container.logoutLibrus() else container.removeLibrusAccount(activeId)
                    }
                },
                onAccountSnapshot = {
                    withContext(Dispatchers.IO) { container.librusAccountRegistry.snapshot() }
                },
                onSelectAccount = { accountId ->
                    withContext(Dispatchers.IO) { container.selectLibrusAccount(accountId) }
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
                onLoadHomework = {
                    withContext(Dispatchers.IO) {
                        val id = container.librusAccountRegistry.snapshot().activeAccountId
                        if (id == null) container.loadLibrusHomework() else container.loadLibrusHomework(id)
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
                onLogin = { login, password ->
                    withContext(Dispatchers.IO) {
                        container.loginLibrusAccount(login, password)
                    }
                }
            )
        }
    }
}

@Composable
private fun MojaSzkolaApp(
    onRestoreSession: suspend () -> SessionRestoreResult,
    onLogout: suspend () -> Unit,
    onAccountSnapshot: suspend () -> LibrusAccountRegistrySnapshot,
    onSelectAccount: suspend (String) -> SessionRestoreResult,
    onLoadProfile: suspend () -> LibrusProfileResult,
    onLoadGrades: suspend () -> LibrusGradesResult,
    onLoadHomework: suspend () -> LibrusHomeworkResult,
    onLoadClass: suspend () -> LibrusClassResult,
    onLoadTimetable: suspend (String) -> LibrusTimetableResult,
    onLogin: suspend (String, String) -> Unit
) {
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
    var addingAccount by remember { mutableStateOf(false) }
    var accounts by remember { mutableStateOf<List<pl.mojaszkola.app.data.LibrusAccountEntry>>(emptyList()) }
    var activeAccountId by remember { mutableStateOf<String?>(null) }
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
                        if (authenticated) loadHomework(onLoadHomework, { homeworkLoading = it }, { homework = it }, { homeworkStatus = it; reportStatus(it) }) {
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
            restoreChecking = false
        }
    }

    MaterialTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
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
                    accounts.forEachIndexed { index, account ->
                        Button(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            enabled = !loading && account.accountId != activeAccountId,
                            onClick = {
                                loading = true
                                scope.launch {
                                    try {
                                        when (onSelectAccount(account.accountId)) {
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
                                                val refreshed = onAccountSnapshot()
                                                accounts = refreshed.accounts
                                                activeAccountId = refreshed.activeAccountId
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
                                                    if (authenticated) loadHomework(onLoadHomework, { homeworkLoading = it }, { homework = it }, { homeworkStatus = it; reportStatus(it) }) {
                                        diagnosticMessage = "Запит до Librus повернув HTTP 401 (Unauthorized). Обліковий запис і збережена сесія не видаляються автоматично."
                                                    }
                                                }
                                            }
                                            else -> {
                                                authenticated = false
                                                errorMessage = "Не вдалося відновити сесію цього облікового запису."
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
                    }
                    if (accounts.size < 3) {
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { addingAccount = true; authenticated = false; errorMessage = null }
                        ) { Text("Додати дитину") }
                    }
                    Text(
                        text = restoredStatus ?: if (restoredLocally)
                            "Збережену сесію відновлено локально. Її чинність на сервері ще не підтверджена."
                        else
                            "Сесію Librus підтверджено захищеним запитом до шкільного gateway.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(12.dp))
                    if (profileLoading) {
                        Spacer(Modifier.height(12.dp))
                        CircularProgressIndicator()
                    }
                    profileStatus?.let {
                        Spacer(Modifier.height(12.dp))
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                    }
                    classStatus?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("Розклад на тиждень від $weekStart", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            enabled = !timetableLoading,
                            onClick = {
                                val targetWeek = LocalDate.parse(weekStart).minusWeeks(1).toString()
                                weekStart = targetWeek
                                timetable = null
                                timetableStatus = null
                                scope.launch {
                                    loadTimetable(onLoadTimetable, targetWeek, { timetableLoading = it }, { timetable = it }, { timetableStatus = it; reportStatus(it) }) {
                                        diagnosticMessage = "Запит до Librus повернув HTTP 401 (Unauthorized). Обліковий запис і збережена сесія не видаляються автоматично."
                                    }
                                }
                            }
                        ) { Text("←") }
                        Button(
                            enabled = !timetableLoading && weekStart != currentWeekStart,
                            onClick = {
                                weekStart = currentWeekStart
                                timetable = null
                                timetableStatus = null
                                scope.launch {
                                    loadTimetable(onLoadTimetable, currentWeekStart, { timetableLoading = it }, { timetable = it }, { timetableStatus = it; reportStatus(it) }) {
                                        diagnosticMessage = "Запит до Librus повернув HTTP 401 (Unauthorized). Обліковий запис і збережена сесія не видаляються автоматично."
                                    }
                                }
                            }
                        ) { Text("Поточний") }
                        Button(
                            enabled = !timetableLoading,
                            onClick = {
                                val targetWeek = LocalDate.parse(weekStart).plusWeeks(1).toString()
                                weekStart = targetWeek
                                scope.launch {
                                    loadTimetable(onLoadTimetable, targetWeek, { timetableLoading = it }, { timetable = it }, { timetableStatus = it; reportStatus(it) }) {
                                        diagnosticMessage = "Запит до Librus повернув HTTP 401 (Unauthorized). Обліковий запис і збережена сесія не видаляються автоматично."
                                    }
                                }
                            }
                        ) { Text("→") }
                    }
                    if (timetableLoading) {
                        CircularProgressIndicator()
                    }
                    timetableStatus?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    timetable?.days?.toSortedMap()?.forEach { (date, lessons) ->
                        Spacer(Modifier.height(12.dp))
                        Text(date, style = MaterialTheme.typography.titleSmall)
                        lessons.forEach { lesson ->
                            val time = listOf(lesson.start, lesson.end).filter { it.isNotBlank() }.joinToString("–")
                            val details = listOf(time, lesson.teacher, lesson.room).filter { it.isNotBlank() }.joinToString(" · ")
                            val original = listOfNotNull(
                                lesson.originalSubject?.takeIf { it != lesson.subject }?.let { "предмет: $it" },
                                lesson.originalTeacher?.takeIf { it != lesson.teacher }?.let { "вчитель: $it" }
                            ).joinToString(" · ")
                            Text(buildString {
                                if (lesson.number != null) append("${lesson.number}. ")
                                append(lesson.subject)
                                if (lesson.cancelled) append(" · скасовано")
                                else if (lesson.substitution) append(" · заміна")
                                if (details.isNotBlank()) append("\n$details")
                                if (original.isNotBlank()) append("\nБуло: $original")
                                lesson.substitutionNote?.takeIf { it.isNotBlank() }?.let { append("\nПримітка: $it") }
                            }, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 4.dp))
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    Text("Оцінки", style = MaterialTheme.typography.titleMedium)
                    if (gradesLoading) CircularProgressIndicator()
                    gradesStatus?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    grades.forEach { grade ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Text(
                                listOf(grade.value, grade.subject).filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            val metadata = listOf(grade.category, grade.date, grade.semester, grade.teacher)
                                .filter { it.isNotBlank() }.joinToString(" · ")
                            if (metadata.isNotBlank()) Text(metadata, style = MaterialTheme.typography.bodySmall)
                            if (grade.comment.isNotBlank()) Text(grade.comment, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    Text("Домашні завдання", style = MaterialTheme.typography.titleMedium)
                    if (homeworkLoading) CircularProgressIndicator()
                    homeworkStatus?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    homework.forEach { item ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            val heading = listOf(item.subject, item.date).filter { it.isNotBlank() }.joinToString(" · ")
                            if (heading.isNotBlank()) Text(heading, style = MaterialTheme.typography.bodyLarge)
                            Text(item.text, style = MaterialTheme.typography.bodyMedium)
                            if (item.teacher.isNotBlank()) Text(item.teacher, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(Modifier.height(20.dp))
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
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Логін Librus") },
                        singleLine = true,
                        enabled = !loading && !restoreChecking,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text)
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it; errorMessage = null },
                        modifier = Modifier.fillMaxWidth(),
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
                                            if (authenticated) loadHomework(onLoadHomework, { homeworkLoading = it }, { homework = it }, { homeworkStatus = it; reportStatus(it) }) {
                                        diagnosticMessage = "Запит до Librus повернув HTTP 401 (Unauthorized). Обліковий запис і збережена сесія не видаляються автоматично."
                                            }
                                        }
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
    onLoadHomework: suspend () -> LibrusHomeworkResult,
    onLoading: (Boolean) -> Unit,
    onHomework: (List<LibrusHomework>) -> Unit,
    onStatus: (String) -> Unit,
    onUnauthorized: () -> Unit
) {
    onLoading(true)
    try {
        when (val result = onLoadHomework()) {
            is LibrusHomeworkResult.Success -> {
                onHomework(result.items)
                onStatus(if (result.items.isEmpty()) "Домашніх завдань не знайдено." else "")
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
