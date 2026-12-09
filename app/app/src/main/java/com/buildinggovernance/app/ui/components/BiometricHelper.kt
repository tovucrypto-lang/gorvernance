package com.buildinggovernance.app.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat

data class BiometricAvailability(
    val canAuthenticate: Boolean,
    val hasHardware: Boolean,
    val isBiometricEnrolled: Boolean,
    val statusText: String,
)

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun checkBiometricAvailability(context: Context): BiometricAvailability {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
        return BiometricAvailability(
            canAuthenticate = false,
            hasHardware = false,
            isBiometricEnrolled = false,
            statusText = "Thiết bị chạy Android dưới 9.0 chưa hỗ trợ TouchID/FaceID",
        )
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val manager = context.getSystemService(BiometricManager::class.java)
            ?: return BiometricAvailability(
                canAuthenticate = false,
                hasHardware = false,
                isBiometricEnrolled = false,
                statusText = "Không kiểm tra được cảm biến sinh trắc học",
            )
        val bioWeak = manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
        val bioOrDevice = manager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
        )
        return when {
            bioWeak == BiometricManager.BIOMETRIC_SUCCESS -> BiometricAvailability(
                canAuthenticate = true,
                hasHardware = true,
                isBiometricEnrolled = true,
                statusText = "Dùng vân tay hoặc khuôn mặt (TouchID/FaceID) để đăng nhập nhanh",
            )
            bioOrDevice == BiometricManager.BIOMETRIC_SUCCESS -> BiometricAvailability(
                canAuthenticate = true,
                hasHardware = bioWeak != BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
                isBiometricEnrolled = false,
                statusText = "Xác thực nhanh bằng sinh trắc học hoặc mã khóa thiết bị",
            )
            bioOrDevice == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricAvailability(
                canAuthenticate = false,
                hasHardware = true,
                isBiometricEnrolled = false,
                statusText = "Thiết bị chưa cài đặt vân tay, khuôn mặt hoặc khóa màn hình",
            )
            else -> BiometricAvailability(
                canAuthenticate = false,
                hasHardware = false,
                isBiometricEnrolled = false,
                statusText = "Thiết bị không hỗ trợ xác thực sinh trắc học",
            )
        }
    }
    val hasFingerprint = context.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
    return if (hasFingerprint) {
        BiometricAvailability(
            canAuthenticate = true,
            hasHardware = true,
            isBiometricEnrolled = true,
            statusText = "Dùng vân tay (TouchID) để đăng nhập nhanh",
        )
    } else {
        BiometricAvailability(
            canAuthenticate = false,
            hasHardware = false,
            isBiometricEnrolled = false,
            statusText = "Thiết bị không có cảm biến vân tay",
        )
    }
}

fun launchBiometricPrompt(
    context: Context,
    title: String,
    subtitle: String,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
) {
    val activity = context.findActivity()
    if (activity == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
        onError("Không thể mở hộp thoại xác thực sinh trắc học.")
        return
    }
    val executor = ContextCompat.getMainExecutor(activity)
    val builder = BiometricPrompt.Builder(activity)
        .setTitle(title)
        .setSubtitle(subtitle)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        builder.setAllowedAuthenticators(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
        )
    } else {
        builder.setNegativeButton("Hủy", executor) { _, _ ->
            onError("Đã hủy xác thực TouchID/FaceID.")
        }
    }

    val prompt = builder.build()
    val cancellationSignal = CancellationSignal()
    prompt.authenticate(
        cancellationSignal,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                super.onAuthenticationError(errorCode, errString)
                val cancelled = errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                if (!cancelled) {
                    onError(errString?.toString().orEmpty().ifBlank { "Xác thực sinh trắc học không thành công." })
                }
            }
        },
    )
}
