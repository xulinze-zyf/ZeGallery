package app.shiguang.local;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Arrays;

/** Verify that a multi-frame metadata stream also fits in a small heap. */
public class LargeMoveCheck {
 public static void main(String[] args)throws Exception{
  Path root=Files.createTempDirectory(Paths.get(args[0]),"long-move-");
  Path base=Files.createDirectories(root.resolve("source"));
  Path originals=Files.createDirectories(base.resolve("originals"));
  char[] note=new char[13500];Arrays.fill(note,'图');
  String value=new String(note),encoded=Vault.enc(value);
  int count=144;
  try(BufferedWriter out=Files.newBufferedWriter(base.resolve("index.tsv"),StandardCharsets.UTF_8)){
   out.write("Shiguang/3\t"+(count+1)+"\n");
   for(int k=1;k<=count;k++){
    byte[] data=("transfer-"+k).getBytes(StandardCharsets.UTF_8);
    String hash=Vault.hex(Vault.digest().digest(data));
    Files.write(originals.resolve(hash),data);
    out.write("F\t"+k+"\t"+hash+"\tphoto"+k+".jpg\t"+(20000+k)+"\t"+data.length+"\t1\t0\n");
    out.write("N\t"+k+"\t"+encoded+"\n");
   }
  }
  Vault a=new Vault(base.toFile()),b=new Vault(root.resolve("target").toFile());
  System.out.println("Migration index: "+a.index.length()+" bytes, heap: "+Runtime.getRuntime().maxMemory());
  try(MoveCheck.Pair p=new MoveCheck.Pair(a,b)){
   try{p.go();}catch(Exception e){if(p.send.isDone())p.send.get();throw e;}
  }
  b=new Vault(b.base);
  if(b.live().items.size()!=count||!b.item(count).note().equals(value)||!b.item(1).note().equals(value))
   throw new AssertionError("notes missing");
  if(!a.revision().equals(b.revision())||b.audit(true,()->true,(n,total)->{}).problems()!=0)
   throw new AssertionError("migration catalog or media mismatch");
  System.out.println("Large manifest, all records, notes, original hashes and restart passed");
 }
}
