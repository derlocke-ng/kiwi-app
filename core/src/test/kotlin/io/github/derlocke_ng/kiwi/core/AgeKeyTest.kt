package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

class AgeKeyTest {
    @Test
    fun aNewKeyLooksLikeAges() {
        val key = AgeKey.new()
        assertTrue(Regex("age1[0-9a-z]{58}").matches(key.public))
        assertTrue(key.secret.startsWith("AGE-SECRET-KEY-1"))
        assertEquals(key.public, AgeKey.of(key.secret).public)
    }

    @Test
    fun aCombinedKeyLooksLikeAges() {
        val key = AgeKey.new(combined = true)
        assertTrue(key.combined)
        assertTrue(Regex("age1pq1[0-9a-z]{1952}").matches(key.public))
        assertTrue(key.secret.startsWith("AGE-SECRET-KEY-PQ-1"))
        assertEquals(key.public, AgeKey.of(key.secret).public)
        assertFalse(AgeKey.new().combined)
        assertFalse(key.toString().contains("SECRET"))
    }

    /** Made with age 1.4.0 (`age-keygen -pq`, `age -a -r`): age and the phone agree on combined keys. */
    @Test
    fun opensWhatAgeMadeForACombinedKey() {
        fun res(name: String) = javaClass.getResource("/age-combined/$name")!!.readText()
        val key = AgeKey.of(res("secret.txt"))
        assertTrue(key.combined)
        assertEquals(res("public.txt").trim(), key.public)
        assertEquals("token-for-the-test", key.open(res("token.age").toByteArray()).decodeToString().trim())
        assertEquals(Problem.WrongKey, assertThrows(KiwiException::class.java) { AgeKey.new(combined = true).open(res("token.age").toByteArray()) }.problem)
        assertEquals(Problem.WrongKey, assertThrows(KiwiException::class.java) { AgeKey.new().open(res("token.age").toByteArray()) }.problem)
    }

    @Test
    fun refusesWhatIsNoKey() {
        assertEquals(Problem.WrongKey, assertThrows(KiwiException::class.java) { AgeKey.of("nonsense") }.problem)
    }

    @Test
    fun anotherKeyDoesNotOpenIt() {
        FakeControlNode().use { node ->
            // a challenge for one key, tried with another
            val mine = AgeKey.new()
            node.controllers["phone"] = mine.public
            val blob = java.util.Base64.getDecoder().decode(
                ControlApi(node.url, node.ca.pem).call("POST", "/api/controller/hello", jsonOf("name" to "phone")).text("challenge"),
            )
            assertTrue(mine.open(blob).decodeToString().startsWith("token-"))
            assertEquals(Problem.WrongKey, assertThrows(KiwiException::class.java) { AgeKey.new().open(blob) }.problem)
        }
    }

    /** Against the real tool, as the control node uses it (`age -e -r <public>`). Skipped where age is not installed. */
    @Test
    fun opensWhatAgeEncrypts() {
        there("age")
        val key = AgeKey.new()
        val age = ProcessBuilder("age", "-e", "-r", key.public).redirectErrorStream(false).start()
        age.outputStream.use { it.write("a token\n".toByteArray()) }
        val blob = age.inputStream.readBytes()
        assertTrue(age.waitFor(20, TimeUnit.SECONDS) && age.exitValue() == 0)
        assertEquals("a token", key.open(blob).decodeToString().trim())
    }

    /** age-keygen derives the same public key from our secret. */
    @Test
    fun ageAgreesOnThePublicKey() {
        there("age-keygen")
        val key = AgeKey.new()
        val file = File.createTempFile("kiwi-test", ".key")
        try {
            file.writeText(key.secret + "\n")
            val p = ProcessBuilder("age-keygen", "-y", file.path).start()
            val out = p.inputStream.readBytes().decodeToString().trim()
            assertTrue(p.waitFor(20, TimeUnit.SECONDS))
            assertEquals(key.public, out)
        } finally {
            file.delete()
        }
    }

    /** The real tool; without it the test is skipped, but not where the build says that it is there (build.yml): nobody would see it. */
    private fun there(tool: String) = if (System.getenv("KIWI_AGE") == "there") org.junit.Assert.assertTrue("$tool is not installed", runs(tool, "--version")) else assumeTrue(runs(tool, "--version"))

    private fun runs(vararg command: String): Boolean = try {
        ProcessBuilder(*command).redirectErrorStream(true).start().let { p ->
            p.inputStream.readBytes()
            p.waitFor(20, TimeUnit.SECONDS) && p.exitValue() == 0
        }
    } catch (e: Exception) {
        false
    }
}
