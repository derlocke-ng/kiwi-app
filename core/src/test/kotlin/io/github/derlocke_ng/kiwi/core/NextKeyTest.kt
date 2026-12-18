package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/** A master's WireGuard key rotated (kiwi-server 591): the phone follows as the machines' agents do. */
class NextKeyTest {
    private fun key(n: Int): String = Base64.getEncoder().encodeToString(ByteArray(32) { (it + n).toByte() })

    private val old = key(2)
    private val new = key(7)

    private val two = """
        [Interface]
        PrivateKey = ${key(1)}
        Address = 10.8.0.5/32, 10.9.0.5/32

        [Peer]
        PublicKey = $old
        AllowedIPs = 10.8.0.0/16
        Endpoint = a.example.org:51820

        [Peer]
        PublicKey = ${key(4)}
        AllowedIPs = 10.9.0.0/16
        Endpoint = b.example.org:51820
    """.trimIndent()

    private val rotating = listOf(NextKey("10.8.0.1", old, new))
    private val t = 1_800_000_000_000L

    private val other = key(4)
    private val keys = listOf(old, other)
    private val min = 60_000L

    @Test
    fun `what the watch says is added, and an end it says takes no key away`() {
        val config = Wire.parse(two)
        assertEquals(rotating, Wire.learnt(config, emptyList(), rotating))
        assertEquals(rotating, Wire.learnt(config, rotating, rotating))
        // finished while Kiwi was closed: the config kept still has the old key, so the new one stays in use
        val after = Wire.learnt(config, rotating, emptyList())
        assertEquals(rotating, after)
        assertEquals(new, config.withKeys(Wire.keysFor(config, after, mapOf(old to new))).peers[0].publicKey)
        // cancelled and announced anew: the pair of the same master is the new one
        val again = listOf(NextKey("10.8.0.1", old, key(9)))
        assertEquals(again, Wire.learnt(config, rotating, again))
        // another master's beside it; one about no key of this config changes nothing
        val second = NextKey("10.9.0.1", other, key(11))
        assertEquals(rotating + second, Wire.learnt(config, rotating, listOf(second)))
        assertEquals(rotating, Wire.learnt(config, rotating, listOf(NextKey("10.8.0.1", new, key(12)))))
    }

    @Test
    fun `a master silent through a rotation takes its other key, one that shakes hands keeps its own`() {
        val s = Silence()
        // the first look: nothing yet, whatever was heard
        assertEquals(emptyList<Pair<Int, String>>(), s.note(keys, listOf(null, t), rotating, 0, online = true))
        assertEquals(emptyList<Pair<Int, String>>(), s.note(keys, listOf(null, t), rotating, 2 * min, online = true))
        // three minutes awake without a handshake: the new key; the master not rotated is never touched
        assertEquals(listOf(0 to new), s.note(keys, listOf(null, null), rotating, 3 * min, online = true))

        // one that shakes hands, however long it was asleep before, stays
        val h = Silence()
        h.note(keys, listOf(t, t), rotating, 0, online = true)
        h.note(keys, listOf(t + 130_000, t), rotating, 2 * min, online = true)
        assertEquals(emptyList<Pair<Int, String>>(), h.note(keys, listOf(t + 130_000, t), rotating, 3 * min + 30_000, online = true))
        assertEquals(emptyList<Pair<Int, String>>(), h.note(keys, listOf(t + 260_000, t), rotating, 4 * min + 30_000, online = true))
    }

    @Test
    fun `asleep or without a network, nothing counts as silence`() {
        val s = Silence()
        s.note(keys, listOf(t, t), rotating, 0, online = true)
        // the uptime clock stands still while the phone sleeps: an hour later in wall time is a minute here
        assertEquals(emptyList<Pair<Int, String>>(), s.note(keys, listOf(t, t), rotating, min, online = true))
        // no network for ten minutes: nothing is due, and the silence starts again when it is back
        for (m in 2..12) assertEquals(emptyList<Pair<Int, String>>(), s.note(keys, listOf(t, t), rotating, m * min, online = false))
        assertEquals(emptyList<Pair<Int, String>>(), s.note(keys, listOf(t, t), rotating, 14 * min, online = true))
        assertEquals(listOf(0 to new), s.note(keys, listOf(t, t), rotating, 15 * min, online = true))
    }

