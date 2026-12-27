package app.shiguang.local;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** A second phone must never acknowledge changed media based only on length or timestamp. */
public class MoveIntegrityCheck {
 private static final int SIZE=196613;
 private static final byte[] DATA=MoveCheck.data(703,SIZE),BAD=MoveCheck.data(817,SIZE);
 private static final ArrayList<String> issues=new ArrayList<>();
 static void damage(File file){
  try{
   Path path=file.toPath();FileTime time=Files.getLastModifiedTime(path);
   Files.write(path,BAD);Files.setLastModifiedTime(path,time);
   if(!Files.getLastModifiedTime(path).equals(time)||file.length()!=SIZE)throw new IOException("bad test fixture");
  }catch(IOException e){throw new UncheckedIOException(e);}
 }
 static void late(Vault from,File root,boolean duplicate)throws Exception{
  String which=duplicate?"existing":"staged",hash=from.item(1).hash;
  Vault dst=new Vault(new File(root,which));
  if(duplicate)MoveCheck.add(dst,DATA,"手机.jpg","本机");
  String original=dst.revision();
  File file=duplicate?dst.original(dst.item(1)):dst.staged(hash);
  AtomicBoolean touched=new AtomicBoolean();
  try(MoveCheck.Pair pair=new MoveCheck.Pair(from,dst,false,false,()->{damage(file);touched.set(true);})){
   pair.a.allow();boolean rejected=false;
   try{pair.receive.get(12,TimeUnit.SECONDS);}
   catch(ExecutionException e){
    if(!(e.getCause() instanceof IOException))throw e;
    rejected=true;
    if(!(e.getCause() instanceof Migration.Failure)||!e.getCause().getMessage().contains("校验"))issues.add(which+": unclear reason");
   }
   if(!touched.get())throw new AssertionError("merge point not reached");
   if(!rejected||pair.received||!original.equals(dst.revision())){
    issues.add(which+": acknowledged same-length damage and published changed catalog");return;
   }
  }
  if(!original.equals(new Vault(dst.base).revision()))throw new AssertionError("published on disk");
  try(MoveCheck.Pair p=new MoveCheck.Pair(from,dst)){p.go();}
  Vault restored=new Vault(dst.base);
  if(restored.live().items.size()!=2||!restored.item(1).albums.contains("旧机")||
    !Arrays.equals(DATA,Files.readAllBytes(restored.original(restored.item(1)).toPath())))throw new AssertionError("retry did not repair");
  System.out.println(which+" change rejected; metadata retained, retry and reopen OK");
 }
 // Model the receiver's free-space report. A broken cache already occupies one full copy.
 static class Volume extends File {
  private static final long serialVersionUID=1L;
  Volume(File root,String name){super(root,name);}
  @Override public long getUsableSpace(){
   long free=16777216L+SIZE+4096;
   File[] files=listFiles();if(files!=null)for(File f:files)if(f.getName().endsWith(".part"))free-=f.length();
   return free;
  }
 }
 static void space(Vault from,File root,int extra)throws Exception{
  Vault dst=new Vault(new Volume(root,"low-"+extra));
  Files.write(dst.staged(from.item(1).hash).toPath(),Arrays.copyOf(BAD,SIZE+extra));
  try(MoveCheck.Pair pair=new MoveCheck.Pair(from,dst)){
   try{pair.go();}catch(ExecutionException failed){
    if(!(failed.getCause() instanceof Migration.Failure))throw failed;
    issues.add("unusable cache +"+extra+" blocks resume: "+failed.getCause().getMessage());return;
   }
  }
  if(dst.pendingMove(false)!=0||!Arrays.equals(DATA,Files.readAllBytes(dst.original(dst.item(1)).toPath())))
   throw new AssertionError("bad cache reuse");
  System.out.println("Reclaimed unusable cache (+"+extra+") before checking free space");
 }
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory(Paths.get(args[0]),"move-validation-").toFile();
  Vault from=new Vault(new File(root,"source"));MoveCheck.add(from,DATA,"photo.jpg","旧机");
  MoveCheck.add(from,new byte[]{10,20,30},"video.mp4","旧机");
  late(from,root,false);late(from,root,true);space(from,root,0);space(from,root,64);
  if(!issues.isEmpty())throw new AssertionError(issues);
  if(from.audit(true,()->true,(n,total)->{}).problems()!=0)throw new AssertionError("sender altered");
 }
}
