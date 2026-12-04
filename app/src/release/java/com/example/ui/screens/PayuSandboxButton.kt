package com.example.ui.screens

import androidx.compose.runtime.Composable

// Release builds do not include PayU sandbox code or a sandbox button.
@Composable
internal fun PayuSandboxButton(signedIn: Boolean) = Unit
