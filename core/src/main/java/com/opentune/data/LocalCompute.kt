package com.opentune.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * One background lane for local, CPU-bound work over the user's own history and library:
 * Home's mixes, daylist, Discover seeds, recents, artwork-heavy sections and smart-download
 * selection. Putting all of it on one lane means a refresh that comes due after a day away
 * runs its passes one after another instead of fanning out over every core and starving the UI.
 *
 * Never put network calls, database waits or anything that suspends for long on this lane.
 */
object LocalCompute {
    val lane: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1)
}
