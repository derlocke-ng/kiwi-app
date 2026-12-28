package io.github.derlocke_ng.kiwi.core

/** A vault that only turns the bytes around: enough to see that the plain key is never written. */
class FakeVault(val cannot: Set<Lock> = emptySet()) : Vault {
    /** The locks whose owner was not asked yet. */
    val locked = mutableSetOf<Lock>()
    val forgotten = mutableSetOf<Lock>()
    var wraps = 0

    override fun can(lock: Lock) = lock !in cannot

    override fun wrap(lock: Lock, plain: ByteArray): ByteArray {
        wraps++
        forgotten -= lock
        return plain.reversedArray()
    }

    override fun open(lock: Lock, wrapped: ByteArray): ByteArray {
        if (lock in forgotten) throw KiwiException(Problem.KeyLost)
        if (lock in locked) throw KiwiException(Problem.Locked)
        return wrapped.reversedArray()
    }

    override fun forget(lock: Lock) {
        forgotten += lock
    }
}
