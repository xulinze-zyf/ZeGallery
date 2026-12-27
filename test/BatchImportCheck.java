package app.shiguang.local;
import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import java.util.*;

public final class BatchImportCheck {
 private static void check(boolean result,String msg){if(!result)throw new AssertionError(msg);}
 private static byte[] data(int n){return new byte[]{12,(byte)n,26};}
 private static Vault.Staged pick(Vault db,int n,String name)throws IOException{
  byte[] bytes=data(n);
  return db.stage(new ByteArrayInputStream(bytes),name,bytes.length);
 }
 private static void fail(Vault db,Vault.Staged a,Vault.Staged b,Vault.CancelCheck cancel)throws Exception{
  String rev=db.revision();
  try(Vault.Staged x=a;Vault.Staged y=b){
   db.commitImports(Arrays.asList(x,y),"failed","red",cancel);
   throw new AssertionError("failed import was committed");
  }catch(IOException expected){}
  check(db.revision().equals(rev)&&!db.live().folders.contains("failed"),"catalog changed after rollback");
  check(db.tmp.list().length==0,"staging leak");
 }
 public static void main(String[] args)throws Exception{
  Path root=Files.createTempDirectory(Paths.get(args[0]),"import-group-");
  Vault db=new Vault(root.toFile());
  try(Vault.Staged a=pick(db,1,"海");Vault.Staged b=pick(db,2,"2.JPG");Vault.Staged c=pick(db,1,"海.jpg")){
   List<Vault.Result> results=db.commitImports(Arrays.asList(a,b,c),"旅行/海","夏天 夕阳",null);
   check(!results.get(0).duplicate&&!results.get(1).duplicate&&results.get(2).duplicate,"batch counting");
  }
  check(db.item(1).type.equals("图片")&&db.item(1).name.equals("海.jpg")&&db.item(2).tags.size()==2,"suffix and labels");
  check(db.item(3)==null&&db.store.list().length==2,"duplicated originals");
  db.privacy(new int[]{2},true);
  db.update("trash","",new int[]{1,2});
  try(Vault.Staged a=pick(db,1,"1.jpg");Vault.Staged b=pick(db,2,"2.jpg")){
   db.commitImports(Arrays.asList(a,b),"分类","新标签",null);
  }
  check(!db.item(1).trash&&db.item(1).tags.contains("新标签")&&db.item(1).albums.contains("分类"),"ordinary reimport");
  check(db.item(2).hidden&&db.item(2).trash&&!db.item(2).tags.contains("新标签")&&!db.item(2).albums.contains("分类"),"private reimport");
  Path index=db.index.toPath(),aFile=db.original(db.item(1)).toPath(),bFile=db.original(db.item(2)).toPath();
  Files.setLastModifiedTime(index,FileTime.fromMillis(1700000000000L));
  FileTime time=Files.getLastModifiedTime(index);
  Path obstacle=Files.createDirectory(root.resolve("index.new"));
  Files.write(bFile,data(9));
  try(Vault.Staged a=pick(db,1,"1.jpg");Vault.Staged b=pick(db,2,"2.jpg")){
   for(Vault.Result r:db.commitImports(Arrays.asList(a,b),"分类","新标签",null))check(r.duplicate,"duplicate missing");
  }
  check(Files.getLastModifiedTime(index).equals(time)&&Arrays.equals(Files.readAllBytes(bFile),data(2)),"no-op write or lost private repair");
  Files.delete(aFile);
  fail(db,pick(db,1,"1.jpg"),pick(db,3,"3.jpg"),null);
  check(db.store.list().length==2&&db.item(3)==null&&Arrays.equals(Files.readAllBytes(aFile),data(1)),"lost existing repair after failed save");
  Files.delete(obstacle);
  Vault.Staged bad=pick(db,4,"4.mp4");
  Files.write(bad.file.toPath(),data(5));
  fail(db,pick(db,3,"3.jpg"),bad,null);
  check(db.store.list().length==2,"corrupt stage installed");
  Vault.Staged last=pick(db,6,"6.jpg");
  fail(db,pick(db,3,"3.jpg"),last,()->{
   if(!last.file.exists())throw new InterruptedIOException("cancel after promotion");
  });
  check(db.store.list().length==2,"cancelled group left new originals");
  try(Vault.Staged a=pick(db,1,"1.jpg");Vault.Staged b=pick(db,3,"three.jpg")){
   db.privacy(new int[]{1},true);
   db.commitImports(Arrays.asList(a,b),"after","other",null);
  }
  Vault checkDB=new Vault(root.toFile());
  check(checkDB.item(1).hidden&&!checkDB.item(1).albums.contains("after")&&!checkDB.item(1).tags.contains("other"),"stale batch privacy");
  check(checkDB.item(3).albums.contains("after")&&checkDB.tmp.list().length==0,"committed group failed restart");
  System.out.println("Import groups: in-batch dedupe, suffix, privacy, trash, no-op, repair, bad stage, cancellation, rollback and reopen passed");
 }
}
