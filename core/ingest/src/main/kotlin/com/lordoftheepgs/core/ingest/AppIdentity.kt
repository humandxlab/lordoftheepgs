package com.lordoftheepgs.core.ingest

/** How the app names itself to servers: one User-Agent everywhere except Stalker portals, which need a MAG one. */
object AppIdentity {
    /** Set once at start-up to "MatriArchTV/<versionName>". */
    @Volatile var userAgent: String = "MatriArchTV"
}
