package app.shiguang.local;

import app.shiguang.local.AlbumCopies.Pair;
import app.shiguang.local.AlbumCopies.Source;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Real temporary vault, synthetic location ranges and a read-only media provider. */
public final class PhotoVersionsCheck {
 private static final BooleanSupplier OPEN=()->true;
 private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 private static String hash(byte[] data){return Vault.hex(Vault.digest().digest(data));}
 private static String projected(InputStream in,String raw,long size,BooleanSupplier active)throws IOException{
  return PhotoVersions.masked(in,raw,size,Arrays.asList(new long[]{65530,24},new long[]{40,4}),active);
 }
 private static String project(File file,String raw,long size)throws IOException{
  try(InputStream in=new FileInputStream(file)){return projected(in,raw,size,OPEN);}
 }
 private static final class Library extends AlbumCopiesCheck.Library {
  @Override public String withoutLocation(PhotoVersions.Stream file,String raw,long size,BooleanSupplier active)throws IOException{
   try(InputStream in=file.open()){return projected(in,raw,size,active);}
  }
 }
 interface Failing {void run()throws IOException;}
 private static void rejects(Failing task,String label)throws IOException{
  try{task.run();throw new AssertionError(label);}catch(IOException expected){/* expected */}
 }
 static Vault.Result put(Vault v,byte[] data,Vault.Item link,String folder)throws IOException{
  try(Vault.Staged file=v.stage(new ByteArrayInputStream(data),"trip.jpg",data.length)){
   file.samePhoto=link;
   return v.commitImports(Collections.singletonList(file),folder,"海风",null).get(0);
  }
 }
 private static PhotoVersions.Lookup lookup(Vault db){
  return new PhotoVersions.Lookup(db,OPEN,db.imported());
 }
 private static Vault.Item match(Vault db,byte[] bytes)throws IOException{
  String raw=hash(bytes),masked=projected(new ByteArrayInputStream(bytes),raw,bytes.length,OPEN);
  return lookup(db).findKnown(raw,bytes.length,db.imported().get((long)bytes.length),masked,
    item->project(db.original(item),item.hash,item.size));
 }
 private static void backupNotes(){
  check(BackupNote.describe(0,0,0,false).contains("没有完整备份"),"missing backup");
  check(BackupNote.describe(10,0,0,true).contains("尚未验证"),"unverified backup");
  check(BackupNote.describe(10,9,0,true).contains("尚未验证"),"older validation");
  check(BackupNote.describe(10,13,0,true).contains("仍可用"),"verified but external ZIP may be gone");
  check(BackupNote.describe(10,13,14,true).contains("未通过"),"failed verification");
  check(BackupNote.describe(10,13,0,false).contains("图库有变化"),"stale backup");
 }
 public static void main(String[] args)throws Exception{
  backupNotes();
  byte[] full=new byte[99000];new Random(51).nextBytes(full);
  byte[] old=full.clone();Arrays.fill(old,40,44,(byte)0);Arrays.fill(old,65530,65554,(byte)0);
  byte[] other=full.clone();other[43]^=0x7f;
  byte[] changed=full.clone();changed[80000]^=0x7f;
  long n=full.length;
  check(hash(old).equals(projected(new ByteArrayInputStream(full),hash(full),n,OPEN)),"range crosses read buffer");
  check(projected(new ByteArrayInputStream(old),hash(old),n,OPEN).isEmpty(),"empty location");
  check(projected(new ByteArrayInputStream(changed),hash(full),n,OPEN).isEmpty(),"changed while comparing");
  check(projected(new ByteArrayInputStream(full),hash(full),n+1,OPEN).isEmpty(),"short stream");
  check(PhotoVersions.masked(new ByteArrayInputStream(full),hash(full),n,Arrays.asList(new long[]{20,32},new long[]{21,8}),OPEN).isEmpty(),"overlap");
  check(PhotoVersions.masked(new ByteArrayInputStream(full),hash(full),n,Collections.singletonList(new long[]{Long.MAX_VALUE,32}),OPEN).isEmpty(),"invalid offset");
  rejects(()->projected(new ByteArrayInputStream(full),hash(full),n,()->false),"ignored cancel");
  File base=Files.createTempDirectory(Paths.get(args[0]),"gps-approval-").toFile();
  Vault v=new Vault(base);
  Vault.Item oldPhoto=put(v,old,null,"出游").item;
  int[] ids={oldPhoto.id};
  v.update("love","",ids);v.annotate(ids,"set","星光","备注保持不变","出游",true);
  v.update("order","出游",ids);
  Vault.Item existing=match(v,full);
  check(existing!=null&&existing.id==oldPhoto.id,"granted view not linked");
  check(match(v,changed)==null,"same-size pixel edit linked");
  Vault.Result same=put(v,full,existing,"精选");
  check(same.duplicate&&v.live().items.size()==1&&same.item.hash.equals(hash(old)),"ordinary import replaced data without consent");
  check(same.item.albums.contains("精选")&&same.item.tags.contains("星光"),"lost filing on ordinary import");
  check(Arrays.equals(old,Files.readAllBytes(v.original(same.item).toPath())),"ordinary import wrote GPS");
  String before=v.revision();
  Library source=new Library();
  Source first=source.add("camera-one",full,2,false);
  List<String> events=new ArrayList<>();
  AlbumCopies plan=new AlbumCopies(v,source,OPEN,(stage,at,total,bytes,size)->events.add(stage));
  plan.locate(Collections.singletonList(same.item));
  check(plan.matches.isEmpty()&&plan.supplements.size()==1&&v.revision().equals(before),"removal offered without explicit supplement");
  rejects(plan::recheck,"redacted copy accepted for removal");
  source.content.put(first.uri,other);
  check(plan.completeSelected()==0&&plan.matches.isEmpty()&&v.revision().equals(before),"changed GPS after prompt");
  source.content.put(first.uri,full);
  Source second=source.add("camera-two",other,3,false);
  AlbumCopies many=new AlbumCopies(v,source,OPEN);
  many.locate(Collections.singletonList(same.item));
  check(many.ambiguous==1&&many.supplements.isEmpty()&&many.matches.isEmpty(),"chose between two location variants");
  many=new AlbumCopies(v,source,OPEN);
  many.picked(Arrays.asList(new Pair(same.item,first),new Pair(same.item,second)));
  check(many.supplements.isEmpty()&&many.ambiguous==2,"coalesced two selected camera originals");
  // Force cancellation after staging the replacement, before publication.
  try(Vault.Staged staged=v.stage(new ByteArrayInputStream(full),"trip.jpg",n)){
   rejects(()->v.completePhoto(same.item,staged,s->project(s.file,s.hash,s.size),()->{
    if(new File(v.store,hash(full)).exists())throw new InterruptedIOException("test");
   }),"unexpected publication");
  }
  check(before.equals(v.revision())&&v.original(same.item).isFile()&&!new File(v.store,hash(full)).exists(),"journal rollback");
  check(before.equals(new Vault(base).revision()),"cancel/reopen");
  AlbumCopies picked=new AlbumCopies(v,source,OPEN,(stage,at,total,bytes,size)->events.add(stage));
  picked.picked(Collections.singletonList(new Pair(same.item,first)));
  check(picked.supplements.size()==1&&picked.matches.isEmpty(),"picker assumed location equality");
  check(picked.completeSelected()==1&&picked.matches.size()==1,"no upgrade");
  check(picked.recheck().equals(Collections.singletonList(first.uri)),"wrong removal target");
  check(events.contains("核对拾光副本")&&events.contains("核对相册原图")&&events.contains("补全拍摄信息"),"progress stages absent");
  Vault reopened=new Vault(base);
  Vault.Item now=reopened.item(oldPhoto.id);
  check(now.hash.equals(hash(full))&&now.created==oldPhoto.created&&now.liked&&now.note().equals("备注保持不变"),"identity/details changed");
  check(now.tags.containsAll(Arrays.asList("星光","海风"))&&now.albums.containsAll(Arrays.asList("出游","精选")),"classification changed");
  check(now.hash.equals(reopened.live().covers.get("出游"))&&reopened.live().orders.get("出游").contains(now.hash),"cover/order lost");
  check(!reopened.revision().equals(before)&&!reopened.original(oldPhoto).exists(),"stale backup revision or file left");
  check(Arrays.equals(Files.readAllBytes(reopened.original(now).toPath()),full),"replacement bytes");
  check(match(reopened,old).id==now.id,"revoked permission not recognized");
  check(match(reopened,other)==null,"two complete locations coalesced");
  check(put(reopened,old,now,"").duplicate&&reopened.live().items.size()==1&&reopened.item(now.id).hash.equals(now.hash),"downgraded under revoked grant");
  reopened.privacy(ids,true);
  rejects(()->put(reopened,old,now,"泄露"),"stale import leaked private");
  check(reopened.livePhoto(now.hash)==null&&reopened.imported().isEmpty(),"private badge");
  reopened.privacy(ids,false);reopened.update("trash","",ids);
  rejects(()->put(reopened,old,now,"恢复"),"stale variant restored trash");
  reopened.update("restore","",ids);
  put(reopened,other,null,"其他地点");
  rejects(()->match(reopened,old),"ambiguous masked photo auto-linked");
  check(reopened.live().items.size()==2,"actual different photos lost");
  ByteArrayOutputStream zip=new ByteArrayOutputStream();reopened.exportZip(zip,true);
  Vault restored=new Vault(Files.createTempDirectory(Paths.get(args[0]),"gps-backup-").toFile());
  restored.importZip(new ByteArrayInputStream(zip.toByteArray()));
  Vault.Item after=restored.livePhoto(now.hash);
  check(after!=null&&after.albums.contains("精选")&&after.liked&&after.note().equals(now.note()),"backup lost metadata");
  System.out.println("Location variants: grants in both directions, divergent originals, consent, journal cancellation, progress, scope and ZIP round-trip passed.");
 }
}
