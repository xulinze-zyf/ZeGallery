package app.shiguang.local;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
public class Upgrade12 {
 public static void main(String[] args)throws Exception{
  File base=new File(args[0]);
  Vault updated=new Vault(new File(base,"index12")),restore=new Vault(new File(base,"restore12"));
  try(InputStream zip=new FileInputStream(new File(base,"backup12.zip"))){restore.importZip(zip);}
  String expected=new String(Files.readAllBytes(new File(base,"before.json").toPath()),StandardCharsets.UTF_8);
  for(Vault db:new Vault[]{updated,restore}){
   if(!db.snapshot(true,true).equals(expected)||db.hasPrivate())throw new AssertionError("changed v1.2 collection");
   db.privacy(new int[]{1},true);db=new Vault(db.base);
   if(!db.hasPrivate()||db.item(1).tags.size()!=2||!db.item(2).trash)throw new AssertionError("failed v1.3 rewrite");
   db.privacy(new int[]{1},false);
   if(!db.snapshot(true,true).equals(expected))throw new AssertionError("changed metadata");
  }
  System.out.println("v1.2 direct upgrade and ZIP restore preserved tags, notes, covers, likes, trash, IDs and folders. v1.3 privacy round-trip matched.");
 }
}
