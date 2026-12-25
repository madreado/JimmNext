package dev.jimmnext.sharedui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jimmnext.designsystem.LocalJimmColors

@Composable
fun LoginScreen(
    state: MessengerUiState,
    onLogin: (LoginConnectionRequest) -> Unit,
    onDemoLogin: (String) -> Unit,
) {
    val palette = LocalJimmColors.current
    var uin by remember { mutableStateOf(state.selfUin) }
    var password by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("icq.jimm.online") }
    var portText by remember { mutableStateOf("5193") }
    var useTls by remember { mutableStateOf(true) }
    var useRoasted by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }
    val passwordFocus = remember { FocusRequester() }

    fun submitLogin() {
        if (state.isConnecting || uin.isBlank() || password.isBlank()) return
        val port = portText.toIntOrNull() ?: if (useTls) 5193 else 5190
        onLogin(LoginConnectionRequest(uin.trim(), password, host.trim(), port, useTls, useRoasted))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(28.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(palette.accentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("✿", color = palette.accent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                Column {
                    Text("JimmNext", color = palette.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("Neo-Jimm Pro · OSCAR TLS", color = palette.textSecondary, fontSize = 12.sp)
                }
            }

            OutlinedTextField(
                value = uin,
                onValueChange = { uin = it },
                label = { Text("UIN / Screen Name") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                        if (password.isBlank()) passwordFocus.requestFocus() else submitLogin()
                        true
                    } else false
                },
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Пароль (Enter — войти)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(passwordFocus)
                    .onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                            submitLogin()
                            true
                        } else false
                    },
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.background)
                    .clickable { showAdvanced = !showAdvanced }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${if (useTls) "🔒 TLS" else "⚠ Plain TCP"} · $host:$portText",
                    color = if (useTls) palette.accent else palette.statusAway,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                )
                Text(if (showAdvanced) "Скрыть ▲" else "Сервер ▼", color = palette.textSecondary, fontSize = 11.sp)
            }

            AnimatedVisibility(visible = showAdvanced) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = host,
                            onValueChange = { host = it },
                            label = { Text("Сервер") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1.7f),
                        )
                        OutlinedTextField(
                            value = portText,
                            onValueChange = { portText = it.filter(Char::isDigit) },
                            label = { Text("Порт") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("Шифрование TLS", color = palette.textPrimary, fontSize = 13.sp)
                            Text(
                                if (useTls) "Рекомендуется (5193)" else "Трафик не шифруется (5190)!",
                                color = if (useTls) palette.textSecondary else palette.statusDnd,
                                fontSize = 11.sp,
                            )
                        }
                        Switch(
                            checked = useTls,
                            onCheckedChange = { enabled ->
                                useTls = enabled
                                if (portText == "5193" && !enabled) portText = "5190"
                                if (portText == "5190" && enabled) portText = "5193"
                            },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Классический FLAP Roasted (вместо BUCP MD5)", color = palette.textSecondary, fontSize = 12.sp)
                        Switch(checked = useRoasted, onCheckedChange = { useRoasted = it })
                    }
                }
            }

            state.connectionError?.let { err ->
                Text(
                    text = err,
                    color = palette.statusDnd,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.statusDnd.copy(alpha = 0.12f))
                        .padding(10.dp),
                )
            }

            Button(
                onClick = ::submitLogin,
                enabled = !state.isConnecting && uin.isNotBlank() && password.isNotBlank(),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF04210F)),
                modifier = Modifier.fillMaxWidth().height(46.dp),
            ) {
                if (state.isConnecting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF04210F))
                } else {
                    Text("Войти в OSCAR", fontWeight = FontWeight.SemiBold)
                }
            }

            OutlinedButton(
                onClick = { onDemoLogin(uin.trim()) },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(42.dp),
            ) {
                Text("Открыть интерфейс (Демо-режим)", color = palette.textPrimary, fontSize = 12.sp)
            }

            Spacer(Modifier.height(2.dp))
        }
    }
}
