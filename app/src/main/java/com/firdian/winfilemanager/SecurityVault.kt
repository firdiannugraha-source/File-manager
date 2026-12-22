package com.firdian.winfilemanager

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

// Preferensi keamanan & brankas
private const val SEC_PREFS_NAME = "win_file_manager_security"
private const val KEY_PIN_SALT = "vault_pin_salt"
private const val KEY_PIN_HASH = "vault_pin_hash"
private const val KEY_MASTER_WRAPPED_PIN = "vault_master_wrapped_pin"
private const val KEY_MASTER_WRAPPED_PIN_IV = "vault_master_wrapped_pin_iv"
private const val KEY_MASTER_WRAP_SALT = "vault_master_wrap_salt"
private const val KEY_MASTER_WRAPPED_BIO = "vault_master_wrapped_bio"
private const val KEY_MASTER_WRAPPED_BIO_IV = "vault_master_wrapped_bio_iv"
const val KEY_APP_LOCK_ENABLED = "pref_app_lock_enabled"
const val KEY_VAULT_BIOMETRIC_ENABLED = "pref_vault_biometric_enabled"
const val KEY_VAULT_AUTO_LOCK_BG = "pref_vault_auto_lock_bg"

private const val KEYSTORE_ALIAS_VAULT = "finmanager_vault_bio_key"
private const val PBKDF2_ITERATIONS = 100_000
private const val VAULT_CHUNK_SIZE = 64 * 1024 // 64 KB chunk untuk enkripsi streaming AES-256-GCM
private val VAULT_MAGIC = byteArrayOf(0x46, 0x4D, 0x56, 0x31) // "FMV1"

data class VaultEntry(
    val id: String,
    val vaultFile: File,
    val originalName: String,
    val originalSize: Long,
    val lockedAt: Long,
    val encryptedSize: Long
)

object VaultCrypto {
    private val rng = SecureRandom()

    private fun prefs(context: Context) = context.getSharedPreferences(SEC_PREFS_NAME, Context.MODE_PRIVATE)

    fun getVaultDir(context: Context): File = File(context.filesDir, "finmanager_vault").apply {
        if (!exists()) mkdirs()
        val nomedia = File(this, ".nomedia")
        if (!nomedia.exists()) try { nomedia.createNewFile() } catch (_: Exception) {}
    }

    fun getVaultTempDir(context: Context): File = File(context.cacheDir, "vault_preview_tmp").apply {
        if (!exists()) mkdirs()
    }

    fun wipeVaultTempCache(context: Context) {
        try {
            val dir = File(context.cacheDir, "vault_preview_tmp")
            if (dir.exists()) dir.deleteRecursively()
        } catch (_: Exception) {
        }
    }

    fun isPinConfigured(context: Context): Boolean {
        val p = prefs(context)
        return p.contains(KEY_PIN_HASH) && p.contains(KEY_PIN_SALT) && p.contains(KEY_MASTER_WRAPPED_PIN)
    }

    fun isAppLockEnabled(context: Context): Boolean =
        isPinConfigured(context) && prefs(context).getBoolean(KEY_APP_LOCK_ENABLED, false)

