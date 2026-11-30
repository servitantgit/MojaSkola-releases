package pl.mojaszkola.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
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
import pl.mojaszkola.app.protocol.LibrusClassResult
import pl.mojaszkola.app.protocol.LibrusLoginRejectedException
import pl.mojaszkola.app.protocol.LibrusSessionNotEstablishedException
import pl.mojaszkola.app.protocol.LibrusProfileResult
import pl.mojaszkola.app.protocol.SessionRestoreResult

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as MojaSzkolaApplication).appContainer
        setContent {
            MojaSzkolaApp(
                onRestoreSession = {
                    withContext(Dispatchers.IO) {
                        container.librusAuthenticationCoordinator.restoreAndValidateSession()
                    }
                },
                onLogout = {
                    withContext(Dispatchers.IO) { container.librusAuthenticationCoordinator.logout() }
                },
                onLoadProfile = {
                    withContext(Dispatchers.IO) { container.loadLibrusProfile() }
                },
                onLoadClass = {
                    withContext(Dispatchers.IO) { container.loadLibrusClass() }
                },
                onLogin = { login, password ->
                    withContext(Dispatchers.IO) {
                        container.librusAuthenticationCoordinator.login(login, password)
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
    onLoadProfile: suspend () -> LibrusProfileResult,
    onLoadClass: suspend () -> LibrusClassResult,
    onLogin: suspend (String, String) -> Unit
) {
    var login by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var authenticated by remember { mutableStateOf(false) }
    var restoreChecking by remember { mutableStateOf(true) }
    var restoredLocally by remember { mutableStateOf(false) }
    var restoredStatus by remember { mutableStateOf<String?>(null) }
    var profileStatus by remember { mutableStateOf<String?>(null) }
    var profileLoading by remember { mutableStateOf(false) }
    var classStatus by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        try {
            when (onRestoreSession()) {
                SessionRestoreResult.RestoredAndValidated -> {
                    authenticated = true
                    val profileAuthorized = loadProfile(onLoadProfile, { profileStatus = it }, { profileLoading = it }) {
                        authenticated = false
                        scope.launch { onLogout() }
                    }
                    if (profileAuthorized) loadClass(onLoadClass, { profileLoading = it }, { classStatus = it }) {
                        authenticated = false
                        scope.launch { onLogout() }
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
                Modifier.fillMaxSize().padding(24.dp),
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
                    Spacer(Modifier.height(20.dp))
                    Button(onClick = {
                        scope.launch {
                            onLogout()
                            authenticated = false
                            restoredLocally = false
                            restoredStatus = null
                            profileStatus = null
                            classStatus = null
                            errorMessage = null
                        }
                    }) { Text("Вийти") }
                } else {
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
                                        authenticated = true
                                        password = ""
                                        val profileAuthorized = loadProfile(onLoadProfile, { profileStatus = it }, { profileLoading = it }) {
                                            authenticated = false
                                            scope.launch { onLogout() }
                                        }
                                        if (profileAuthorized) loadClass(onLoadClass, { profileLoading = it }, { classStatus = it }) {
                                            authenticated = false
                                            scope.launch { onLogout() }
                                        }
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (_: LibrusLoginRejectedException) {
                                        errorMessage = "Librus не прийняв логін або пароль."
                                    } catch (_: LibrusSessionNotEstablishedException) {
                                        errorMessage = "Не вдалося підтвердити сесію Librus."
                                    } catch (_: IOException) {
                                        errorMessage = "Не вдалося з’єднатися з Librus. Перевірте інтернет."
                                    } catch (_: Exception) {
                                        errorMessage = "Не вдалося виконати вхід. Спробуйте пізніше."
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
) {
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
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        onStatus("Не вдалося завантажити дані класу Librus.")
    } finally {
        onLoading(false)
    }
}