    @Test
    fun `a key that does not answer either waits twice as long each time, at most a quarter hour, and one that answers starts over`() {
        val s = Silence()
        s.note(keys, listOf(null, t), rotating, 0, online = true)
        assertEquals(listOf(0 to new), s.note(keys, listOf(null, t), rotating, 3 * min, online = true))
        s.swapped(old, new, 3 * min)
        val onNew = listOf(new, other)
        // the master is merely off: the new key gets six minutes, then the old one twelve, then fifteen
        assertEquals(emptyList<Pair<Int, String>>(), s.note(onNew, listOf(null, t), rotating, 8 * min, online = true))
        assertEquals(listOf(0 to old), s.note(onNew, listOf(null, t), rotating, 9 * min, online = true))
        s.swapped(new, old, 9 * min)
        assertEquals(emptyList<Pair<Int, String>>(), s.note(keys, listOf(null, t), rotating, 20 * min, online = true))
        assertEquals(listOf(0 to new), s.note(keys, listOf(null, t), rotating, 21 * min, online = true))
        s.swapped(old, new, 21 * min)
        assertEquals(emptyList<Pair<Int, String>>(), s.note(onNew, listOf(null, t), rotating, 35 * min, online = true))
        assertEquals(listOf(0 to old), s.note(onNew, listOf(null, t), rotating, 36 * min, online = true))
        s.swapped(new, old, 36 * min)
        // it answers: three minutes again from then on
        s.note(keys, listOf(t + 1, t), rotating, 37 * min, online = true)
        assertEquals(emptyList<Pair<Int, String>>(), s.note(keys, listOf(t + 1, t), rotating, 39 * min, online = true))
        assertEquals(listOf(0 to new), s.note(keys, listOf(t + 1, t), rotating, 40 * min, online = true))
    }

    @Test
    fun `two masters rotated at once are each followed`() {
        val both = listOf(NextKey("10.8.0.1", old, new), NextKey("10.9.0.1", other, key(8)))
        val s = Silence()
        s.note(keys, listOf(null, null), both, 0, online = true)
        assertEquals(listOf(0 to new, 1 to key(8)), s.note(keys, listOf(null, null), both, 3 * min, online = true))
    }

    @Test
    fun `the key in use is the one the tunnel is started with`() {
        val onNew = Wire.parse(two).withKeys(mapOf(old to new)).peers
        assertEquals(new, onNew[0].publicKey)
        assertEquals(other, onNew[1].publicKey)
    }

    @Test
    fun `a key followed stays only while that master is rotated and the config still names the other`() {
        val wire = Wire.parse(two)
        assertEquals(mapOf(old to new), Wire.keysFor(wire, rotating, mapOf(old to new)))
        // the rotation over: the config as the control node gave it
        assertEquals(emptyMap<String, String>(), Wire.keysFor(wire, emptyList(), mapOf(old to new)))
        // the config names the new key now (its switch): nothing to follow
        assertEquals(emptyMap<String, String>(), Wire.keysFor(Wire.parse(two.replace(old, new)), rotating, mapOf(old to new)))
        // a key no rotation names is never taken
        assertEquals(emptyMap<String, String>(), Wire.keysFor(wire, rotating, mapOf(old to key(9))))
        assertEquals(emptyMap<String, String>(), Wire.keysFor(wire, rotating, mapOf(old to old)))
    }

    @Test
    fun `what is kept says the rotation and the key followed, and the tunnel uses it`() {
        val kept = VpnKept(two, name = "pixel", sum = "abc", on = true, next = rotating, keys = mapOf(old to new))
        val back = VpnKept.parse(kept.json())!!
        assertEquals(rotating, back.next)
        assertEquals(mapOf(old to new), back.keys)
        assertEquals(new, back.wire().peers[0].publicKey)
        assertTrue("PublicKey = $new" in back.wire().text())
        // the config itself is as the control node made it
        assertTrue("PublicKey = $old" in back.config)
        // a key kept beside a config that no longer fits it is dropped on reading
        assertEquals(emptyMap<String, String>(), VpnKept.parse(kept.copy(next = emptyList()).json())!!.keys)
    }

    @Test
    fun `vpn_next is read with addresses and keys only as they should be`() {
        assertEquals(
            rotating,
            Wire.nextOf(
                listOf(
                    Triple("10.8.0.1", old, new),
                    Triple("not an address", old, new),
                    Triple("10.8.0.2", "short", new),
                    Triple("10.8.0.3", old, old),
                    Triple(null, old, new),
                ),
            ),
        )
    }

    @Test
    fun `the device API's vpn_next comes with the device`() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val k = AgeKey.new()
            val api = Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", k), k)
            node.devices["pixel"] = two
            assertEquals(emptyList<NextKey>(), Devices.get(api, "pixel").next)
            node.vpnNext = """[{"address": "10.8.0.1", "old": "$old", "new": "$new"}]"""
            assertEquals(rotating, Devices.get(api, "pixel").next)
        }
    }
}