    fun setAppLockEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_APP_LOCK_ENABLED, enabled && isPinConfigured(context)).apply()
    }

    fun isBiometricEnabled(context: Context): Boolean =
        isPinConfigured(context) &&
            prefs(context).getBoolean(KEY_VAULT_BIOMETRIC_ENABLED, false) &&
            prefs(context).contains(KEY_MASTER_WRAPPED_BIO)

    fun isAutoLockOnBackground(context: Context): Boolean =
        prefs(context).getBoolean(KEY_VAULT_AUTO_LOCK_BG, true)

    fun setAutoLockOnBackground(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_VAULT_AUTO_LOCK_BG, enabled).apply()
    }

    private fun deriveKey(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private fun gcmEncrypt(keyBytes: ByteArray, plain: ByteArray): Pair<ByteArray, ByteArray> {
        val iv = ByteArray(12).also { rng.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        return iv to cipher.doFinal(plain)
    }

    private fun gcmDecrypt(keyBytes: ByteArray, iv: ByteArray, cipherText: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        return cipher.doFinal(cipherText)
    }

    private fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun unb64(str: String): ByteArray = Base64.decode(str, Base64.NO_WRAP)

    private fun getOrCreateKeystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEYSTORE_ALIAS_VAULT, null) as? SecretKey)?.let { return it }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS_VAULT,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(false)
            .build()
        kg.init(spec)
        return kg.generateKey()
    }

    /** Simpan SALINAN master key terenkripsi Keystore agar bisa dibuka via BiometricPrompt. */
    fun enableBiometricUnlock(context: Context, masterKey: ByteArray): Boolean {
        return try {
            val ksKey = getOrCreateKeystoreKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, ksKey)
            val wrapped = cipher.doFinal(masterKey)
            prefs(context).edit()
                .putString(KEY_MASTER_WRAPPED_BIO, b64(wrapped))
                .putString(KEY_MASTER_WRAPPED_BIO_IV, b64(cipher.iv))
                .putBoolean(KEY_VAULT_BIOMETRIC_ENABLED, true)
                .apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun disableBiometricUnlock(context: Context) {
        prefs(context).edit()
            .remove(KEY_MASTER_WRAPPED_BIO)
            .remove(KEY_MASTER_WRAPPED_BIO_IV)
            .putBoolean(KEY_VAULT_BIOMETRIC_ENABLED, false)
            .apply()
    }

    /** Dipanggil HANYA setelah BiometricPrompt sukses mengautentikasi pengguna. */
    fun unlockMasterKeyWithBiometric(context: Context): ByteArray? {
        return try {
            val p = prefs(context)
            val wrappedStr = p.getString(KEY_MASTER_WRAPPED_BIO, null) ?: return null
            val ivStr = p.getString(KEY_MASTER_WRAPPED_BIO_IV, null) ?: return null
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val ksKey = ks.getKey(KEYSTORE_ALIAS_VAULT, null) as? SecretKey ?: return null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, ksKey, GCMParameterSpec(128, unb64(ivStr)))
            cipher.doFinal(unb64(wrappedStr))
        } catch (_: Exception) {
            // Jika kunci Keystore tidak valid, nonaktifkan biometrik dengan aman (PIN tetap bekerja).
            disableBiometricUnlock(context)
            null
        }
    }

    /** Setup PIN pertama kali dan buat Master Key AES-256 acak. */
    fun setupPin(context: Context, pin: String): ByteArray {
        val pinSalt = ByteArray(16).also { rng.nextBytes(it) }
        val pinHash = deriveKey(pin, pinSalt)
        val wrapSalt = ByteArray(16).also { rng.nextBytes(it) }
        val wrapKey = deriveKey(pin, wrapSalt)
        val masterKey = ByteArray(32).also { rng.nextBytes(it) }
        val (iv, wrapped) = gcmEncrypt(wrapKey, masterKey)

        prefs(context).edit()
            .putString(KEY_PIN_SALT, b64(pinSalt))
            .putString(KEY_PIN_HASH, b64(pinHash))
            .putString(KEY_MASTER_WRAP_SALT, b64(wrapSalt))
            .putString(KEY_MASTER_WRAPPED_PIN_IV, b64(iv))
            .putString(KEY_MASTER_WRAPPED_PIN, b64(wrapped))
            .apply()
        return masterKey
    }

    /** Verifikasi PIN secara constant-time dan kembalikan Master Key jika cocok. */
    fun verifyPinAndUnlock(context: Context, pin: String): ByteArray? {
        val p = prefs(context)
        val saltStr = p.getString(KEY_PIN_SALT, null) ?: return null
        val hashStr = p.getString(KEY_PIN_HASH, null) ?: return null
        val wrapSaltStr = p.getString(KEY_MASTER_WRAP_SALT, null) ?: return null
        val ivStr = p.getString(KEY_MASTER_WRAPPED_PIN_IV, null) ?: return null
        val wrappedStr = p.getString(KEY_MASTER_WRAPPED_PIN, null) ?: return null

        val computedHash = deriveKey(pin, unb64(saltStr))
        if (!MessageDigest.isEqual(computedHash, unb64(hashStr))) return null

        return try {
            val wrapKey = deriveKey(pin, unb64(wrapSaltStr))
            gcmDecrypt(wrapKey, unb64(ivStr), unb64(wrappedStr))
        } catch (_: Exception) {
            null
        }
    }

    /** Ganti PIN dengan re-wrapping Master Key yang sama sehingga file di Brankas tidak perlu dienkripsi ulang. */
    fun changePin(context: Context, currentPin: String, newPin: String): Boolean {
        val masterKey = verifyPinAndUnlock(context, currentPin) ?: return false
        val newPinSalt = ByteArray(16).also { rng.nextBytes(it) }
        val newPinHash = deriveKey(newPin, newPinSalt)
        val newWrapSalt = ByteArray(16).also { rng.nextBytes(it) }
        val newWrapKey = deriveKey(newPin, newWrapSalt)
        val (iv, wrapped) = gcmEncrypt(newWrapKey, masterKey)

        prefs(context).edit()
            .putString(KEY_PIN_SALT, b64(newPinSalt))
            .putString(KEY_PIN_HASH, b64(newPinHash))
            .putString(KEY_MASTER_WRAP_SALT, b64(newWrapSalt))
            .putString(KEY_MASTER_WRAPPED_PIN_IV, b64(iv))
            .putString(KEY_MASTER_WRAPPED_PIN, b64(wrapped))
            .apply()
        return true
    }

    /** Menghitung nonce 12-byte unik untuk tiap chunk AES-GCM dari base IV + index chunk. */
    private fun chunkIv(baseIv: ByteArray, chunkIndex: Long): ByteArray {
        val out = baseIv.copyOf(12)
        val idxBytes = ByteBuffer.allocate(8).putLong(chunkIndex).array()
        for (i in 0 until 8) {
            out[4 + i] = (out[4 + i].toInt() xor idxBytes[i].toInt()).toByte()
        }
        return out
    }

    /** Enkripsi file secara streaming ke Brankas menggunakan AES-256-GCM (format FMV1). */
    suspend fun encryptFileToVault(
        context: Context,
        source: File,
        masterKey: ByteArray,
        deleteOriginal: Boolean,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Boolean = withContext(Dispatchers.IO) {
        if (!source.isFile || !source.exists()) return@withContext false
        val vaultDir = getVaultDir(context)
        val id = "${System.currentTimeMillis()}_${rng.nextInt(100000)}"
        val destFile = File(vaultDir, "$id.fmv")
        val tmpFile = File(vaultDir, "$id.fmv.part")
        try {
            val totalSize = source.length().coerceAtLeast(1L)
            val metaJson = JSONObject().apply {
                put("name", source.name)
                put("size", source.length())
                put("lockedAt", System.currentTimeMillis())
                put("origPath", source.absolutePath)
            }.toString().toByteArray(Charsets.UTF_8)

            val (metaIv, metaCipher) = gcmEncrypt(masterKey, metaJson)
            val baseIv = ByteArray(12).also { rng.nextBytes(it) }
            val keySpec = SecretKeySpec(masterKey, "AES")
            val buf = ByteArray(VAULT_CHUNK_SIZE)
            var processed = 0L
            var chunkIndex = 0L

            DataOutputStream(BufferedOutputStream(FileOutputStream(tmpFile))).use { dos ->
                dos.write(VAULT_MAGIC)
                dos.write(metaIv)
                dos.writeInt(metaCipher.size)
                dos.write(metaCipher)
                dos.write(baseIv)

                BufferedInputStream(FileInputStream(source)).use { bis ->
                    while (true) {
                        ensureActive()
                        var filled = 0
                        while (filled < VAULT_CHUNK_SIZE) {
                            val r = bis.read(buf, filled, VAULT_CHUNK_SIZE - filled)
                            if (r == -1) break
                            filled += r
                        }
                        if (filled <= 0) break
                        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                        cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(128, chunkIv(baseIv, chunkIndex)))
                        val encryptedChunk = cipher.doFinal(buf, 0, filled)
                        dos.writeInt(encryptedChunk.size)
                        dos.write(encryptedChunk)
                        processed += filled
                        chunkIndex++
                        onProgress((processed.toFloat() / totalSize.toFloat()).coerceIn(0f, 0.99f), source.name)
                    }
                }
                // Penanda EOF (panjang chunk = 0)
                dos.writeInt(0)
            }

            if (!tmpFile.renameTo(destFile)) {
                tmpFile.delete()
                return@withContext false
            }
            if (deleteOriginal) {
                try { source.delete() } catch (_: Exception) {}
            }
            onProgress(1f, source.name)
            true
        } catch (e: CancellationException) {
            tmpFile.delete()
            destFile.delete()
            throw e
        } catch (_: Exception) {
            tmpFile.delete()
            destFile.delete()
            false
        }
    }

    /** Baca hanya header metadata terenkripsi untuk menampilkan daftar Brankas dengan cepat. */
    suspend fun listVaultEntries(context: Context, masterKey: ByteArray): List<VaultEntry> = withContext(Dispatchers.IO) {
        val vaultDir = getVaultDir(context)
        val files = vaultDir.listFiles { f -> f.isFile && f.extension.equals("fmv", true) } ?: return@withContext emptyList()
        val entries = mutableListOf<VaultEntry>()
        files.forEach { file ->
            try {
                DataInputStream(BufferedInputStream(FileInputStream(file))).use { dis ->
                    val magic = ByteArray(4)
                    dis.readFully(magic)
                    if (!magic.contentEquals(VAULT_MAGIC)) return@use
                    val metaIv = ByteArray(12)
                    dis.readFully(metaIv)
                    val metaLen = dis.readInt()
                    if (metaLen <= 0 || metaLen > 16384) return@use
                    val metaCipher = ByteArray(metaLen)
                    dis.readFully(metaCipher)
                    val metaBytes = gcmDecrypt(masterKey, metaIv, metaCipher)
                    val obj = JSONObject(String(metaBytes, Charsets.UTF_8))
                    entries.add(
                        VaultEntry(
                            id = file.nameWithoutExtension,
                            vaultFile = file,
                            originalName = obj.optString("name", file.name),
                            originalSize = obj.optLong("size", 0L),
                            lockedAt = obj.optLong("lockedAt", file.lastModified()),
                            encryptedSize = file.length()
                        )
                    )
                }
            } catch (_: Exception) {
                // Lewati file korup / bukan milik master key ini
            }
        }
        entries.sortedByDescending { it.lockedAt }
    }

    /** Dekripsi satu entri Brankas secara streaming ke file tujuan. */
    suspend fun decryptVaultEntry(
        entry: VaultEntry,
        destFile: File,
        masterKey: ByteArray,
        deleteFromVault: Boolean = false,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Boolean = withContext(Dispatchers.IO) {
        val tmpDest = File(destFile.parentFile, "${destFile.name}.fmvtmp")
        try {
            val totalSize = entry.originalSize.coerceAtLeast(1L)
            val keySpec = SecretKeySpec(masterKey, "AES")
            var written = 0L
            var chunkIndex = 0L

            DataInputStream(BufferedInputStream(FileInputStream(entry.vaultFile))).use { dis ->
                val magic = ByteArray(4)
                dis.readFully(magic)
                if (!magic.contentEquals(VAULT_MAGIC)) return@withContext false
                val metaIv = ByteArray(12)
                dis.readFully(metaIv)
                val metaLen = dis.readInt()
                if (metaLen <= 0 || metaLen > 16384) return@withContext false
                val metaCipher = ByteArray(metaLen)
                dis.readFully(metaCipher)
                // Verifikasi integritas header
                gcmDecrypt(masterKey, metaIv, metaCipher)

                val baseIv = ByteArray(12)
                dis.readFully(baseIv)

                BufferedOutputStream(FileOutputStream(tmpDest)).use { bos ->
                    while (true) {
                        ensureActive()
                        val encLen = dis.readInt()
                        if (encLen == 0) break
                        if (encLen < 0 || encLen > VAULT_CHUNK_SIZE + 1024) throw SecurityException("Ukuran chunk tidak valid")
                        val encChunk = ByteArray(encLen)
                        dis.readFully(encChunk)
                        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                        cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(128, chunkIv(baseIv, chunkIndex)))
                        val plain = cipher.doFinal(encChunk)
                        bos.write(plain)
                        written += plain.size
                        chunkIndex++
                        onProgress((written.toFloat() / totalSize.toFloat()).coerceIn(0f, 0.99f), entry.originalName)
                    }
                }
            }

            if (destFile.exists()) destFile.delete()
            if (!tmpDest.renameTo(destFile)) {
                tmpDest.delete()
                return@withContext false
            }
            if (deleteFromVault) {
                try { entry.vaultFile.delete() } catch (_: Exception) {}
            }
            onProgress(1f, entry.originalName)
            true
        } catch (e: CancellationException) {
            tmpDest.delete()
            throw e
        } catch (_: Exception) {
            tmpDest.delete()
            false
        }
    }

    fun deleteVaultEntry(entry: VaultEntry): Boolean = try {
        entry.vaultFile.delete()
    } catch (_: Exception) {
        false
    }
}

