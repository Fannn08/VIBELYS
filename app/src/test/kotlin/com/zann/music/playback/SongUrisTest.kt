package com.zann.music.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Queue items play vibelys://song/<id>; zaneva://song/<id> and auralys://song/<id> from before the renames are still read. */
class SongUrisTest {
    @Test
    fun newAddressesUseTheVibelysScheme() {
        assertEquals("vibelys://song/dQw4w9WgXcQ", SongUris.song("dQw4w9WgXcQ"))
        assertEquals("vibelys://song/local:42", SongUris.song("local:42"))
        assertEquals("vibelys://cached/dQw4w9WgXcQ", SongUris.cached("dQw4w9WgXcQ"))
    }

    @Test
    fun everySchemeIsASongScheme() {
        assertTrue(SongUris.isSongScheme("vibelys"))
        assertTrue(SongUris.isSongScheme("zaneva"))
        assertTrue(SongUris.isSongScheme("auralys"))
        assertTrue(SongUris.isSongScheme("VIBELYS"))
        assertTrue(SongUris.isSongScheme("Zaneva"))
        assertFalse(SongUris.isSongScheme("https"))
        assertFalse(SongUris.isSongScheme("file"))
        assertFalse(SongUris.isSongScheme(null))
    }
}
