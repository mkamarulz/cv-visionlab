package com.example.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.math.sqrt

data class EnrolledTemplateInfo(
    val id: String,
    val label: String,
    val enrolledAtMs: Long,
    val dimensions: Int
)

data class VerificationMatch(
    val matchedLabel: String,
    val cosineSimilarity: Float,
    val isMatch: Boolean
)

/**
 * Encrypts consent-based geometric face templates at rest using Android Keystore AES-256-GCM.
 * Raw images and plaintext biometric vectors are never written to disk or synced off-device.
 */
class BiometricVault(private val context: Context) {

    private val keyAlias = "visionlab_biometric_aes_key"
    private val vaultFile: File get() = File(context.filesDir, "biometric_vault.enc")

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore"
        )
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plainText: String): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return ByteBuffer.allocate(4 + iv.size + encrypted.size)
            .putInt(iv.size)
            .put(iv)
            .put(encrypted)
            .array()
    }

    private fun decrypt(payload: ByteArray): String {
        val buffer = ByteBuffer.wrap(payload)
        val ivLen = buffer.int
        val iv = ByteArray(ivLen).also { buffer.get(it) }
        val encrypted = ByteArray(buffer.remaining()).also { buffer.get(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(encrypted), Charsets.UTF_8)
    }

    suspend fun enrollTemplate(label: String, vector: FloatArray): EnrolledTemplateInfo =
        withContext(Dispatchers.IO) {
            require(vector.isNotEmpty()) { "Geometry vector must not be empty." }
            val normalized = normalize(vector)
            val id = "tpl_${System.currentTimeMillis()}"
            val enrolledAt = System.currentTimeMillis()
            val encodedVec = Base64.encodeToString(floatArrayToBytes(normalized), Base64.NO_WRAP)

            val root = loadRootJson()
            val entry = JSONObject().apply {
                put("id", id)
                put("label", label.trim().ifEmpty { "Enrolled Subject" })
                put("enrolledAtMs", enrolledAt)
                put("dimensions", normalized.size)
                put("vector", encodedVec)
            }
            root.put(id, entry)
            vaultFile.writeBytes(encrypt(root.toString()))
            EnrolledTemplateInfo(id, entry.getString("label"), enrolledAt, normalized.size)
        }

    suspend fun listTemplates(): List<EnrolledTemplateInfo> = withContext(Dispatchers.IO) {
        val root = loadRootJson()
        val result = mutableListOf<EnrolledTemplateInfo>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val obj = root.getJSONObject(k)
            result.add(
                EnrolledTemplateInfo(
                    id = obj.getString("id"),
                    label = obj.getString("label"),
                    enrolledAtMs = obj.getLong("enrolledAtMs"),
                    dimensions = obj.getInt("dimensions")
                )
            )
        }
        result.sortedByDescending { it.enrolledAtMs }
    }

    suspend fun verify(candidateVector: FloatArray, threshold: Float = 0.90f): VerificationMatch? =
        withContext(Dispatchers.IO) {
            val root = loadRootJson()
            if (root.length() == 0) return@withContext null
            val normCandidate = normalize(candidateVector)
            var bestLabel = ""
            var bestSim = -1f
            val keys = root.keys()
            while (keys.hasNext()) {
                val obj = root.getJSONObject(keys.next())
                val stored = bytesToFloatArray(
                    Base64.decode(obj.getString("vector"), Base64.NO_WRAP)
                )
                if (stored.size == normCandidate.size) {
                    val sim = dot(normCandidate, stored)
                    if (sim > bestSim) {
                        bestSim = sim
                        bestLabel = obj.getString("label")
                    }
                }
            }
            if (bestLabel.isEmpty()) null
            else VerificationMatch(
                matchedLabel = bestLabel,
                cosineSimilarity = bestSim.coerceIn(-1f, 1f),
                isMatch = bestSim >= threshold
            )
        }

    suspend fun deleteTemplate(id: String) = withContext(Dispatchers.IO) {
        if (!vaultFile.exists()) return@withContext
        val root = loadRootJson()
        root.remove(id)
        if (root.length() == 0) {
            vaultFile.delete()
        } else {
            vaultFile.writeBytes(encrypt(root.toString()))
        }
    }

    suspend fun deleteAll() = withContext(Dispatchers.IO) {
        if (vaultFile.exists()) vaultFile.delete()
    }

    private fun loadRootJson(): JSONObject {
        if (!vaultFile.exists()) return JSONObject()
        return runCatching { JSONObject(decrypt(vaultFile.readBytes())) }
            .getOrDefault(JSONObject())
    }

    private fun normalize(v: FloatArray): FloatArray {
        val norm = sqrt(v.fold(0f) { acc, x -> acc + x * x })
        return if (norm > 1e-6f) FloatArray(v.size) { v[it] / norm } else v.copyOf()
    }

    private fun dot(a: FloatArray, b: FloatArray): Float {
        var s = 0f
        for (i in a.indices) s += a[i] * b[i]
        return s
    }

    private fun floatArrayToBytes(arr: FloatArray): ByteArray {
        val buf = ByteBuffer.allocate(arr.size * 4)
        arr.forEach { buf.putFloat(it) }
        return buf.array()
    }

    private fun bytesToFloatArray(bytes: ByteArray): FloatArray {
        val buf = ByteBuffer.wrap(bytes)
        return FloatArray(bytes.size / 4) { buf.float }
    }
}
