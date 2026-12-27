package io.github.derlocke_ng.kiwi.core

import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.Executors

/** A slow control node is not a silent one: given a little more time, it answers. */
class SlowTest {
    @Test
    fun `silent to little patience, there to more`() {
        val threads = Executors.newCachedThreadPool()
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.executor = threads
        server.createContext("/healthz") { x ->
            Thread.sleep(2_000)
            // (whoever had no patience hung up by now)
            runCatching { x.sendResponseHeaders(200, 2); x.responseBody.use { it.write("{}".toByteArray()) } }
        }
        server.start()
        try {
            val api = ControlApi("http://127.0.0.1:${server.address.port}", null)
            assertFalse(api.answers(1))
            assertTrue(api.answers(10))
        } finally {
            server.stop(0)
            threads.shutdownNow()
        }
    }
}
