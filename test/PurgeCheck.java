package app.shiguang.local;

import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Fault injection uses a child JVM and an isolated synthetic catalog. */
public final class PurgeCheck {
 static final int COUNT=240;
 static final int INTERRUPTED=71;
 static int failed;
 static void check(boolean pass,String label){
  if(pass)return;
  failed++;System.err.println("FAILED "+label);
 }
 static Vault seed(Path base,int n)throws Exception{
  Vault.Index index=new Vault.Index();
  Path store=Files.createDirectories(base.resolve("originals"));
  for(int id=1;id<=n+1;id++){
   byte[] b=("test-image-"+id).getBytes(StandardCharsets.UTF_8);
   String h=Vault.hex(Vault.digest().digest(b));
   Vault.Item it=new Vault.Item(id,h,"img-"+id+".jpg",10000+id,b.length);
   it.hidden=id%2==0;it.trash=id<=n;index.add(it);
   Files.write(store.resolve(h),b);
  }
  Files.write(base.resolve("index.tsv"),Vault.serialize(index));
  return new Vault(base.toFile());
 }
 static void interrupt(Vault db)throws Exception{
  String previous=db.revision();
  int[] ids=new int[COUNT];for(int i=0;i<COUNT;i++)ids[i]=i+1;
  Thread monitor=new Thread(()->{
   while(previous.equals(db.revision()))Thread.yield();
   Runtime.getRuntime().halt(INTERRUPTED);
  });
  monitor.setDaemon(true);monitor.start();
  db.update("purge","",ids);monitor.join(5000);
  throw new AssertionError("fault injector did not run");
 }
 static void interruptedPurge(Path root)throws Exception{
  Vault db=seed(root,COUNT);
  File kept=db.original(db.item(COUNT+1));
  String orphanHash=Vault.hex(Vault.digest().digest(new byte[]{42}));
  Path unrelated=Files.write(db.store.toPath().resolve(orphanHash),new byte[]{42});
  Process p=new ProcessBuilder(Paths.get(System.getProperty("java.home"),"bin","java").toString(),
      "-cp",System.getProperty("java.class.path"),PurgeCheck.class.getName(),root.toString(),"child").inheritIO().start();
  if(!p.waitFor(40,TimeUnit.SECONDS)||p.exitValue()!=INTERRUPTED)throw new AssertionError("child did not simulate interruption");
  int before=db.store.listFiles().length-2;
  Vault restarted=new Vault(db.base);restarted=new Vault(db.base);
  int after=db.store.listFiles().length-2;
  System.out.println("Interrupted purge, pending originals before and after restart: "+before+" -> "+after);
  check(after==0,"unindexed, permanently deleted originals still occupy storage");
  check(Files.readAllBytes(unrelated)[0]==42&&kept.isFile()&&restarted.item(COUNT+1)!=null,"unrelated data changed");
  check(restarted.item(1)==null&&restarted.item(COUNT)==null,"deleted rows reappeared");
 }
 static void concurrentScan(Path root)throws Exception{
  Vault db=seed(root,5);
  boolean[] modified={false};
  try{
   db.audit(true,()->true,(checked,total)->{
    if(checked==1&&!modified[0]){
     modified[0]=true;
     try{db.update("purge","",new int[]{3});}catch(IOException e){throw new RuntimeException(e);}
    }
   });
   check(false,"audit published stale status");
  }catch(IOException expected){
   check(expected.getMessage().contains("变化"),"audit must ask for another check");
  }catch(ConcurrentModificationException ex){
   check(false,"purge mutated the scanner's original index");
  }
  check(modified[0]&&db.item(3)==null&&db.item(2)!=null,"purge result while scanning");
 }
 static void failedSave(Path root)throws Exception{
  Vault db=seed(root,3);
  String snapshot=db.snapshot(true,true);File original=db.original(db.item(1));
  Files.createDirectory(root.resolve("index.new"));
  try{db.update("purge","",new int[]{1});check(false,"simulated save should fail");}catch(IOException expected){}
  Files.delete(root.resolve("index.new"));
  Vault reopened=new Vault(root.toFile());
  check(original.isFile()&&snapshot.equals(reopened.snapshot(true,true))&&reopened.item(1).trash,"original lost despite aborted commit");
 }
 static void limits(Path root)throws Exception{
  Vault db=seed(root,3);
  String retained=db.item(1).hash,removed=db.item(2).hash;
  Path previews=Files.createDirectories(root.resolve("preview"));
  for(String name:new String[]{"building.jpg",retained+".jpg",removed+".jpg","custom.jpg"})
   Files.write(previews.resolve(name),new byte[]{18});
  Files.copy(db.original(db.item(2)).toPath(),db.staged(removed).toPath());
  db.update("purge","",new int[]{2});
  PreviewCache.prune(previews.toFile(),db::references);
  check(!db.staged(removed).exists()&&!Files.exists(previews.resolve(removed+".jpg"))&&
      !Files.exists(previews.resolve("building.jpg")),"interrupted transfer and preview residue");
  check(Files.exists(previews.resolve(retained+".jpg"))&&Files.exists(previews.resolve("custom.jpg")),"unrelated cache cleanup");
  // A damaged cleanup record must not be usable as a deletion instruction.
  Path unknown=Files.write(db.store.toPath().resolve(removed),new byte[]{15});
  Files.write(root.resolve("purge-"+retained+".lst"),removed.getBytes(StandardCharsets.US_ASCII));
  new Vault(root.toFile());check(Files.exists(unknown),"corrupt purge record affected an unknown original");
 }
 public static void main(String[] args)throws Exception{
  if(args.length==2&&args[1].equals("child")){
   interrupt(new Vault(new File(args[0])));return;
  }
  Path test=Files.createTempDirectory(Paths.get(args[0]),"purge-");
  limits(test.resolve("scope"));concurrentScan(test.resolve("audit"));failedSave(test.resolve("failure"));interruptedPurge(test.resolve("interrupted"));
  if(failed!=0)throw new AssertionError(failed+" failures");
  System.out.println("Purge, concurrent audit, interruption and restart, save failure and unrelated originals passed");
 }
}
