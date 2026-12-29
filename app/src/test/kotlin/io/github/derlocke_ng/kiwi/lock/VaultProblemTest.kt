package io.github.derlocke_ng.kiwi.lock

import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.UserNotAuthenticatedException
import io.github.derlocke_ng.kiwi.core.Lock
import io.github.derlocke_ng.kiwi.core.Problem
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.InvalidKeyException
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import javax.crypto.BadPaddingException
import javax.crypto.IllegalBlockSizeException

/** What a Keystore throws, and what that means for a way to unlock: a way is called gone only where it is. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VaultProblemTest {
    @Test
    fun goneForGood() {
        for (lock in Lock.entries) {
            assertEquals(Problem.KeyLost, vaultProblem(lock, KeyPermanentlyInvalidatedException()))
            assertEquals(Problem.KeyLost, vaultProblem(lock, UnrecoverableKeyException().apply { initCause(KeyPermanentlyInvalidatedException()) }))
            assertEquals(Problem.KeyLost, vaultProblem(lock, BadPaddingException()))
        }
    }

    @Test
    fun theOwnerIsAskedWhereAKeystoreDoesNotSayWhy() {
        for (lock in listOf(Lock.Biometric, Lock.ScreenLock)) {
            for (e in listOf(UserNotAuthenticatedException(), IllegalBlockSizeException(), InvalidKeyException(), ProviderException())) {
                assertEquals("$lock $e", Problem.Locked, vaultProblem(lock, e))
            }
        }
    }

    /** A key that cannot be got at all: asked again and again, the owner's yes would change nothing. */
    @Test
    fun aKeyThatCannotBeGotIsNotAskedForForEver() {
        for (lock in listOf(Lock.Password, Lock.ScreenLock)) assertEquals(Problem.KeptUnread, vaultProblem(lock, UnrecoverableKeyException()))
        // the fingerprint has the password beside it, which makes it a new key; an older Kiwi's stands alone
        assertEquals(Problem.KeyLost, vaultProblem(Lock.Biometric, UnrecoverableKeyException()))
        assertEquals(Problem.KeptUnread, vaultProblem(Lock.Biometric, UnrecoverableKeyException(), old = true))
    }

    /** Some Keystores wrap what they mean. */
    @Test
    fun whatIsWrappedIsReadToo() {
        assertEquals(Problem.KeyLost, vaultProblem(Lock.Password, ProviderException(BadPaddingException())))
    }

    @Test
    fun aPasswordsKeyThatDoesNotAnswerIsNotLost() {
        for (e in listOf(ProviderException(), InvalidKeyException(), IllegalBlockSizeException())) {
            assertEquals(Problem.KeptUnread, vaultProblem(Lock.Password, e))
        }
    }
}
