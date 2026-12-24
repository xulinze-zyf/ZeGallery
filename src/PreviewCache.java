package app.shiguang.local;
import java.io.File;

/** Only generated thumbnails in the preview directory are eligible for cleanup. */
final class PreviewCache {
 long bytes,released;
 PreviewCache(File directory,boolean clear){
  File[] files=directory.listFiles();
  if(files!=null)for(File f:files)if(f.getName().matches("[a-f0-9]{64}[.]jpg")&&f.isFile()){
   long size=f.length();
   if(clear&&f.delete())released+=size;else bytes+=size;
  }
 }
}
