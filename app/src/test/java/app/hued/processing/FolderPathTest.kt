package app.hued.processing

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FolderPathTest {

    @Test
    fun `both spellings come down to the same path`() {
        assertEquals("Pictures/Trips", FolderPath.relative("/storage/emulated/0/Pictures/Trips"))
        assertEquals("Pictures/Trips", FolderPath.relative("Pictures/Trips"))
        assertEquals("DCIM/Camera", FolderPath.relative("/storage/12AB-34CD/DCIM/Camera"))
    }

    @Test
    fun `a folder left out stays out whichever way access is given`() {
        assertTrue(FolderPath.covers("/storage/emulated/0/Pictures/Trips", "Pictures/Trips"))
        assertTrue(FolderPath.covers("Pictures/Trips", "/storage/emulated/0/Pictures/Trips"))
        assertTrue(FolderPath.covers("Screenshots", "/storage/emulated/0/Pictures/Screenshots"))
        assertFalse(FolderPath.covers("/storage/emulated/0/Pictures/Trips", "DCIM/Camera"))
    }

    @Test
    fun `only the folder of saved cards is the app's own`() {
        assertTrue(FolderPath.isOwnCards("/storage/emulated/0/Pictures/hued"))
        assertTrue(FolderPath.isOwnCards("Pictures/hued"))
        assertFalse(FolderPath.isOwnCards("Pictures/hued trip"))
        assertFalse(FolderPath.isOwnCards("DCIM/hued"))
        assertFalse(FolderPath.isOwnCards("Pictures"))
    }

    @Test
    fun `the storage itself is never shortened to nothing, which would cover everything`() {
        assertFalse(FolderPath.covers("/storage/emulated/0/", "DCIM/Camera"))
        assertFalse(FolderPath.covers("/storage/emulated/0", "DCIM/Camera"))
    }
}
