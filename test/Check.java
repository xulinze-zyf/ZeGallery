package app.shiguang.local;
import java.io.*;
import java.nio.file.*;
import java.net.*;
import java.util.*;
public class Check {
 public static void main(String[] args)throws Exception{
  System.setOut(new PrintStream(System.out,true,"UTF-8")); File root=Files.createTempDirectory(Paths.get(args[0]),"sgtest").toFile();
  Vault library=new Vault(new File(root,"first"));
  byte[] test=new byte[200000];new Random(6).nextBytes(test);
  library.receive(new ByteArrayInputStream(test),"旅行.jpg","春日/照片",test.length);
  if(!library.receive(new ByteArrayInputStream(test),"重复.png","喜欢",test.length).duplicate)throw new Error("dedup");
  library.update("love","",new int[]{1});
  library.receive(new ByteArrayInputStream("abcd".getBytes()),"a.doc","",4);
  library.update("trash","",new int[]{2});
  ByteArrayOutputStream b=new ByteArrayOutputStream();library.exportZip(b);
  Vault copy=new Vault(new File(root,"restored"));
  if(copy.importZip(new ByteArrayInputStream(b.toByteArray()))!=2||copy.importZip(new ByteArrayInputStream(b.toByteArray()))!=0)throw new Error("restore");
  if(!new Vault(copy.base).snapshot(true,true).equals(library.snapshot(true,true)))throw new Error("mismatch");
  byte[] broken=b.toByteArray();broken[broken.length/2]^=1;
  Vault empty=new Vault(new File(root,"damaged"));try{empty.importZip(new ByteArrayInputStream(broken));throw new Error("corruption");}catch(IOException ok){}
  if(empty.item(1)!=null)throw new Error("partial restore");
  System.out.println("BACKUP_OK");
  Vault db=new Vault(new File(root,"test"));
  byte[] html=Files.readAllBytes(Paths.get(args[1]));
  Transfer t=new Transfer(InetAddress.getByName("127.0.0.1"),db,html,"",false,()->{});
  System.out.println(t.status());
  BufferedReader in=new BufferedReader(new InputStreamReader(System.in));String cmd;
  while((cmd=in.readLine())!=null){
   if(cmd.equals("share")){t.close();t=new Transfer(InetAddress.getByName("127.0.0.1"),db,html,"",true,()->{});System.out.println(t.status());}
   else if(cmd.equals("data"))System.out.println(new Vault(db.base).snapshot(true,true));
   else if(cmd.equals("damage")){
    Path file=db.original(db.item(1)).toPath();
    byte[] data=Files.readAllBytes(file);data[data.length/2]^=1;Files.write(file,data);
    System.out.println("CHANGED");
   }
   else if(cmd.equals("hide")){db.privacy(new int[]{1},true);System.out.println("PRIVATE");}
   else if(cmd.equals("pending"))System.out.println(db.tmp.listFiles().length);
   else if(cmd.equals("stop")){t.close();System.out.println("CLOSED");}
   else break;
  }
  t.close();
 }
}

