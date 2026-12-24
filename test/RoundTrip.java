package app.shiguang.local;
import java.nio.file.*;
import java.io.*;
import java.util.*;
public class RoundTrip {
 static String show(Vault v){return v.snapshot(true,true)+"\n"+v.snapshot(true,true,true);}
 public static void main(String[] args)throws Exception {
  Path root=Files.createTempDirectory(Paths.get(args[0]),"mix-");
  Vault v=new Vault(root.resolve("A").toFile());
  Random rnd=new Random(208);
  for(int n=1;n<=256;n++){
   byte[] bytes=new byte[4096+n];rnd.nextBytes(bytes);
   String name="样例"+n+".bin",path="行程/"+(n%8)+"/归档";
   Vault.Result r=v.receive(new ByteArrayInputStream(bytes),name,path,bytes.length,"相册"+n%9);
   if(r.duplicate||r.item.id!=n)throw new AssertionError("new");
   int[] id={n};
   if(n%4==0)v.annotate(id,"set","海边 猫咪","备注\n多行 "+n);
   if(n%5==0)v.privacy(id,true);
   if(n%7==0)v.update("trash","",id);
   if(n%9==0)v.update("love","",id);
   if(n%16==0){
    String saved=show(v);Path primary=v.index.toPath();
    Files.write(primary,Arrays.copyOf(Files.readAllBytes(primary),65));
    v=new Vault(v.base);
    if(!saved.equals(show(v)))throw new AssertionError("round trip "+n);
   }
  }
  ByteArrayOutputStream backup=new ByteArrayOutputStream();v.exportZip(backup,true);
  Vault copy=new Vault(root.resolve("B").toFile());
  if(copy.importZip(new ByteArrayInputStream(backup.toByteArray()))!=256)throw new AssertionError("restore");
  if(copy.importZip(new ByteArrayInputStream(backup.toByteArray()))!=0)throw new AssertionError("duplicate");
  copy=new Vault(copy.base);
  if(!show(v).equals(show(copy)))throw new AssertionError("metadata");
  for(int id=1;id<=256;id++)
   if(!Arrays.equals(Files.readAllBytes(v.original(v.item(id)).toPath()),Files.readAllBytes(copy.original(copy.item(id)).toPath())))throw new AssertionError("original "+id);
  System.out.println("256 generated files, 16 interrupted-index recovery cycles and 2 ZIP merges: byte-exact, privacy, trash and metadata matched");
 }
}
