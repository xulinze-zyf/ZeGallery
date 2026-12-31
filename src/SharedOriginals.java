package app.shiguang.local;

import android.app.Activity;
import android.content.*;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;
import java.io.*;
import java.util.*;

/**
 * The OS grants the recipient read access to individual, opaque URIs. No
 * filesystem path is accepted as input. The bounded list of issued links
 * stays in this process and is never written to the gallery or a public dir.
 */
public final class SharedOriginals extends ContentProvider {
 static final int CHOOSER_REQUEST=53;
 static final String AUTHORITY="app.shiguang.local.shared";
 private static final int LIMIT=Outgoing.LIMIT*5;
 private static final long LIFETIME=60L*60*1000;
 private static final Map<String,Entry> links=new LinkedHashMap<>();
 private static final class Entry {
  final Vault vault;
  final Vault.Item item;
  final String name,mime;
  final long expiry;
  Entry(Vault vault,Vault.Item item,String name,long expiry){
   this.vault=vault;this.item=item;this.name=name;this.expiry=expiry;
   String type=Outgoing.mime(name);
   if("application/octet-stream".equals(type)&&name.lastIndexOf('.')>0){
    String ext=name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
    String mapped=MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
    if(mapped!=null)type=mapped;
   }
   mime=type;
  }
  boolean live(){return SystemClock.elapsedRealtime()<expiry&&Outgoing.available(vault,item);}
 }
 private static synchronized Entry entry(Uri uri){
  if(uri==null)return null;
  Entry grant=links.get(uri.toString());
  if(grant!=null&&!grant.live()){links.remove(uri.toString());return null;}
  return grant;
 }
 static void choose(Activity host,Outgoing selection)throws IOException{
  selection.check();
  if(!selection.sharing||selection.items.isEmpty())throw new IOException();
  List<String> types=new ArrayList<>();
  ArrayList<Uri> uris=new ArrayList<>();
  Map<String,Entry> batch=new LinkedHashMap<>();
  Set<String> used=new HashSet<>();
  long expiry=SystemClock.elapsedRealtime()+LIFETIME;
  for(Vault.Item item:selection.items){
   if(!Outgoing.available(selection.vault,item))throw new IOException("图库已变化");
   Entry data=new Entry(selection.vault,item,Outgoing.distinct(item.name,used),expiry);
   Uri uri=new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(UUID.randomUUID().toString()).build();
   uris.add(uri);batch.put(uri.toString(),data);types.add(data.mime);
  }
  boolean multiple=uris.size()>1;
  Intent send=new Intent(multiple?Intent.ACTION_SEND_MULTIPLE:Intent.ACTION_SEND);
  send.setType(Outgoing.commonType(types));
  if(multiple)send.putParcelableArrayListExtra(Intent.EXTRA_STREAM,uris);
  else send.putExtra(Intent.EXTRA_STREAM,uris.get(0));
  ClipData clip=new ClipData("拾光",new LinkedHashSet<>(types).toArray(new String[0]),new ClipData.Item(uris.get(0)));
  for(int k=1;k<uris.size();k++)clip.addItem(new ClipData.Item(uris.get(k)));
  send.setClipData(clip);send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
  Intent chooser=Intent.createChooser(send,"分享原件");
  chooser.putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS,new ComponentName[]{new ComponentName(host,Main.class)});
  selection.check();
  synchronized(SharedOriginals.class){
   links.values().removeIf(grant->!grant.live());
   Iterator<String> keys=links.keySet().iterator();
   while(links.size()+batch.size()>LIMIT&&keys.hasNext()){keys.next();keys.remove();}
   links.putAll(batch);
  }
  try{host.startActivityForResult(chooser,CHOOSER_REQUEST);}
  catch(RuntimeException failed){
   synchronized(SharedOriginals.class){links.keySet().removeAll(batch.keySet());}
   throw failed;
  }
 }
 @Override public boolean onCreate(){return true;}
 @Override public String getType(Uri uri){
  Entry record=entry(uri);return record==null?null:record.mime;
 }
 @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String order){
  Entry record=entry(uri);
  String[] columns=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
  MatrixCursor table=new MatrixCursor(columns,1);
  if(record!=null){
   Object[] row=new Object[columns.length];
   for(int i=0;i<columns.length;i++){
    if(OpenableColumns.DISPLAY_NAME.equals(columns[i]))row[i]=record.name;
    else if(OpenableColumns.SIZE.equals(columns[i]))row[i]=record.item.size;
    else if("mime_type".equals(columns[i]))row[i]=record.mime;
   }
   table.addRow(row);
  }
  return table;
 }
 @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
  if(!"r".equals(mode))throw new FileNotFoundException("仅允许读取");
  Entry record=entry(uri);
  if(record==null)throw new FileNotFoundException("请重新分享");
  synchronized(record.vault){
   if(!record.live())throw new FileNotFoundException("分享已失效");
   File file=record.vault.original(record.item);
   if(!file.isFile()||file.length()!=record.item.size)throw new FileNotFoundException("原件不可用");
   try{return ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);}
   catch(FileNotFoundException missing){throw new FileNotFoundException("原件无法打开");}
  }
 }
 @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
 @Override public int update(Uri uri,ContentValues values,String where,String[] args){throw new UnsupportedOperationException();}
 @Override public int delete(Uri uri,String where,String[] args){throw new UnsupportedOperationException();}
}
