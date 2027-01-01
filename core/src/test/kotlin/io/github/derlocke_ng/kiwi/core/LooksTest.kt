package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A place's long lists looked at another way (kiwi-server's backlog 396): the same page, never another one. */
class LooksTest {
    @Test
    fun `a search and Show 50 more stay on their page`() {
        assertEquals("n-accounts=100", Places.looks("/accounts", "/accounts?n-accounts=100"))
        assertEquals("n-who-family=100&q-who-kids=m1", Places.looks("/access#tor", "/access?q-who-kids=m1&n-who-family=100"))
        // the page's own tab or filter stays as it is, and is none of it
        assertEquals("n-activity=100", Places.looks("/activity?show=failed", "/activity?n-activity=100&show=failed"))
        assertNull(Places.looks("/activity?show=failed", "/activity?n-activity=100"))
        assertNull(Places.looks("/activity", "/accounts?n-accounts=100"))
        // the spot of a page is a jump, and no other address at all
        assertNull(Places.looks("/access", "/access#tor"))
        assertNull(Places.looks("/access", "https://elsewhere.example/access?n-x=100"))
        // a table's own filter, also one the page came with: taken away it has to be said
        assertEquals("q=state%3Abad", Places.looks("/machines", "/machines?q=state%3Abad"))
        assertEquals("q=", Places.looks("/machines?q=site:home", "/machines"))
        assertEquals("", Places.looks("/machines", "/machines"))
    }

    @Test
    fun `a place is asked as it is looked at`() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val key = AgeKey.new()
            val api = Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
            node.answerAs["/accounts"] = 200 to """{"place": {"key": "accounts", "title": "Accounts", "parts": []}, "said": "", "here": "/accounts", "acts": {}}"""
            fun asked(path: String, looks: String?): String? { Places.read(api, path, looks); return node.queries["/accounts"] }
            assertEquals(null, asked("/accounts", null))
            assertEquals("lists=1", asked("/accounts", ""))
            assertEquals("tab=x&n-accounts=100&q-accounts=an+na&lists=1", asked("/accounts?tab=x#who", "n-accounts=100&q-accounts=an+na"))
            assertEquals("q=b&lists=1", asked("/accounts?q=a", "q=b"))
            assertEquals("lists=1", asked("/accounts?q=a", "q="))
        }
    }

    @Test
    fun `a site of the map opens in the map`() {
        assertEquals("home", Pages.siteIn("/?map=home#map"))
        assertEquals("", Pages.siteIn("/?map=#map"))
        assertEquals("bei Anna", Pages.siteIn("/?map=bei+Anna#map"))
        for (other in listOf("/machines?q=site:berlin", "/", "/hosts/quince", "/federation")) assertNull(Pages.siteIn(other))
    }
}
