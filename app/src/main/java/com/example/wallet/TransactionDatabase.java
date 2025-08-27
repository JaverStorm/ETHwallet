package com.example.wallet;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

@Database(entities = {Transaction.class}, version = 4, exportSchema = false)
public abstract class TransactionDatabase extends RoomDatabase {
    public abstract TransactionDao transactionDao();

    // Миграция с  3 на 4 версию
    public static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE transactions RENAME TO temp_transactions");

            database.execSQL("CREATE TABLE transactions (" +
                    "txHash TEXT NOT NULL PRIMARY KEY, " +
                    "`from` TEXT, " +
                    "`to` TEXT, " +
                    "value TEXT, " +
                    "timestamp INTEGER NOT NULL DEFAULT 0)");

            database.execSQL("INSERT INTO transactions (txHash, `from`, `to`, value, timestamp) " +
                    "SELECT txHash, `from`, `to`, value, COALESCE(timestamp, 0) FROM temp_transactions");

            database.execSQL("DROP TABLE temp_transactions");
        }
    };

    // Миграция со 2 на 3 версию
    public static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE transactions ADD COLUMN timestamp INTEGER DEFAULT 0");
        }
    };

    // Миграция с 1 на 2 версию
    public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE transactions RENAME TO temp_transactions");
            database.execSQL("CREATE TABLE transactions (txHash TEXT NOT NULL PRIMARY KEY, `from` TEXT, `to` TEXT, value TEXT)");
            database.execSQL("INSERT INTO transactions (txHash, `from`, `to`, value) " +
                    "SELECT txHash, `from`, `to`, value FROM temp_transactions");
            database.execSQL("DROP TABLE temp_transactions");
        }
    };

    public static TransactionDatabase buildDatabase(Context context) {
        return Room.databaseBuilder(context, TransactionDatabase.class, "transaction_database")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build();
    }
}