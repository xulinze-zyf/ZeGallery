package app.shiguang.local;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.Size;
import java.io.*;
import java.util.*;

/** A temporary list of MediaStore entries. Only IDs in this scan can be read via the picker. */
final class DeviceLibrary {
 static final int REQUEST=57;
 static String[] permissions(){
  if(Build.VERSION.SDK_INT>=34)return new String[]{Manifest.permission.READ_MEDIA_IMAGES,Manifest.permission.READ_MEDIA_VIDEO,Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED};
  if(Build.VERSION.SDK_INT>=33)return new String[]{Manifest.permission.READ_MEDIA_IMAGES,Manifest.permission.READ_MEDIA_VIDEO};
  return new String[]{Manifest.permission.READ_EXTERNAL_STORAGE};
 }
 private static boolean granted(Context c,String p){return c.checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED;}
 // 0 no permission, 1 partial, 2 all photos and videos.
 static int access(Context c){
  if(Build.VERSION.SDK_INT<33)return granted(c,Manifest.permission.READ_EXTERNAL_STORAGE)?2:0;
  boolean images=granted(c,Manifest.permission.READ_MEDIA_IMAGES),videos=granted(c,Manifest.permission.READ_MEDIA_VIDEO);
  if(images&&videos)return 2;
  return images||videos||(Build.VERSION.SDK_INT>=34&&granted(c,Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED))?1:0;
 }
 static boolean fullMedia(Context c){
  return Build.VERSION.SDK_INT>=29&&granted(c,Manifest.permission.ACCESS_MEDIA_LOCATION);
 }
 // Ordinary import and the picker badge must read the same representation.
 // A request to remove a system original can never use a fallback stream.
 static InputStream mediaStream(ContentResolver resolver,Uri uri,boolean preferFull,boolean requireFull)throws IOException{
  if((preferFull||requireFull)&&Build.VERSION.SDK_INT>=29&&MediaStore.AUTHORITY.equals(uri.getAuthority())){
   try{
    InputStream in=resolver.openInputStream(MediaStore.setRequireOriginal(uri));
    if(in!=null)return in;
   }catch(FileNotFoundException|SecurityException|UnsupportedOperationException|IllegalArgumentException e){
    if(requireFull)throw e;
   }
  }
  if(requireFull)throw new IOException("无法读取完整原图");
  return resolver.openInputStream(uri);
 }
 private static Uri collection(boolean video){return video?MediaStore.Video.Media.EXTERNAL_CONTENT_URI:MediaStore.Images.Media.EXTERNAL_CONTENT_URI;}
 // A provider may omit optional columns or return a different order.
 static final class Columns {
  final int id,name,bucket,album,added,duration,taken,size;
  Columns(Cursor c){
   id=c.getColumnIndex("_id");name=c.getColumnIndex("_display_name");
   bucket=c.getColumnIndex("bucket_id");album=c.getColumnIndex("bucket_display_name");
   added=c.getColumnIndex("date_added");duration=c.getColumnIndex("duration");
   taken=c.getColumnIndex("datetaken");size=c.getColumnIndex("_size");
   if(id<0)throw new IllegalArgumentException("媒体库未提供文件编号");
  }
 }
 static String text(Cursor c,int index){return index<0||c.isNull(index)?null:c.getString(index);}
 static long number(Cursor c,int index,long missing){return index<0||c.isNull(index)?missing:c.getLong(index);}
 static final class Entry {
  final String key,name,album,bucket;
  final boolean video,hasName;
  final long id,time,seconds,takenMs,bytes;
  Entry(boolean video,Cursor row,Columns cols){
   bytes=number(row,cols.size,-1);
   this.video=video;id=number(row,cols.id,-1);key=(video?"v":"p")+id;
   String title=text(row,cols.name),folder=text(row,cols.album),group=text(row,cols.bucket);
   hasName=title!=null&&!title.isEmpty();
   name=hasName?title:key;
   album=folder==null||folder.isEmpty()?"其他相册":folder;
   bucket=group==null||group.isEmpty()?album:group;
   time=number(row,cols.added,0);
   takenMs=number(row,cols.taken,0);
   long length=video?number(row,cols.duration,-1):-1;
   seconds=length<=0?0:Math.max(1,length/1000+(length%1000>=500?1:0));
  }
  Uri uri(){return ContentUris.withAppendedId(collection(video),id);}
  // A MediaStore ID alone does not guarantee the selected metadata is still current.
  long checkedSize(String currentName,long currentSize)throws IOException{
   if((hasName&&currentName!=null&&!currentName.isEmpty()&&!name.equals(currentName))||
      (bytes>=0&&currentSize>=0&&bytes!=currentSize))throw new Changed();
   return bytes>=0?bytes:currentSize;
  }
  void append(StringBuilder out){
   out.append('[').append(Vault.quote(key)).append(',').append(Vault.quote(name)).append(',')
      .append(Vault.quote(bucket)).append(',').append(Vault.quote(album)).append(',').append(time).append(',').append(seconds).append(',').append(takenMs).append(',').append(bytes).append(']');
  }
 }
 final int generation;
 final ContentResolver resolver;
 private final ArrayList<Entry> files=new ArrayList<>();
 private final Map<String,Entry> allowed=new HashMap<>();
 private final CancellationSignal cancel=new CancellationSignal();
 private final Object[] lanes={new Object(),new Object(),new Object()};
 volatile boolean ready;
 boolean someFailed;
 DeviceLibrary(int generation,ContentResolver resolver){this.generation=generation;this.resolver=resolver;}
 void close(){ready=false;cancel.cancel();}
 // Some providers reject optional metadata columns. Preserve the normal grid in that case.
 private Cursor open(boolean video,String[] cols,String where){
  String[] extended=Arrays.copyOf(cols,cols.length+1);
  extended[cols.length]="datetaken";
  try{
   Cursor cursor=resolver.query(collection(video),extended,where,null,null,cancel);
   if(cursor!=null)return cursor;
  }catch(IllegalArgumentException|android.database.SQLException ignored){}
  return resolver.query(collection(video),cols,where,null,null,cancel);
 }
 private void query(boolean video){
  String[] cols={"_id","_display_name","bucket_id","bucket_display_name","date_added","duration","_size"};
  if(!video)cols=new String[]{"_id","_display_name","bucket_id","bucket_display_name","date_added","_size"};
  String where="_size>0";
  if(Build.VERSION.SDK_INT>=29)where+=" AND is_pending=0";
  if(Build.VERSION.SDK_INT>=30)where+=" AND is_trashed=0";
  try(Cursor c=open(video,cols,where)){
   if(c==null){someFailed=true;return;}
   Columns columns=new Columns(c);
   while(c.moveToNext()){
    cancel.throwIfCanceled();
    Entry f;
    try{f=new Entry(video,c,columns);}
    catch(OperationCanceledException cancelled){throw cancelled;}
    catch(RuntimeException invalidRow){someFailed=true;continue;}
    if(f.id<0){someFailed=true;continue;}
    if(!allowed.containsKey(f.key)){allowed.put(f.key,f);files.add(f);}
   }
  }catch(OperationCanceledException e){throw e;}
  catch(RuntimeException e){someFailed=true;}
 }
 void scan(){
  query(false);cancel.throwIfCanceled();query(true);cancel.throwIfCanceled();
  Collections.sort(files,(a,b)->{int t=Long.compare(b.time,a.time);return t!=0?t:Long.compare(b.id,a.id);});
  cancel.throwIfCanceled();ready=true;
 }
 int size(){return files.size();}
 String page(int offset){
  if(!ready||offset<0||offset>=files.size())return "[]";
  int end=Math.min(offset+400,files.size());StringBuilder buf=new StringBuilder("[");
  for(int i=offset;i<end;i++){if(i!=offset)buf.append(',');files.get(i).append(buf);}
  return buf.append(']').toString();
 }
 static final class Changed extends IOException {
  private static final long serialVersionUID=1L;
  Changed(){super("所选文件的名称或大小已变化，请重新选择");}
 }
 Entry selected(String key){return ready?allowed.get(key):null;}
 interface Matches {void send(List<String> ids,int checked,int total,int failed);}
 static boolean identical(InputStream in,long expected,Set<String> hashes,Vault vault,java.util.function.BooleanSupplier stillOpen)throws IOException{
  String hash=digest(in,expected,stillOpen);
  return !hash.isEmpty()&&hashes.contains(hash)&&vault.hasVerifiedCopy(hash,stillOpen);
 }
 private static String digest(InputStream in,long expected,java.util.function.BooleanSupplier stillOpen)throws IOException{
  java.security.MessageDigest md=Vault.digest();byte[] buf=new byte[131072];long read=0;
  for(int n;stillOpen.getAsBoolean()&&(n=in.read(buf))>=0;){
   read+=n;if(read>expected)return "";
   md.update(buf,0,n);
  }
  return !stillOpen.getAsBoolean()||read!=expected?"":Vault.hex(md.digest());
 }
 void findImported(Vault vault,boolean preferFull,Matches callback){
  Map<Long,Set<String>> hashes=vault.imported();
  PhotoVersions.Lookup photos=new PhotoVersions.Lookup(vault,()->ready,hashes);
  ArrayList<Entry> candidates=new ArrayList<>();
  for(Entry e:files)if(hashes.containsKey(e.bytes))candidates.add(e);
  List<String> hits=new ArrayList<>();int n=0,failed=0,total=candidates.size();
  callback.send(hits,0,total,0);
  long last=System.nanoTime();
  for(Entry e:candidates){
   if(!ready)return;
   PhotoVersions.Stream stream=()->mediaStream(resolver,e.uri(),preferFull,false);
   try(InputStream in=stream.open()){
    String hash=in==null?"":digest(in,e.bytes,()->ready);
    if(hash.isEmpty())failed++;
    else if(hashes.get(e.bytes).contains(hash)?vault.hasVerifiedCopy(hash,()->ready):
         !e.video&&Build.VERSION.SDK_INT>=29&&photos.find(stream,hash,e.bytes)!=null)hits.add(e.key);
   }catch(IOException|RuntimeException ex){failed++;}
   if(!ready)return;
   n++;
   if(n==total||hits.size()>=200||System.nanoTime()-last>300000000L){
    callback.send(hits,n,total,failed);hits=new ArrayList<>();last=System.nanoTime();
   }
  }
 }
 private Bitmap detail(Entry e)throws IOException{
  BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
  try(InputStream in=resolver.openInputStream(e.uri())){BitmapFactory.decodeStream(in,null,opts);}
  opts.inSampleSize=1;opts.inJustDecodeBounds=false;
  while(Math.max(opts.outHeight,opts.outWidth)/opts.inSampleSize>2048)opts.inSampleSize*=2;
  cancel.throwIfCanceled();
  Bitmap image;
  try(InputStream in=resolver.openInputStream(e.uri())){image=BitmapFactory.decodeStream(in,null,opts);}
  if(image==null)return null;
  try(InputStream in=resolver.openInputStream(e.uri())){
   android.media.ExifInterface exif=new android.media.ExifInterface(in);
   int ex=exif.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,1);
   int deg=ex==3||ex==4?180:ex==5||ex==8?270:ex==6||ex==7?90:0;
   boolean flip=ex==2||ex==4||ex==5||ex==7;
   if(deg!=0||flip){
    Matrix matrix=new Matrix();if(flip)matrix.postScale(-1,1);matrix.postRotate(deg);
    Bitmap changed=Bitmap.createBitmap(image,0,0,image.getWidth(),image.getHeight(),matrix,true);
    if(changed!=image)image.recycle();image=changed;
   }
  }catch(IOException|RuntimeException ignored){}
  return image;
 }
 // Generate compressed previews in memory. No copies in the vault or its thumbnail directory.
 byte[] thumbnail(String key,boolean large)throws IOException{
  Entry e=ready?allowed.get(key):null;
  if(e==null)return null;
  synchronized(lanes[(key.hashCode()&Integer.MAX_VALUE)%lanes.length]){
   cancel.throwIfCanceled();
   Bitmap b=null;
   try{
    if(large&&!e.video)b=detail(e);
    if(b==null){
     int edge=large?1280:256;
     if(Build.VERSION.SDK_INT>=29)b=resolver.loadThumbnail(e.uri(),new Size(edge,edge),cancel);
     else if(e.video)b=MediaStore.Video.Thumbnails.getThumbnail(resolver,e.id,MediaStore.Video.Thumbnails.MINI_KIND,null);
     else b=MediaStore.Images.Thumbnails.getThumbnail(resolver,e.id,MediaStore.Images.Thumbnails.MINI_KIND,null);
    }
    if(b==null||!ready)return null;
    ByteArrayOutputStream data=new ByteArrayOutputStream();
    if(!b.compress(Bitmap.CompressFormat.JPEG,85,data))return null;
    return data.toByteArray();
   }finally{if(b!=null)b.recycle();}
  }
 }
}
