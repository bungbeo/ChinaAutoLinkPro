package net.prototux.aare.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.prototux.aare.R
import net.prototux.aare.adb.AdbBridge

/**
 * Pair and connect AARE's own ADB bridge (no Shizuku app): the numbers come from Developer options >
 * Wireless debugging. The pairing port and the connect port are different numbers on that screen.
 */
@Composable
internal fun AdbBridgeCard() {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var host by remember { mutableStateOf("127.0.0.1") }
    var pairPort by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var connectPort by remember { mutableStateOf("") }
    var state by remember { mutableStateOf(AdbBridge.state(ctx)) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val working = stringResource(R.string.adb_working)
    val pairOk = stringResource(R.string.adb_pair_ok)
    val connectOk = stringResource(R.string.adb_connect_ok)
    val pairFailed = stringResource(R.string.adb_pair_failed, "%s")
    val connectFailed = stringResource(R.string.adb_connect_failed, "%s")

    Section(stringResource(R.string.adb_title)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.adb_intro))
            Text(stringResource(when (state) {
                AdbBridge.State.NOT_PAIRED -> R.string.adb_status_not_paired
                AdbBridge.State.PAIRED -> R.string.adb_status_paired
                AdbBridge.State.CONNECTED -> R.string.adb_status_connected
            }))
            OutlinedTextField(host, { host = it }, label = { Text(stringResource(R.string.adb_host_label)) }, singleLine = true)
            OutlinedTextField(
                pairPort, { pairPort = it.filter(Char::isDigit) }, label = { Text(stringResource(R.string.adb_pair_port_label)) },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            OutlinedTextField(
                code, { code = it.filter(Char::isDigit) }, label = { Text(stringResource(R.string.adb_code_label)) },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Button(enabled = !busy && pairPort.isNotBlank() && code.length >= 6, onClick = {
                busy = true; message = working
                scope.launch {
                    val result = withContext(Dispatchers.IO) { AdbBridge.pair(ctx, host.trim(), pairPort.toInt(), code) }
                    message = result.fold({ pairOk }, { pairFailed.replace("%s", it.message ?: it.javaClass.simpleName) })
                    state = AdbBridge.state(ctx); busy = false
                }
            }) { Text(stringResource(R.string.adb_pair_button)) }
            OutlinedTextField(
                connectPort, { connectPort = it.filter(Char::isDigit) }, label = { Text(stringResource(R.string.adb_connect_port_label)) },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Button(enabled = !busy, onClick = {
                busy = true; message = working
                scope.launch {
                    val result = withContext(Dispatchers.IO) { AdbBridge.connect(ctx, host.trim(), connectPort.toIntOrNull()) }
                    message = result.fold({ connectOk }, { connectFailed.replace("%s", it.message ?: it.javaClass.simpleName) })
                    state = AdbBridge.state(ctx); busy = false
                }
            }) { Text(stringResource(R.string.adb_connect_button)) }
            message?.let { Text(it) }
        }
    }
}
