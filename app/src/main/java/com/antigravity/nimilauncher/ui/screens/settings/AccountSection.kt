package com.antigravity.nimilauncher.ui.screens.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.nimilauncher.App
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.SignInResult
import com.antigravity.nimilauncher.ui.components.AutoCard
import com.antigravity.nimilauncher.ui.components.PrimaryButton
import com.antigravity.nimilauncher.ui.components.SecondaryButton
import com.antigravity.nimilauncher.ui.components.SectionHeading
import com.antigravity.nimilauncher.ui.theme.Auto
import kotlinx.coroutines.launch

/** Account: Google sign-in and this month's billable navigation destination count (beta). */
@Composable
internal fun AccountSection() {
    val colors = Auto.colors
    val context = LocalContext.current
    val app = context.applicationContext as App
    if (!app.auth.available) return
    val user by app.auth.user.collectAsStateWithLifecycle()
    val count by app.navUsage.monthCount.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var failure by remember { mutableStateOf<SignInResult?>(null) }

    SectionHeading(stringResource(R.string.settings_account))
    AutoCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val current = user
            if (current == null) {
                PrimaryButton(
                    text = stringResource(R.string.account_sign_in),
                    onClick = {
                        val activity = context.findActivity() ?: return@PrimaryButton
                        scope.launch { failure = app.auth.signIn(activity).takeUnless { it == SignInResult.SUCCESS } }
                    },
                    icon = Icons.Rounded.AccountCircle,
                )
                failure?.let { result ->
                    if (result != SignInResult.CANCELLED) {
                        Text(text = stringResource(signInErrorText(result)), color = colors.textMuted, fontSize = 14.sp)
                    }
                }
            } else {
                Text(
                    text = current.email ?: stringResource(R.string.account_signed_in),
                    color = colors.text,
                    fontSize = 16.sp,
                )
                Text(
                    text = stringResource(R.string.account_destinations_month, count),
                    color = colors.textMuted,
                    fontSize = 15.sp,
                )
                SecondaryButton(
                    text = stringResource(R.string.account_sign_out),
                    onClick = { app.auth.signOut() },
                    icon = Icons.AutoMirrored.Rounded.Logout,
                )
            }
        }
    }
}

private fun signInErrorText(result: SignInResult): Int = when (result) {
    SignInResult.NO_CREDENTIAL -> R.string.account_error_no_account
    SignInResult.UNAVAILABLE -> R.string.account_error_unavailable
    else -> R.string.account_error_failed
}

/** Walks the [ContextWrapper] chain to the hosting [Activity], or null when there is none. */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
