package tm.dafcargo.asia.chat

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import tm.dafcargo.asia.chat.cloud.ChatCursor
import tm.dafcargo.asia.chat.cloud.ChatLink

/** Separate private file; no schema change to freight or GPS tables. */
internal class ChatStore(context:Context,name:String="cargo-chat.db"):SQLiteOpenHelper(context.applicationContext,name,null,2){
    override fun onCreate(db:SQLiteDatabase){
        db.execSQL("""CREATE TABLE messages(
            generation TEXT NOT NULL,id TEXT NOT NULL,sender TEXT NOT NULL,kind TEXT NOT NULL,
            body TEXT NOT NULL,mime TEXT,filename TEXT,media BLOB,lat REAL,lon REAL,duration INTEGER,
            created INTEGER NOT NULL,server INTEGER,receipt TEXT NOT NULL,
            delivered INTEGER NOT NULL,read_ack INTEGER NOT NULL,notified INTEGER NOT NULL,read_intent INTEGER NOT NULL DEFAULT 0,
            PRIMARY KEY(generation,id))""")
        db.execSQL("CREATE INDEX chat_time ON messages(generation,created,id)")
        db.execSQL("CREATE TABLE cursor(generation TEXT PRIMARY KEY,seconds INTEGER NOT NULL,nanos INTEGER NOT NULL,id TEXT NOT NULL)")
        createDeleted(db)
        db.execSQL("CREATE TABLE revoked(generation TEXT PRIMARY KEY)")
    }
    private fun createDeleted(db:SQLiteDatabase){
        db.execSQL("CREATE TABLE removed(generation TEXT NOT NULL,id TEXT NOT NULL,PRIMARY KEY(generation,id))")
    }
    override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int){if(oldVersion<2)createDeleted(db)}
    // Keep only a key to prevent the latest-page listener from restoring a local deletion.
    fun deleteLocal(g:String,id:String)=tx{db->
        if(revoked(db,g))return@tx false
        val deleted=db.delete("messages","generation=? AND id=? AND receipt!='QUEUED'",arrayOf(g,id))
        if(deleted>0) db.execSQL("INSERT OR IGNORE INTO removed VALUES(?,?)",arrayOf(g,id))
        deleted>0
    }
    private fun Cursor.s(k:String)=getString(getColumnIndexOrThrow(k))
    private fun Cursor.n(k:String)=getColumnIndexOrThrow(k)
    private fun Cursor.lng(k:String)=getLong(n(k))
    private fun Cursor.optLong(k:String)=n(k).let{if(isNull(it))null else getLong(it)}
    private fun Cursor.optDouble(k:String)=n(k).let{if(isNull(it))null else getDouble(it)}
    private fun Cursor.message():LocalMessage=LocalMessage(s("id"),s("generation"),s("sender"),MessageKind.valueOf(s("kind")),s("body"),
        s("mime"),s("filename"),n("media").let{if(isNull(it))null else getBlob(it)},optDouble("lat"),optDouble("lon"),optLong("duration"),lng("created"),
        optLong("server"),Receipt.valueOf(s("receipt")),lng("delivered")!=0L,lng("read_ack")!=0L,lng("notified")!=0L)
    private fun values(m:LocalMessage)=ContentValues().apply{
        put("generation",m.generation);put("id",m.id);put("sender",m.senderUid);put("kind",m.kind.name);put("body",m.text)
        put("mime",m.mime);put("filename",m.filename);put("media",m.bytes);put("lat",m.lat);put("lon",m.lon);put("duration",m.durationMs)
        put("created",m.createdAt);put("server",m.serverAt);put("receipt",m.receipt.name);put("delivered",if(m.deliveredAck)1 else 0)
        put("read_ack",if(m.readAck)1 else 0);put("notified",if(m.notified)1 else 0)
    }
    private inline fun <T> tx(f:(SQLiteDatabase)->T):T{
        val db=writableDatabase;db.beginTransaction()
        return try{f(db).also{db.setTransactionSuccessful()}}finally{db.endTransaction()}
    }
    private fun find(db:SQLiteDatabase,g:String,id:String)=db.query("messages",null,"generation=? AND id=?",arrayOf(g,id),null,null,null).use{if(it.moveToFirst())it.message() else null}
    private fun revoked(db:SQLiteDatabase,g:String)=db.rawQuery("SELECT 1 FROM revoked WHERE generation=?",arrayOf(g)).use{it.moveToFirst()}
    private fun room(db:SQLiteDatabase,m:LocalMessage):Boolean {
        return db.rawQuery("SELECT COUNT(*),COALESCE(SUM(length(media)),0) FROM messages",null).use{
            it.moveToFirst();it.getInt(0)<ChatLimits.MAX_HISTORY && it.getLong(1)+(m.bytes?.size?:0)<=ChatLimits.MAX_LOCAL_BYTES
        }
    }
    /** Returns false for revocation, capacity or invalid record. Never silently removes pending messages. */
    fun enqueue(m:LocalMessage):Boolean=tx{db->
        if(revoked(db,m.generation)||!ChatLimits.valid(m)||!room(db,m))return@tx false
        db.insertWithOnConflict("messages",null,values(m),SQLiteDatabase.CONFLICT_IGNORE)!=-1L
    }
    /** Idempotent receipt merge; payload immutable. Acknowledgment only after the transaction succeeds. */
    fun merge(m:LocalMessage):Boolean=tx{db->
        if(revoked(db,m.generation)||!ChatLimits.validReceived(m)||m.serverAt==null)return@tx false
        if(db.rawQuery("SELECT 1 FROM removed WHERE generation=? AND id=?",arrayOf(m.generation,m.id)).use{it.moveToFirst()})return@tx true
        val old=find(db,m.generation,m.id)
        if(old==null){
            if(!room(db,m))return@tx false
            db.insertOrThrow("messages",null,values(m));true
        }else{
            if(old.senderUid!=m.senderUid||old.kind!=m.kind||old.createdAt!=m.createdAt||old.text!=m.text||
                old.mime!=m.mime||old.filename!=m.filename||old.lat!=m.lat||old.lon!=m.lon||
                !(old.bytes contentEquals m.bytes))return@tx false
            val receipt=ChatLimits.advance(old.receipt,m.receipt)
            val delivered=old.deliveredAck||m.deliveredAck
            val read=old.readAck||m.readAck
            if(old.serverAt==m.serverAt&&old.receipt==receipt&&old.deliveredAck==delivered&&old.readAck==read)return@tx true
            val v=ContentValues().apply{
                put("server",m.serverAt);put("receipt",receipt.name)
                put("delivered",if(delivered)1 else 0);put("read_ack",if(read)1 else 0)
            }
            db.update("messages",v,"generation=? AND id=?",arrayOf(m.generation,m.id));true
        }
    }
    fun setReceipt(g:String,id:String,r:Receipt)=tx{db->
        if(revoked(db,g))return@tx
        val old=find(db,g,id)?:return@tx
        db.update("messages",ContentValues().apply{put("receipt",ChatLimits.advance(old.receipt,r).name)},"generation=? AND id=?",arrayOf(g,id))
        Unit
    }
    fun markReadIntent(g:String,uid:String,ids:Set<String>)=tx{db->
        if(!revoked(db,g))ids.forEach{id->db.update("messages",ContentValues().apply{put("read_intent",1)},"generation=? AND id=? AND sender!=? AND read_ack=0",arrayOf(g,id,uid))}
    }
    fun readIntents(g:String,uid:String)=rows("generation=? AND sender!=? AND read_intent=1 AND read_ack=0",arrayOf(g,uid),"created,id",30)
    fun ack(g:String,id:String,read:Boolean)=tx{db->
        if(revoked(db,g))return@tx
        db.update("messages",ContentValues().apply{put("delivered",1);if(read){put("read_ack",1);put("read_intent",0)}},"generation=? AND id=?",arrayOf(g,id));Unit
    }
    private fun rows(where:String,args:Array<String>,order:String,limit:Int,includeMedia:Boolean=false):List<LocalMessage>{
        val db=readableDatabase
        if(revoked(db,args[0]))return emptyList()
        // Acknowledgement scans only need metadata; avoid decoding up to 50 large BLOBs.
        val columns=if(includeMedia)null else arrayOf("generation","id","sender","kind","body","mime","filename","NULL AS media","lat","lon","duration","created","server","receipt","delivered","read_ack","notified")
        return db.query("messages",columns,where,args,null,null,order,limit.toString()).use{c->buildList{while(c.moveToNext())add(c.message())}}
    }
    fun history(g:String,limit:Int=100):List<LocalMessage>{
        val db=readableDatabase
        if(revoked(db,g))return emptyList()
        return db.rawQuery("SELECT generation,id,sender,kind,body,mime,filename,NULL AS media,lat,lon,duration,created,server,receipt,delivered,read_ack,notified FROM messages WHERE generation=? ORDER BY COALESCE(server,created) DESC,id DESC LIMIT ?",arrayOf(g,limit.coerceIn(1,ChatLimits.MAX_HISTORY).toString())).use{c->buildList{while(c.moveToNext())add(c.message())}}.reversed()
    }
    fun attachment(g:String,id:String):LocalMessage?=if(isRevoked(g))null else find(readableDatabase,g,id)
    fun hasPending(g:String,uid:String):Boolean{
        val db=readableDatabase
        if(revoked(db,g))return false
        return db.rawQuery("SELECT 1 FROM messages WHERE generation=? AND sender=? AND receipt='QUEUED' LIMIT 1",arrayOf(g,uid)).use{it.moveToFirst()}
    }
    fun pending(g:String,uid:String)=rows("generation=? AND sender=? AND receipt='QUEUED'",arrayOf(g,uid),"created,id",20,includeMedia=true)
    fun awaitingReceipt(g:String,uid:String)=rows("generation=? AND sender=? AND receipt IN ('SENT','DELIVERED')",arrayOf(g,uid),"created DESC",20)
    fun deliveries(g:String,uid:String)=rows("generation=? AND sender!=? AND delivered=0",arrayOf(g,uid),"created,id",30)
    fun unreads(g:String,uid:String)=rows("generation=? AND sender!=? AND read_ack=0",arrayOf(g,uid),"created,id",100)
    fun unnotified(g:String,uid:String)=rows("generation=? AND sender!=? AND notified=0",arrayOf(g,uid),"created,id",50)
    fun markNotified(g:String,ids:List<String>)=tx{db->ids.forEach{ id->db.update("messages",ContentValues().apply{put("notified",1)},"generation=? AND id=?",arrayOf(g,id))}}
    fun cursor(g:String):ChatCursor?=readableDatabase.query("cursor",null,"generation=?",arrayOf(g),null,null,null).use{
        if(it.moveToFirst())ChatCursor(it.lng("seconds"),it.lng("nanos").toInt(),it.s("id"))else null
    }
    fun setCursor(g:String,c:ChatCursor)=tx{db->
        if(!revoked(db,g))db.insertWithOnConflict("cursor",null,ContentValues().apply{
            put("generation",g);put("seconds",c.seconds);put("nanos",c.nanoseconds);put("id",c.id)
        },SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }
    fun isRevoked(g:String)=revoked(readableDatabase,g)
    /** Durable tombstone makes any racing writer fail closed. */
    fun revoke(g:String)=tx{db->
        db.insertWithOnConflict("revoked",null,ContentValues().apply{put("generation",g)},SQLiteDatabase.CONFLICT_IGNORE)
        db.delete("messages","generation=?",arrayOf(g));db.delete("cursor","generation=?",arrayOf(g));db.delete("removed","generation=?",arrayOf(g));Unit
    }
    /** Explicit local deletion only after all outgoing records acknowledged. */
    fun clearHistory(g:String,uid:String)=tx{db->
        db.execSQL("INSERT OR IGNORE INTO removed SELECT generation,id FROM messages WHERE generation=? AND (sender!=? AND read_ack=1 OR sender=? AND receipt IN ('READ','FAILED'))",arrayOf(g,uid,uid))
        db.delete("messages","generation=? AND (sender!=? AND read_ack=1 OR sender=? AND receipt IN ('READ','FAILED'))",arrayOf(g,uid,uid))
    }
    companion object{
        @Volatile private var instance:ChatStore?=null
        fun get(context:Context)=instance?:synchronized(this){instance?:ChatStore(context).also{it.setWriteAheadLoggingEnabled(true);instance=it}}
    }
}
