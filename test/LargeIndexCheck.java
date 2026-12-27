package app.shiguang.local;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Arrays;

/** Run with -Xmx32m. Notes are URL encoded in existing Shiguang/3 catalogs. */
public class LargeIndexCheck {
 public static void main(String[] args)throws Exception{
  Path scratch=Files.createTempDirectory(Paths.get(args[0]),"large-index-");
  Path table=scratch.resolve("index.tsv");
  char[] chars=new char[1800];Arrays.fill(chars,'测');
  String note=new String(chars),encoded=Vault.enc(note);
  int count=1000;
  try(BufferedWriter out=Files.newBufferedWriter(table,StandardCharsets.UTF_8)){
   out.write("Shiguang/3\t"+(count+1)+"\n");
   for(int k=1;k<=count;k++){
    String hash=Vault.hex(Vault.digest().digest(("unique-"+k).getBytes(StandardCharsets.UTF_8)));
    out.write("F\t"+k+"\t"+hash+"\tphoto"+k+".jpg\t"+(20000+k)+"\t8\t1\t0\n");
    out.write("N\t"+k+"\t"+encoded+"\n");
   }
  }
  System.out.println("Input manifest bytes: "+Files.size(table)+" heap limit: "+Runtime.getRuntime().maxMemory());
  Vault db=new Vault(scratch.toFile());
  if(!db.item(count).liked||!db.item(1).note().equals(note)||!db.item(count).note().equals(note))throw new AssertionError();
  System.out.println("Opened large encoded notes without truncation");
  if(args.length>1&&args[1].equals("write")){
   db.update("unlove","",new int[]{count});
   db=null;
   Vault again=new Vault(scratch.toFile());
   if(again.item(count).liked||!again.item(count).note().equals(note))throw new AssertionError();
   System.out.println("Saved, mirrored and reopened large notes");
  }
 }
}
