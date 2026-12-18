package io.github.derlocke_ng.kiwi

/** A Keystore that can say no for a moment ([busy] times), or have lost its key ([gone]). */
class FakeSealer : Sealer {
    var busy = 0
    var gone = false

    override fun seal(plain: ByteArray): ByteArray = byteArrayOf(7) + plain.map { (it.toInt() xor 0x5a).toByte() }

    override fun open(sealed: ByteArray): ByteArray {
        if (gone) throw SealBroken()
        if (busy > 0) {
            busy--
            throw java.security.ProviderException("Keystore operation failed")
        }
        return sealed.drop(1).map { (it.toInt() xor 0x5a).toByte() }.toByteArray()
    }

    override fun forget() {
        gone = true
    }
}
