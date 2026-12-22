package com.veyra.app.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Entity(tableName = "wallet_snapshots", primaryKeys = ["sessionId", "lookup"])
data class WalletSnapshot(
    val sessionId: String,
    val lookup: String,
    val savedAt: Long,
    val ciphertext: String,
)

@Dao
interface WalletDao {
    @Query("SELECT * FROM wallet_snapshots WHERE sessionId = :sessionId AND lookup = :lookup")
    suspend fun find(sessionId: String, lookup: String): WalletSnapshot?

    @Query("DELETE FROM wallet_snapshots WHERE :active IS NULL OR sessionId != :active")
    suspend fun discardOtherSessions(active: String?)

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(snapshot: WalletSnapshot)

    @Query(
        """DELETE FROM wallet_snapshots WHERE sessionId = :sessionId AND lookup LIKE 'history:%'
        AND lookup NOT IN (SELECT lookup FROM wallet_snapshots WHERE sessionId = :sessionId
        AND lookup LIKE 'history:%' ORDER BY savedAt DESC, rowid DESC LIMIT 100)"""
    )
    suspend fun pruneHistory(sessionId: String)

    @Transaction
    suspend fun save(snapshot: WalletSnapshot) {
        put(snapshot)
        if (snapshot.lookup.startsWith("history:")) pruneHistory(snapshot.sessionId)
    }
}

@Database(entities = [WalletSnapshot::class], version = 1, exportSchema = true)
abstract class WalletDatabase : RoomDatabase() {
    abstract fun wallet(): WalletDao
}

@Module
@InstallIn(SingletonComponent::class)
object WalletStorageModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): WalletDatabase =
        Room.databaseBuilder(context, WalletDatabase::class.java, "wallet.db").build()

    @Provides fun walletDao(database: WalletDatabase) = database.wallet()
}
