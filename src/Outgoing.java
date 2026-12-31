package app.shiguang.local;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** A single, user-confirmed selection. No album or sharing operation edits the catalog. */
final class Outgoing {
 static final int LIMIT=200;
 final Vault vault;
 final String revision;
 final List<Vault.Item> items;
 final boolean sharing;
 private Outgoing(Vault vault,String revision,List<Vault.Item> items,boolean sharing){
  this.vault=vault;this.revision=revision;this.items=Collections.unmodifiableList(items);this.sharing=sharing;
 }
 static boolean media(Vault.Item i){return "图片".equals(i.type)||"视频".equals(i.type);}
 static Outgoing select(Vault vault,String revision,int[] ids,boolean sharing)throws IOException{
  if(ids==null||ids.length<1||ids.length>LIMIT)throw new IOException("每次请选择 1 至 200 项");
  Set<Integer> seen=new HashSet<>();
  List<Vault.Item> rows=new ArrayList<>();
  for(int id:ids){
   Vault.Item item=vault.scopedItem(id,false);
   if(item==null||item.trash||(!sharing&&!media(item))||!seen.add(id))throw changed();
   rows.add(item);
  }
  Outgoing plan=new Outgoing(vault,revision,rows,sharing);
  plan.check();
  return plan;
 }
 private static IOException changed(){return new IOException("图库已变化，请重新选择");}
 void check()throws IOException{if(!vault.revision().equals(revision))throw changed();}
 static boolean available(Vault vault,Vault.Item item){
  Vault.Item current=vault.scopedItem(item.id,false);
  return current!=null&&!current.trash&&current.hash.equals(item.hash)&&current.size==item.size;
 }
 // Public names must fit a UTF-8 file system component, even after collision suffixes.
 static String displayName(String raw){
  String name=Vault.clean(raw).replaceAll("[\\p{Cf}\\p{Zl}\\p{Zp}]","_").replaceFirst("^[. ]+","").trim();
  if(name.isEmpty())return "拾光文件";
  if(name.getBytes(StandardCharsets.UTF_8).length<=180)return name;
  int dot=name.lastIndexOf('.');
  String ext=dot>0&&name.length()-dot<=17?name.substring(dot):"";
  String body=name.substring(0,name.length()-ext.length());
  while((body+ext).getBytes(StandardCharsets.UTF_8).length>180)body=body.substring(0,body.offsetByCodePoints(body.length(),-1));
  return body+ext;
 }
 static String numbered(String name,int n){
  if(n<2)return name;
  int p=name.lastIndexOf('.');
  if(p<=0||name.length()-p>17)p=name.length();
  return name.substring(0,p)+" ("+n+")"+name.substring(p);
 }
 static String distinct(String name,Set<String> used){
  String clean=displayName(name),candidate=clean;int n=1;
  while(!used.add(candidate.toLowerCase(Locale.ROOT)))candidate=numbered(clean,++n);
  return candidate;
 }
 static String mime(String name){
  String ext=name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
  switch(ext){
   case "pdf":return "application/pdf";
   case "txt":case "md":return "text/plain";
   case "zip":return "application/zip";
   case "avi":return "video/x-msvideo";
   case "mpeg":case "mpg":return "video/mpeg";
   case "ts":return "video/mp2t";
   case "opus":return "audio/opus";
   case "wma":return "audio/x-ms-wma";
   default:return Transfer.mime(name);
  }
 }
 static String commonType(List<String> types){
  String match=types.get(0);
  for(String type:types){
   if(match.equals(type))continue;
   String prefix=match.substring(0,match.indexOf('/')+1);
   if(!type.startsWith(prefix))return "*/*";
   match=prefix+"*";
  }
  return match;
 }
 interface Album {
  // A negative value means the provider cannot give a reliable estimate.
  default long freeBytes(){return -1;}
  default boolean noSpace(Throwable error){
   for(int depth=0;error!=null&&depth<12;depth++,error=error.getCause()){
    String msg=String.valueOf(error.getMessage()).toLowerCase(Locale.ROOT);
    if(msg.equals("no space")||msg.contains("enospc")||msg.contains("edquot")||msg.contains("no space left on device")||
       msg.contains("disk quota exceeded")||msg.contains("空间不足"))return true;
   }
   return false;
  }
  Set<String> existing(List<Vault.Item> items,Vault.ArchiveJob job)throws IOException;
  Pending start(Vault.Item item,String name)throws IOException;
 }
 interface Pending extends AutoCloseable {
  OutputStream write()throws IOException;
  InputStream read()throws IOException;
  void publish()throws IOException;
  // Discard only this attempt's own unfinished output.
  void close()throws IOException;
 }
 static final class Result {
  final List<Integer> remaining=new ArrayList<>();
  int saved,photos,existing,failed;
  boolean stopped,changed,limited,cleanup,shortSpace;
  long required,available=-1;
  String json(){
   return "{\"saved\":"+saved+",\"photos\":"+photos+",\"existing\":"+existing+",\"failed\":"+failed+
    ",\"stopped\":"+stopped+",\"changed\":"+changed+",\"limited\":"+limited+
    ",\"shortSpace\":"+shortSpace+",\"required\":"+required+",\"available\":"+available+
    ",\"cleanup\":"+cleanup+",\"remaining\":"+remaining+"}";
  }
 }
 // Compute a digest while streaming. The two album passes cover the actual source
 // bytes copied and what the provider persisted before it is allowed to publish.
 static String stream(InputStream in,OutputStream out,long size,Vault.ArchiveJob job,
                      String phase,int done,int count)throws IOException{
  if(in==null)throw new IOException("读取原件失败");
  MessageDigest digest=Vault.digest();byte[] buf=new byte[131072];long pos=0;
  job.progress(phase,done,count,0,size,0,-1);
  for(;;){
   job.check();
   int n=in.read(buf);
   if(n<0)break;
   if(n>size-pos)throw new IOException("文件大小已变化");
   if(out!=null)out.write(buf,0,n);
   digest.update(buf,0,n);pos+=n;
   job.progress(phase,done,count,pos,size,0,-1);
  }
  job.check();
  if(pos!=size)throw new IOException("文件读取不完整");
  return Vault.hex(digest.digest());
 }
 void verifyShare(Vault.ArchiveJob job)throws IOException{
  if(!sharing)throw new IOException();
  int done=0;
  for(Vault.Item item:items){
   job.check();check();
   if(!available(vault,item))throw changed();
   try(InputStream in=new FileInputStream(vault.original(item))){
    if(!stream(in,null,item.size,job,"核对分享原件",done,items.size()).equals(item.hash))throw new IOException("原件未通过校验");
   }catch(IOException error){
    job.check();
    throw new IOException("第 "+(done+1)+" 项原件无法完整读取，未打开分享面板。请检查文件或取消勾选后重试。",error);
   }
   done++;
  }
  job.check();check();
 }
 Result putBack(Album album,Vault.ArchiveJob job)throws IOException{
  if(sharing)throw new IOException();
  Result result=new Result();
  Set<String> existing=Collections.emptySet();
  try{job.check();check();existing=album.existing(items,job);}
  catch(IOException|RuntimeException failed){result.limited=true;}
  // Only verified existing originals can reduce the cost. Reserve no public rows
  // before checking whether this group fits in the destination volume.
  for(Vault.Item item:items)if(!existing.contains(item.hash)){
   long bytes=Math.max(0,item.size);
   result.required+=Math.min(Long.MAX_VALUE-result.required,bytes);
  }
  result.available=album.freeBytes();
  result.shortSpace=result.available>=0&&result.required>result.available;
  Set<String> used=new HashSet<>();
  for(int k=0;k<items.size();k++){
   Vault.Item item=items.get(k);
   if(!job.active()||!vault.revision().equals(revision)||!available(vault,item)){
    result.stopped=!job.active();result.changed=!vault.revision().equals(revision)||!available(vault,item);
    for(int j=k;j<items.size();j++)result.remaining.add(items.get(j).id);
    break;
   }
   if(result.shortSpace){
    if(existing.contains(item.hash))result.existing++;else result.remaining.add(item.id);
    continue;
   }
   Pending target=null;
   try{
    job.check();check();
    if(existing.contains(item.hash)){result.existing++;continue;}
    long free=album.freeBytes();
    if(free>=0&&free<item.size){
     result.shortSpace=true;result.available=free;result.remaining.add(item.id);continue;
    }
    File file=vault.original(item);
    if(!file.isFile()||file.length()!=item.size||item.size<=0)throw new IOException("找不到完整的原件");
    try(InputStream src=new FileInputStream(file)){
     target=album.start(item,distinct(item.name,used));
     try(OutputStream dest=target.write()){
      if(dest==null||!stream(src,dest,item.size,job,"写入相册副本",k,items.size()).equals(item.hash))throw new IOException("原件校验失败");
     }
    }
    job.check();check();
    try(InputStream saved=target.read()){
     if(!stream(saved,null,item.size,job,"读回核对副本",k,items.size()).equals(item.hash))throw new IOException("副本校验失败");
    }
    job.check();check();
    if(!available(vault,item))throw changed();
    target.publish();result.saved++;
    if("图片".equals(item.type))result.photos++;
   }catch(IOException|RuntimeException error){
    result.remaining.add(item.id);
    if(!job.active())result.stopped=true;
    else if(!vault.revision().equals(revision))result.changed=true;
    else if(album.noSpace(error)){result.shortSpace=true;result.available=album.freeBytes();}
    else result.failed++;
   }finally{
    if(target!=null)try{target.close();}catch(IOException|RuntimeException failed){result.cleanup=true;}
   }
  }
  return result;
 }
}
