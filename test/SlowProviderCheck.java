package app.shiguang.local;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Hold a provider in mid-I/O, then ask for the same views used by the UI. */
public class SlowProviderCheck {
 static final class Gate {
  final CountDownLatch entered=new CountDownLatch(1),resume=new CountDownLatch(1);
  void block()throws IOException{
   entered.countDown();
   try{if(!resume.await(12,TimeUnit.SECONDS))throw new IOException("waited too long");}
   catch(InterruptedException e){throw new InterruptedIOException();}
  }
 }
 static int failed=0;
 static void run(Path dir,byte[] zip,boolean restore)throws Exception{
  Vault db=new Vault(dir.toFile());
  db.receive(new ByteArrayInputStream(new byte[]{1}),"existing.jpg","old",1);
  String initial=db.snapshot(true,true);
  Gate gate=new Gate();ExecutorService jobs=Executors.newFixedThreadPool(2);
  ByteArrayOutputStream dest=new ByteArrayOutputStream();
  try{
   Future<?> worker=jobs.submit(()->{
    if(restore){
     InputStream in=new FilterInputStream(new ByteArrayInputStream(zip)){
      @Override public int read(byte[] b,int off,int len)throws IOException{gate.block();return super.read(b,off,len);}
     };
     db.importZip(in);
    }else{
     OutputStream out=new FilterOutputStream(dest){
      @Override public void write(byte[] b,int off,int len)throws IOException{gate.block();out.write(b,off,len);}
     };
     db.exportZip(out);
    }
    return null;
   });
   if(!gate.entered.await(8,TimeUnit.SECONDS))throw new AssertionError("provider was not called");
   Future<String> reader=jobs.submit(()->{
    if(db.item(1)==null||db.scopedItem(1,false)==null||db.hasPrivate()||db.publicImages().size()!=1)
     throw new AssertionError("partly published index");
    return db.snapshot(true,true);
   });
   try{
    if(!initial.equals(reader.get(900,TimeUnit.MILLISECONDS)))throw new AssertionError("mixed revisions");
   }catch(TimeoutException blocked){failed++;System.err.println("FAILED read blocked during "+(restore?"restore":"export"));}
   finally{gate.resume.countDown();}
   worker.get(8,TimeUnit.SECONDS);
   if(restore){
    if(db.live().items.size()!=2||new Vault(db.base).item(2)==null)throw new AssertionError("commit missing");
   }else if(Vault.verifyBackup(new ByteArrayInputStream(dest.toByteArray()),()->true,(a,b)->{}).total!=1)
    throw new AssertionError("bad export");
  }finally{gate.resume.countDown();jobs.shutdownNow();}
 }
 public static void main(String[] args)throws Exception{
  Path d=Files.createTempDirectory(Paths.get(args[0]),"provider-");
  Vault src=new Vault(d.resolve("src").toFile());
  byte[] data=new byte[270000];new Random(18).nextBytes(data);
  src.receive(new ByteArrayInputStream(data),"incoming.mp4","new",data.length);
  ByteArrayOutputStream zip=new ByteArrayOutputStream();src.exportZip(zip);
  run(d.resolve("export"),zip.toByteArray(),false);
  run(d.resolve("restore"),zip.toByteArray(),true);
  if(failed>0)throw new AssertionError(failed+" stalled readers");
  System.out.println("Current UI snapshot readable during both stalled export and restore; atomic publication passed");
 }
}
