package com.sentinelx.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sentinelx.data.AccountVault
import com.sentinelx.domain.*
import java.util.UUID

@Composable
fun AccountScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val vault = remember { AccountVault(context) }
    val accounts = remember { mutableStateListOf<AccountProfile>() }
    var error by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    var showDialog by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var hint by remember { mutableStateOf("") }
    var provider by remember { mutableStateOf(AccountProvider.GOOGLE) }

    LaunchedEffect(Unit) {
        try {
            accounts.addAll(vault.load())
        } catch (e: Exception) {
            error = e.message ?: "تعذر فتح مخزن الحسابات"
        }
        loaded = true
    }

    LazyColumn(
        modifier.fillMaxSize().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("ACCOUNT SHIELD", color = MaterialTheme.colorScheme.primary)
            Text("درع الحسابات", style = MaterialTheme.typography.headlineMedium)
            Text("إدارة حساباتك وحفظ بياناتها محلياً بتشفير")
        }
        item {
            Button(
                onClick = { showDialog = true },
                enabled = loaded
            ) {
                Text("إضافة حساب")
            }
        }
        if (accounts.isEmpty() && loaded) {
            item { Text("لا توجد حسابات مضافة حتى الآن") }
        }
        items(accounts, key = { it.id }) { account ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(account.displayName, style = MaterialTheme.typography.titleMedium)
                    Text(account.provider.label)
                    if (account.accountHint.isNotBlank()) {
                        Text(account.accountHint)
                    }
                    Text("إضافة يدوية")
                }
            }
        }
        if (error.isNotBlank()) {
            item { Text(error, color = MaterialTheme.colorScheme.error) }
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("إضافة حساب") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("اسم الحساب") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = hint,
                        onValueChange = { hint = it },
                        label = { Text("البريد أو اسم المستخدم (اختياري)") },
                        singleLine = true
                    )
                    var expanded by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick = { expanded = true }) {
                            Text(provider.label)
                        }
                        DropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false }
                        ) {
                            AccountProvider.values().forEach { item ->
                                DropdownMenuItem(
                                    text = { Text(item.label) },
                                    onClick = {
                                        provider = item
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }
                    Text(
                        "لا تدخل كلمة المرور أو رمز التحقق هنا.",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val now = System.currentTimeMillis()
                        val account = AccountProfile(
                            id = UUID.randomUUID().toString(),
                            provider = provider,
                            displayName = name.trim(),
                            accountHint = hint.trim(),
                            createdAtMillis = now,
                            updatedAtMillis = now,
                            registrationSource = AccountRegistrationSource.MANUAL
                        )
                        try {
                            val updated = accounts.toList() + account
                            vault.save(updated)
                            accounts.clear()
                            accounts.addAll(updated)
                            name = ""
                            hint = ""
                            error = ""
                            showDialog = false
                        } catch (e: Exception) {
                            error = e.message ?: "تعذر حفظ الحساب"
                        }
                    },
                    enabled = name.isNotBlank()
                ) {
                    Text("حفظ")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) {
                    Text("إلغاء")
                }
            }
        )
    }
}
