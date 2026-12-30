package app.shiguang.local;

import android.app.PendingIntent;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import java.io.*;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Android 11+ only. All candidate URIs are rebuilt from local MediaStore rows. */
final class DeviceOriginals implements AlbumCopies.Reader {
 private static final String[] FIELDS={"_id","_display_name","_size","date_added","generation_modified","volume_name","is_pending","is_trashed","relative_path"};
 private final ContentResolver resolver;
 private final CancellationSignal stop;
 DeviceOriginals(ContentResolver resolver,CancellationSignal stop){this.resolver=resolver;this.stop=stop;}
 private static AlbumCopies.Source source(Cursor c,boolean video)throws IOException{
  for(int i=0;i<FIELDS.length;i++)if(c.isNull(i))throw new IOException();
  long id=c.getLong(0),size=c.getLong(2),generation=c.getLong(4);
  String volume=c.getString(5),name=c.getString(1);
  if(id<=0||size<=0||generation<0||volume.isEmpty()||name.isEmpty()||c.getInt(6)!=0||c.getInt(7)!=0)throw new IOException();
  Uri collection=video?MediaStore.Video.Media.getContentUri(volume):MediaStore.Images.Media.getContentUri(volume);
  String path=c.getString(8);
  if(!path.isEmpty()&&!path.endsWith("/"))path+="/";
  return new AlbumCopies.Source(ContentUris.withAppendedId(collection,id).toString(),name,path,size,c.getLong(3),generation,video);
 }
 private AlbumCopies.Source lookup(Uri uri,boolean video)throws IOException{
  try(Cursor c=resolver.query(uri,FIELDS,null,null,null,stop)){
   if(c==null||!c.moveToFirst())return null;
   AlbumCopies.Source one=source(c,video);
   return c.moveToNext()?null:one;
  }
 }
 AlbumCopies.Source picked(DeviceLibrary.Entry entry){
  if(entry==null||!entry.hasName||entry.bytes<=0)return null;
  try{
   AlbumCopies.Source s=lookup(entry.uri(),entry.video);
   return s!=null&&s.name.equals(entry.name)&&s.size==entry.bytes&&s.added==entry.time&&
    ContentUris.parseId(Uri.parse(s.uri))==entry.id?s:null;
  }catch(IOException|RuntimeException e){return null;}
 }
 @Override public AlbumCopies.Source current(AlbumCopies.Source expected)throws IOException{
  return lookup(Uri.parse(expected.uri),expected.video);
 }
 @Override public List<AlbumCopies.Source> find(Set<Long> sizes,boolean video,BooleanSupplier active)throws IOException{
  if(sizes.isEmpty()||sizes.size()>AlbumCopies.MAX)throw new IOException();
  Uri uri=video?MediaStore.Video.Media.EXTERNAL_CONTENT_URI:MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
  String[] args=new String[sizes.size()];int i=0;
  for(long size:sizes)args[i++]=Long.toString(size);
  String where="is_pending=0 AND is_trashed=0 AND _size IN ("+String.join(",",Collections.nCopies(args.length,"?"))+")";
  ArrayList<AlbumCopies.Source> out=new ArrayList<>();
  try(Cursor c=resolver.query(uri,FIELDS,where,args,null,stop)){
   if(c==null)throw new IOException();
   while(c.moveToNext()){
    if(!active.getAsBoolean())throw new InterruptedIOException();
    // A malformed row can conceal a duplicate. Isolate its size bucket.
    // If even its size is unknown, mark this whole media type uncertain.
    long size=c.isNull(2)?-1:c.getLong(2);
    if(size<=0){out.add(AlbumCopies.Source.unknown(-1,video));break;}
    if(!sizes.contains(size))continue;
    try{out.add(source(c,video));}
    catch(OperationCanceledException cancelled){throw cancelled;}
    catch(IOException|RuntimeException invalid){out.add(AlbumCopies.Source.unknown(size,video));}
   }
  }
  return out;
 }
 @Override public InputStream original(AlbumCopies.Source source)throws IOException{
  // If Android can supply only a version with metadata removed, do not
  // offer to remove the device file. Never fall back to a redacted stream.
  Uri exact=MediaStore.setRequireOriginal(Uri.parse(source.uri));
  ParcelFileDescriptor fd=resolver.openFileDescriptor(exact,"r",stop);
  if(fd==null)throw new IOException();
  return new ParcelFileDescriptor.AutoCloseInputStream(fd);
 }
 @Override public boolean playable(File file,boolean video)throws IOException{
  if(video){
   MediaMetadataRetriever movie=new MediaMetadataRetriever();
   try{
    movie.setDataSource(file.getAbsolutePath());
    Bitmap frame=movie.getScaledFrameAtTime(-1,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,256,256);
    if(frame==null)return false;
    frame.recycle();return true;
   }finally{movie.release();}
  }
  BitmapFactory.Options options=new BitmapFactory.Options();
  options.inJustDecodeBounds=true;
  BitmapFactory.decodeFile(file.getAbsolutePath(),options);
  if(options.outWidth<=0||options.outHeight<=0)return false;
  options.inSampleSize=1;
  while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>512)options.inSampleSize*=2;
  options.inJustDecodeBounds=false;
  Bitmap photo=BitmapFactory.decodeFile(file.getAbsolutePath(),options);
  if(photo==null)return false;
  photo.recycle();return true;
 }
 PendingIntent prompt(List<String> sources,boolean permanent)throws IOException{
  if(sources.isEmpty()||sources.size()>AlbumCopies.MAX)throw new IOException();
  List<Uri> uris=new ArrayList<>();
  for(String encoded:sources){
   Uri uri=Uri.parse(encoded);
   if(!"content".equals(uri.getScheme())||!MediaStore.AUTHORITY.equals(uri.getAuthority())||ContentUris.parseId(uri)<=0)
    throw new IOException();
   uris.add(uri);
  }
  return permanent?MediaStore.createDeleteRequest(resolver,uris):MediaStore.createTrashRequest(resolver,uris,true);
 }
 // Recheck the library view after the system action. A missing row under a
 // partial grant does not constitute proof that every external copy is gone.
 boolean stillVisible(AlbumCopies.Source s)throws IOException{
  try(Cursor c=resolver.query(Uri.parse(s.uri),new String[]{"is_trashed"},null,null,null,stop)){
   if(c==null)throw new IOException();
   return c.moveToFirst()&&c.getInt(0)==0;
  }
 }
}
