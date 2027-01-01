package io.github.derlocke_ng.kiwi.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** Every job has words: "ring-private" stood as a page's title (found on an emulator, 1 Jan 2027). */
class JobWordsTest {
    /** The control node's jobs as kiwi-server 2.458.0 has them (`ACTIONS` in its control.py). */
    private val jobs = """
        address-allow admin-login adopt adopt-debian ai-load apply at-boot backup backup-to boot-key-accept boot-keys build card
        check desk-build desk-joined doctor erase export firmware firmware-now handover move move-gone mtu mtu-write nbde-bind
        nbde-tang netboot old-data peer-remove plan poweroff prune reboot remove remove-erase remove-left restore ring-off ring-on
        ring-private ring-public ring-window rotate rotate-ca rotate-luks rotate-machine-key rotate-ring rotate-seed
        rotate-wireguard router save self-unlock-off self-unlock-on self-update service setup start-anyway start-new status switch
        switch-gone tell-test unlock unlock-away unlock-pause update vps-rescue vps-restart vps-revert vps-snapshot wake watch
        window
    """.trim().split(Regex("\\s+"))

    @Test
    fun everyJobHasWords() = assertEquals(emptyList<String>(), jobs.filter { actionLabel(it) == null })

    @Test
    fun aJobOfANewerControlNodeReadsAsWords() = assertEquals("Wash dishes", unknownAction("wash-dishes"))

    @Test
    fun noColonStandsAtTheEnd() {
        assertEquals("Set At boot", actionWords("Set At boot:", ""))
        assertEquals("Set At boot: kumquat", actionWords("Set At boot:", "kumquat"))
    }
}
