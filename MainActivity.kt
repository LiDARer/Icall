package com.example.simcaller

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) { DialerScreen() }
            }
        }
    }
}

private fun Context.has(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

private fun simAccounts(context: Context): List<PhoneAccountHandle> {
    if (!context.has(Manifest.permission.READ_PHONE_STATE)) return emptyList()
    val telecom = context.getSystemService(TelecomManager::class.java)
    return try {
        telecom.callCapablePhoneAccounts
    } catch (e: SecurityException) {
        emptyList()
    }
}

private fun simLabel(context: Context, handle: PhoneAccountHandle, index: Int): String {
    val telecom = context.getSystemService(TelecomManager::class.java)
    val label = try {
        telecom.getPhoneAccount(handle)?.label?.toString()
    } catch (e: SecurityException) {
        null
    }
    return "SIM ${index + 1}" + if (!label.isNullOrBlank()) " ($label)" else ""
}

private fun placeCall(context: Context, number: String, handle: PhoneAccountHandle?): String? {
    if (!context.has(Manifest.permission.CALL_PHONE)) return "Нет разрешения на звонки"
    val telecom = context.getSystemService(TelecomManager::class.java)
    val extras = Bundle()
    if (handle != null) extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
    return try {
        telecom.placeCall(Uri.fromParts("tel", number, null), extras)
        null
    } catch (e: SecurityException) {
        "Не удалось позвонить: ${e.message}"
    }
}

@Composable
fun DialerScreen() {
    val context = LocalContext.current
    var number by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var sims by remember { mutableStateOf<List<PhoneAccountHandle>>(emptyList()) }
    var showSimDialog by remember { mutableStateOf(false) }

    // Решает, звонить сразу или сначала спросить SIM
    fun startCall() {
        val accounts = simAccounts(context)
        if (accounts.size > 1) {
            sims = accounts
            showSimDialog = true
        } else {
            message = placeCall(context, number, accounts.firstOrNull())
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result[Manifest.permission.CALL_PHONE] == true) {
            message = null
            startCall()
        } else {
            message = "Без разрешения «Телефон» приложение не может звонить. " +
                "Разрешите его в Настройки → Приложения → Разрешения."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom
    ) {
        Text(
            text = number.ifEmpty { "Введите номер" },
            fontSize = 32.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp)
        )

        message?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(12.dp))
        }

        val keys = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("*", "0", "#")
        )
        keys.forEach { row ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                row.forEach { key ->
                    OutlinedButton(
                        onClick = { number += key },
                        modifier = Modifier
                            .weight(1f)
                            .padding(4.dp)
                            .height(64.dp)
                    ) { Text(key, fontSize = 24.sp) }
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    if (number.isBlank()) return@Button
                    message = null
                    if (context.has(Manifest.permission.CALL_PHONE)) {
                        startCall()
                    } else {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.CALL_PHONE,
                                Manifest.permission.READ_PHONE_STATE
                            )
                        )
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp)
            ) { Text("Позвонить", fontSize = 18.sp) }

            OutlinedButton(
                onClick = { number = number.dropLast(1) },
                modifier = Modifier.height(56.dp)
            ) { Text("⌫", fontSize = 18.sp) }
        }
    }

    if (showSimDialog) {
        AlertDialog(
            onDismissRequest = { showSimDialog = false },
            title = { Text("Выберите SIM") },
            text = {
                Column {
                    sims.forEachIndexed { index, handle ->
                        TextButton(
                            onClick = {
                                showSimDialog = false
                                message = placeCall(context, number, handle)
                            }
                        ) { Text(simLabel(context, handle, index)) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showSimDialog = false }) { Text("Отмена") }
            }
        )
    }
}
