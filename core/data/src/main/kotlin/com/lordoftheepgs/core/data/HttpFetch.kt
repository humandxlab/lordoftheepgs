package com.lordoftheepgs.core.data

import com.lordoftheepgs.core.ingest.HttpFetcher
import com.lordoftheepgs.core.ingest.UrlConnectionFetcher

/** The network seam used on device: gzip-aware HttpURLConnection with timeouts and no URL in errors. */
fun defaultFetcher(): HttpFetcher = UrlConnectionFetcher()