object BiometricAuthHelper {
    fun canAuthenticate(context: Context): Boolean {
        return try {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                    val bm = context.getSystemService(BiometricManager::class.java) ?: return false
                    bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
                }
                Build.VERSION.SDK_INT == Build.VERSION_CODES.Q -> {
                    val bm = context.getSystemService(BiometricManager::class.java) ?: return false
                    @Suppress("DEPRECATION")
                    bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
                }
                Build.VERSION.SDK_INT == Build.VERSION_CODES.P -> {
                    context.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
                }
                else -> false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun promptBiometric(
        activity: Activity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            onError("Biometrik memerlukan Android 9 atau lebih baru")
            return
        }
        try {
            val executor = ContextCompat.getMainExecutor(activity)
            val cancelSignal = CancellationSignal()
            val prompt = BiometricPrompt.Builder(activity)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButton("Gunakan PIN", executor) { _, _ -> }
                .build()
            prompt.authenticate(
                cancelSignal,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        super.onAuthenticationSucceeded(result)
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        super.onAuthenticationError(errorCode, errString)
                        if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED &&
                            errorCode != BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                        ) {
                            onError(errString?.toString() ?: "Autentikasi biometrik gagal")
                        }
                    }
                }
            )
        } catch (_: Exception) {
            onError("Tidak dapat membuka autentikasi biometrik")
        }
    }
}

