package tm.dafcargo.asia

import android.database.sqlite.SQLiteOpenHelper

// SQLiteOpenHelper has close() on API 26–28, but does not implement AutoCloseable there.
internal inline fun <T : SQLiteOpenHelper, R> T.withTestStore(block: (T) -> R): R =
    try {
        block(this)
    } finally {
        close()
    }
