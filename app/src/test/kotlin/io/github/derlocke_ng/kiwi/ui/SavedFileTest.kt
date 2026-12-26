package io.github.derlocke_ng.kiwi.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Only a disk image is told to go to an image writer: the CA certificate is a file to keep (kiwi-server 1271). */
class SavedFileTest {
    @Test
    fun `install media are images`() {
        assertTrue(isImage("yuzu.iso"))
        assertTrue(isImage("kiwi-pear-1798297000.iso"))
        assertTrue(isImage("board.img"))
        assertTrue(isImage("board.img.xz"))
    }

    @Test
    fun `a certificate is no image`() {
        assertFalse(isImage("kiwiCA.pem"))
        assertFalse(isImage("network.tar"))
        assertFalse(isImage("noextension"))
    }
}
