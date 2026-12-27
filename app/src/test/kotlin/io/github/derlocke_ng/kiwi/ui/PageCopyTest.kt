package io.github.derlocke_ng.kiwi.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What a page asks Kiwi to copy. */
class PageCopyTest {
    @Test
    fun aTextIsTakenAsItIs() {
        assertEquals(PageCopy(3, "https://control.papaya.home/#join=\"a\"\n"), pageCopy("""{"id":3,"text":"https://control.papaya.home/#join=\"a\"\n"}"""))
    }

    @Test
    fun whatIsNoneIsLeftOut() {
        for (bad in listOf(null, "", "x", "[]", "{}", """{"id":1}""", """{"text":"a"}""", """{"id":1,"text":""}""", """{"id":1,"text":7}""", """{"id":"a","text":"b"}""")) {
            assertNull(bad.toString(), pageCopy(bad))
        }
        assertNull(pageCopy("""{"id":1,"text":"${"a".repeat(PAGE_COPY_MAX + 1)}"}"""))
        assertEquals(PAGE_COPY_MAX, pageCopy("""{"id":1,"text":"${"a".repeat(PAGE_COPY_MAX)}"}""")!!.text.length)
    }
}
