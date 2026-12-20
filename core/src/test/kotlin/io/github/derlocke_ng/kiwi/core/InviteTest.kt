package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class InviteTest {
    @Test
    fun parsesALink() {
        val invite = Invite.parse("  https://control.box.example.org/#join=abcdefgh.0a1b2c3d \n")
        assertEquals("https://control.box.example.org", invite.url)
        assertEquals("abcdefgh.0a1b2c3d", invite.code)
        assertEquals("0a1b2c3d", invite.caMark)
        // the control page's "Open in Kiwi app" link
        assertEquals("https://control.box.example.org", Invite.parse("kiwi://control.box.example.org/#join=abcdefgh.0a1b2c3d").url)
    }

    // a one-time place, as the masters make it: only the network
    private val joinConfig = """
        [Interface]
        PrivateKey = YAnz5TF+lXXJte14tji3zlMNq+hd2rYUIgJBgB3fBmk=
        Address = 10.8.0.42/32
        DNS = 10.8.0.1

        [Peer]
        PublicKey = xTIBA5rboUvnH4htodjb6e697QjLERt1NAB4mZqp8Dg=
        AllowedIPs = 10.8.0.0/16
        Endpoint = gate.example.org:51820
    """.trimIndent()

    private fun packed(text: String): String {
        val d = java.util.zip.Deflater()
        d.setInput(text.toByteArray())
        d.finish()
        val buf = ByteArray(65536)
        val n = d.deflate(buf)
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(buf.copyOf(n))
    }

    @Test
    fun readsAPhonesOneCode() {
        val link = "https://control.box.example.org/#join=abcdefgh.0a1b2c3d&as=pixel&group=family&vpn=" + packed(joinConfig)
        val invite = Invite.parse(link)
        assertEquals("abcdefgh.0a1b2c3d", invite.code)
        assertEquals("pixel", invite.name)
        assertEquals("family", invite.group)
        assertEquals("pixel-join", invite.joinPlace)
        assertEquals(joinConfig, invite.vpn)
        // neither the code nor the key goes into a log
        assertFalse(invite.toString().contains("abcdefgh") || invite.toString().contains("PrivateKey") || invite.toString().contains("YAnz5"))
        // a network without a master: the invite and the name only
        val bare = Invite.parse("https://control.box.example.org/#join=abcdefgh.0a1b2c3d&as=pixel")
        assertEquals(null, bare.vpn)
        assertEquals("pixel", bare.name)
    }

    @Test
    fun refusesABrokenOneCode() {
        val base = "https://control.box.example.org/#join=abcdefgh.0a1b2c3d"
        val bomb = packed("x".repeat(1_000_000))
        for (text in listOf(
            "$base&as=pixel&vpn=***", "$base&as=pixel&vpn=" + packed("no config"), "$base&vpn=" + packed(joinConfig),
            "$base&as=Pixel%20Phone", "$base&as=pixel&vpn=$bomb", "$base&as=pixel&vpn=" + packed(joinConfig).dropLast(6),
        )) {
            assertEquals(text.take(80), Problem.NotAnInvite, assertThrows(KiwiException::class.java) { Invite.parse(text) }.problem)
        }
    }

    @Test
    fun refusesWhatIsNoInvite() {
        for (text in listOf(
            "", "hello", "https://control.box.example.org/", "https://control.box.example.org/#join=nodot",
            "http://control.box.example.org/#join=abc.def", "https:///#join=abc.def", "ftp://x/#join=abc.def",
            "https://control.box.example.org/#join=abc.def and more",
        )) {
            val e = assertThrows(text, KiwiException::class.java) { Invite.parse(text) }
            assertEquals(Problem.NotAnInvite, e.problem)
        }
    }

    @Test
    fun knowsItsFleetByTheCa() {
        val ca = "-----BEGIN CERTIFICATE-----\nAAAA\n-----END CERTIFICATE-----\n"
        val mark = sha256Hex(ca.toByteArray()).take(32)
        assertTrue(Invite("https://x.example", "code.$mark").isFrom(ca))
        assertFalse(Invite("https://x.example", "code.$mark").isFrom(ca + "\n"))
        // the 8 digits an older kiwi-server gave: forgeable, so refused
        val short = Invite("https://x.example", "code.${mark.take(8)}")
        assertTrue(short.tooOld)
        assertFalse(short.isFrom(ca))
    }

    @Test
    fun aLongerMarkIsComparedWhole() {
        val ca = "-----BEGIN CERTIFICATE-----\nAAAA\n-----END CERTIFICATE-----\n"
        val sum = sha256Hex(ca.toByteArray())
        // a control node that names its CA by 128 bits: all of them must match
        assertTrue(Invite("https://x.example", "code.${sum.take(32)}").isFrom(ca))
        assertTrue(Invite("https://x.example", "code.${sum.uppercase()}").isFrom(ca))
        val other = sum.take(31) + (if (sum[31] == '0') '1' else '0')
        assertFalse(Invite("https://x.example", "code.$other").isFrom(ca))
        // too short or not hex: nothing is taken for a mark
        assertFalse(Invite("https://x.example", "code.${sum.take(31)}").isFrom(ca))
        assertFalse(Invite("https://x.example", "code.").isFrom(ca))
        assertFalse(Invite("https://x.example", "code.zzzzzzzz").isFrom(ca))
    }

    @Test
    fun namesAreTheControlNodes() {
        assertTrue(isControllerName("phone"))
        assertTrue(isControllerName("pixel-8a"))
        assertTrue(isControllerName("a".repeat(28)))
        assertFalse(isControllerName(""))
        assertFalse(isControllerName("-phone"))
        assertFalse(isControllerName("Phone"))
        assertFalse(isControllerName("a".repeat(29)))
    }

    @Test
    fun makesANameFromAModel() {
        assertEquals("pixel-8a", controllerNameFrom("Pixel 8a"))
        assertEquals("sm-g991b", controllerNameFrom("SM-G991B"))
        assertEquals("phone", controllerNameFrom("  "))
        assertEquals("phone", controllerNameFrom("电话"))
        assertTrue(isControllerName(controllerNameFrom("A very long model name that goes on and on")))
        assertTrue(isControllerName(controllerNameFrom("abcdefghijklmnopqrstuvwxyz - x")))
    }

    @Test
    fun `the page's link for Android carries the same invite in its query`() {
        val mark = "0a1b2c3d".repeat(4)
        val old = Invite.parse("kiwi://control.box.example.org/#join=abcdefgh.$mark&as=pixel&group=family")
        assertEquals(old, Invite.parse("kiwi://control.box.example.org/?f=join%3Dabcdefgh.$mark%26as%3Dpixel%26group%3Dfamily"))
        // only under Kiwi's own scheme, and only what is an invite
        for (bad in listOf("https://control.box.example.org/?f=join%3Dabcdefgh.$mark", "kiwi://control.box.example.org/?f=%zz", "kiwi://control.box.example.org/?f=", "kiwi:///?f=join%3Dabcdefgh.$mark", "kiwi://control.box.example.org/?g=join%3Dabcdefgh.$mark")) {
            assertEquals(bad, Problem.NotAnInvite, assertThrows(KiwiException::class.java) { Invite.parse(bad) }.problem)
        }
    }
}
