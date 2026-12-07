package app.blockseq.android.crypto

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import app.blockseq.android.data.Store
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

/** Fingerprint unlock can't be used now; the message says why and what to do. */
class FingerprintUnavailable(message: String) : Exception(message)

/** The user chose "Use password" or cancelled the prompt. */
class FingerprintCancelled : Exception("Cancelled")

/**
 * Unlocking #Encrypted blocks with a fingerprint (opt in, Settings → Security).
 *
 * The content key is kept on the phone, encrypted (AES-GCM) with a key in the
 * Android Keystore that never leaves the phone's secure hardware (StrongBox
 * when there is one) and that only a fresh strong-biometric match can use:
 * every unlock needs a fingerprint, with no grace period and no fallback to
 * the phone's PIN (the app's own password field is the fallback). Enrolling
 * a new fingerprint destroys that Keystore key, so fingerprint unlock turns
 * itself off and the encryption password is needed again.
 */
object FingerprintUnlock {
    private const val ALIAS = "blockseq-fingerprint-unlock"
    private val b64e = Base64.getEncoder()
    private val b64d = Base64.getDecoder()

    /** Why fingerprint unlock can't be turned on, or null when it can. */
    fun unavailableReason(context: Context): String? = when (BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG)) {
        BiometricManager.BIOMETRIC_SUCCESS -> null
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> "No fingerprint is set up on this phone (Settings → Security & privacy)."
        BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE, BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> "This phone has no strong fingerprint sensor available."
        else -> "Fingerprint unlock isn't available on this phone right now."
    }

    fun enabled(store: Store) = store.fingerprintKey != null

    /** Turns fingerprint unlock on for [contentKey]: asks for a fingerprint, then keeps the key encrypted. */
    suspend fun enable(activity: FragmentActivity, store: Store, contentKey: ByteArray) {
        unavailableReason(activity)?.let { throw FingerprintUnavailable(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, newKey()) }
        val ok = prompt(activity, cipher, "Turn on fingerprint unlock", "Touch the sensor to unlock encrypted blocks with this fingerprint from now on.")
        store.fingerprintKey = b64e.encodeToString(ok.iv) + ":" + b64e.encodeToString(ok.doFinal(contentKey))
    }

    /**
     * The content key, after a fingerprint match. Checked against the server's
     * key check, so a key from before a change of encryption password is never
     * used. Throws [FingerprintCancelled] for "Use password".
     */
    suspend fun unlock(activity: FragmentActivity, store: Store, setup: EncryptionSetup): ByteArray {
        val (iv, data) = store.fingerprintKey?.split(':')?.takeIf { it.size == 2 } ?: throw FingerprintUnavailable("Fingerprint unlock is off.")
        val key = existingKey() ?: run { disable(store); throw FingerprintUnavailable("Fingerprint unlock was reset. Unlock with your password, then turn it on again in Settings.") }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        try {
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, b64d.decode(iv)))
        } catch (_: KeyPermanentlyInvalidatedException) {
            disable(store)
            throw FingerprintUnavailable("A fingerprint was added or removed on this phone, so fingerprint unlock was turned off. Unlock with your password, then turn it on again in Settings.")
        }
        val ok = prompt(activity, cipher, "Unlock encrypted blocks", null)
        val raw = ok.doFinal(b64d.decode(data))
        if (setup.check.isNotEmpty() && setup.check != BlockCrypto.checkOf(raw)) {
            raw.fill(0)
            disable(store)
            throw FingerprintUnavailable("The encryption password changed, so fingerprint unlock was turned off. Unlock with the new password, then turn it on again in Settings.")
        }
        return raw
    }

    /** Turns it off: forgets the encrypted content key and destroys the Keystore key. */
    fun disable(store: Store) {
        store.fingerprintKey = null
        runCatching { keyStore().deleteEntry(ALIAS) }
    }

    private suspend fun prompt(activity: FragmentActivity, cipher: Cipher, title: String, subtitle: String?): Cipher = suspendCoroutine { cont ->
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .apply { subtitle?.let(::setSubtitle) }
            .setAllowedAuthenticators(BIOMETRIC_STRONG)
            .setNegativeButtonText("Use password")
            .setConfirmationRequired(false)
            .build()
        BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                val c = result.cryptoObject?.cipher
                if (c != null) cont.resume(Result.success(c)) else cont.resume(Result.failure(FingerprintUnavailable("Fingerprint unlock failed.")))
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                val cancelled = errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON || errorCode == BiometricPrompt.ERROR_USER_CANCELED || errorCode == BiometricPrompt.ERROR_CANCELED
                cont.resume(Result.failure(if (cancelled) FingerprintCancelled() else FingerprintUnavailable(errString.toString())))
            }
            // A finger that doesn't match: the prompt stays open and says so itself.
        }).authenticate(info, BiometricPrompt.CryptoObject(cipher))
    }.getOrThrow()

    private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun existingKey(): SecretKey? = (keyStore().getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey

    /** A fresh Keystore key (replacing any old one) that needs a strong biometric match for every use. */
    private fun newKey(): SecretKey {
        runCatching { keyStore().deleteEntry(ALIAS) }
        fun spec(strongBox: Boolean) = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
                else @Suppress("DEPRECATION") setUserAuthenticationValidityDurationSeconds(-1)
                if (strongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) setIsStrongBoxBacked(true)
            }
            .build()
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        return try {
            gen.init(spec(strongBox = true)); gen.generateKey()
        } catch (_: StrongBoxUnavailableException) {
            gen.init(spec(strongBox = false)); gen.generateKey()
        }
    }
}

/** The FragmentActivity behind a Compose context (BiometricPrompt needs one). */
fun Context.fragmentActivity(): FragmentActivity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is FragmentActivity) return c
        c = c.baseContext
    }
    return null
}
