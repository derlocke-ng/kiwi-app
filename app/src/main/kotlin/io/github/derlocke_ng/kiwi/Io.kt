package io.github.derlocke_ng.kiwi

import io.github.derlocke_ng.kiwi.core.KiwiException
import io.github.derlocke_ng.kiwi.core.Problem
import io.github.derlocke_ng.kiwi.core.TurnedDown
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * [block] off the screen's thread. What Kiwi knows comes out as it is, a [TurnedDown] too: its caller shows it at the
 * answer it is about. Anything else is an error nobody expected.
 */
internal suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) {
    try {
        block()
    } catch (e: KiwiException) {
        throw e
    } catch (e: TurnedDown) {
        throw e
    } catch (e: Exception) {
        throw KiwiException(Problem.Unexpected, e)
    }
}

/**
 * For what an object starts while it is being made (`init`): it runs once the object is whole. The screen's own scope runs
 * such work at once and only leaves off where it waits; storage that answers fast enough is never waited for, and the work
 * went on into parts that were not there yet: Kiwi stopped as it started, now and then (27 Dec 2026).
 */
internal val AFTER_MADE: kotlinx.coroutines.CoroutineDispatcher get() = Dispatchers.Main
