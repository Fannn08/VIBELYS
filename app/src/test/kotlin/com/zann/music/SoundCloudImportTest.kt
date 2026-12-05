package com.zann.music

import com.zann.music.data.importer.SoundCloudImport
import com.zann.music.data.importer.SoundCloudImport.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SoundCloudImportTest {
    @Test fun parsesLinksAndShareText() {
        assertEquals(
            "https://soundcloud.com/artist/sets/my-album",
            SoundCloudImport.parse("https://soundcloud.com/artist/sets/my-album?si=abc&utm_source=clipboard"),
        )
        assertEquals(
            "https://soundcloud.com/artist/track-name",
            SoundCloudImport.parse("Dengar ini https://m.soundcloud.com/artist/track-name?ref=x ya"),
        )
        assertEquals("https://on.soundcloud.com/AbCd12", SoundCloudImport.parse("https://on.soundcloud.com/AbCd12"))
        assertEquals("https://soundcloud.com/a/b", SoundCloudImport.parse("soundcloud.com/a/b"))
    }

    @Test fun rejectsOtherSites() {
        assertNull(SoundCloudImport.parse("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"))
        assertNull(SoundCloudImport.parse("https://notsoundcloud.com/x/y"))
        assertNull(SoundCloudImport.parse("halo"))
    }

    @Test fun classifiesLinks() {
        assertEquals(Kind.SET, SoundCloudImport.kindOf("https://soundcloud.com/artist/sets/my-album"))
        assertEquals(Kind.TRACK, SoundCloudImport.kindOf("https://soundcloud.com/artist/song"))
        assertEquals(Kind.TRACK, SoundCloudImport.kindOf("https://soundcloud.com/artist/song/s-AbC123"))
        assertEquals(Kind.PROFILE, SoundCloudImport.kindOf("https://soundcloud.com/artist"))
        assertEquals(Kind.PROFILE, SoundCloudImport.kindOf("https://soundcloud.com/artist/sets"))
        assertEquals(Kind.PROFILE, SoundCloudImport.kindOf("https://soundcloud.com/artist/tracks"))
        assertEquals(Kind.SHORT, SoundCloudImport.kindOf("https://on.soundcloud.com/AbCd12"))
    }

    @Test fun splitsArtistFromTitle() {
        assertEquals("Tulus" to "Hati-Hati di Jalan", SoundCloudImport.splitTitle("Tulus - Hati-Hati di Jalan", "Some Label"))
        assertEquals("Nadin Amizah" to "Bertaut", SoundCloudImport.splitTitle("Bertaut", "Nadin Amizah"))
        assertEquals("Uploader" to "- Lagu", SoundCloudImport.splitTitle("- Lagu", "Uploader"))
    }
}
