package com.markscene.app.ui.security

import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.fragment.app.FragmentActivity
import androidx.core.content.ContextCompat
import com.markscene.app.R

class BiometricAuthenticator(private val activity: FragmentActivity) {
    // Android 9·10 은 강한 생체 인증과 화면 잠금을 함께 물을 수 없다. 그대로 물으면 화면 잠금이 있어도 쓸 수 없다고 답한다.
    private val allowed = BiometricManager.Authenticators.DEVICE_CREDENTIAL or
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.P..Build.VERSION_CODES.Q) BiometricManager.Authenticators.BIOMETRIC_WEAK
        else BiometricManager.Authenticators.BIOMETRIC_STRONG

    fun isBiometricAvailable(): Boolean {
        val biometricManager = BiometricManager.from(activity)
        return when (biometricManager.canAuthenticate(allowed)) {
            BiometricManager.BIOMETRIC_SUCCESS -> true
            else -> false
        }
    }

    fun authenticate(
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val biometricPrompt = BiometricPrompt(activity, executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    onError(errString.toString())
                }

                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    onError(activity.getString(R.string.lock_failed))
                }
            })

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(activity.getString(R.string.unlock))
            .setSubtitle(activity.getString(R.string.lock_prompt))
            .setAllowedAuthenticators(allowed)
            .build()

        biometricPrompt.authenticate(promptInfo)
    }
}
