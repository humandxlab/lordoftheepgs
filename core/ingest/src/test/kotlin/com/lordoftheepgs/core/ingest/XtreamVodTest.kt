package com.lordoftheepgs.core.ingest

import java.io.ByteArrayInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class XtreamVodTest {
    @Test fun readsCategoriesFromArrayAndKeyedObject() {
        val a = XtreamVodJson.categories("""[{"category_id":"4","category_name":" Drama "},{"category_id":5,"category_name":null},{"category_name":"x"}]""")
        assertEquals(listOf(VodCategory("4", "Drama"), VodCategory("5", "")), a)
        val b = XtreamVodJson.categories("""{"4":{"category_id":"4","category_name":"Drama"}}""")
        assertEquals(listOf(VodCategory("4", "Drama")), b)
    }

    @Test fun readsVodStreamsWithStringNumbersAndNulls() {
        val s = XtreamVodJson.vodStreams("""[
            {"stream_id":"501","name":"Night Harbour","stream_icon":"http://i/1.jpg","rating":"7.5","added":"1700000000","category_id":"4","container_extension":"mkv"},
            {"stream_id":502,"name":"Bare","stream_icon":null,"rating":null,"category_ids":[4,6],"category_id":"4"},
            {"name":"No id"}
        ]""")
        assertEquals(2, s.size)
        assertEquals(VodStream(501, "Night Harbour", "http://i/1.jpg", 7.5, 1700000000L, listOf("4"), "mkv"), s[0])
        assertNull(s[1].icon)
        assertNull(s[1].rating)
        assertEquals(listOf("4", "6"), s[1].categoryIds)
    }

    @Test fun readsVodStreamsKeyedById() {
        val s = XtreamVodJson.vodStreams("""{"501":{"stream_id":501,"name":"A"},"502":{"stream_id":"502","name":"B"}}""")
        assertEquals(listOf(501L, 502L), s.map { it.streamId })
    }

    @Test fun readsVodInfo() {
        val i = XtreamVodJson.vodInfo("""{"info":{"plot":"A quiet port.","cast":"A, B","director":"C","genre":"Drama","releasedate":"2021-03-04","duration_secs":"5400","backdrop_path":["http://i/b.jpg"],"youtube_trailer":"abc"},"movie_data":{"stream_id":501,"container_extension":"mp4"}}""")
        assertNotNull(i)
        assertEquals(5400L, i.durationSecs)
        assertEquals("http://i/b.jpg", i.backdrop)
        assertEquals("mp4", i.containerExtension)
        assertEquals("2021-03-04", i.releaseDate)
    }

    @Test fun readsVodInfoWithMissingFieldsAndClockDuration() {
        val i = XtreamVodJson.vodInfo("""{"info":{"plot":null,"duration":"01:30:05","backdrop_path":[]}}""")
        assertNotNull(i)
        assertNull(i.plot)
        assertNull(i.backdrop)
        assertEquals(5405L, i.durationSecs)
        assertNull(XtreamVodJson.vodInfo("""[]"""))
        assertNull(XtreamVodJson.vodInfo("""{"info":[]}"""))
    }

    @Test fun readsSeriesList() {
        val s = XtreamVodJson.series("""[{"series_id":"9","name":"Tides","cover":"c.jpg","plot":null,"genre":"Drama","rating":"8","last_modified":"1700000500","category_id":"7"},{"series_id":10,"name":"Two","category_ids":["7"]}]""")
        assertEquals(2, s.size)
        assertEquals(Series(9, "Tides", "c.jpg", null, "Drama", 8.0, 1700000500L, listOf("7")), s[0])
        assertNull(s[1].lastModified)
    }

    @Test fun readsSeriesInfoGroupedBySeasonObject() {
        val info = XtreamVodJson.seriesInfo("""{
          "seasons":[{"season_number":"2","name":"Season 2","cover":"s2.jpg"},{"season_number":1,"name":"Season 1"}],
          "info":{"name":"Tides"},
          "episodes":{
            "2":[{"id":"302","episode_num":"2","title":"Two B","container_extension":"mkv","info":{"duration_secs":"1500"}},{"id":"301","episode_num":1,"title":"Two A","container_extension":"mkv"}],
            "1":[{"id":"201","episode_num":1,"title":"One A","container_extension":"mp4","season":1,"info":{"plot":"Start","movie_image":"e.jpg","duration":"00:42:00"}}]
          }}""")
        assertNotNull(info)
        assertEquals(listOf(1, 2), info.seasons.map { it.number })
        assertEquals("s2.jpg", info.seasons[1].cover)
        assertEquals(listOf(1, 2), info.episodes.keys.toList())
        assertEquals(listOf(301L, 302L), info.episodes.getValue(2).map { it.id })
        assertEquals(1500L, info.episodes.getValue(2)[1].durationSecs)
        val e = info.episodes.getValue(1).single()
        assertEquals(Episode(201, 1, 1, "One A", "mp4", "Start", 2520L, "e.jpg"), e)
    }

    @Test fun readsSeriesInfoWithEpisodesAsArrayOfArrays() {
        val info = XtreamVodJson.seriesInfo("""{"episodes":[[{"id":1,"season":1,"episode_num":1,"title":"x"}],[{"id":2,"season":2,"episode_num":1,"title":"y"}]]}""")
        assertNotNull(info)
        assertEquals(listOf(1, 2), info.seasons.map { it.number })
    }

    @Test fun seriesInfoToleratesEmptyEpisodes() {
        val info = XtreamVodJson.seriesInfo("""{"seasons":[],"episodes":[]}""")
        assertNotNull(info)
        assertTrue(info.episodes.isEmpty())
    }

    @Test fun resumeRules() {
        val min = 60_000L
        assertFalse(ResumePoint("m1", 1 * min, 100 * min).shouldResume())
        assertFalse(ResumePoint("m1", 2 * min, 100 * min).shouldResume())
        assertTrue(ResumePoint("m1", 30 * min, 100 * min).shouldResume())
        assertFalse(ResumePoint("m1", 99 * min, 100 * min).shouldResume())
        assertFalse(ResumePoint("m1", 30 * min, 100 * min).isWatched())
        assertTrue(ResumePoint("m1", 92 * min, 100 * min).isWatched())
        assertFalse(ResumePoint("m1", 0, 0).isWatched())
    }

    @Test fun clientFetchesAndBuildsUrls() {
        val seen = mutableListOf<String>()
        val client = XtreamVodClient(XtreamAccount("p.example", "u", "p")) { url ->
            seen += url
            val body = if ("get_vod_streams" in url) """[{"stream_id":1,"name":"A"}]""" else """[]"""
            ByteArrayInputStream(body.toByteArray())
        }
        assertEquals(1, client.vodStreams("4").size)
        assertTrue(seen.single().endsWith("action=get_vod_streams&category_id=4"))
        assertTrue(client.seriesCategories().isEmpty())
        assertEquals("http://p.example/movie/u/p/1.mkv", client.urls.movie(1, "mkv"))
    }
}
