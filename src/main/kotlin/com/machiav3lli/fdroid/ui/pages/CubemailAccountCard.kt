package com.machiav3lli.fdroid.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import com.machiav3lli.fdroid.data.network.CubemailSession
import kotlinx.coroutines.launch

/**
 * Cube AppHub account panel for the settings screen. Signed out → a Cubemail
 * sign-in form; signed in → the account + a sign-out button. The token this
 * stores is what authorises gated app installs.
 */
@Composable
fun CubemailAccountCard() {
    val account by CubemailSession.account.collectAsState()
    val scope = rememberCoroutineScope()

    var handle by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Cube AppHub account", fontWeight = FontWeight.Bold)

            val acc = account
            if (acc != null) {
                Text(
                    (acc.displayName.ifBlank { acc.handle }) + "  ·  " + acc.email,
                )
                OutlinedButton(onClick = { CubemailSession.logout() }) {
                    Text("Sign out")
                }
            } else {
                Text(
                    "Sign in with your Cubemail account to install apps.",
                )
                OutlinedTextField(
                    value = handle,
                    onValueChange = { handle = it; error = null },
                    label = { Text("Cubemail handle") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; error = null },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(it) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (busy) CircularProgressIndicator(modifier = Modifier.size(22.dp))
                    Button(
                        enabled = !busy && handle.isNotBlank() && password.isNotBlank(),
                        onClick = {
                            busy = true
                            error = null
                            scope.launch {
                                val res = CubemailSession.login(handle, password)
                                busy = false
                                if (res.ok) {
                                    handle = ""; password = ""
                                } else {
                                    error = res.error ?: "Sign-in failed"
                                }
                            }
                        },
                        modifier = Modifier.padding(start = 12.dp),
                    ) { Text("Sign in") }
                }
            }
        }
    }
}
