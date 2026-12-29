package com.ns1.signalfx.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

// A versão foi incrementada para 4 para forçar a migração destrutiva
@Database(entities = [Signal::class], version = 4, exportSchema = false)
abstract class SignalDatabase : RoomDatabase() {

    abstract fun signalDao(): SignalDao

    companion object {
        @Volatile
        private var INSTANCE: SignalDatabase? = null

        fun getDatabase(context: Context): SignalDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    SignalDatabase::class.java,
                    "signal_database"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
