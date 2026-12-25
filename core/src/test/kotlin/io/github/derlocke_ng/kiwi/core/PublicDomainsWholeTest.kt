package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The list of the Internet's endings is whole: a name broken in two by a line's end would be none. */
class PublicDomainsWholeTest {
    @Test
    fun everyEndingIsAName() {
        val odd = PublicDomains.all().filterNot { Regex("[a-z]{2,}|xn--[a-z0-9]+(-[a-z0-9]+)*").matches(it) }
        assertEquals(emptyList<String>(), odd)
        // each of these stood at a line's end once
        listOf(
            "xn--42c2d9a", "xn--6qq986b3xl", "xn--9krt00a", "xn--czru2d", "xn--flw351e", "xn--hxt814e", "xn--kput3i", "xn--mgberp4a5d4a87g",
            "xn--mgbx4cd0ab", "xn--nyqy26a", "xn--rhqv96g", "xn--vermgensberatung-pwb", "xn--y9a3aq",
        ).forEach { assertTrue(it, PublicDomains.has("example.$it")) }
    }
}
