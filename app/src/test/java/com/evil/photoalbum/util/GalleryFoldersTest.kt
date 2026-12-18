package com.evil.photoalbum.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryFoldersTest {

    @Test
    fun appManagedFoldersAreExcludedFromGallery() {
        assertFalse(GalleryFolders.isGalleryPath("Pictures/ФотоАльбомы"))
        assertFalse(GalleryFolders.isGalleryPath("Pictures/ФотоАльбомы/"))
        assertFalse(GalleryFolders.isGalleryPath("Pictures/ФотоАльбомы/Личное — Семья"))
        assertFalse(GalleryFolders.isGalleryPath("Pictures/ВозвратИзАльбомов"))
        assertFalse(GalleryFolders.isGalleryPath("Pictures/ВозвратИзАльбомов/old"))
        assertFalse(GalleryFolders.isGalleryPath(""))
        assertFalse(GalleryFolders.isGalleryPath("   "))
    }

    @Test
    fun normalGalleryFoldersAreRecognizedAndHiddenAreExcluded() {
        assertTrue(GalleryFolders.isGalleryPath("DCIM/Camera"))
        assertTrue(GalleryFolders.isGalleryPath("DCIM/Camera/"))
        assertTrue(GalleryFolders.isGalleryPath("Download"))
        assertTrue(GalleryFolders.isGalleryPath("Pictures/Семья"))
        assertTrue(GalleryFolders.isGalleryPath("Pictures/Screenshots"))
        assertFalse(GalleryFolders.isGalleryPath("Pictures/.thumbnails"))
        assertFalse(GalleryFolders.isGalleryPath(".hidden/Album"))
    }

    @Test
    fun folderNameIsLastSegmentOrFallback() {
        assertEquals("Camera", GalleryFolders.folderName("DCIM/Camera/"))
        assertEquals("Camera", GalleryFolders.folderName("DCIM\\Camera"))
        assertEquals("Download", GalleryFolders.folderName("Download"))
        assertEquals("Семья", GalleryFolders.folderName("Pictures/Семья"))
        assertEquals("Галерея", GalleryFolders.folderName(""))
    }

    @Test
    fun duplicateLeafNamesUseFullPath() {
        val names = GalleryFolders.displayNames(
            listOf("DCIM/Camera", "Pictures/Camera/", "Download", "Pictures/Семья", "DCIM/Camera/")
        )
        assertEquals("DCIM/Camera", names["DCIM/Camera"])
        assertEquals("Pictures/Camera", names["Pictures/Camera"])
        assertEquals("Download", names["Download"])
        assertEquals("Семья", names["Pictures/Семья"])
        assertEquals(4, names.size)
    }

    @Test
    fun renamedPathKeepsParentFolder() {
        assertEquals("Pictures/Новая семья", GalleryFolders.renamedPath("Pictures/Семья/", "Новая семья"))
        assertEquals("Загрузки", GalleryFolders.renamedPath("Download", "Загрузки"))
        assertEquals("Pictures/Семья 2", GalleryFolders.renamedPath("Pictures/Семья", " Семья? 2 "))
        assertEquals("DCIM/Отпуск 2026", GalleryFolders.renamedPath("DCIM/Camera", "Отпуск 2026"))
    }

    @Test
    fun invalidOrEmptyNewNameProducesEmptyPath() {
        assertEquals("", GalleryFolders.renamedPath("Pictures/Семья", "   "))
        assertEquals("", GalleryFolders.renamedPath("Pictures/Семья", "..."))
        assertEquals("Pictures/Семья", GalleryFolders.renamedPath("Pictures/Семья", "...Семья"))
        assertEquals("Pictures/Семья", GalleryFolders.renamedPath("Pictures/Семья", ".Семья."))
    }

    @Test
    fun sanitizeFolderNameStripsInvalidCharsAndLeadingDots() {
        assertEquals("Семья", GalleryFolders.sanitizeFolderName("  ..Семья?..."))
        assertEquals("", GalleryFolders.sanitizeFolderName("////"))
        assertEquals("Фото 2026", GalleryFolders.sanitizeFolderName("Фото: 2026"))
    }
}
