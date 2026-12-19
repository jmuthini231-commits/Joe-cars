package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

object CreationTypes {
    const val STYLE_TRANSFER = "style_transfer"
    const val AI_EDIT = "ai_edit"
    const val IMAGE_GEN = "image_gen"
    const val TEXT_EDIT = "text_edit"
}

@Entity(tableName = "creations")
data class CreationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val title: String,
    val prompt: String,
    val styleName: String? = null,
    val imageFileName: String? = null,
    val textContent: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface CreationDao {
    @Query("SELECT * FROM creations ORDER BY createdAt DESC LIMIT 60")
    fun observeAll(): Flow<List<CreationEntity>>

    @Insert
    suspend fun insert(entity: CreationEntity): Long

    @Query("DELETE FROM creations WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM creations")
    suspend fun clearAll()
}

@Database(entities = [CreationEntity::class], version = 1, exportSchema = false)
abstract class StudioDatabase : RoomDatabase() {
    abstract fun creationDao(): CreationDao

    companion object {
        @Volatile
        private var INSTANCE: StudioDatabase? = null

        fun getInstance(context: Context): StudioDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StudioDatabase::class.java,
                    "prismedit_studio.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
