package app.shiguang.local;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public final class RecoveryCheck {
 static final byte[] PHOTO={41,52,63,74};
 static final List<String> errors=new ArrayList<>();
 static void check(boolean ok,String msg){if(!ok)errors.add(msg);}
 static Vault sample(Path root,String id)throws Exception{
  Vault v=new Vault(root.resolve(id).toFile());
  v.receive(new ByteArrayInputStream(PHOTO),"photo.jpg","album/child",4,"keep");
  v.receive(new ByteArrayInputStream(new byte[]{8,9}),"second.mp4","album",2);
  v.annotate(new int[]{1},"set","keep","two\nlines");
  v.privacy(new int[]{1},true);
  v.update("trash","",new int[]{2});
  return v;
 }
 static void testIndex(Path root,String kind)throws Exception{
  Vault db=sample(root,kind);
  String before=db.snapshot(true,true),secret=db.snapshot(true,true,true);
  Path path=db.index.toPath();
  String data=new String(Files.readAllBytes(path),StandardCharsets.UTF_8);
  switch(kind){
   case "missing":Files.delete(path);break;
   case "short":Files.write(path,data.substring(0,data.indexOf("H\t1\n")).getBytes(StandardCharsets.UTF_8));break;
   case "empty":Files.write(path,new byte[0]);break;
   case "header":Files.write(path,"Shiguang/3\t3\n".getBytes(StandardCharsets.UTF_8));break;
   case "altered":Files.write(path,data.replace("keep","lost").getBytes(StandardCharsets.UTF_8));break;
  }
  for(int i=0;i<2;i++){
   try{
    Vault next=new Vault(db.base);
    check(before.equals(next.snapshot(true,true))&&secret.equals(next.snapshot(true,true,true)),kind+" lost metadata after restart "+i);
    check(next.scopedItem(1,false)==null,kind+" exposed a private entry");
    if(i==0&&next.item(1)!=null)next.update("love","",new int[]{1});
    if(i==0)secret=next.snapshot(true,true,true);
   }catch(IOException err){errors.add(kind+" could not recover: "+err.getMessage());break;}
  }
  check(Arrays.equals(PHOTO,Files.readAllBytes(db.original(db.item(1)).toPath())),kind+" original changed");
 }
 static void bothInvalid(Path root,boolean missing)throws Exception{
  Vault v=sample(root,missing?"lostBoth":"brokenBoth");
  for(Path p:new Path[]{v.index.toPath(),v.base.toPath().resolve("index.mirror")}){
   if(missing)Files.deleteIfExists(p);else Files.write(p,"Shiguang/3\t3\nF\t".getBytes(StandardCharsets.UTF_8));
  }
  try{new Vault(v.base);errors.add("accepted an empty gallery despite existing originals");}
  catch(IOException expected){}
  check(v.store.listFiles().length==2,"unreadable indexes removed an original");
 }
 static void repair(Path root)throws Exception{
  Vault v=new Vault(root.resolve("repair").toFile());
  v.receive(new ByteArrayInputStream(PHOTO),"photo.jpg","keep",4);
  Path path=v.original(v.item(1)).toPath();Files.delete(path);
  Files.createDirectory(v.base.toPath().resolve("index.new"));
  try{v.receive(new ByteArrayInputStream(PHOTO),"photo.jpg","new",4);errors.add("write failure was not reported");}catch(IOException expected){}
  check(Files.isRegularFile(path)&&Arrays.equals(Files.readAllBytes(path),PHOTO),"valid repair of missing original was discarded");
  check(v.item(1).albums.equals(Collections.singleton("keep")),"failed metadata edit was committed");
  try{v.receive(new ByteArrayInputStream(new byte[]{6}),"new.jpg","new",1);errors.add("new photo was committed");}catch(IOException expected){}
  check(v.item(2)==null&&v.store.listFiles().length==1,"wrong cleanup after failed new import");
 }
 public static void main(String[] args)throws Exception{
  Path root=Files.createTempDirectory(Paths.get(args[0]),"recovery-");
  for(String kind:new String[]{"missing","short","empty","altered","header"})testIndex(root,kind);
  bothInvalid(root,true);bothInvalid(root,false);
  Vault next=sample(root,"newest");
  next.update("purge","",new int[]{2});
  Files.delete(next.index.toPath());
  next=new Vault(next.base);
  check(next.item(2)==null&&next.item(1).hidden,"older mirror restored a purged item or privacy state");
  Files.write(next.base.toPath().resolve("index.mirror"),new byte[0]);
  next=new Vault(next.base);
  next.update("love","",new int[]{1});
  Files.delete(next.index.toPath());
  check(new Vault(next.base).item(1).liked,"failed to refresh a damaged mirror");
  repair(root);
  if(!errors.isEmpty())throw new AssertionError(errors.toString());
  System.out.println("Index loss, truncation, bit changes, privacy, two restarts, unreadable copies and repair rollback passed");
 }
}
