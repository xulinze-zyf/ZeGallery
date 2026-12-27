package app.shiguang.local;
import java.io.*;
import java.nio.file.*;
import java.util.concurrent.*;
public class ScopeCheck{
 static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
 static void race(Path root,String op)throws Exception{
  Vault db=new Vault(root.toFile());
  byte[] photo={1,2,7};
  db.receive(new ByteArrayInputStream(photo),"beach.jpg","summer",3);
  int[] ids={1};
  CountDownLatch chosen=new CountDownLatch(1),next=new CountDownLatch(1);
  FutureTask<Boolean> editor=new FutureTask<>(()->{
   if(db.scopedItem(1,false)==null)throw new AssertionError("not public at start");
   chosen.countDown();next.await();
   try{
    if(op.equals("annotate"))db.annotateScoped(ids,"set","tag","new","",false,false);
    else db.updateScoped(op,"",ids,false);
    return false;
   }catch(IOException expected){return true;}
  });
  new Thread(editor).start();
  check(chosen.await(10,TimeUnit.SECONDS),"editor missing");
  try{db.privacy(ids,true);}finally{next.countDown();}
  boolean blocked=editor.get(10,TimeUnit.SECONDS);
  Vault.Item it=new Vault(root.toFile()).item(1);
  boolean changed=!it.hidden||it.trash||!it.note().isEmpty();
  System.out.println(op+" from stale selection blocked = "+blocked+"; private record changed = "+changed);
  if(changed||!blocked)throw new AssertionError("stale "+op);
 }
 interface Write {void run()throws IOException;}
 static void expectClosed(Write write)throws Exception{
  try{write.run();throw new AssertionError("stale operation accepted");}catch(IOException ok){}
 }
 static void documents(Path root)throws Exception{
  Vault db=new Vault(root.toFile());
  byte[] photo={6,1,3,7};int[] ids={1};
  db.receive(new ByteArrayInputStream(photo),"beach.jpg","summer",photo.length);
  String pub=db.revision();
  db.privacy(ids,true);String hidden=db.revision();
  Vault.CopyTarget closed=()->{throw new AssertionError("document opened before scope and revision checks");};
  expectClosed(()->db.exportBackup(closed,true,false,pub));
  expectClosed(()->db.exportBackup(closed,false,false,hidden));
  expectClosed(()->db.exportBackup(closed,false,true,hidden));
  expectClosed(()->db.exportOriginal(1,false,pub,closed));
  expectClosed(()->db.exportOriginal(1,false,hidden,closed));
  ByteArrayOutputStream copy=new ByteArrayOutputStream();
  db.exportOriginal(1,true,hidden,()->copy);
  check(java.util.Arrays.equals(photo,copy.toByteArray()),"authorised export");
  db.annotateScoped(ids,"set","tag","saved","",false,true);
  db.updateScoped("trash","",ids,true);
  expectClosed(()->db.updateScoped("restore","",ids,false));
  expectClosed(()->db.updateScoped("purge","",ids,false));
  check(db.item(1).trash&&db.item(1).hidden,"lost private recycle bin state");
  db.updateScoped("restore","",ids,true);
  check(db.item(1).note().equals("saved")&&!db.item(1).trash,"legitimate restore");
  System.out.println("Stale export, private scope, trash and valid original export passed");
 }
 public static void main(String[] a)throws Exception{
  documents(Files.createTempDirectory(Paths.get(a[0]),"documents-"));
  int failed=0;
  for(String op:new String[]{"trash","annotate"}){
   try{race(Files.createTempDirectory(Paths.get(a[0]),"scope-"),op);}
   catch(AssertionError e){failed++;System.out.println(e);}
  }
  if(failed>0)throw new AssertionError("private edits = "+failed);
 }
}
