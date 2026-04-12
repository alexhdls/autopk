package com.example.autopkmobileapp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.autopkmobileapp.ui.theme.AutoPKAccent
import com.example.autopkmobileapp.ui.theme.AutoPKDark
import com.example.autopkmobileapp.ui.theme.AutoPKGray
import com.example.autopkmobileapp.ui.theme.AutoPKSurface

private const val MAX_NAME_LENGTH = 40

// Soft, neutral gradient: light mint wash → off-white (readable with black text)
private val WelcomeGradient = Brush.verticalGradient(
    colors = listOf(
        AutoPKSurface,
        Color(0xFFF5FAF7),
        Color.White
    )
)

@Composable
fun WelcomeScreen(
    onContinue: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var nameInput by remember { mutableStateOf("") }
    val trimmed = nameInput.trim()
    val canContinue = trimmed.isNotEmpty()
    val keyboard = LocalSoftwareKeyboardController.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(WelcomeGradient)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Welcome to AutoPK",
            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
            color = AutoPKDark,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Let's personalize your dashboard. What should we call you?",
            style = MaterialTheme.typography.bodyLarge,
            color = AutoPKDark.copy(alpha = 0.78f),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(32.dp))
        OutlinedTextField(
            value = nameInput,
            onValueChange = { if (it.length <= MAX_NAME_LENGTH) nameInput = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Your name") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    keyboard?.hide()
                    if (canContinue) onContinue(trimmed)
                }
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = AutoPKDark,
                unfocusedTextColor = AutoPKDark,
                focusedBorderColor = AutoPKDark,
                unfocusedBorderColor = AutoPKDark.copy(alpha = 0.5f),
                focusedLabelColor = AutoPKDark,
                unfocusedLabelColor = AutoPKDark.copy(alpha = 0.7f),
                cursorColor = AutoPKAccent,
                focusedContainerColor = Color.White.copy(alpha = 0.95f),
                unfocusedContainerColor = Color.White.copy(alpha = 0.95f)
            ),
            shape = MaterialTheme.shapes.large
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = { onContinue(trimmed) },
            enabled = canContinue,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = AutoPKAccent,
                contentColor = Color.White,
                disabledContainerColor = AutoPKGray.copy(alpha = 0.35f),
                disabledContentColor = AutoPKDark.copy(alpha = 0.45f)
            )
        ) {
            Text("Continue")
        }
    }
}
