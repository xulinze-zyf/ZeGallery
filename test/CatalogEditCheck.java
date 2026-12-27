package app.shiguang.local;

import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** Keep old snapshots alive deliberately, like another reader during a save. */
public final class CatalogEditCheck {
 private interface Job { void run() throws Exception; }
 private static int edits;
 private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 private static void frozen(Vault db,Job operation)throws Exception{
  Vault.Index old=db.live();
  Vault.Snapshot pub=db.pages(false),privateView=db.pages(true);
  String before=db.snapshot(true,true,false),secret=db.snapshot(true,true,true);
  byte[] prior=Vault.serialize(old);
  operation.run();
  check(Arrays.equals(prior,Vault.serialize(old)),"previously published items changed "+edits);
  check(pub.nextPage().equals(before)&&privateView.nextPage().equals(secret),"inconsistent reader "+edits);
  Vault cold=new Vault(db.base);
  check(db.revision().equals(cold.revision()),"revision on disk");
  for(boolean hidden:new boolean[]{false,true})
   check(db.snapshot(true,true,hidden).equals(cold.snapshot(true,true,hidden)),"reopen "+edits);
  edits++;
 }
 private static void small(Path base)throws Exception{
  Vault v=new Vault(base.resolve("local").toFile());
  byte[] a={1,2,3},b={4,5,6};
  v.receive(new ByteArrayInputStream(a),"A","First/Sub",a.length,"old");
  v.receive(new ByteArrayInputStream(b),"B.png","First/Sub",b.length);
  int[] one={1},two={2},both={2,1};
  frozen(v,()->v.updateScoped("love","",one,false));
  frozen(v,()->v.updateScoped("unlove","",one,false));
  frozen(v,()->v.updateScoped("order","First/Sub",both,false));
  frozen(v,()->v.updateScoped("cover","First/Sub",two,false));
  frozen(v,()->v.updateScoped("fileOne","Fast",two,false));
  frozen(v,()->v.updateScoped("undoFile","Fast",two,false));
  frozen(v,()->v.updateScoped("add","Trip",both,false));
  frozen(v,()->v.updateScoped("remove","Trip",one,false));
  frozen(v,()->v.rename("First","Renamed"));
  frozen(v,()->v.updateScoped("drop","Trip",new int[0],false));
  frozen(v,()->v.privacy(one,true));
  frozen(v,()->v.annotateScoped(one,"set","new","保密备注","",false,true));
  frozen(v,()->v.updateScoped("trash","",one,true));
  frozen(v,()->v.updateScoped("restore","",one,true));
  frozen(v,()->v.privacy(one,false));
  frozen(v,()->v.receive(new ByteArrayInputStream(a),"A.jpg","FromPhone",a.length,"phone"));
  check(v.item(1).name.equals("A.jpg")&&v.item(1).tags.contains("phone"),"media repair");
  frozen(v,()->v.receive(new ByteArrayInputStream(a),"A.jpg","Another",a.length,"another"));
  Vault from=new Vault(base.resolve("from").toFile());
  from.receive(new ByteArrayInputStream(a),"A.jpg","Remote",a.length,"import");
  from.update("love","",one);
  from.privacy(one,true);
  ByteArrayOutputStream zip=new ByteArrayOutputStream();
  from.exportZip(zip);
  frozen(v,()->v.importZip(new ByteArrayInputStream(zip.toByteArray())));
  check(v.item(1).hidden&&v.item(1).liked&&v.item(1).tags.contains("import"),"zip metadata");
  from.annotateScoped(one,"set","more","来自旧手机","",false,true);
  frozen(v,()->v.mergeVerified(from.live(),Collections.emptySet(),()->{}));
  check(v.item(1).tags.contains("more")&&v.item(1).note().contains("来自旧手机"),"move merge");
  String old=v.snapshot(true,true,true);
  try{
   v.annotateScoped(one,"set","should_not_commit",String.join("",Collections.nCopies(16001,"x")),"",false,true);
   throw new AssertionError("long note accepted");
  }catch(IOException expected){}
  check(v.snapshot(true,true,true).equals(old),"validation failure changed published tags");
  Path block=Files.createDirectory(base.resolve("local/index.new"));
  Files.createFile(block.resolve("occupied"));
  for(Job op:new Job[]{()->v.updateScoped("trash","",one,true),()->v.privacy(one,false),
    ()->v.rename("Renamed","Never"),()->v.updateScoped("drop","Renamed/Sub",new int[0],false),
    ()->v.annotateScoped(one,"set","bad","bad","",false,true)}){
   try{op.run();throw new AssertionError("write should have failed");}catch(IOException expected){}
   check(v.snapshot(true,true,true).equals(old),"write failure changed published items");
  }
  System.out.println(edits+" concurrent snapshots stable across edits, import, ZIP, migration, privacy and restart. Invalid edit and 5 save failures preserved state.");
 }
 private static void dense(Path dir,int count)throws Exception{
  try(BufferedWriter b=Files.newBufferedWriter(dir.resolve("index.tsv"),StandardCharsets.UTF_8)){
   b.write("Shiguang/3\t"+(count+1)+"\nA\tTrips\n");
   for(int i=1;i<=count;i++){
    String hash=Vault.hex(Vault.digest().digest(("media-"+i).getBytes(StandardCharsets.UTF_8)));
    b.write("F\t"+i+"\t"+hash+"\tPhoto_"+i+".jpg\t1700000000000\t123456\t0\t0"+(i%2==0?"\tTrips":"")+"\n");
    if(i%10==0)b.write("T\t"+i+"\tMuseum\n");
   }
  }
  Vault v=new Vault(dir.toFile());
  Vault.Snapshot reader=v.pages(false);
  Vault.Item untouched=v.item(count);
  v.updateScoped("love","",new int[]{3},false);
  v.updateScoped("add","New album",new int[]{1,4,6},false);
  check(untouched==v.item(count),"unrelated item copied");
  int pages=0;
  while(reader.more()){
   String json=reader.nextPage();pages++;
   check(!json.contains("New album")&&!json.contains("\"liked\":true"),"old snapshot changed");
  }
  reader=null;v=null;
  Vault cold=new Vault(dir.toFile());
  check(cold.item(3).liked&&cold.item(4).albums.contains("New album")&&cold.item(count)!=null,"large gallery edit");
  // Same-size catalog, interrupted before the first media entry. A failed
  // merge must leave enough room to write and reopen the original catalog.
  Path partial=dir.resolve("incomplete.zip");
  try(ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(partial)))){
   zip.putNextEntry(new ZipEntry("index.tsv"));Vault.writeIndex(cold.live(),zip);zip.closeEntry();
  }
  String before=cold.revision();
  try(InputStream in=Files.newInputStream(partial)){
   cold.importZip(in);throw new AssertionError("incomplete ZIP accepted");
  }catch(IOException expected){
   if(!"备份不完整".equals(expected.getMessage()))throw expected;
  }
  check(before.equals(cold.revision())&&cold.item(3).liked&&cold.item(count)!=null,"incomplete restore changed state");
  cold.updateScoped("unlove","",new int[]{3},false);cold=null;
  Vault reopened=new Vault(dir.toFile());
  check(!reopened.item(3).liked&&reopened.item(4).albums.contains("New album")&&reopened.item(count)!=null,"post-failure edit");
  System.out.println("Rejected second "+count+"-entry ZIP with missing originals, preserved local state and reopened after another edit");
  System.out.println(count+" metadata records; "+pages+" pages across two edits, consistent original snapshot and persisted edits");
 }
 public static void main(String[] args)throws Exception{
  Path dir=Files.createTempDirectory(Paths.get(args[0]),"catalog-edit-");
  if(args.length>1)dense(dir,Integer.parseInt(args[1]));else small(dir);
 }
}
