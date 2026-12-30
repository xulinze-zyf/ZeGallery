package app.shiguang.local;

import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.BooleanSupplier;

/** A short-lived, read-only plan. Only the system can change a device photo. */
final class AlbumCopies {
 static final int MAX=200;
 static final class Source {
  final String uri,name,directory;
  final long size,added,generation;
  final boolean video;
  Source(String uri,String name,String directory,long size,long added,long generation,boolean video){
   this.uri=uri;this.name=name;this.directory=directory;this.size=size;this.added=added;this.generation=generation;this.video=video;
  }
  static Source unknown(long size,boolean video){return new Source("","","",size,-1,-1,video);}
  String label(){
   // Display the actual system target, not the gallery's (possibly different)
   // name. Do not let a file name inject extra lines into the confirmation.
   return (directory+name).replaceAll("[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}]"," ");
  }
  boolean same(Source b){
   return b!=null&&generation>=0&&generation==b.generation&&size==b.size&&added==b.added&&video==b.video
     &&uri.equals(b.uri)&&name.equals(b.name)&&directory.equals(b.directory);
  }
 }
 interface Reader {
  List<Source> find(Set<Long> sizes,boolean video,BooleanSupplier active)throws IOException;
  Source current(Source expected)throws IOException;
  InputStream original(Source source)throws IOException;
  boolean playable(File copy,boolean video)throws IOException;
  default String withoutLocation(PhotoVersions.Stream input,String hash,long size,BooleanSupplier active)throws IOException{
   return PhotoVersions.withoutLocation(input,hash,size,active);
  }
 }
 interface Progress {void update(String stage,int at,int total,long bytes,long size);}
 static final class Pair {
  final Vault.Item item;
  final Source source;
  final String proposedHash;
  Pair(Vault.Item item,Source source){this(item,source,null);}
  private Pair(Vault.Item item,Source source,String proposedHash){this.item=item;this.source=source;this.proposedHash=proposedHash;}
 }
 final List<Pair> matches=new ArrayList<>();
 final List<Pair> supplements=new ArrayList<>();
 int ambiguous,unreadable,invalid,missing;
 private final Vault vault;
 private final Reader reader;
 private final BooleanSupplier active;
 private final Progress progress;
 private int at,total;
 private void report(String stage,long done,long size){
  if(progress!=null)progress.update(stage,at,total,done,size);
 }
 private final byte[] buf=new byte[131072];
 AlbumCopies(Vault vault,Reader reader,BooleanSupplier active){
  this(vault,reader,active,null);
 }
 AlbumCopies(Vault vault,Reader reader,BooleanSupplier active,Progress progress){
  this.vault=vault;this.reader=reader;this.active=active;this.progress=progress;
 }
 private void check()throws InterruptedIOException{
  if(!active.getAsBoolean())throw new InterruptedIOException("已取消核对");
 }
 private boolean current(Vault.Item item){
  Vault.Item now=vault.scopedItem(item.id,false);
  return now!=null&&!now.trash&&now.size==item.size&&now.hash.equals(item.hash)&&now.type.equals(item.type);
 }
 private boolean valid(Vault.Item item)throws IOException{
  if(item==null||item.size<=0||!current(item)||!("图片".equals(item.type)||"视频".equals(item.type)))return false;
  report("核对拾光副本",0,item.size);
  try(FileInputStream in=vault.openVerified(item,active,n->report("核对拾光副本",n,item.size))){
   return in.getChannel().size()==item.size&&reader.playable(vault.original(item),"视频".equals(item.type))&&current(item);
  }
 }
 private boolean compatible(Vault.Item item,Source source){
  return item!=null&&source!=null&&source.size==item.size&&source.video=="视频".equals(item.type)&&source.generation>=0;
 }
 private String fingerprint(Source source)throws IOException{
  check();
  report("核对相册原图",0,source.size);
  MessageDigest digest=Vault.digest();long n=0;
  try(InputStream input=reader.original(source)){
   if(input==null)throw new IOException();
   for(int got;(got=input.read(buf))!=-1;){
    check();n+=got;if(n>source.size)throw new IOException();
    digest.update(buf,0,got);
    report("核对相册原图",n,source.size);
   }
  }
  check();
  if(n!=source.size||!source.same(reader.current(source)))throw new IOException();
  return Vault.hex(digest.digest());
 }
 // Only a candidate for a user-confirmed update, never a removal match.
 private String locationCandidate(Source source,String raw)throws IOException{
  if(source.video||vault.references(raw))return "";
  String hash=reader.withoutLocation(()->reader.original(source),raw,source.size,active);
  if(!hash.isEmpty()&&!source.same(reader.current(source)))throw new IOException("相册文件已变化");
  return hash;
 }
 // For a fresh import only consider the exact rows selected in the device picker.
 // Missing or changed rows must never fall back to a library-wide search.
 void picked(List<Pair> selected)throws IOException{
  Set<String> seen=new HashSet<>();
  total=selected.size();at=0;
  Set<String> repeated=new HashSet<>(),pending=new HashSet<>();
  for(Pair p:selected){
   check();at++;
   if(!compatible(p.item,p.source)||!seen.add(p.source.uri)){missing++;continue;}
   try{
    if(!valid(p.item)){invalid++;continue;}
    String raw=fingerprint(p.source);
    if(!p.item.hash.equals(raw)){
     if(p.item.hash.equals(locationCandidate(p.source,raw))){
      if(!pending.add(p.item.hash))repeated.add(p.item.hash);
      supplements.add(new Pair(p.item,p.source,raw));
     }else missing++;
     continue;
    }
    matches.add(p);
   }catch(IOException|RuntimeException e){check();unreadable++;}
  }
  supplements.removeIf(p->{
   if(!repeated.contains(p.item.hash)&&matches.stream().noneMatch(pair->pair.item.id==p.item.id))return false;
   ambiguous++;return true;
  });
  check();
 }
 // Legacy items have no stored source URI. Size is only a prefilter. Never choose
 // between two equal copies, even if the name of one happens to match.
 void locate(List<Vault.Item> items)throws IOException{
  total=items.size();at=0;
  Map<String,Vault.Item> validItems=new LinkedHashMap<>();
  for(Vault.Item item:items){
   check();at++;
   try{if(!valid(item))invalid++;else validItems.put(item.hash,item);}
   catch(IOException|RuntimeException e){check();invalid++;}
  }
  for(boolean video:new boolean[]{false,true}){
   Map<String,Vault.Item> wanted=new LinkedHashMap<>();
   Set<Long> sizes=new LinkedHashSet<>();
   for(Vault.Item item:validItems.values()){
    check();
    if(item==null||video!="视频".equals(item.type))continue;
    wanted.put(item.hash,item);sizes.add(item.size);
   }
   if(sizes.isEmpty())continue;
   Map<String,Source> first=new HashMap<>();
   Set<String> multiple=new HashSet<>();
   Set<Long> uncertain=new HashSet<>();
   Map<String,String> needsLocation=new HashMap<>();
   List<Source> candidates;
   at=total=0;report("查找相册原图",0,0);
   try{candidates=reader.find(sizes,video,active);}
   catch(IOException|RuntimeException e){check();unreadable+=wanted.size();continue;}
   total=candidates.size();
   for(Source source:candidates){
    check();at++;
    if(source==null||source.size<=0){uncertain.addAll(sizes);break;}
    if(!sizes.contains(source.size)||source.video!=video)continue;
    if(source.generation<0){uncertain.add(source.size);continue;}
    try{
     String hash=fingerprint(source);
     if(!wanted.containsKey(hash)){
      String original=hash;
      hash=locationCandidate(source,hash);
      if(!wanted.containsKey(hash))continue;
      needsLocation.put(hash,original);
     }
     Source prior=first.putIfAbsent(hash,source);
     if(prior!=null&&!prior.uri.equals(source.uri))multiple.add(hash);
    }catch(IOException|RuntimeException e){check();uncertain.add(source.size);}
   }
   for(Vault.Item item:wanted.values()){
    Source source=first.get(item.hash);
    if(multiple.contains(item.hash))ambiguous++;
    else if(uncertain.contains(item.size))unreadable++;
    else if(!compatible(item,source))missing++;
    else if(!current(item))invalid++;
    else if(needsLocation.containsKey(item.hash))supplements.add(new Pair(item,source,needsLocation.get(item.hash)));
    else matches.add(new Pair(item,source));
   }
  }
  check();
 }
 // No deferred or implicit consent. Read fresh bytes, prove that masking
 // only GPS values yields the old verified picture, then verify both again.
 int completeSelected()throws IOException{
  int updated=0;at=0;total=supplements.size();
  for(Pair p:supplements){
   check();at++;report("补全拍摄信息",0,0);
   try{
    if(!current(p.item)||!p.source.same(reader.current(p.source)))throw new IOException();
    Vault.Item next;
    try(InputStream input=reader.original(p.source);
        Vault.Staged staged=vault.stage(input,p.item.name,p.item.size)){
     check();
     if(!staged.hash.equals(p.proposedHash)||!reader.playable(staged.file,false)||!p.source.same(reader.current(p.source)))throw new IOException();
     next=vault.completePhoto(p.item,staged,
       part->reader.withoutLocation(()->new FileInputStream(part.file),part.hash,part.size,active),this::check);
     updated++;
    }
    check();
    if(valid(next)&&next.hash.equals(fingerprint(p.source)))matches.add(new Pair(next,p.source));
    else invalid++;
   }catch(IOException|RuntimeException e){check();unreadable++;}
  }
  supplements.clear();check();return updated;
 }
 // Reopen and check BOTH copies after the app prompt, immediately before
 // constructing the system request. Any change cancels the entire request.
 List<String> recheck()throws IOException{
  if(matches.isEmpty()||matches.size()>MAX)throw new IOException();
  List<String> uris=new ArrayList<>(matches.size());
  at=0;total=matches.size();
  for(Pair p:matches){
   check();at++;
   if(!compatible(p.item,p.source)||!p.source.same(reader.current(p.source))||!valid(p.item)
       ||!p.item.hash.equals(fingerprint(p.source)))throw new IOException();
   uris.add(p.source.uri);
  }
  for(Pair p:matches){
   check();
   if(!current(p.item)||!p.source.same(reader.current(p.source)))throw new IOException();
  }
  check();return uris;
 }
 boolean stillAvailable(){
  for(Pair p:matches)if(!current(p.item))return false;
  return !matches.isEmpty();
 }
}
