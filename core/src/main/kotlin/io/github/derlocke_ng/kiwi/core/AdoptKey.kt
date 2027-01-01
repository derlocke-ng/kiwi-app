package io.github.derlocke_ng.kiwi.core

/**
 * The question before a running Debian machine or board is taken over with its password (kiwi-server's `host-key-new`): is this its SSH host
 * key? Nothing was sent to the machine yet. [why]: another key was known there, or it changed since the last look, in the control
 * node's words ("" else); [keys]: "SHA256:… (ED25519)", Ed25519 first.
 */
data class AdoptKey(val why: String, val keys: List<String>) {
    companion object {
        /** The question [job] ended with; null where it asks none. */
        fun of(job: Job): AdoptKey? {
            if (job.state != "failed" || job.hostKeys.isEmpty()) return null
            // (the command's own words end with "Compare the SSH host key SHA256:… and send it again."; Kiwi says that itself, as the page does)
            val why = job.error.removePrefix(COMPARE).trim().substringBefore("Compare the SSH host key").trim()
            return AdoptKey(why, job.hostKeys)
        }

        /** What goes back: the fingerprint without its kind. */
        fun sent(key: String): String = key.substringBefore(' ')

        /** "ED25519"; the key itself where its kind is not said. */
        fun kind(key: String): String = key.substringAfterLast('(', "").removeSuffix(")").ifEmpty { sent(key) }

        private const val COMPARE = "Compare it with the one on the machine."
    }
}
