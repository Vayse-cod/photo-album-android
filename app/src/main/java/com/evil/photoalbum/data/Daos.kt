package com.evil.photoalbum.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update

@Dao
interface AlbumDao {
    @Query("SELECT * FROM albums ORDER BY createdAt ASC, id ASC")
    suspend fun getAlbums(): List<AlbumEntity>

    @Query("SELECT * FROM objects ORDER BY createdAt ASC, id ASC")
    suspend fun getObjects(): List<ObjectEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAlbum(album: AlbumEntity): Long

    @Update
    suspend fun updateAlbum(album: AlbumEntity)

    @Delete
    suspend fun deleteAlbum(album: AlbumEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertObject(obj: ObjectEntity): Long

    @Query("SELECT * FROM objects WHERE albumId = :albumId ORDER BY createdAt ASC, id ASC")
    suspend fun getObjectsForAlbum(albumId: Long): List<ObjectEntity>

    @Query("DELETE FROM objects WHERE id = :id")
    suspend fun deleteObjectById(id: Long)

    @Query("DELETE FROM objects WHERE albumId = :albumId")
    suspend fun deleteObjectsForAlbum(albumId: Long)
}

@Dao
interface ProcessedMediaDao {
    @Query("SELECT * FROM processed_media")
    suspend fun getAll(): List<ProcessedMediaEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ProcessedMediaEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ProcessedMediaEntity>)

    @Query("DELETE FROM processed_media WHERE mediaId = :mediaId")
    suspend fun deleteById(mediaId: Long)

    @Query("DELETE FROM processed_media WHERE status = :status")
    suspend fun deleteByStatus(status: String)
}
