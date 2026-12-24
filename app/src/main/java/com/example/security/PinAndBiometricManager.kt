package com.example.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.util.SalonTimeAndValidation
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

enum class PinVerifyResult {
  SUCCESS,
  INVALID_PIN,
  LOCKED_OUT,
  NO_PIN_SET,
}

data class PinCheckOutcome(
  val result: PinVerifyResult,
  val remainingAttempts: Int,
  val lockSecondsRemaining: Int = 0,
)

/**
 * Stores 4-to-6 digit PINs as a salted PBKDF2-HMAC-SHA256 hash sealed with Android Keystore AES-256-GCM.
 * Enforces max 5 failed attempts followed by a 30-second lockout delay, and requires the old PIN to change.
 */
class PinAndBiometricManager(private val context: Context) {

  companion object {
    const val MAX_ATTEMPTS = 5
    const val LOCKOUT_DELAY_MS = 30_000L
    private const val PREF_NAME = "atul_salon_secure_pin_store"
    private const val KEY_PAYLOAD = "sealed_pin_payload"
    private const val KEY_ATTEMPTS = "pin_failed_attempts"
    private const val KEY_LOCK_UNTIL = "pin_lock_until_ms"
    private const val KEY_ALIAS = "atul_salon_pin_master_key"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val PBKDF2_ITERATIONS = 12_000
    private val rng = SecureRandom()

    fun hashPinWithSalt(pin: String, salt: ByteArray): ByteArray {
      val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
      return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    fun generateSalt(): ByteArray = ByteArray(16).also { rng.nextBytes(it) }

    fun encodeSaltedHash(pin: String): String {
      val salt = generateSalt()
      val hash = hashPinWithSalt(pin, salt)
      return Base64.encodeToString(salt, Base64.NO_WRAP) + ":" +
        Base64.encodeToString(hash, Base64.NO_WRAP)
    }

    fun verifySaltedHash(pin: String, stored: String): Boolean {
      val parts = stored.split(':')
      if (parts.size != 2) return false
      val salt = runCatching { Base64.decode(parts[0], Base64.NO_WRAP) }.getOrNull() ?: return false
      val expected = runCatching { Base64.decode(parts[1], Base64.NO_WRAP) }.getOrNull() ?: return false
      val actual = hashPinWithSalt(pin, salt)
      return MessageDigest.isEqual(actual, expected)
    }
  }

  private val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

  fun hasPinSet(): Boolean = !prefs.getString(KEY_PAYLOAD, null).isNullOrBlank()

  fun remainingLockSeconds(): Int {
    val until = prefs.getLong(KEY_LOCK_UNTIL, 0L)
    val diff = until - System.currentTimeMillis()
    return if (diff > 0L) ((diff + 999L) / 1000L).toInt() else 0
  }

  fun remainingAttempts(): Int {
    if (remainingLockSeconds() > 0) return 0
    val used = prefs.getInt(KEY_ATTEMPTS, 0)
    return (MAX_ATTEMPTS - used).coerceAtLeast(0)
  }

  fun setPin(pin: String) {
    require(SalonTimeAndValidation.isValidPin(pin)) { "PIN must be 4 to 6 digits." }
    val rawSaltedHash = encodeSaltedHash(pin)
    val sealed = sealString(rawSaltedHash)
    prefs.edit()
      .putString(KEY_PAYLOAD, sealed)
      .putInt(KEY_ATTEMPTS, 0)
      .remove(KEY_LOCK_UNTIL)
      .apply()
  }

  fun changePin(oldPin: String, newPin: String): PinCheckOutcome {
    val check = verifyPin(oldPin)
    if (check.result != PinVerifyResult.SUCCESS) return check
    setPin(newPin)
    return PinCheckOutcome(PinVerifyResult.SUCCESS, MAX_ATTEMPTS, 0)
  }

  fun verifyPin(pin: String): PinCheckOutcome {
    val sealed = prefs.getString(KEY_PAYLOAD, null)
    if (sealed.isNullOrBlank()) {
      return PinCheckOutcome(PinVerifyResult.NO_PIN_SET, MAX_ATTEMPTS, 0)
    }
    val lockSecs = remainingLockSeconds()
    if (lockSecs > 0) {
      return PinCheckOutcome(PinVerifyResult.LOCKED_OUT, 0, lockSecs)
    }

    val unsealed = if (SalonTimeAndValidation.isValidPin(pin)) unsealString(sealed) else null
    if (unsealed != null && verifySaltedHash(pin, unsealed)) {
      prefs.edit().putInt(KEY_ATTEMPTS, 0).remove(KEY_LOCK_UNTIL).apply()
      return PinCheckOutcome(PinVerifyResult.SUCCESS, MAX_ATTEMPTS, 0)
    }

    val used = prefs.getInt(KEY_ATTEMPTS, 0) + 1
    if (used >= MAX_ATTEMPTS) {
      val lockUntil = System.currentTimeMillis() + LOCKOUT_DELAY_MS
      prefs.edit().putInt(KEY_ATTEMPTS, 0).putLong(KEY_LOCK_UNTIL, lockUntil).apply()
      return PinCheckOutcome(PinVerifyResult.LOCKED_OUT, 0, (LOCKOUT_DELAY_MS / 1000L).toInt())
    }
    prefs.edit().putInt(KEY_ATTEMPTS, used).apply()
    return PinCheckOutcome(PinVerifyResult.INVALID_PIN, (MAX_ATTEMPTS - used).coerceAtLeast(0), 0)
  }

  fun clearPin() {
    prefs.edit().remove(KEY_PAYLOAD).remove(KEY_ATTEMPTS).remove(KEY_LOCK_UNTIL).apply()
  }

  private val biometricAuthenticators =
    BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK

  fun isBiometricAvailable(): Boolean = biometricStatusMessage() == null

  /** Returns null when biometric authentication is ready, or a short user-facing reason otherwise. */
  fun biometricStatusMessage(): String? {
    val manager = BiometricManager.from(context)
    return when (manager.canAuthenticate(biometricAuthenticators)) {
      BiometricManager.BIOMETRIC_SUCCESS -> null
      BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE ->
        "This phone does not have biometric hardware. Use your PIN instead."
      BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE ->
        "Biometric sensor is currently unavailable. Try again or use your PIN."
      BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
        "No fingerprint or face lock is saved on this phone. Add one in Android Settings."
      BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED ->
        "A device security update is required for biometric unlock."
      BiometricManager.BIOMETRIC_ERROR_UNSUPPORTED ->
        "Biometric unlock is not supported on this Android version. Use your PIN."
      else ->
        "Biometric unlock is unavailable on this phone. Use your PIN instead."
    }
  }

  fun promptBiometric(
    activity: FragmentActivity,
    title: String,
    subtitle: String,
    negativeButtonText: String,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
  ) {
    val unavailable = biometricStatusMessage()
    if (unavailable != null) {
      onError(unavailable)
      return
    }
    val executor = ContextCompat.getMainExecutor(activity)
    val callback = object : BiometricPrompt.AuthenticationCallback() {
      override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
        prefs.edit().putInt(KEY_ATTEMPTS, 0).remove(KEY_LOCK_UNTIL).apply()
        onSuccess()
      }

      override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
        if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
          errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
          errorCode != BiometricPrompt.ERROR_CANCELED
        ) {
          onError(errString.toString())
        }
      }
    }
    runCatching {
      val prompt = BiometricPrompt(activity, executor, callback)
      val promptInfo = BiometricPrompt.PromptInfo.Builder()
        .setTitle(title)
        .setSubtitle(subtitle)
        .setNegativeButtonText(negativeButtonText)
        .setAllowedAuthenticators(biometricAuthenticators)
        .setConfirmationRequired(false)
        .build()
      prompt.authenticate(promptInfo)
    }.onFailure { err ->
      onError(err.message ?: "Unable to start biometric prompt. Use your PIN instead.")
    }
  }

  private fun getOrCreateAesKey(): SecretKey? = runCatching {
    val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
    if (existing != null) return@runCatching existing
    val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val spec = KeyGenParameterSpec.Builder(
      KEY_ALIAS,
      KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
    )
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
      .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
      .setKeySize(256)
      .build()
    kg.init(spec)
    kg.generateKey()
  }.getOrNull()

  private fun sealString(plain: String): String {
    val key = getOrCreateAesKey() ?: return "PLAIN:$plain"
    return runCatching {
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.ENCRYPT_MODE, key)
      val cipherText = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
      val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
      val ctB64 = Base64.encodeToString(cipherText, Base64.NO_WRAP)
      "GCM:$ivB64:$ctB64"
    }.getOrElse { "PLAIN:$plain" }
  }

  private fun unsealString(payload: String): String? {
    if (payload.startsWith("PLAIN:")) {
      return payload.removePrefix("PLAIN:")
    }
    if (!payload.startsWith("GCM:")) return null
    val parts = payload.split(':')
    if (parts.size != 3) return null
    val key = getOrCreateAesKey() ?: return null
    return runCatching {
      val iv = Base64.decode(parts[1], Base64.NO_WRAP)
      val ct = Base64.decode(parts[2], Base64.NO_WRAP)
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
      String(cipher.doFinal(ct), Charsets.UTF_8)
    }.getOrNull()
  }
}
