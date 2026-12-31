package io.github.derlocke_ng.kiwi.core

/** What the network's recovery key is for, from a phone: a forgotten network password, and a new recovery key in place of the old one. */
object Recovery {
    /** The fewest characters of a network password, as the control page has it. */
    const val PASSWORD_LEAST = 12

    /** A recovery key as it is typed or pasted: spaces and line ends in it do not count. */
    fun tidy(recovery: String): String = recovery.filterNot { it.isWhitespace() }.uppercase()

    fun looksRight(recovery: String): Boolean = tidy(recovery).startsWith("AGE-SECRET-KEY-")

    /** Whether every character is there and right: such a key ends with a checksum of its own. */
    fun whole(recovery: String): Boolean = looksRight(recovery) && runCatching { AgeKey.of(tidy(recovery)) }.isSuccess

    /** As long as a whole key and still none: a character is wrong. */
    fun mistyped(recovery: String): Boolean = tidy(recovery).let { it.length >= (if (it.startsWith("AGE-SECRET-KEY-PQ-")) 77 else 74) && looksRight(it) && !whole(it) }

    /** The recovery key in a scanned code, as Kiwi prints it (the key itself, nothing beside it); null where it is none. */
    fun scanned(text: String): String? = tidy(text).takeIf { it.length <= 200 && whole(it) }

    /** The key in groups of four, to read and to type: its start is one word, as age writes it. */
    fun grouped(recovery: String): String {
        val key = tidy(recovery)
        val start = key.lastIndexOf("-1") + 2
        return if (start < 2) key else (listOf(key.take(start)) + key.drop(start).chunked(4)).joinToString(" ")
    }

    /**
     * A new network password with the [recovery] key in place of the forgotten one (`POST /api/recover`), which opens the secret
     * store too. Refused: the control node's own words, as they are: another key, five wrong tries, or a key it could not look
     * at are three different things ([Problem.Refused]). A control node from before has the page's form (`POST /recover`) only:
     * sent on is done, and the form once more says that the key is not this network's ([Problem.WrongRecoveryKey]); the page's
     * session that comes with it is not kept. Where the network password is for emergencies only, this was one: [onNobody] as in
     * [openStore].
     */
    fun newPassword(api: ControlApi, recovery: String, new: String, onNobody: (id: String) -> Unit = {}) {
        require(new.trim().length >= PASSWORD_LEAST)
        val said = api.call("POST", "/api/recover", jsonOf("recovery" to tidy(recovery), "new" to new, "again" to new), readSeconds = 60, once = true)
        when (said.status) {
            200 -> {
                said.nobodysLogin()?.let(onNobody)
                return
            }
            401 -> throw KiwiException(Problem.LoggedOut)
            404, 405 -> Unit
            else -> throw KiwiException(Problem.Refused, said = said.text("error"))
        }
        val answer = api.form("/recover", listOf("recovery" to tidy(recovery), "password" to new, "again" to new))
        when (answer.status) {
            in 300..399 -> Unit
            in 200..299 -> throw KiwiException(Problem.WrongRecoveryKey)
            404, 405 -> throw KiwiException(Problem.OldControlNode)
            else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
        }
    }

    /** How a new recovery key ended. [Both]: it is in place, and the old one is still needed; [said] says for what. */
    sealed class End {
        data object Done : End()

        data class Both(val said: String) : End()

        data class NotDone(val said: String) : End()

        /** No answer: it may be in place. */
        data object NotKnown : End()
    }

    /** [recovery], made on this phone, in place of the old recovery key (`POST /api/store/recovery`): only its public half and its copy key are sent. */
    fun replace(api: ControlApi, password: String, recovery: AgeKey): End {
        val answer = try {
            api.call(
                "POST", "/api/store/recovery",
                jsonOf("password" to password, "recovery" to recovery.public, "copy_key" to Rekey.copyKey(recovery.secret)),
                readSeconds = 120,
                once = true,
            )
        } catch (e: KiwiException) {
            if (e.problem != Problem.NoAnswer) throw e
            return End.NotKnown
        }
        return when (answer.status) {
            200 -> End.Done
            401 -> throw KiwiException(Problem.LoggedOut)
            404, 405 -> if (answer.text("error") == null) throw KiwiException(Problem.OldControlNode) else End.NotDone(answer.text("error").orEmpty())
            in 400..499 -> if (answer.json.flag("both")) End.Both(answer.text("error").orEmpty()) else End.NotDone(answer.text("error").orEmpty())
            else -> End.NotKnown
        }
    }
}
