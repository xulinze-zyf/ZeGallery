package app.shiguang.local;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Reordering is one revision-bound edit of a single group of siblings. */
public final class FolderGridCheck {
 static void check(boolean value,String why){if(!value)throw new AssertionError(why);}
 static void verify(Vault db,List<String> top,List<String> children,byte[] pic)throws Exception{
  check(ImportCheck.order(db,"").equals(top),"top order");
  check(ImportCheck.order(db,"旅行").equals(children),"child order");
  check(ImportCheck.order(db,"旅行/海边").equals(Collections.singletonList("旅行/海边/傍晚")),"subtree");
  check(db.live().pinned.equals(new HashSet<>(Arrays.asList(top.get(0),children.get(0)))),"pins");
  check(db.live().covers.get("旅行").equals(db.item(1).hash),"custom cover");
  check(db.item(1).albums.containsAll(Arrays.asList("旅行","旅行/海边/傍晚","壁纸")),"membership");
  check(Arrays.equals(pic,Files.readAllBytes(db.original(db.item(1)).toPath())),"original changed");
 }
 public static void main(String[] args)throws Exception{
  Path root=Files.createTempDirectory(Paths.get(args[0]),"folder-grid-");
  Vault db=new Vault(root.resolve("gallery").toFile());
  byte[] pic=Files.readAllBytes(Paths.get(args[0],"boat.jpg"));
  db.receive(new ByteArrayInputStream(pic),"海边.jpg","旅行",pic.length);
  List<String> top=new ArrayList<>(Arrays.asList("随手拍","旅行","读书笔记","猫咪","壁纸","摄影练习","海边日记","日常穿搭","周末散步","视频片段","校园生活","灵感收集","演出现场","天空","收藏的画","美食","声音收藏","日落时分","纪念","游戏截图","山水","头像","素材","彩色卡片"));
  for(int i=1;i<=12;i++)top.add("文档 "+i);
  List<String> children=new ArrayList<>();
  for(String label:Arrays.asList("海边","森林","公园","海岛","日落","旧城","灯塔","小巷","山顶","湖泊","夜景","草原","花园"))
   children.add("旅行/"+label);
  for(String f:top)if(!f.equals("旅行"))db.update("make",f,new int[0]);
  for(String f:children)db.update("make",f,new int[0]);
  db.update("fileOne","旅行/海边/傍晚",new int[]{1});
  db.update("cover","旅行",new int[]{1});
  db.update("add","壁纸",new int[]{1});
  String original=db.revision();
  db.arrange("旅行",children,Collections.singleton(children.get(0)),original);
  String next=db.revision();
  try{
   db.arrange("",top,Collections.singleton(top.get(0)),original);
   throw new AssertionError("accepted stale order");
  }catch(IOException expected){check(expected.getMessage().contains("变化"),"unexpected rejection");}
  check(next.equals(db.revision()),"rejected edit changed library");
  db.arrange("",top,Collections.singleton(top.get(0)),next);
  db=new Vault(db.base);verify(db,top,children,pic);
  ByteArrayOutputStream zip=new ByteArrayOutputStream();
  db.exportZip(zip);
  Files.write(Paths.get(args[0],"FolderGrid.zip"),zip.toByteArray());
  Vault restore=new Vault(root.resolve("restored").toFile());
  restore.importZip(new ByteArrayInputStream(zip.toByteArray()));
  verify(new Vault(restore.base),top,children,pic);
  // Move both groups after the first export. The later order must travel with the phone.
  top.add(1,top.remove(27));children.add(children.remove(1));
  db.arrange("",top,Collections.singleton(top.get(0)),db.revision());
  db.arrange("旅行",children,Collections.singleton(children.get(0)),db.revision());
  verify(new Vault(db.base),top,children,pic);
  Vault moved=new Vault(root.resolve("moved").toFile());
  try(MoveCheck.Pair pair=new MoveCheck.Pair(db,moved)){pair.go();}
  verify(new Vault(moved.base),top,children,pic);
  System.out.println("Folder order, stale edit, subtrees, pins, covers, ZIP, restart and migration passed");
 }
}
