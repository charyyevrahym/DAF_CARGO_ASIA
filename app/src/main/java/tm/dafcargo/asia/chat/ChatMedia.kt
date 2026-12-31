package tm.dafcargo.asia.chat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.provider.OpenableColumns
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.UUID
import kotlin.math.max

internal data class MediaDraft(val kind:MessageKind,val filename:String,val mime:String,val bytes:ByteArray,val durationMs:Long?=null)
internal object ChatMedia {
    private const val INPUT_IMAGE_CAP=12*1024*1024
    fun bounded(stream:InputStream,max:Int):ByteArray {
        val out=ByteArrayOutputStream()
        val buffer=ByteArray(8192)
        while(true){
            val n=stream.read(buffer)
            if(n<0)break;if(n==0)continue
            if(out.size()+n>max)throw IllegalArgumentException("Media limit")
            out.write(buffer,0,n)
        }
        return out.toByteArray()
    }
    fun pick(context:Context,uri:Uri):MediaDraft {
        val cr=context.contentResolver
        val mime=cr.getType(uri)?.lowercase() ?: throw IllegalArgumentException("Unknown type")
        val name=cr.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{if(it.moveToFirst())it.getString(0)else null}
            ?: "attachment"
        if(mime=="image/jpeg"||mime=="image/png"){
            val bytes=cr.openInputStream(uri)?.use{bounded(it,INPUT_IMAGE_CAP)}?:error("No file")
            val opt=BitmapFactory.Options().apply{inJustDecodeBounds=true}
            BitmapFactory.decodeByteArray(bytes,0,bytes.size,opt)
            require(opt.outWidth in 1..16000&&opt.outHeight in 1..16000)
            var sample=1
            while(max(opt.outWidth,opt.outHeight)/sample>1024)sample*=2
            val bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply{inSampleSize=sample})
                ?:error("Invalid image")
            try{
                for(q in listOf(85,70,55,40,25)){
                    val out=ByteArrayOutputStream()
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG,q,out))
                    if(out.size()<=ChatLimits.MAX_MEDIA){
                        val output=out.toByteArray()
                        require(ChatLimits.validMedia("image/jpeg",output))
                        return MediaDraft(MessageKind.PHOTO,ChatLimits.safeName(name.substringBeforeLast('.')).take(92)+".jpg","image/jpeg",output)
                    }
                }
            }finally{bitmap.recycle()}
            throw IllegalArgumentException("Compressed photo too large")
        }
        require(mime in setOf("application/pdf","text/plain","video/mp4"))
        val data=cr.openInputStream(uri)?.use{bounded(it,ChatLimits.MAX_MEDIA)}?:error("No file")
        require(ChatLimits.validMedia(mime,data))
        val ext=if(mime=="video/mp4")".mp4" else if(mime=="application/pdf")".pdf" else ".txt"
        return MediaDraft(MessageKind.FILE,ChatLimits.safeName(name.substringBeforeLast('.')).take(92)+ext,mime,data)
    }
    fun tempFile(context:Context,suffix:String):File{
        val dir=context.filesDir.resolve("chat_temp").also{it.mkdirs()}
        return dir.resolve(UUID.randomUUID().toString()+suffix)
    }
}
internal class VoiceSession(private val context:Context) {
    private var recorder:MediaRecorder?=null
    private var file:File?=null
    private var started=0L
    fun start(onLimit:()->Unit) {
        check(recorder==null)
        val f=ChatMedia.tempFile(context,".m4a")
        @Suppress("DEPRECATION")
        val r=if(Build.VERSION.SDK_INT>=31)MediaRecorder(context)else MediaRecorder()
        file=f;recorder=r
        try{
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1);r.setAudioSamplingRate(16000);r.setAudioEncodingBitRate(24_000)
            r.setOutputFile(f.absolutePath)
            r.setMaxDuration(60_000);r.setMaxFileSize(220_000)
            r.setOnInfoListener{_,what,_->if(what==MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED||what==MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED)onLimit()}
            r.prepare();r.start();started=android.os.SystemClock.elapsedRealtime()
        }catch(e:Exception){cancel();throw e}
    }
    fun peak():Int?=runCatching{recorder?.maxAmplitude}.getOrNull()
    fun finish():MediaDraft? {
        val r=recorder?:return null
        val f=file?:return null
        recorder=null;file=null
        val duration=(android.os.SystemClock.elapsedRealtime()-started).coerceIn(1,ChatLimits.MAX_VOICE_MS)
        return try{
            // Max-duration may have stopped the recorder itself; verify the file either way.
            runCatching{r.stop()};r.release()
            val bytes=f.inputStream().use{ChatMedia.bounded(it,ChatLimits.MAX_MEDIA)}
            if(duration<500||!ChatLimits.validMedia("audio/mp4",bytes))null
            else MediaDraft(MessageKind.VOICE,"voice.m4a","audio/mp4",bytes,duration)
        }catch(_:Exception){runCatching{r.release()};null}finally{f.delete()}
    }
    fun cancel(){
        val r=recorder;recorder=null
        runCatching{r?.stop()};runCatching{r?.release()}
        file?.delete();file=null
    }
}
internal class VoicePlayback(private val context:Context){
    private var player:MediaPlayer?=null
    private var file:File?=null
    fun play(bytes:ByteArray,onFinished:()->Unit){
        stop()
        require(ChatLimits.validMedia("audio/mp4",bytes))
        val f=ChatMedia.tempFile(context,".m4a");f.writeBytes(bytes);file=f
        val p=MediaPlayer();player=p
        try{
            p.setDataSource(f.absolutePath);p.setOnCompletionListener{stop();onFinished()}
            p.setOnErrorListener{_,_,_->stop();onFinished();true}
            p.prepare();p.start()
        }catch(e:Exception){stop();throw e}
    }
    fun stop(){runCatching{player?.release()};player=null;file?.delete();file=null}
}
