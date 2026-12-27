package app.shiguang.local;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;

public final class MoveCheck {
 static void require(boolean ok,String label){if(!ok)throw new AssertionError(label);}
 static byte[] data(int seed,int count){byte[] b=new byte[count];new Random(seed).nextBytes(b);return b;}
 static void add(Vault db,byte[] input,String name,String folder)throws Exception{db.receive(new ByteArrayInputStream(input),name,folder,input.length);}
 static void qr()throws Exception{
  String code="SG2:192.168.100.221:43875:ABCDEF0123456789AABBCCDDEEFF0011";
  BitMatrix m=QR.encode(code);int w=m.getWidth();
  byte[] buf=new byte[w*w];for(int y=0;y<w;y++)for(int x=0;x<w;x++)buf[(w-1-x)*w+y]=(byte)(m.get(x,y)?0:255);
  String r=QR.decode(new PlanarYUVLuminanceSource(buf,w,w,0,0,w,w,false));
  require(Migration.Ticket.parse(r).code().equals(code),"QR encode/rotated decode");
  for(String bad:new String[]{"SG2:8.8.8.8:43200:"+code.substring(code.length()-32),code.replace("43875","88888"),code.replace("192.168.100.221","github.com"),"SG2:127.0.0.1:8765:1234","https://example.org"}){
   try{Migration.Ticket.parse(bad);throw new AssertionError("invalid QR accepted");}catch(IOException valid){
    require(!valid.getMessage().contains("拾光 1.2"),"obsolete migration warning");
   }
  }
  System.out.println("QR rotated NV21 decode and non-local QR rejection OK");
 }
 static class Pair implements Closeable {
  final ExecutorService threads=Executors.newFixedThreadPool(2);
  final BlockingQueue<String> ticket=new ArrayBlockingQueue<>(1);
  final Migration a,b;
  final CountDownLatch confirm=new CountDownLatch(2);
  volatile String expected,seen;
  volatile boolean senderDone=false,received=false;
  volatile long firstRequest=0;volatile int resumed=0;
  Future<?> send,receive;
  Pair(Vault from,Vault to)throws Exception{this(from,to,false);}
  Pair(Vault from,Vault to,boolean interrupt)throws Exception{this(from,to,interrupt,false);}
  Pair(Vault from,Vault to,boolean interrupt,boolean pauseAtMerge)throws Exception{this(from,to,interrupt,pauseAtMerge,()->{});}
  Pair(Vault from,Vault to,boolean interrupt,boolean pauseAtMerge,Runnable beforeMerge)throws Exception{
   final Migration[] ref=new Migration[1];
   a=new Migration(from,(stage,msg,p,n,t)->{
    if(stage.equals("qr"))ticket.add(msg);
    if(stage.equals("approve")){expected=msg;confirm.countDown();}
    if(stage.equals("sent"))senderDone=true;
   });
   b=new Migration(to,(stage,msg,p,n,t)->{
    if(stage.equals("waiting")){seen=msg;confirm.countDown();}
    if(stage.equals("received"))received=true;
    if(stage.equals("receiving")&&p>0&&p<99&&firstRequest++==0)resumed=p;
    if(stage.equals("receiving")&&msg.contains("合并收藏夹")){
     beforeMerge.run();
     if(pauseAtMerge)ref[0].close();
    }
    if(interrupt&&stage.equals("receiving")&&p>0&&p<99)ref[0].close();
   });
   ref[0]=b;
   send=threads.submit(()->{try{a.send(InetAddress.getByName("127.0.0.1"));}finally{a.close();}return null;});
   String qr=ticket.poll(8,TimeUnit.SECONDS);require(qr!=null,"ticket");
   Migration.Ticket parsed=Migration.Ticket.parse(qr.replace("127.0.0.1","192.168.1.5"));
   Migration.Ticket local=new Migration.Ticket(InetAddress.getByName("127.0.0.1"),parsed.port,parsed.key);
   receive=threads.submit(()->{try{b.receive(local);}finally{b.close();}return null;});
   require(confirm.await(5,TimeUnit.SECONDS)&&expected.equals(seen),"matching challenge");
   require(!receive.isDone(),"no release until permission");
  }
  void go()throws Exception{a.allow();receive.get(18,TimeUnit.SECONDS);send.get(18,TimeUnit.SECONDS);require(senderDone&&received,"both confirmed");}
  public void close(){a.close();b.close();threads.shutdownNow();}
 }
 public static void main(String[] args)throws Exception{
  qr();
  File base=Files.createTempDirectory(Paths.get(args[0]),"migration").toFile();
  Vault from=new Vault(new File(base,"old")),to=new Vault(new File(base,"new"));
  byte[] huge=data(1,6*1024*1024+191);
  add(from,huge,"海边.mp4","旅行/海边");add(from,data(2,124),"小猫.png","插画");
  add(from,data(9,40),"回收站.jpg","旧文件");add(from,new byte[0],"empty.txt","");
  from.update("love","",new int[]{1,2});from.update("trash","",new int[]{3});from.update("make","空相册",new int[0]);
  add(to,data(2,124),"same.png","已有数据");add(to,data(7,44),"only.jpg","已有数据");
  from.annotate(new int[]{2},"set","旅行 小猫","海风\n第二行");
  from.update("cover","插画",new int[]{2});
  to.annotate(new int[]{1},"set","小猫 家人","家里的猫");
  String before=to.snapshot(true,true),original=from.snapshot(true,true);
  try(Pair p=new Pair(from,to)){p.a.close();try{p.receive.get(4,TimeUnit.SECONDS);throw new AssertionError("no auth");}catch(ExecutionException expected){}}
  require(before.equals(to.snapshot(true,true))&&to.pendingMove(false)==0,"cancel left no changes");
  System.out.println("Pairing and old-device refusal OK");
  try(Pair p=new Pair(from,to,true)){
   p.a.allow();
   try{p.receive.get(8,TimeUnit.SECONDS);throw new AssertionError("did not stop");}catch(ExecutionException expected){}
  }
  require(before.equals(to.snapshot(true,true))&&to.pendingMove(false)>0&&to.pendingMove(false)<huge.length,"network interruption");
  final long resumedAt=to.pendingMove(false);
  System.out.println("Cancelled at "+resumedAt+" bytes, no partial gallery entries.");
  to=new Vault(to.base);
  try(Pair p=new Pair(from,to)){p.go();require(p.resumed>=(int)((resumedAt+256*1024)*100.0/(huge.length+124)),"should resume from retained prefix");}
  require(to.pendingMove(false)==0,"staging not cleared");
  require(to.item(1).albums.size()==2&&to.item(1).liked&&to.item(1).name.equals("same.png"),"duplicate merge");
  require(to.item(1).tags.size()==3&&to.item(1).note().equals("家里的猫\n\n海风\n第二行"),"merged annotation");
  require(to.live().covers.get("插画").equals(to.item(1).hash)&&to.live().folders.contains("旅行"),"cover and parents");
  require(to.item(3).liked&&to.item(2).name.equals("only.jpg")&&to.item(4).size==0&&to.item(5)==null,"local preservation");
  require(Arrays.equals(huge,Files.readAllBytes(to.original(to.item(3)).toPath())),"large bytes mismatch");
  require(to.live().folders.contains("空相册")&&!to.snapshot(true,true).contains("回收站.jpg"),"folders/trash");
  String merged=to.snapshot(true,true);to=new Vault(to.base);
  try(Pair p=new Pair(from,to)){p.go();}
  require(merged.equals(to.snapshot(true,true))&&original.equals(from.snapshot(true,true)),"idempotent");
  System.out.println("Resume after restart, multi-folder merge, skip trash, likes, empty file, repeated migration, SHA-256 OK");
  Vault paused=new Vault(new File(base,"paused-before-merge"));
  add(paused,data(11,48),"原有.jpg","原有");
  String stable=paused.snapshot(true,true);
  try(Pair p=new Pair(from,paused,false,true)){
   p.a.allow();
   try{p.receive.get(10,TimeUnit.SECONDS);}catch(ExecutionException expected){}
   require(!p.received&&stable.equals(paused.snapshot(true,true)),"pause before merge still changed the gallery");
  }
  paused=new Vault(paused.base);
  require(stable.equals(paused.snapshot(true,true))&&paused.pendingMove(false)>=huge.length,"staged originals missing after last-second pause");
  try(Pair p=new Pair(from,paused)){p.go();}
  require(paused.pendingMove(false)==0&&paused.item(1).name.equals("原有.jpg")&&paused.item(2).hash.equals(from.item(1).hash)&&paused.live().items.size()==4,"resume after pause before merge");
  System.out.println("Pause after file verification, unchanged gallery, restart and merge from staged originals passed");
  Vault rollback=new Vault(new File(base,"rollback"));
  Vault.Index incoming=from.live();
  for(Vault.Item item:incoming.items.values())
   Files.copy(from.original(item).toPath(),rollback.staged(item.hash).toPath());
  String empty=rollback.snapshot(true,true);
  try{
   rollback.mergeVerified(incoming,incoming.byHash.keySet(),()->{
    if(new File(rollback.base,"index.new").isFile())throw new InterruptedIOException("paused before index commit");
   });
   throw new AssertionError("committed after cancellation");
  }catch(InterruptedIOException expected){}
  require(empty.equals(new Vault(rollback.base).snapshot(true,true))&&rollback.store.listFiles().length==0,"rolled back originals and index");
  for(Vault.Item item:incoming.items.values())
   require(rollback.staged(item.hash).isFile()&&rollback.staged(item.hash).length()==item.size,"resume data after rollback");
  try(Pair p=new Pair(from,rollback)){p.go();}
  require(rollback.pendingMove(false)==0&&rollback.live().items.size()==3,"resume after rollback");
  System.out.println("Paused immediately before index publication, restored staged originals and resumed successfully");
  from.privacy(new int[]{2},true);
  try(Migration rejected=new Migration(from,(stage,msg,pct,count,size)->{})){
   try{rejected.send(InetAddress.getByName("127.0.0.1"),false);throw new AssertionError("send without consent");}catch(Migration.Failure expected){}
  }
  try(Pair p=new Pair(from,to)){p.go();}
  require(to.item(1).hidden&&!to.snapshot(true,true).contains("same.png"),"private item exposed on merge");
  from.privacy(new int[]{2},false);
  try(Pair p=new Pair(from,to)){p.go();}
  require(new Vault(to.base).item(1).hidden,"privacy downgraded on public duplicate");
  System.out.println("Private migration refusal, consent, fresh and duplicate merge policy passed");
  Vault broken=new Vault(new File(base,"bad"));
  add(broken,data(2,124),"ok.jpg","");add(broken,data(1,124),"x.jpg","");
  Files.write(broken.original(broken.item(2)).toPath(),data(12,124));
  Vault target=new Vault(new File(base,"clean"));String blank=target.snapshot(true,true);
  try(Pair p=new Pair(broken,target)){
   p.a.allow();try{p.receive.get(4,TimeUnit.SECONDS);throw new AssertionError("accepted broken content");}catch(ExecutionException ok){}
  }
  require(blank.equals(target.snapshot(true,true)),"no partial catalog");
  require(target.pendingMove(false)==124&&target.pendingMove(true)==0,"unmerged data cleanup");
  System.out.println("Corrupt source rejected, destination unchanged, cleanup OK");
  to.rename("已有数据","手机收藏");
  require(new Vault(to.base).item(1).albums.contains("手机收藏")&&to.item(2).albums.contains("手机收藏"),"rename");
  try{to.rename("手机收藏","插画");throw new AssertionError("overwrite existing folder");}catch(IOException expected){}
  System.out.println("Renaming and duplicate name check passed");
 }
}
