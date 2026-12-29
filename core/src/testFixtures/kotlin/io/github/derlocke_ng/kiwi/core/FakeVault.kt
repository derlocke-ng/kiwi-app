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

    override fun can(lock: Lock) = lock !in cannot

    override fun wrap(lock: Lock, plain: ByteArray): ByteArray {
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

    override fun clean(kept: Collection<ByteArray>) {
        keys.keys.retainAll(kept.map { it[0] }.toSet())
    }
}
