package app.shiguang.local;

import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.Arrays;

public final class OriginalCheck {
 private static final String[] NAMES={"boat.jpg","clip18.mp4"};
 static void verify(Vault library,Path dir,String stage)throws Exception{
  for(int i=0;i<NAMES.length;i++){
   byte[] input=Files.readAllBytes(dir.resolve(NAMES[i]));
   String hash=Vault.hex(MessageDigest.getInstance("SHA-256").digest(input));
   Vault.Item item=library.live().byHash.get(hash);
   if(item==null||item.size!=input.length||!Arrays.equals(input,Files.readAllBytes(library.original(item).toPath())))
    throw new AssertionError(stage+" changed "+NAMES[i]);
   ByteArrayOutputStream saved=new ByteArrayOutputStream();
   library.writeOriginal(item,()->saved);
   if(!Arrays.equals(saved.toByteArray(),input))throw new AssertionError("Save copy changed");
   System.out.println(stage+" "+NAMES[i]+" "+item.size+" bytes SHA-256 "+hash+" identical");
  }
 }
 static void missingSuffix(Path dir,Path root,Vault source,byte[] archive)throws Exception{
  for(String route:new String[]{"reimport","zip","migration"}){
   Vault target=new Vault(root.resolve("suffix-"+route).toFile());
   for(String name:NAMES){
    try(InputStream in=Files.newInputStream(dir.resolve(name))){
     target.receive(in,name.substring(0,name.lastIndexOf('.')),"本机",-1,"保留");
    }
   }
   target.update("love","",new int[]{1});
   target.privacy(new int[]{1},true);
   try(InputStream in=Files.newInputStream(dir.resolve(NAMES[0]))){
    target.receive(in,NAMES[0],"普通",-1);
   }
   if(!target.item(1).hidden||!"boat".equals(target.item(1).name))throw new AssertionError("private duplicate relabeled");
   target.privacy(new int[]{1},false);
   if(route.equals("zip"))target.importZip(new ByteArrayInputStream(archive));
   else if(route.equals("migration")){try(MoveCheck.Pair pair=new MoveCheck.Pair(source,target)){pair.go();}}
   else for(String name:NAMES){
    try(InputStream in=Files.newInputStream(dir.resolve(name))){target.receive(in,name,"相册",-1);}
   }
   target=new Vault(target.base);
   if(target.live().items.size()!=2||!target.item(1).liked)throw new AssertionError("duplicate or like lost");
   for(int i=0;i<NAMES.length;i++){
    Vault.Item it=target.item(i+1);
    if(!it.type.equals(i==0?"图片":"视频")||!it.name.equals(NAMES[i]))throw new AssertionError(route+" lost media type "+it.name);
    if(!it.tags.contains("保留")||!it.albums.contains("本机")||!it.albums.contains("相册")||
       !Arrays.equals(Files.readAllBytes(target.original(it).toPath()),Files.readAllBytes(dir.resolve(NAMES[i]))))
     throw new AssertionError(route+" metadata or original changed");
   }
  }
  System.out.println("Missing suffix recovered on duplicate import, ZIP and migration with IDs, labels, likes, privacy and bytes preserved");
 }
 public static void main(String[] args)throws Exception{
  Path dir=Paths.get(args[0]),root=Files.createTempDirectory(dir,"original-");
  Vault library=new Vault(root.resolve("gallery").toFile());
  for(String name:NAMES){
   Path p=dir.resolve(name);
   try(InputStream in=Files.newInputStream(p)){library.receive(in,name,"相册",Files.size(p),"风景");}
   try(InputStream in=Files.newInputStream(p)){
    if(!library.receive(in,"copy-"+name,"收藏",-1).duplicate)throw new AssertionError("Duplicate missed");
   }
  }
  library=new Vault(library.base);
  verify(library,dir,"Import + restart");
  ByteArrayOutputStream archive=new ByteArrayOutputStream();library.exportZip(archive);
  missingSuffix(dir,root,library,archive.toByteArray());
  Vault blocked=new Vault(root.resolve("blocked").toFile());
  byte[] kept={42,43,44};
  blocked.receive(new ByteArrayInputStream(kept),"keep.bin","saved",kept.length);
  String stable=blocked.snapshot(true,true);
  try{blocked.receive(new ByteArrayInputStream(kept),"huge.jpg","",Long.MAX_VALUE);throw new AssertionError("accepted size beyond available space");}catch(IOException expected){}
  Files.createDirectory(blocked.base.toPath().resolve("index.new"));
  try{blocked.importZip(new ByteArrayInputStream(archive.toByteArray()));throw new AssertionError("published an unwritable index");}catch(IOException expected){}
  if(blocked.tmp.listFiles().length!=0||blocked.store.listFiles().length!=1||!stable.equals(new Vault(blocked.base).snapshot(true,true))||
     !Arrays.equals(kept,Files.readAllBytes(blocked.original(blocked.item(1)).toPath())))
   throw new AssertionError("unwritable index left staged originals, changed data or changed the index");
  System.out.println("Storage preflight and simulated index write failure preserved the library and cleaned staged originals");
  Vault restored=new Vault(root.resolve("restored").toFile());
  restored.importZip(new ByteArrayInputStream(archive.toByteArray()));verify(restored,dir,"ZIP");
  Vault moved=new Vault(root.resolve("moved").toFile());
  try(MoveCheck.Pair pair=new MoveCheck.Pair(library,moved)){pair.go();}
  verify(moved,dir,"Loopback migration");
  Vault.Item item=moved.live().items.values().iterator().next();
  Path file=moved.original(item).toPath();
  byte[] changed=Files.readAllBytes(file);
  changed[changed.length/2]^=1;
  int accepted=0;
  java.util.List<String> problems=new java.util.ArrayList<>();
  Files.write(file,changed);
  byte[] incomplete=archive.toByteArray();
  int end=new String(incomplete,"ISO-8859-1").indexOf("complete");
  if(end<0)throw new AssertionError("missing complete marker in fixture");
  String before=moved.snapshot(true,true);
  try{moved.importZip(new ByteArrayInputStream(incomplete,0,end));throw new AssertionError("accepted partial backup");}
  catch(IOException expected){}
  if(!Arrays.equals(Files.readAllBytes(file),changed)||!before.equals(moved.snapshot(true,true)))problems.add("incomplete ZIP modified local files");
  if(moved.tmp.listFiles().length!=0)problems.add("left staging files after incomplete ZIP");
  for(byte[] invalid:new byte[][]{changed,Arrays.copyOf(changed,changed.length-1)}){
   Files.write(file,invalid);
   ByteArrayOutputStream rejected=new ByteArrayOutputStream();
   try{moved.writeOriginal(item,()->{problems.add("opened destination for damaged original");return rejected;});accepted++;}catch(IOException expected){}
   if(rejected.size()!=0)problems.add("save wrote "+rejected.size()+" corrupt bytes before rejecting");
   try{moved.exportZip(new ByteArrayOutputStream());throw new AssertionError("ZIP accepted corrupt data");}
   catch(IOException expected){}
  }
  moved.update("trash","",new int[]{item.id});
  for(byte[] damaged:new byte[][]{changed,Arrays.copyOf(changed,changed.length-1)}){
   Files.write(file,damaged);
   try{moved.update("restore","",new int[]{item.id});}catch(IOException expected){}
   if(!moved.item(item.id).trash){problems.add("restored damaged original of length "+damaged.length);moved.update("trash","",new int[]{item.id});}
  }
  Vault.Item second=moved.item(2);
  moved.update("trash","",new int[]{second.id});
  try{moved.update("restore","",new int[]{item.id,second.id});throw new AssertionError("did not report partial restore");}catch(IOException partial){}
  moved=new Vault(moved.base);
  if(!moved.item(item.id).trash||moved.item(second.id).trash)problems.add("mixed batch did not isolate damaged item");
  if(!problems.isEmpty())throw new AssertionError(problems.toString());
  System.out.println("Rejected incomplete ZIP without replacing local bytes, opened no damaged export target and retained only broken items in bin");
  if(moved.importZip(new ByteArrayInputStream(archive.toByteArray()))!=0)throw new AssertionError("repair duplicated a record");
  verify(new Vault(moved.base),dir,"Repair from complete backup");
  if(moved.item(item.id).trash)throw new AssertionError("unrestored copy");
  if(accepted!=0)throw new AssertionError("Save copy failed to reject "+accepted+" damaged files");
  System.out.println("Save copy and ZIP rejected same-size corruption and truncated originals");
 }
}
