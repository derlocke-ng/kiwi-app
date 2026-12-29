package io.github.derlocke_ng.kiwi.core

/** A vault that only turns the bytes around, each by a key of its own: enough to see that the plain key is never written. */
class FakeVault(val cannot: Set<Lock> = emptySet()) : Vault {
    /** The locks whose owner was not asked yet. */
    val locked = mutableSetOf<Lock>()

    /** The keys there are: a number, and its lock. [lost]: locks whose keys the phone made void. */
    val keys = mutableMapOf<Byte, Lock>()
    val lost = mutableSetOf<Lock>()
    var wraps = 0

    /** What a wrap or an opening throws where the phone's Keystore does not answer. */
    var trouble: Problem? = null

    /** Kiwi is killed before this many more steps of the Keystore are done (each key made, each key deleted); -1: never. */
    var diesIn = -1

    private fun step() {
        if (diesIn == 0) throw Killed()
        if (diesIn > 0) diesIn--
    }

    override fun can(lock: Lock) = lock !in cannot

    override fun wrap(lock: Lock, plain: ByteArray): ByteArray {
        step()
        wraps++
        lost -= lock
        keys[wraps.toByte()] = lock
        return byteArrayOf(wraps.toByte()) + plain.reversedArray()
    }

    override fun open(lock: Lock, wrapped: ByteArray, released: javax.crypto.Cipher?): ByteArray {
        trouble?.let { throw KiwiException(it) }
        if (keys[wrapped[0]] != lock || lock in lost) throw KiwiException(Problem.KeyLost)
        if (lock in locked) throw KiwiException(Problem.Locked)
        return wrapped.drop(1).toByteArray().reversedArray()
    }

    override fun clean(kept: Collection<Pair<Lock, ByteArray>>) {
        val stay = kept.map { it.second[0] }.toSet()
        for (key in keys.keys.toList()) if (key !in stay) {
            step()
            keys.remove(key)
        }
    }
}

/** Android ended Kiwi here: nothing after it is done, and nothing in Kiwi can answer it. */
class Killed : Error("killed")
