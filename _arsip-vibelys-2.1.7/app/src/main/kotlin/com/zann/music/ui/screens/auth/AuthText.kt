package com.zann.music.ui.screens.auth

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.zann.music.R
import com.zann.music.data.profile.AuthError

@Composable
fun authErrorText(error: AuthError): String = stringResource(
    when (error) {
        AuthError.USERNAME_INVALID -> R.string.auth_err_username_invalid
        AuthError.USERNAME_TAKEN -> R.string.auth_err_username_taken
        AuthError.PASSWORD_SHORT -> R.string.auth_err_password_short
        AuthError.PASSWORD_MISMATCH -> R.string.auth_err_password_mismatch
        AuthError.WRONG_CREDENTIALS -> R.string.auth_err_wrong
        AuthError.TOO_MANY_ATTEMPTS -> R.string.auth_err_locked
    },
)
