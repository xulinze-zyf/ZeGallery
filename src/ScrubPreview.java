package app.shiguang.local;

import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.os.*;
import android.util.Base64;
import java.io.*;

/** At most one frame in the decoder and one pending request, never on the UI thread. */
final class ScrubPreview {
 interface Output {void show(int ms,String jpeg);}
 private final Handler thread,ui=new Handler(Looper.getMainLooper());
 private final HandlerThread worker=new HandlerThread("preview-frames",android.os.Process.THREAD_PRIORITY_BACKGROUND);
 private final String path;
 private final Output output;
 private volatile int session;
 private boolean disabled;
 private MediaMetadataRetriever reader;
 ScrubPreview(String file,Output output){
  this.path=file;this.output=output;worker.start();thread=new Handler(worker.getLooper());
 }
 void request(int ms){
  int generation=session;
  thread.removeCallbacksAndMessages(null);
  thread.post(()->{
   if(disabled||generation!=session)return;
   Bitmap image=null;
   try{
    if(reader==null){
     reader=new MediaMetadataRetriever();
     try(FileInputStream in=new FileInputStream(path)){reader.setDataSource(in.getFD());}
    }
    if(generation!=session)return;
    image=reader.getScaledFrameAtTime(ms*1000L,MediaMetadataRetriever.OPTION_CLOSEST,320,224);
    if(image==null||generation!=session)return;
    ByteArrayOutputStream bytes=new ByteArrayOutputStream();
    if(!image.compress(Bitmap.CompressFormat.JPEG,78,bytes))return;
    String value=Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP);
    ui.post(()->{if(generation==session)output.show(ms,value);});
   }catch(IOException|RuntimeException|OutOfMemoryError e){
    disabled=true;release();
   }finally{if(image!=null)image.recycle();}
  });
 }
 private void release(){
  if(reader!=null)try{reader.release();}catch(Exception ignored){}finally{reader=null;}
 }
 void cancel(){
  session++;thread.removeCallbacksAndMessages(null);thread.post(this::release);
 }
 void close(){cancel();worker.quitSafely();}
}