@Composable
fun PinLockOverlay(
    title: String,
    subtitle: String,
    showBiometricButton: Boolean,
    dismissible: Boolean = false,
    onDismiss: (() -> Unit)? = null,
    onRequestBiometric: (() -> Unit)? = null,
    onVerifyPin: (String) -> Boolean
) {
    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }

    fun submitPin() {
        if (pin.length < 4) {
            errorMsg = "Masukkan minimal 4 digit PIN"
            return
        }
        if (onVerifyPin(pin)) {
            pin = ""
            errorMsg = null
        } else {
            errorMsg = "PIN salah, coba lagi"
            pin = ""
        }
    }

    LaunchedEffect(Unit) {
        try { focusRequester.requestFocus() } catch (_: Exception) {}
        if (showBiometricButton && onRequestBiometric != null) {
            onRequestBiometric()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.98f))
            .focusRequester(focusRequester)
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (val code = e.nativeKeyEvent.keyCode) {
                    in android.view.KeyEvent.KEYCODE_0..android.view.KeyEvent.KEYCODE_9 -> {
                        if (pin.length < 8) { pin += (code - android.view.KeyEvent.KEYCODE_0); errorMsg = null }
                        true
                    }
                    in android.view.KeyEvent.KEYCODE_NUMPAD_0..android.view.KeyEvent.KEYCODE_NUMPAD_9 -> {
                        if (pin.length < 8) { pin += (code - android.view.KeyEvent.KEYCODE_NUMPAD_0); errorMsg = null }
                        true
                    }
                    android.view.KeyEvent.KEYCODE_DEL -> {
                        if (pin.isNotEmpty()) pin = pin.dropLast(1)
                        true
                    }
                    android.view.KeyEvent.KEYCODE_ENTER, android.view.KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                        submitPin()
                        true
                    }
                    android.view.KeyEvent.KEYCODE_ESCAPE -> {
                        if (dismissible && onDismiss != null) { onDismiss(); true } else false
                    }
                    else -> false
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
            }
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f), textAlign = TextAlign.Center)

            // Indikator titik PIN
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                val dotCount = maxOf(4, pin.length)
                repeat(dotCount) { i ->
                    val filled = i < pin.length
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(if (filled) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .border(
                                width = 1.5.dp,
                                color = if (errorMsg != null) Color(0xFFE53935) else MaterialTheme.colorScheme.primary.copy(alpha = if (filled) 1f else 0.45f),
                                shape = CircleShape
                            )
                    )
                }
            }

            Box(modifier = Modifier.height(18.dp), contentAlignment = Alignment.Center) {
                errorMsg?.let { Text(it, fontSize = 12.sp, color = Color(0xFFE53935)) }
            }

            // Keypad 3x4
            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("BIO", "0", "DEL")
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { r ->
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        r.forEach { key ->
                            when (key) {
                                "BIO" -> {
                                    if (showBiometricButton && onRequestBiometric != null) {
                                        Box(
                                            modifier = Modifier
                                                .size(62.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                                .clickable { onRequestBiometric() },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Fingerprint, contentDescription = "Biometrik", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.size(62.dp))
                                    }
                                }
                                "DEL" -> {
                                    Box(
                                        modifier = Modifier
                                            .size(62.dp)
                                            .clip(CircleShape)
                                            .clickable(enabled = pin.isNotEmpty()) { pin = pin.dropLast(1); errorMsg = null },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Backspace, contentDescription = "Hapus", tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (pin.isNotEmpty()) 0.85f else 0.3f))
                                    }
                                }
                                else -> {
                                    Box(
                                        modifier = Modifier
                                            .size(62.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                            .clickable {
                                                if (pin.length < 8) {
                                                    pin += key
                                                    errorMsg = null
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(key, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (dismissible && onDismiss != null) {
                    TextButton(onClick = onDismiss) { Text("Batal") }
                }
                Button(onClick = { submitPin() }, enabled = pin.length >= 4) {
                    Text("Buka Kunci")
                }
            }
        }
    }
}

@Composable
fun SetupPinDialog(
    isChangeMode: Boolean,
    onDismiss: () -> Unit,
    onSetup: (newPin: String) -> Unit,
    onChange: (oldPin: String, newPin: String) -> Boolean
) {
    var oldPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isChangeMode) "Ubah PIN Brankas & Aplikasi" else "Buat PIN Brankas & Aplikasi", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "PIN (4–8 digit) melindungi brankas terenkripsi AES-256-GCM dan kunci aplikasi. Simpan baik-baik karena file terenkripsi tidak bisa dipulihkan tanpa PIN.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
                if (isChangeMode) {
                    OutlinedTextField(
                        value = oldPin,
                        onValueChange = { oldPin = it.filter(Char::isDigit).take(8); errorMsg = null },
                        label = { Text("PIN saat ini") },
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { newPin = it.filter(Char::isDigit).take(8); errorMsg = null },
                    label = { Text("PIN baru (4–8 digit)") },
                    singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { confirmPin = it.filter(Char::isDigit).take(8); errorMsg = null },
                    label = { Text("Konfirmasi PIN baru") },
                    singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                errorMsg?.let { Text(it, fontSize = 11.sp, color = Color(0xFFE53935)) }
            }
        },
        confirmButton = {
            Button(onClick = {
                when {
                    newPin.length < 4 -> errorMsg = "PIN minimal 4 digit"
                    newPin != confirmPin -> errorMsg = "Konfirmasi PIN tidak cocok"
                    isChangeMode -> {
                        if (onChange(oldPin, newPin)) onDismiss()
                        else errorMsg = "PIN saat ini salah"
                    }
                    else -> {
                        onSetup(newPin)
                        onDismiss()
                    }
                }
            }) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
fun VaultScreenDialog(
    entries: List<VaultEntry>,
    isLoading: Boolean,
    onLockNow: () -> Unit,
    onChangePin: () -> Unit,
    onPreviewEntry: (VaultEntry) -> Unit,
    onRestoreEntry: (VaultEntry) -> Unit,
    onDeleteEntry: (VaultEntry) -> Unit,
    onDismiss: () -> Unit
) {
    var pendingDelete by remember { mutableStateOf<VaultEntry?>(null) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(modifier = Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth().fillMaxHeight()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.EnhancedEncryption, contentDescription = null, tint = Color(0xFF00897B), modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Brankas Terenkripsi (AES-256-GCM)", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            val totalBytes = entries.sumOf { it.originalSize }
                            Text("${entries.size} file • ${formatSize(totalBytes)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                        IconButton(onClick = onChangePin) { Icon(Icons.Rounded.Password, contentDescription = "Ubah PIN") }
                        IconButton(onClick = onLockNow) { Icon(Icons.Rounded.Lock, contentDescription = "Kunci Brankas") }
                        IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Tutup") }
                    }
                    HorizontalDivider()

                    when {
                        isLoading -> Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                        entries.isEmpty() -> Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f))
                                Text("Brankas masih kosong", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    "Klik kanan / tahan pada file lalu pilih \"Kunci ke Brankas (AES-256)\" untuk memindahkan dan mengenkripsi file sensitif ke ruang penyimpanan privat.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                        else -> LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(entries, key = { it.id }) { entry ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier.fillMaxWidth().clickable { onPreviewEntry(entry) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color(0xFF00897B), modifier = Modifier.size(22.dp))
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(entry.originalName, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${formatSize(entry.originalSize)} • Dikunci ${formatDate(entry.lockedAt)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                        }
                                        IconButton(onClick = { onPreviewEntry(entry) }) {
                                            Icon(Icons.Rounded.Visibility, contentDescription = "Buka sementara", modifier = Modifier.size(20.dp))
                                        }
                                        IconButton(onClick = { onRestoreEntry(entry) }) {
                                            Icon(Icons.Rounded.LockOpen, contentDescription = "Dekripsi & Pulihkan", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                        }
                                        IconButton(onClick = { pendingDelete = entry }) {
                                            Icon(Icons.Rounded.DeleteForever, contentDescription = "Hapus permanen", tint = Color(0xFFE53935), modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider()
                    Text(
                        "File sementara saat membuka isi brankas otomatis dihapus ketika brankas ditutup atau dikunci.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }

    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Hapus Permanen?") },
            text = { Text("\"${entry.originalName}\" akan dihapus permanen dari Brankas dan tidak bisa dipulihkan.", fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = {
                    val target = entry
                    pendingDelete = null
                    onDeleteEntry(target)
                }) { Text("Hapus", color = Color(0xFFE53935)) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Batal") } }
        )
    }
}
