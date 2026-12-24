package app.shiguang.local;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public final class OrderCheck {
 static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
 static void reject(Vault v,String op,String name,int... ids)throws IOException{
  try{v.update(op,name,ids);throw new AssertionError("should reject "+op);}catch(IOException expected){}
 }
 static void verify(Vault v,String folder,byte[][] samples){
  Vault.Index x=v.live();
  List<String> expected=new ArrayList<>();
  for(int i:new int[]{2,0,1})expected.add(Vault.hex(Vault.digest().digest(samples[i])));
  check(new ArrayList<>(x.orders.get(folder)).equals(expected),"order across restored IDs");
  Collections.reverse(expected);
  check(new ArrayList<>(x.orders.get("壁纸")).equals(expected),"independent album");
  check(x.pinned.contains(folder),"pin");
  check(!v.snapshot(true,false).contains("\"orders\""),"no PC leak");
 }
 public static void main(String[] args)throws Exception{
  File base=Files.createTempDirectory(Paths.get(args[0]),"layout").toFile();
  byte[][] samples={MoveCheck.data(7,9000),MoveCheck.data(8,7000),MoveCheck.data(9,8000)};
  Vault v=new Vault(new File(base,"library"));
  for(byte[] data:samples)v.receive(new ByteArrayInputStream(data),"图.jpg","旅行/海边",data.length);
  for(int i=1;i<=3;i++)v.update("fileOne","壁纸",new int[]{i});
  reject(v,"fileOne","壁纸",1);
  v.update("undoFile","壁纸",new int[]{1});
  check(v.item(1).albums.equals(Collections.singleton("旅行/海边")),"undo affects one folder only");
  reject(v,"undoFile","壁纸",1);
  v.update("fileOne","壁纸",new int[]{1});
  v.update("order","旅行/海边",new int[]{3,1,2});
  v.update("order","壁纸",new int[]{2,1,3});
  v.arrange("旅行",Collections.singletonList("旅行/海边"),Collections.singleton("旅行/海边"));
  verify(v,"旅行/海边",samples);
  v.annotate(new int[]{2},"set","风景","海边的天空","旅行/海边",true);
  v.update("love","",new int[]{2});
  String prior=v.snapshot(true,true);
  v.update("trash","",new int[]{2});
  v=new Vault(v.base);
  check(v.item(2).trash&&!v.live().items.containsKey(2),"hidden after deletion and restart");
  check(Arrays.equals(Files.readAllBytes(v.original(v.item(2)).toPath()),samples[1]),"original preserved in recycle bin");
  v.update("order","壁纸",new int[]{1,3});
  v.update("restore","",new int[]{2});
  v=new Vault(v.base);
  check(v.snapshot(true,true).equals(prior),"metadata, cover, likes and order after restore");
  System.out.println("Trash and restore after restart retained bytes, tags, notes, folders, ordering, likes and cover");
  v.privacy(new int[]{1},true);
  v.update("order","壁纸",new int[]{3,2});
  v.privacy(new int[]{1},false);
  check(v.snapshot(true,true).contains("[\"壁纸\",[3,1,2]]"),"hidden slot retained while other items move");
  v.update("order","壁纸",new int[]{2,1,3});
  reject(v,"order","壁纸",1,1,2);
  reject(v,"order","壁纸",2,1);
  reject(v,"order","旅行",2,1,3);
  v.privacy(new int[]{1},true);v.update("trash","",new int[]{2});
  check(v.snapshot(true,true).contains("[\"壁纸\",[3]]"),"private & deleted IDs excluded");
  reject(v,"order","壁纸",2,1,3);
  reject(v,"fileOne","新建",1);reject(v,"fileOne","新建",2);
  check(!v.snapshot(true,true,true).contains("\"orders\""),"private scope");
  v.update("order","壁纸",new int[]{3});
  check(v.live().orders.get("壁纸").size()==2,"live excludes trash");
  v.privacy(new int[]{1},false);v.update("restore","",new int[]{2});v.rename("旅行","旅程");
  v=new Vault(v.base);verify(v,"旅程/海边",samples);
  ByteArrayOutputStream bytes=new ByteArrayOutputStream();v.exportZip(bytes);
  Vault z=new Vault(new File(base,"restored"));
  z.receive(new ByteArrayInputStream(samples[1]),"现有.jpg","",samples[1].length);
  z.importZip(new ByteArrayInputStream(bytes.toByteArray()));verify(z,"旅程/海边",samples);
  Vault moved=new Vault(new File(base,"phone"));
  moved.receive(new ByteArrayInputStream(samples[2]),"现有.jpg","",samples[2].length);
  try(MoveCheck.Pair pair=new MoveCheck.Pair(v,moved)){pair.go();}
  verify(moved,"旅程/海边",samples);
  moved.update("order","壁纸",new int[0]);check(!moved.live().orders.containsKey("壁纸"),"reset");
  moved.update("remove","旅程/海边",new int[]{1});check(moved.live().orders.get("旅程/海边").size()==2,"unfile");
  moved.update("drop","旅程/海边",new int[0]);check(moved.live().orders.isEmpty(),"drop");
  System.out.println("Quick file, undo, rejection, order, privacy, reset, restart, rename, ZIP and migration across changed IDs passed");
  // Only work on synthetic files in this fresh test directory.
  Vault bin=new Vault(new File(base,"bin"));
  for(byte[] data:samples)bin.receive(new ByteArrayInputStream(data),"照片.jpg","待整理",data.length);
  bin.update("order","待整理",new int[]{2,3,1});
  bin.annotate(new int[]{2},"set","蓝色","测试","待整理",true);
  bin.privacy(new int[]{1,2},true);
  bin.update("trash","",new int[]{1,2});
  Path ok=bin.original(bin.item(1)).toPath(),blocked=bin.original(bin.item(2)).toPath();
  Path kept=Files.move(blocked,base.toPath().resolve("temporarily-unavailable"));
  Files.createDirectories(blocked.resolve("nonempty"));
  reject(bin,"purge","",1,2);
  bin=new Vault(bin.base);
  check(bin.item(2)!=null&&bin.item(2).hidden&&bin.item(2).trash,"failed purge lost private recycle bin entry");
  check(bin.item(1)==null&&!Files.exists(ok),"successful purge retained bytes or dangling index");
  check(bin.item(3)!=null&&!bin.item(3).trash,"purge affected unrelated photo");
  Files.move(blocked,base.toPath().resolve("stand-in"));
  Files.move(kept,blocked);
  bin.update("restore","",new int[]{2});bin.privacy(new int[]{2},false);
  check(bin.item(2).tags.contains("蓝色")&&bin.item(2).hash.equals(bin.live().covers.get("待整理")),"failed purge lost metadata");
  reject(bin,"purge","",2);
  bin.update("trash","",new int[]{2});
  bin.update("purge","",new int[]{2});bin=new Vault(bin.base);
  check(!Files.exists(blocked)&&bin.item(2)==null&&bin.live().items.size()==1,"purge retry");
  System.out.println("Partial purge reported failure, retained retryable entry and preserved unrelated photo");
 }
}
