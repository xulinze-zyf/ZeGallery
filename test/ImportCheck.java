package app.shiguang.local;

import java.io.*;
import java.nio.file.*;
import java.util.*;
public final class ImportCheck {
 static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
 static List<String> order(Vault vault,String base){
  List<String> result=new ArrayList<>();
  for(String f:vault.live().folders)if(Vault.parent(f).equals(base))result.add(0,f);
  return result;
 }
 static void verify(Vault vault){
  check(order(vault,"").equals(Arrays.asList("游记","壁纸","其他")),"parent order");
  check(order(vault,"游记").equals(Arrays.asList("游记/夏天","游记/春天","游记/秋天")),"child order");
  check(vault.live().pinned.equals(new HashSet<>(Arrays.asList("游记","游记/夏天"))),"pins");
  check(vault.item(1).albums.contains("游记/夏天/海岛")&&vault.item(1).tags.contains("风景")&&vault.item(1).tags.contains("回忆"),"import metadata");
  check(vault.live().covers.get("游记/夏天/海岛").equals(vault.item(1).hash),"cover move");
 }
 public static void main(String[] args)throws Exception{
  check("图片".equals(Vault.kind("岸边.JPE"))&&"image/jpeg".equals(Transfer.mime("岸边.JPE")),"JPEG extension");
  check("视频".equals(Vault.kind("视频.3GPP"))&&"video/3gpp".equals(Transfer.mime("视频.3gpp")),"3GPP extension");
  check(Vault.importName("海边.2026","jpg").equals("海边.2026.jpg"),"dot in photo title");
  check(Vault.importName("第一集.原片","mp4").equals("第一集.原片.mp4"),"dot in video title");
  check(Vault.importName("原片.MOV","mp4").equals("原片.MOV"),"preserve recognized suffix");
  check(Vault.importName("笔记.txt","pdf").equals("笔记.txt")&&Vault.importName("无后缀","pdf").equals("无后缀.pdf"),"non-media names");
  check(Vault.importName("无后缀",null).equals("无后缀"),"provider has no media type");
  File base=Files.createTempDirectory(Paths.get(args[0]),"import").toFile();
  Vault pickedDb=new Vault(new File(base,"picked"));
  DeviceLibrary.Entry picked=MediaDates.entry(false,"_id _display_name bucket_id bucket_display_name date_added _size".split(" "),17L,"test.jpg","B","相机",1000L,5L);
  check(picked.checkedSize(null,-1)==5&&picked.checkedSize("test.jpg",5)==5,"retain scanned length");
  try{
   pickedDb.receive(new ByteArrayInputStream(new byte[3]),picked.name,"",picked.checkedSize(null,-1));
   throw new AssertionError("accepted truncated photo without second size");
  }catch(IOException expected){}
  try{picked.checkedSize("renamed.jpg",5);throw new AssertionError("accepted changed name");}catch(DeviceLibrary.Changed expected){}
  try{picked.checkedSize("test.jpg",4);throw new AssertionError("accepted changed size");}catch(DeviceLibrary.Changed expected){}
  check(pickedDb.item(1)==null&&pickedDb.tmp.listFiles().length==0,"partial pick or temporary file left behind");
  pickedDb.receive(new ByteArrayInputStream(new byte[5]),picked.name,"",picked.checkedSize(null,-1));
  check(pickedDb.item(1).size==5&&pickedDb.item(1).name.equals("test.jpg"),"complete photo not saved");
  DeviceLibrary.Entry unknown=MediaDates.entry(false,"_id _display_name bucket_id bucket_display_name date_added".split(" "),20L,null,null,null,0L);
  check(unknown.checkedSize("now.jpg",42)==42,"second query supplied missing attributes");
  System.out.println("Missing later size, partial stream, changed name/length, successful retry and missing scan metadata passed");
  Vault db=new Vault(new File(base,"gallery"));
  byte[] one=MoveCheck.data(3,300000),other=MoveCheck.data(4,300000),trash=MoveCheck.data(5,300000);
  db.receive(new ByteArrayInputStream(one),"海.jpg","旅行/夏天/海岛",one.length,"夏日 风景");
  check(db.receive(new ByteArrayInputStream(one),"重命名.jpg","壁纸",one.length,"回忆 夏日").duplicate,"identical content");
  check(!db.receive(new ByteArrayInputStream(other),"海.jpg","其他",other.length,"晨光").duplicate,"same name different content");
  db.receive(new ByteArrayInputStream(trash),"删除.jpg","其他",trash.length);
  db.privacy(new int[]{2},true);db.update("trash","",new int[]{3});
  Set<String> hashes=db.imported().get((long)one.length);
  final Vault current=db;
  Path original=db.original(db.item(1)).toPath();
  byte[] altered=one.clone();altered[19]^=1;Files.write(original,altered);
  boolean hiddenByMistake=false;
  try{hiddenByMistake=DeviceLibrary.identical(new ByteArrayInputStream(one),one.length,hashes,current,()->true);}
  catch(IOException unreadable){}
  check(!hiddenByMistake,"broken local copy caused original to be hidden as already imported");
  check(db.receive(new ByteArrayInputStream(one),"海.jpg","",one.length).duplicate,"repair should retain record");
  check(Arrays.equals(one,Files.readAllBytes(original))&&db.item(1).tags.contains("回忆"),"repair copy with original metadata");
  System.out.println("Same-length damage keeps source visible and reimport repairs same ID, original bytes and tags");
  check(hashes.size()==1&&DeviceLibrary.identical(new ByteArrayInputStream(one),one.length,hashes,current,()->true),"same hash");
  for(byte[] unrelated:new byte[][]{other,trash,MoveCheck.data(7,300000)})
   check(!DeviceLibrary.identical(new ByteArrayInputStream(unrelated),one.length,hashes,current,()->true),"private, trash or same-size mismatch");
  check(!DeviceLibrary.identical(new ByteArrayInputStream(one),one.length,hashes,current,()->false),"cancellation");
  check(!DeviceLibrary.identical(new ByteArrayInputStream(one,0,299999),one.length,hashes,current,()->true),"short-read");
  db.receive(new ByteArrayInputStream(other),"海.jpg","壁纸",one.length,"新增");
  check(db.item(2).hidden&&!db.item(2).tags.contains("新增")&&!db.item(2).albums.contains("壁纸"),"hidden untouched");
  System.out.println("Import SHA-256 identity, private scope, trash, cancellation, truncation, tag and folder merge passed");
  db.update("cover","旅行/夏天/海岛",new int[]{1});
  db.update("make","旅行/春天",new int[0]);db.update("make","旅行/秋天",new int[0]);
  db.arrange("旅行",Arrays.asList("旅行/夏天","旅行/春天","旅行/秋天"),Collections.singleton("旅行/夏天"));
  db.arrange("",Arrays.asList("旅行","壁纸","其他"),Collections.singleton("旅行"));
  try{db.arrange("",Arrays.asList("旅行","旅行","壁纸"),Collections.emptySet());throw new AssertionError("invalid layout saved");}catch(IOException ok){}
  try{db.rename("旅行","壁纸");throw new AssertionError("renamed onto existing folder");}catch(IOException ok){}
  check(db.item(1).albums.contains("旅行/夏天/海岛"),"failed rename moved child");
  String target=db.rename("旅行"," 游记 ");verify(db);
  check("游记".equals(Vault.movedPath("旅行","旅行",target)),"exact draft path");
  check(db.item(1).albums.contains(Vault.movedPath("旅行/夏天/海岛","旅行",target)),"nested draft path");
  check("资料/游记/未创建".equals(Vault.movedPath("旅行/未创建","旅行","资料/游记")),"planned child draft");
  for(String draft:new String[]{"旅行","旅行/计划中"})
   check(Vault.movedPath(draft,"旅行",null).isEmpty(),"deleted folder draft reused");
  check("旅行社".equals(Vault.movedPath("旅行社","旅行",null)),"deleted unrelated draft");
  for(String otherPath:new String[]{"旅行社/海岛","其他/旅行",""})
   check(otherPath.equals(Vault.movedPath(otherPath,"旅行",target)),"unrelated draft changed");
  System.out.println("Draft path follows renamed folder, descendants and planned child only");
  db=new Vault(db.base);verify(db);
  ByteArrayOutputStream bytes=new ByteArrayOutputStream();db.exportZip(bytes);
  Vault restored=new Vault(new File(base,"restore"));
  restored.importZip(new ByteArrayInputStream(bytes.toByteArray()));verify(restored);
  Vault moved=new Vault(new File(base,"new"));
  try(MoveCheck.Pair pair=new MoveCheck.Pair(db,moved)){pair.go();}
  verify(moved);
  moved.update("drop","游记/夏天/海岛",new int[0]);
  moved.update("drop","游记/夏天",new int[0]);
  check(moved.live().pinned.equals(Collections.singleton("游记")),"removed folder pin stale");
  System.out.println("Top and child pinning, reorder, rename, invalid input, restart, backup and device migration passed");
 }
}
