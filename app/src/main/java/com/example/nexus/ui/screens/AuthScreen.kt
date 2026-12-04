package com.example.nexus.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.nexus.viewmodel.NexusViewModel
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassCircularProgressRing
import com.example.ui.theme.GlassSegmentedControl
import com.example.ui.theme.GlassTextField
import com.example.ui.theme.LocalLiquidGlassColors
import com.example.ui.theme.NexusMultiColorStops
import com.example.ui.theme.Typography
import com.example.ui.theme.liquidGlassSurface
import com.example.ui.theme.rememberNexusMultiColorBrush

@Composable
fun AuthScreen(
    viewModel: NexusViewModel,
    modifier: Modifier = Modifier
) {
    BackHandler { viewModel.navigateBack() }

    val context = LocalContext.current
    val colors = LocalLiquidGlassColors.current

    var isRegisterMode by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val webClientId = "522845405708-m6h7k8n9rondijus0ccae35t89sdh5ir.apps.googleusercontent.com"

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(52.dp))
        Text(
            text = "Sign in to NEXUS",
            style = Typography.titleLarge.copy(color = colors.textPrimary),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(4.dp))

        Box(
            modifier = Modifier
                .size(80.dp)
                .liquidGlassSurface(
                    shape = CircleShape,
                    fillColor = colors.surfaceElevated,
                    shadowElevation = 12.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.nexus_logo),
                contentDescription = "NEXUS Logo",
                modifier = Modifier.size(52.dp)
            )
        }

        Text(
            text = "NEXUS Orbit Account",
            style = Typography.headlineMedium.copy(
                brush = androidx.compose.ui.graphics.Brush.horizontalGradient(NexusMultiColorStops)
            )
        )
        Text(
            text = "One unified identity for NEXUS, Dino Intelligence, Prime, and My Lab",
            style = Typography.bodySmall.copy(color = colors.textSecondary)
        )

        GlassSegmentedControl(
            items = listOf("Sign In", "Create Account"),
            selectedIndex = if (isRegisterMode) 1 else 0,
            onItemSelected = { isRegisterMode = it == 1 },
            modifier = Modifier.fillMaxWidth(),
            itemLabel = { it }
        )

        GlassCard(
            elevated = true,
            rimBrushOverride = rememberNexusMultiColorBrush(alpha = 0.6f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (isRegisterMode) {
                    GlassTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        placeholder = "Display Name",
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        singleLine = true,
                        testTag = "auth_name_input"
                    )
                }

                GlassTextField(
                    value = email,
                    onValueChange = { email = it },
                    placeholder = "Email address",
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Email,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    testTag = "auth_email_input"
                )

                GlassTextField(
                    value = password,
                    onValueChange = { password = it },
                    placeholder = "Password",
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    testTag = "auth_password_input"
                )

                if (errorMessage != null) {
                    Text(
                        text = errorMessage ?: "",
                        style = Typography.bodySmall.copy(color = colors.error),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }

                GlassButton(
                    onClick = {
                        if (email.isBlank() || password.isBlank()) {
                            errorMessage = "Please enter email and password."
                            return@GlassButton
                        }
                        isLoading = true
                        errorMessage = null

                        if (isRegisterMode) {
                            viewModel.registerWithEmail(email, password, displayName) { success, err ->
                                isLoading = false
                                if (success) {
                                    Toast.makeText(context, "NEXUS account created!", Toast.LENGTH_SHORT).show()
                                    viewModel.navigateBack()
                                } else {
                                    errorMessage = err ?: "Registration failed."
                                }
                            }
                        } else {
                            viewModel.loginWithEmail(email, password) { success, err ->
                                isLoading = false
                                if (success) {
                                    Toast.makeText(context, "Signed in to NEXUS!", Toast.LENGTH_SHORT).show()
                                    viewModel.navigateBack()
                                } else {
                                    errorMessage = err ?: "Sign in failed."
                                }
                            }
                        }
                    },
                    isPrimary = true,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "submit_auth_button"
                ) {
                    if (isLoading) {
                        GlassCircularProgressRing(progress = 0.7f, modifier = Modifier.size(22.dp))
                    } else {
                        Text(
                            text = if (isRegisterMode) "Create NEXUS Account" else "Sign In",
                            style = Typography.labelLarge.copy(color = Color.White)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f).height(1.dp).background(colors.divider))
                    Text("  OR  ", style = Typography.labelSmall.copy(color = colors.textTertiary))
                    Box(modifier = Modifier.weight(1f).height(1.dp).background(colors.divider))
                }

                GlassButton(
                    onClick = {
                        isLoading = true
                        errorMessage = null
                        viewModel.signInWithGoogle(webClientId) { success, err ->
                            isLoading = false
                            if (success) {
                                Toast.makeText(context, "Signed in with Google!", Toast.LENGTH_SHORT).show()
                                viewModel.navigateBack()
                            } else {
                                errorMessage = err ?: "Google Sign-In failed."
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "google_sign_in_button"
                ) {
                    Text(
                        text = "Continue with Google",
                        style = Typography.labelLarge.copy(color = colors.textPrimary)
                    )
                }
            }
        }
    }
}
