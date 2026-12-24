package app.shiguang.local;
import java.io.*;
import java.util.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
public class Upgrade {
 static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
 static File dir;
 static void fail(IOException e){throw new AssertionError(e);}
 public static void main(String[] args)throws Exception{
  dir=new File(args[0]);
  Vault old=new Vault(new File(dir,"gallery")),backup=new Vault(new File(dir,"fromzip"));
  try(InputStream in=new FileInputStream(new File(dir,"v11.zip"))){check(backup.importZip(in)==3,"v1.1 import");}
  check(old.snapshot(true,true).equals(backup.snapshot(true,true)),"v1.1 import and direct upgrade match");
  check(old.live().folders.containsAll(Arrays.asList("旅行","旅行/夏天","旅行/夏天/海边","旅行相册","素材")),"missing parents");
  check(old.item(1).liked&&old.item(2).trash&&old.item(1).albums.size()==2,"v1.1 favorites");
  check(Arrays.equals(Files.readAllBytes(old.original(old.item(1)).toPath()),"photo".getBytes(StandardCharsets.UTF_8)),"v1.1 original");
  System.out.println("v1.1 on-disk upgrade and ZIP import passed");
  old.annotate(new int[]{1},"set","#猫 旅行，插画 #猫","图源 <script> \t\n😺");
  old.annotate(new int[]{1,3},"add","蓝色 旅行","ignored");
  old.annotate(new int[]{1,3},"remove","旅行","ignored");
  check(old.item(1).tags.size()==3&&old.item(1).tags.contains("蓝色")&&!old.item(1).tags.contains("旅行"),"tags");
  check(old.item(3).tags.size()==1&&!old.item(1).note().equals("ignored"),"batch notes");
  old.annotate(new int[]{1},"set","猫 插画 蓝色",old.item(1).note(),"旅行/夏天/海边",true);
  String before=old.snapshot(true,true);
  try{old.rename("旅行","旅行/夏天/春天");throw new AssertionError("cycle");}catch(IOException ok){}
  try{old.rename("旅行","素材");throw new AssertionError("collision");}catch(IOException ok){}
  try{old.update("drop","旅行",new int[0]);throw new AssertionError("drop parent");}catch(IOException ok){}
  check(before.equals(old.snapshot(true,true)),"failed operation changed data");
  old.rename("旅行","素材/游记");
  old=new Vault(old.base);
  String path="素材/游记/夏天/海边";
  check(old.item(1).albums.contains(path)&&old.item(2).albums.contains(path)&&old.item(3).albums.contains("旅行相册"),"nested rename");
  check(old.live().covers.get(path).equals(old.item(1).hash),"cover renamed");
  check(old.item(1).note().equals("图源 <script> \t\n😺"),"note roundtrip");
  String snapshot=old.snapshot(true,true),pc=old.snapshot(true,false);
  check(!pc.contains("图源")&&!pc.contains("\"note\"")&&!pc.contains("\"tags\"")&&!pc.contains("\"covers\""),"no private details on PC");
  ByteArrayOutputStream buf=new ByteArrayOutputStream();old.exportZip(buf);
  Vault restored=new Vault(new File(dir,"v12"));
  check(restored.importZip(new ByteArrayInputStream(buf.toByteArray()))==3,"restore count");
  check(restored.importZip(new ByteArrayInputStream(buf.toByteArray()))==0,"duplicate restore");
  check(snapshot.equals(restored.snapshot(true,true)),"restored changed");
  Files.write(restored.original(restored.item(1)).toPath(),"wrong".getBytes(StandardCharsets.UTF_8));
  restored.importZip(new ByteArrayInputStream(buf.toByteArray()));
  check(Arrays.equals(Files.readAllBytes(restored.original(restored.item(1)).toPath()),"photo".getBytes(StandardCharsets.UTF_8)),"repair from ZIP");
  restored.update("remove",path,new int[]{1});
  check(!restored.live().covers.containsKey(path),"dangling cover");
  restored.update("drop",path,new int[0]);
  check(restored.original(restored.item(1)).isFile(),"deleted original");
  System.out.println("Nested move, scope, deletion, cover, bulk labels, private note, Unicode and repeat backup passed");
 }
}
