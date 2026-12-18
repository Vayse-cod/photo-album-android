package com.evil.photoalbum.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderNamesTest {

    @Test
    fun folderNameWithoutObject() {
        assertEquals("Работа", FolderNames.folderName("Работа", null))
        assertEquals("Работа", FolderNames.folderName(" Работа ", ""))
        assertEquals("Работа", FolderNames.folderName("Работа", "   "))
    }

    @Test
    fun folderNameWithObject() {
        assertEquals("Работа — Объект 5", FolderNames.folderName("Работа", "Объект 5"))
        assertEquals("Личное — Кафе", FolderNames.folderName("Личное", "  Кафе  "))
    }

    @Test
    fun sanitizeInvalidChars() {
        assertEquals("Отчет 2026", FolderNames.sanitizePart("  Отчет: 2026?  "))
        assertEquals("a b", FolderNames.sanitizePart("a/b"))
        assertEquals("name", FolderNames.sanitizePart("name..."))
        assertEquals("", FolderNames.sanitizePart("   "))
    }

    @Test
    fun uniqueDisplayNameAddsSuffix() {
        assertEquals("photo.jpg", FolderNames.uniqueDisplayName("photo.jpg", setOf("other.jpg")))
        assertEquals("photo (1).jpg", FolderNames.uniqueDisplayName("photo.jpg", setOf("photo.jpg")))
        assertEquals(
            "photo (2).jpg",
            FolderNames.uniqueDisplayName("photo.jpg", setOf("photo.jpg", "photo (1).jpg"))
        )
        assertEquals("noext (1)", FolderNames.uniqueDisplayName("noext", setOf("noext")))
        assertEquals("PHOTO (1).JPG", FolderNames.uniqueDisplayName("PHOTO.JPG", setOf("photo.jpg")))
    }

    @Test
    fun albumRootDetection() {
        assertTrue(FolderNames.isInAlbumRoot("Pictures/ФотоАльбомы/Работа/"))
        assertTrue(FolderNames.isInAlbumRoot("Pictures/ФотоАльбомы"))
        assertFalse(FolderNames.isInAlbumRoot("Pictures/ФотоАльбомы2"))
        assertFalse(FolderNames.isInAlbumRoot("Pictures/MAX"))
        assertTrue(FolderNames.isInReturnRoot("Pictures/ВозвратИзАльбомов"))
        assertFalse(FolderNames.isInReturnRoot("Pictures/ВозвратИзАльбомов2"))
    }

    @Test
    fun sourceLabels() {
        assertEquals("Скриншот", FolderNames.sourceLabel("Pictures/Screenshots", "Screenshots"))
        assertEquals("Скриншот", FolderNames.sourceLabel("DCIM/Снимки экрана", "Снимки экрана"))
        assertEquals("Камера", FolderNames.sourceLabel("DCIM/Camera", "Camera"))
        assertEquals("Загрузки", FolderNames.sourceLabel("Download", "Download"))
        assertEquals("Загрузки", FolderNames.sourceLabel("Download/MAX", "MAX"))
        assertEquals("MAX", FolderNames.sourceLabel("Pictures/MAX", "MAX"))
        assertEquals("Возврат", FolderNames.sourceLabel("Pictures/ВозвратИзАльбомов", "ВозвратИзАльбомов"))
    }

    @Test
    fun excludedFolders() {
        assertTrue(FolderNames.isInExcludedFolder("DCIM/Camera/IMG.jpg", setOf("DCIM/Camera")))
        assertTrue(FolderNames.isInExcludedFolder("DCIM/Camera", setOf("dcim/camera/")))
        assertFalse(FolderNames.isInExcludedFolder("DCIM/Camera2/IMG.jpg", setOf("DCIM/Camera")))
        assertFalse(FolderNames.isInExcludedFolder("", setOf("DCIM/Camera")))
    }

    @Test
    fun folderRelativePath() {
        assertEquals("Pictures/ФотоАльбомы/Работа — Офис", FolderNames.folderRelativePath("Работа", "Офис"))
        assertEquals("Pictures/ФотоАльбомы/Работа", FolderNames.folderRelativePath("Работа", null))
    }
}
