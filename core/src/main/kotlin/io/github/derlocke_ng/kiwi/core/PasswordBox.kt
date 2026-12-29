package io.github.derlocke_ng.kiwi.core

import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** The shortest password or PIN of Kiwi's own. */
const val MIN_PASSWORD = 6

/** How long a password is as it counts: signs, not what a keyboard writes one sign with. */
fun passwordLength(password: String): Int = PasswordBox.typed(password).let { it.codePointCount(0, it.length) }

/**
 * A secret under a password: Argon2id makes the key, AES-256-GCM seals. The box is
 * `version | salt | nonce | sealed`, 45 bytes longer than the secret.
 */
internal object PasswordBox {
    private const val VERSION: Byte = 2

    // version 1 took the letters as they were typed (NFC); 2 takes the same digit of another script, or an emoji with or without
    // its style mark, for the same: another keyboard writes them differently, and nobody would see why
    private const val FIRST: Byte = 1
    private const val SALT = 16
    private const val NONCE = 12
    private const val TAG_BITS = 128

    // both: Argon2id, 32 MiB, three passes, one lane
    private const val MEMORY_KIB = 32 * 1024
    private const val PASSES = 3

    fun seal(password: String, secret: ByteArray): ByteArray {
        // (how long it has to be is asked where a new one is set, Phone's check: a rekey seals under the one there is)
        val random = SecureRandom()
        val salt = ByteArray(SALT).also(random::nextBytes)
        val nonce = ByteArray(NONCE).also(random::nextBytes)
        val sealed = Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.ENCRYPT_MODE, key(typed(password), salt), GCMParameterSpec(TAG_BITS, nonce))
            doFinal(secret)
        }
        return byteArrayOf(VERSION) + salt + nonce + sealed
    }

    fun open(password: String, box: ByteArray): ByteArray {
        if (box.size <= 1 + SALT + NONCE || box[0] != VERSION && box[0] != FIRST) throw KiwiException(Problem.KeyLost)
        val salt = box.copyOfRange(1, 1 + SALT)
        val nonce = box.copyOfRange(1 + SALT, 1 + SALT + NONCE)
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").run {
                init(Cipher.DECRYPT_MODE, key(if (box[0] == FIRST) Normalizer.normalize(password, Normalizer.Form.NFC) else typed(password), salt), GCMParameterSpec(TAG_BITS, nonce))
                doFinal(box, 1 + SALT + NONCE, box.size - 1 - SALT - NONCE)
            }
        } catch (e: GeneralSecurityException) {
            throw KiwiException(Problem.WrongPassword, e)
        }
    }

    /** What was typed, however the keyboard writes it. */
    fun typed(password: String): String =
        Normalizer.normalize(password, Normalizer.Form.NFKC).filter { it != '\uFE0F' && it != '\uFE0E' }.map { c -> if (Character.isDigit(c)) '0' + Character.digit(c, 10) else c }.joinToString("")

    private fun key(password: String, salt: ByteArray): SecretKeySpec {
        val out = ByteArray(32)
        val text = password.toByteArray()
        Argon2BytesGenerator().run {
            init(
                Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                    .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                    .withSalt(salt)
                    .withMemoryAsKB(MEMORY_KIB)
                    .withIterations(PASSES)
                    .withParallelism(1)
                    .build(),
            )
            generateBytes(text, out)
        }
        text.fill(0)
        // (it keeps a copy of its own)
        return SecretKeySpec(out, "AES").also { out.fill(0) }
    }
}
