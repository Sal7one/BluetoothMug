package dev.sal7one.still

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class Notice(val title: String, val asset: String) {
    Project("Still · MITNC 1.1", "LICENSE"),
    Libraries("Android and Kotlin libraries", "libraries.txt"),
    Apache("Apache License 2.0", "apache-2.0.txt"),
    Sans("DM Sans · OFL 1.1", "dmsans.txt"),
    Lora("Lora · OFL 1.1", "lora.txt"),
}

@Composable
internal fun LicenseButton() {
    var open by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Notice?>(null) }
    TextButton(onClick = { open = true }) {
        Text("Still ${BuildConfig.VERSION_NAME}  ·  Licenses")
    }
    if (!open) return
    val notice = selected
    val back = { if (notice == null) open = false else selected = null }
    AlertDialog(
        onDismissRequest = back,
        title = { Text(notice?.title ?: "Licenses", fontFamily = display) },
        text = {
            if (notice == null) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Notice.entries.forEach { item ->
                        TextButton(onClick = { selected = item }, modifier = Modifier.fillMaxWidth()) {
                            Text(item.title)
                        }
                    }
                }
            } else {
                val assets = LocalContext.current.assets
                val content by produceState("", notice) {
                    value = withContext(Dispatchers.IO) {
                        assets.open("licenses/${notice.asset}").bufferedReader().use { it.readText() }
                    }
                }
                SelectionContainer {
                    Text(content, Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                        fontSize = 14.sp, lineHeight = 21.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = back) { Text(if (notice == null) "Close" else "Back") } },
    )
}
