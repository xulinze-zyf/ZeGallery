package app.shiguang.local;

import android.content.*;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Writes only brand new platform album entries. Never writes to a lookup result. */
final class MediaAlbum implements Outgoing.Album {
 private final Context context;
 private final ContentResolver resolver;
 private final boolean modern=Build.VERSION.SDK_INT>=29;
 boolean limited;
 MediaAlbum(Context context){
  this.context=context.getApplicationContext();
  resolver=this.context.getContentResolver();
  limited=DeviceLibrary.access(context)!=2;
 }
 static long volumeSpace(){
  try{return new android.os.StatFs(Environment.getExternalStorageDirectory().getAbsolutePath()).getAvailableBytes();}
  catch(RuntimeException unavailable){return -1;}
 }
 @Override public long freeBytes(){return volumeSpace();}
 @Override public boolean noSpace(Throwable error){
  if(Outgoing.Album.super.noSpace(error))return true;
  for(int depth=0;error!=null&&depth<12;depth++,error=error.getCause()){
   if(error instanceof android.system.ErrnoException){
    int errno=((android.system.ErrnoException)error).errno;
    if(errno==android.system.OsConstants.ENOSPC||errno==android.system.OsConstants.EDQUOT)return true;
   }
  }
  return false;
 }
 private static Uri collection(boolean video){
  return video?MediaStore.Video.Media.EXTERNAL_CONTENT_URI:MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
 }
 @Override public Set<String> existing(List<Vault.Item> items,Vault.ArchiveJob job)throws IOException{
  Set<String> found=new HashSet<>();
  for(boolean video:new boolean[]{false,true}){
   job.check();
   Map<Long,Set<String>> wanted=new HashMap<>();
   for(Vault.Item item:items)if("视频".equals(item.type)==video)
    wanted.computeIfAbsent(item.size,k->new HashSet<>()).add(item.hash);
   if(wanted.isEmpty())continue;
   String[] args=new String[wanted.size()];int p=0;
   for(long size:wanted.keySet())args[p++]=Long.toString(size);
   String where="_size IN ("+String.join(",",Collections.nCopies(args.length,"?"))+")"+
     (modern?" AND is_pending=0":"")+(Build.VERSION.SDK_INT>=30?" AND is_trashed=0":"");
   String[] cols=modern?new String[]{"_id","_size","volume_name"}:new String[]{"_id","_size"};
   Uri base=collection(video);
   boolean full=DeviceLibrary.fullMedia(context);
   job.progress("查找相册中的相同文件",0,0,0,0,0,-1);
   try(Cursor c=resolver.query(base,cols,where,args,null)){
    if(c==null){limited=true;continue;}
    int total=c.getCount();
    while(!wanted.isEmpty()&&c.moveToNext()){
     job.check();
     try{
      long size=c.getLong(1);
      Set<String> hashes=wanted.get(size);
      if(hashes==null)continue;
      Uri volume=base;
      if(modern)volume=video?MediaStore.Video.Media.getContentUri(c.getString(2)):MediaStore.Images.Media.getContentUri(c.getString(2));
      Uri uri=ContentUris.withAppendedId(volume,c.getLong(0));
      try(InputStream input=DeviceLibrary.mediaStream(resolver,uri,full,false)){
       String hash=Outgoing.stream(input,null,size,job,"核对相册已有文件",c.getPosition(),total);
       if(hashes.remove(hash))found.add(hash);
       if(hashes.isEmpty())wanted.remove(size);
      }
     }catch(IOException|RuntimeException inaccessible){job.check();limited=true;}
    }
   }catch(RuntimeException denied){job.check();limited=true;}
  }
  return found;
 }
 @Override public Outgoing.Pending start(Vault.Item item,String name)throws IOException{
  boolean video="视频".equals(item.type);
  String folder=video?Environment.DIRECTORY_MOVIES:Environment.DIRECTORY_PICTURES;
  String mime=Outgoing.mime(name);
  if(!mime.startsWith(video?"video/":"image/"))throw new IOException("无法辨认文件格式");
  if(!modern)return new Legacy(folder,name,mime);
  String volume=MediaStore.VOLUME_EXTERNAL_PRIMARY;
  Uri album=video?MediaStore.Video.Media.getContentUri(volume):MediaStore.Images.Media.getContentUri(volume);
  ContentValues row=new ContentValues();
  row.put(MediaStore.MediaColumns.DISPLAY_NAME,name);
  row.put(MediaStore.MediaColumns.MIME_TYPE,mime);
  row.put(MediaStore.MediaColumns.RELATIVE_PATH,folder+"/拾光/");
  row.put(MediaStore.MediaColumns.IS_PENDING,1);
  Uri uri=resolver.insert(album,row);
  if(uri==null)throw new IOException("无法在系统相册创建副本");
  return new Outgoing.Pending(){
   boolean published;
   public OutputStream write()throws IOException{return resolver.openOutputStream(uri,"w");}
   public InputStream read()throws IOException{return resolver.openInputStream(uri);}
   public void publish()throws IOException{
    ContentValues values=new ContentValues();
    values.put(MediaStore.MediaColumns.IS_PENDING,0);
    if(resolver.update(uri,values,null,null)!=1)throw new IOException("无法完成相册副本");
    published=true;
   }
   public void close()throws IOException{
    // Only our still-pending insert can be discarded, even if the final update
    // succeeded in the provider but its reply was lost.
    if(!published&&resolver.delete(uri,"is_pending=1",null)!=1)throw new IOException("请检查未完成的副本");
   }
  };
 }
 // Android 8 and 9 have neither RELATIVE_PATH nor IS_PENDING. Keep incomplete
 // data out of media scans and never replace a same-named existing file.
 private final class Legacy implements Outgoing.Pending {
  final File folder,part;
  final String name,mime;
  boolean published;
  Legacy(String parent,String name,String mime)throws IOException{
   this.name=name;this.mime=mime;
   File base=Environment.getExternalStoragePublicDirectory(parent);
   folder=new File(base,"拾光");
   if(!folder.mkdirs()&&!folder.isDirectory())throw new IOException("无法建立拾光相册");
   if(!folder.getCanonicalFile().equals(new File(base.getCanonicalFile(),"拾光")))throw new IOException("相册路径不正确");
   part=File.createTempFile(".zg-",".pending",folder);
  }
  public OutputStream write()throws IOException{return new FileOutputStream(part);}
  public InputStream read()throws IOException{return new FileInputStream(part);}
  public void publish()throws IOException{
   for(int n=1;n<=10000;n++){
    File dest=new File(folder,Outgoing.numbered(name,n));
    try{Files.move(part.toPath(),dest.toPath());}
    catch(FileAlreadyExistsException taken){continue;}
    published=true;
    try{MediaScannerConnection.scanFile(context,new String[]{dest.getAbsolutePath()},new String[]{mime},null);}
    catch(RuntimeException unavailable){limited=true;}
    return;
   }
   throw new IOException("同名文件过多");
  }
  public void close()throws IOException{
   if(!published)Files.deleteIfExists(part.toPath());
  }
 }
}
