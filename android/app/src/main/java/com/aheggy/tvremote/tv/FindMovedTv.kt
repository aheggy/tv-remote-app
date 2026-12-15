package com.aheggy.tvremote.tv

// The saved TV didn't answer at its old IP. Did the scan find it somewhere else?
// Returns the found TV if it's the same TV (same unique ID and brand) at a NEW IP, otherwise null.
// (Same IP = nothing new to try. No saved unique ID = we can't tell which TV is ours.)
fun findMovedTv(saved: SavedTv, found: List<FoundTv>): FoundTv? {
    if (saved.uniqueId.isBlank()) return null          // rule 1: no ID, no way to know it's ours
    return found.firstOrNull {
        it.uniqueId == saved.uniqueId &&               // rule 2: the same TV...
            it.brand == saved.brand &&                 // ...of the same brand
            it.ipAddress != saved.ipAddress            // rule 3: and at a different IP
    }
}
