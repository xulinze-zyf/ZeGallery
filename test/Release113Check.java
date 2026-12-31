package app.shiguang.local;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import static app.shiguang.local.OutgoingCheck.check;
import static app.shiguang.local.OutgoingCheck.reject;

/** Checks for the user's private-repair, classification, undo and disk-full paths. */
public final class Release113Check {
 static Vault.Item add(Vault vault,int seed,String name)throws Exception{
  byte[] data=new byte[4096+seed];new Random(seed).nextBytes(data);
  return vault.receive(new ByteArrayInputStream(data),name,"原分类",data.length,"出游").item;
 }
 static void protectedFiles(File home)throws Exception{
  Vault v=new Vault(home);
  Vault.Item visible=add(v,1,"普通.jpg"),hidden=add(v,2,"私有.jpg"),bin=add(v,3,"已删除.jpg"),privateBin=add(v,4,"隐私回收站.jpg");
  v.privacy(new int[]{hidden.id,privateBin.id},true);
  v.update("trash","",new int[]{bin.id,privateBin.id});
  ByteArrayOutputStream zip=new ByteArrayOutputStream();
  v.exportBackup(zip,true,false);
  Vault fresh=new Vault(new File(home.getParentFile(),"new"));
  Vault.RestoreReport restored=fresh.restoreZip(new ByteArrayInputStream(zip.toByteArray()),new Vault.ArchiveJob());
  check(restored.added==4&&restored.ordinaryAdded==1&&restored.ordinaryUpdated==0&&fresh.live().items.size()==2,"restore vs ordinary and migration counts");
  check(!restored.examples.contains(hidden.id)&&!restored.examples.contains(privateBin.id),"private restore ID exposed");
  Files.delete(v.original(privateBin).toPath());
  byte[] bad=Files.readAllBytes(v.original(hidden).toPath());bad[127]^=1;Files.write(v.original(hidden).toPath(),bad);
  Vault.Report publicReport=v.audit(true,()->true,(i,n)->{});
  check(publicReport.total==4&&publicReport.problems()==2&&publicReport.issues.isEmpty()&&publicReport.privatePage(0).equals("[]"),"ordinary audit leaked details");
  reject(()->v.auditPrivate(false,()->true,(i,n)->{}));
  reject(()->v.auditPrivate(true,()->false,(i,n)->{}));
  Vault.Report personal=v.auditPrivate(true,()->true,(i,n)->check(n==2,"incorrect progress"));
  String page=personal.privatePage(0);
  check(personal.issues.isEmpty()&&personal.total==2&&personal.missing==1&&personal.damaged==1&&
   page.contains("["+hidden.id+",1]")&&page.contains("["+privateBin.id+",0]")&&!page.contains("私有")&&
   personal.privatePage(-1).equals("[]")&&personal.privatePage(30).equals("[]"),"private issue identification");
  reject(()->v.exportBackup(new ByteArrayOutputStream(),true,false));
  check(Vault.verifyBackup(new ByteArrayInputStream(zip.toByteArray()),()->true,(i,n)->{}).problems()==0,"known good backup");
  Vault.RestoreReport repaired=v.restoreZip(new ByteArrayInputStream(zip.toByteArray()),new Vault.ArchiveJob());
  check(repaired.repaired==2&&repaired.ordinaryUpdated==0&&v.item(privateBin.id).trash&&v.item(visible.id)!=null,"repair retained scope");
  check(v.auditPrivate(true,()->true,(i,n)->{}).problems()==0,"repair still broken");
 }
 static void memberships(File home)throws Exception{
  Vault v=new Vault(home);
  Vault.Item a=add(v,11,"山.jpg"),b=add(v,12,"海.mp4"),c=add(v,13,"隐私.jpg");
  int[] rows={a.id,b.id};
  v.update("add","相片",new int[]{a.id});
  v.update("cover","相片",new int[]{a.id});
  v.update("order","原分类",new int[]{c.id,b.id,a.id});
  v.update("make","归档/夏天",new int[0]);
  v.privacy(new int[]{c.id},true);
  List<String> add=Arrays.asList("归档/夏天","相片"),remove=Collections.singletonList("原分类");
  String before=v.revision();
  reject(()->v.memberships(new int[]{a.id,c.id},before,add,remove));
  reject(()->v.memberships(new int[]{a.id,a.id},before,add,remove));
  reject(()->v.memberships(rows,before,add,add));
  reject(()->v.memberships(rows,before,Collections.singletonList("不存在"),remove));
  check(v.revision().equals(before)&&v.item(a.id).albums.contains("原分类"),"partial or invalid write");
  v.memberships(rows,before,add,remove);
  reject(()->v.memberships(rows,before,remove,add));
  for(int id:rows)check(v.item(id).albums.containsAll(add)&&!v.item(id).albums.contains("原分类"),"membership mismatch");
  check(v.item(c.id).albums.contains("原分类")&&v.item(c.id).hidden,"changed private folder");
  v.memberships(new int[]{a.id},v.revision(),Collections.emptyList(),Collections.singletonList("相片"));
  check(!v.live().covers.containsKey("相片")&&v.item(a.id).albums.contains("归档/夏天"),"cover not detached cleanly");
  v.updateScoped("trash","",rows,false);
  String deleted=v.revision();
  reject(()->v.memberships(rows,deleted,remove,add));
  reject(()->v.undoTrash(rows,true,deleted));
  reject(()->v.undoTrash(rows,false,before));
  v.undoTrash(rows,false,deleted);
  reject(()->v.undoTrash(rows,false,deleted));
  Vault reloaded=new Vault(home);
  check(!reloaded.item(a.id).trash&&!reloaded.item(b.id).trash&&reloaded.item(b.id).albums.containsAll(add),"undo failed after reopen");
  check(reloaded.audit(true,()->true,(i,n)->{}).problems()==0,"edits touched source");
 }
 static class Quota extends OutgoingCheck.Album {
  long free=-1;
  @Override public long freeBytes(){return free;}
 }
 static void capacity(File home)throws Exception{
  Vault v=new Vault(home);
  Vault.Item a=add(v,21,"甲.jpg"),b=add(v,22,"乙.mp4"),c=add(v,23,"丙.png");
  Outgoing plan=Outgoing.select(v,v.revision(),new int[]{a.id,b.id,c.id},false);
  Quota disk=new Quota();disk.free=a.size+c.size-1;disk.exists.add(b.hash);
  Outgoing.Result r=plan.putBack(disk,new Vault.ArchiveJob());
  check(r.shortSpace&&r.required==a.size+c.size&&r.existing==1&&disk.started==0&&r.remaining.equals(Arrays.asList(a.id,c.id)),"preflight before writes");
  disk.free+=1;r=plan.putBack(disk,new Vault.ArchiveJob());
  check(!r.shortSpace&&r.saved==2&&r.existing==1&&r.remaining.isEmpty(),"capacity must exclude duplicates");
  disk.free=0;r=plan.putBack(disk,new Vault.ArchiveJob());
  check(!r.shortSpace&&r.existing==3&&r.required==0&&disk.started==2,"no space needed for existing files");
  final int[] attempts={0};
  Outgoing.Album full=new Outgoing.Album(){
   public Set<String> existing(List<Vault.Item> rows,Vault.ArchiveJob job){return Collections.emptySet();}
   public Outgoing.Pending start(Vault.Item item,String name)throws IOException{
    attempts[0]++;throw new IOException("storage failure",new IOException("No space left on device"));
   }
  };
  r=plan.putBack(full,new Vault.ArchiveJob());
  check(r.shortSpace&&attempts[0]==1&&r.remaining.equals(Arrays.asList(a.id,b.id,c.id)),"storage repeatedly attempted");
  Quota pending=new Quota();pending.fail=b.id;pending.writeFailure="no space";
  r=plan.putBack(pending,new Vault.ArchiveJob());
  check(r.shortSpace&&r.saved==1&&pending.started==2&&pending.discarded==1&&pending.closed==2&&
   r.remaining.equals(Arrays.asList(b.id,c.id)),"partial output must be discarded once and never published");
  Quota partial=new Quota(){
   @Override public Outgoing.Pending start(Vault.Item item,String name){
    if(item==b)throw new IllegalStateException("ENOSPC");
    return super.start(item,name);
   }
  };
  r=plan.putBack(partial,new Vault.ArchiveJob());
  check(r.shortSpace&&r.saved==1&&r.remaining.equals(Arrays.asList(b.id,c.id))&&partial.saved.size()==1,"lost partial success");
  Quota shrinking=new Quota();shrinking.free=100000;shrinking.afterRead=()->shrinking.free=0;
  r=plan.putBack(shrinking,new Vault.ArchiveJob());
  check(r.shortSpace&&r.saved==1&&shrinking.started==1&&r.remaining.size()==2,"mid-batch space check");
 }
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory(Paths.get(args[0]),"release113-").toFile();
  memberships(new File(root,"albums"));protectedFiles(new File(root,"private"));capacity(new File(root,"capacity"));
  System.out.println("1.13: album transaction, revision-bound undo, private audit, backup repair and out-of-space recovery passed.");
 }
}
