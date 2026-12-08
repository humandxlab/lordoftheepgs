package com.lordoftheepgs.core.data

import com.lordoftheepgs.core.ingest.HeaderHttpFetcher
import com.lordoftheepgs.core.ingest.HttpFetcher
import com.lordoftheepgs.core.ingest.UrlConnectionFetcher

/** The network seam used on device: gzip-aware HttpURLConnection with timeouts and no URL in errors. */
fun defaultFetcher(): HttpFetcher = UrlConnectionFetcher()

/** Like [defaultFetcher], with request headers: Stalker portals need a cookie and a MAG user agent. */
fun defaultHeaderFetcher(): HeaderHttpFetcher = UrlConnectionFetcher()
