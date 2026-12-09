package com.buildinggovernance.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.buildinggovernance.app.BuildConfig
import com.buildinggovernance.app.model.AuthSession
import com.buildinggovernance.app.ui.components.HomeWallpaperPreset
import com.buildinggovernance.app.ui.components.HomeWallpaperSettings
import com.buildinggovernance.app.ui.components.SystemDateFormat
import com.buildinggovernance.app.ui.components.SystemFormatSettings
import com.buildinggovernance.app.ui.components.WallpaperOverlayLevel
import java.io.File
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class BiometricCredential(
    val email: String,
    val password: String,
    val displayName: String,
    val useInAppSandbox: Boolean,
)

class SessionStore(context: Context) {
    private val preferences = context.getSharedPreferences("auth_session", Context.MODE_PRIVATE)
    private val biometricPreferences = context.getSharedPreferences("biometric_vault", Context.MODE_PRIVATE)
    private val formatPreferences = context.getSharedPreferences("system_format_settings", Context.MODE_PRIVATE)
    private val wallpaperPreferences = context.getSharedPreferences("home_wallpaper_settings", Context.MODE_PRIVATE)
    private val keyAlias = "building_governance_session_v1"

    fun read(): AuthSession? {
        val iv = preferences.getString("iv", null) ?: return null
        val payload = preferences.getString("payload", null) ?: return null
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
            val decoded = cipher.doFinal(Base64.decode(payload, Base64.NO_WRAP)).toString(Charsets.UTF_8)
            val value = JSONObject(decoded)
            val useSandbox = BuildConfig.ALLOW_LOCAL_TEST && value.optBoolean("useInAppSandbox", false)
            AuthSession(
                accessToken = value.getString("accessToken"),
                refreshToken = value.getString("refreshToken"),
                expiresAt = value.getLong("expiresAt"),
                useInAppSandbox = useSandbox,
            )
        } catch (_: Exception) {
            clear()
            null
        }
    }

    fun save(session: AuthSession) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val plainText = JSONObject()
            .put("accessToken", session.accessToken)
            .put("refreshToken", session.refreshToken)
            .put("expiresAt", session.expiresAt)
            .put("useInAppSandbox", BuildConfig.ALLOW_LOCAL_TEST && session.useInAppSandbox)
            .toString()
            .toByteArray(Charsets.UTF_8)
        val encrypted = cipher.doFinal(plainText)
        preferences.edit()
            .putString("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("payload", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .apply()
    }

    fun clear() {
        preferences.edit().clear().apply()
    }

    fun readBiometricCredential(): BiometricCredential? {
        val iv = biometricPreferences.getString("iv", null) ?: return null
        val payload = biometricPreferences.getString("payload", null) ?: return null
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
            val decoded = cipher.doFinal(Base64.decode(payload, Base64.NO_WRAP)).toString(Charsets.UTF_8)
            val value = JSONObject(decoded)
            val email = value.optString("email")
            val password = value.optString("password")
            if (email.isBlank() || password.isBlank()) return null
            BiometricCredential(
                email = email,
                password = password,
                displayName = value.optString("displayName"),
                useInAppSandbox = BuildConfig.ALLOW_LOCAL_TEST && value.optBoolean("useInAppSandbox", false),
            )
        } catch (_: Exception) {
            clearBiometricCredential()
            null
        }
    }

    fun saveBiometricCredential(credential: BiometricCredential) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val plainText = JSONObject()
            .put("email", credential.email.trim())
            .put("password", credential.password)
            .put("displayName", credential.displayName.trim())
            .put("useInAppSandbox", BuildConfig.ALLOW_LOCAL_TEST && credential.useInAppSandbox)
            .toString()
            .toByteArray(Charsets.UTF_8)
        val encrypted = cipher.doFinal(plainText)
        biometricPreferences.edit()
            .putString("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("payload", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .apply()
    }

    fun clearBiometricCredential() {
        biometricPreferences.edit().clear().apply()
    }

    fun readFormatSettings(): SystemFormatSettings {
        val dateFormat = formatPreferences.getString("date_format", null)
            ?.takeIf { it.isNotBlank() }
            ?: SystemDateFormat.DD_MM_YYYY.pattern
        val currencyUnit = formatPreferences.getString("currency_unit", null)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "VND"
        val decimalPlaces = formatPreferences.getInt("decimal_places", 2).coerceIn(0, 2)
        return SystemFormatSettings(
            dateFormat = dateFormat,
            currencyUnit = currencyUnit,
            decimalPlaces = decimalPlaces,
        )
    }

    fun saveFormatSettings(settings: SystemFormatSettings) {
        formatPreferences.edit()
            .putString("date_format", settings.dateFormat.ifBlank { SystemDateFormat.DD_MM_YYYY.pattern })
            .putString("currency_unit", settings.currencyUnit.trim().ifBlank { "VND" })
            .putInt("decimal_places", settings.decimalPlaces.coerceIn(0, 2))
            .apply()
    }

    fun readHomeWallpaperSettings(): HomeWallpaperSettings {
        val rawMode = wallpaperPreferences.getString("mode", HomeWallpaperSettings.MODE_PRESET)
            ?: HomeWallpaperSettings.MODE_PRESET
        val presetId = HomeWallpaperPreset.fromId(wallpaperPreferences.getString("preset_id", null)).id
        val customPath = wallpaperPreferences.getString("custom_image_path", null).orEmpty()
        val overlay = WallpaperOverlayLevel.fromId(wallpaperPreferences.getString("custom_overlay", null))
        val validCustom = rawMode == HomeWallpaperSettings.MODE_CUSTOM &&
            customPath.isNotBlank() &&
            File(customPath).exists()
        return HomeWallpaperSettings(
            mode = if (validCustom) HomeWallpaperSettings.MODE_CUSTOM else HomeWallpaperSettings.MODE_PRESET,
            presetId = presetId,
            customImagePath = if (validCustom) customPath else "",
            customOverlayLevel = overlay,
        )
    }

    fun saveHomeWallpaperSettings(settings: HomeWallpaperSettings) {
        val validCustom = settings.mode == HomeWallpaperSettings.MODE_CUSTOM &&
            settings.customImagePath.isNotBlank() &&
            File(settings.customImagePath).exists()
        wallpaperPreferences.edit()
            .putString("mode", if (validCustom) HomeWallpaperSettings.MODE_CUSTOM else HomeWallpaperSettings.MODE_PRESET)
            .putString("preset_id", settings.resolvedPreset.id)
            .putString("custom_image_path", settings.customImagePath.takeIf { validCustom }.orEmpty())
            .putString("custom_overlay", settings.customOverlayLevel.id)
            .apply()
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(keyAlias, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }
}
