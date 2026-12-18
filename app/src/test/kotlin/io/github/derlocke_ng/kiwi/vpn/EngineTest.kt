package io.github.derlocke_ng.kiwi.vpn

import com.wireguard.android.backend.GoBackend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

/** Kiwi calls wireguard-go as the WireGuard library does: a new version of it must still have these, or the VPN fails. */
class EngineTest {
    @Test
    fun `the library still has wireguard-go's functions as Kiwi calls them`() {
        val int = Int::class.javaPrimitiveType!!
        val text = String::class.java
        for ((name, types, gives) in listOf(
            Triple("wgTurnOn", arrayOf(text, int, text), int),
            Triple("wgTurnOff", arrayOf(int), Void.TYPE),
            Triple("wgGetSocketV4", arrayOf(int), int),
            Triple("wgGetSocketV6", arrayOf(int), int),
            Triple("wgGetConfig", arrayOf(int), text),
        )) {
            val m = GoBackend::class.java.getDeclaredMethod(name, *types)
            assertEquals(name, gives, m.returnType)
            assertTrue(name, Modifier.isStatic(m.modifiers) && Modifier.isNative(m.modifiers))
        }
    }
}
