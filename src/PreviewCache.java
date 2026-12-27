package app.shiguang.local;
import java.io.File;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** Only generated thumbnails in the preview directory are eligible for cleanup. */
final class PreviewCache {
 private static final Pattern NAME=Pattern.compile("[a-f0-9]{64}[.]jpg");
 static void prune(File directory,Predicate<String> keep){
  File[] files=directory.listFiles();if(files==null)return;
  for(File f:files){
   String name=f.getName();
   if((name.equals("building.jpg")||NAME.matcher(name).matches()&&!keep.test(name.substring(0,64)))&&f.isFile())f.delete();
  }
 }
 long bytes,released;
 PreviewCache(File directory,boolean clear){
  File[] files=directory.listFiles();
  if(files!=null)for(File f:files)if(NAME.matcher(f.getName()).matches()&&f.isFile()){
   long size=f.length();
   if(clear&&f.delete())released+=size;else bytes+=size;
  }
 }
}
