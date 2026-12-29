package app.shiguang.local;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

// Optional integration test. Supply the scratch directory and one or more
// earlier class directories. Only queues of strings cross classloader boundaries.
public final class VersionMoveCheck {
 public static final class Side implements Callable<Boolean>,Closeable {
  private final File root;
  private final boolean sender,legacyRecipient;
  private final BlockingQueue<String> code,confirmation;
  private volatile Migration task;
  private boolean finished;
  public Side(File dir,boolean out,BlockingQueue<String> ticket,BlockingQueue<String> digits,boolean legacy){
   root=dir;sender=out;code=ticket;confirmation=digits;legacyRecipient=legacy;
  }
  private void stage(String stage,String text,int pct,int count,long total){
   if(stage.equals("qr"))code.add(text);
   if(stage.equals("waiting"))confirmation.add(text);
   if(stage.equals("approve")){
    try{
     if(!text.equals(confirmation.poll(8,TimeUnit.SECONDS)))throw new AssertionError("Confirmation mismatch");
     task.allow();
    }catch(InterruptedException e){Thread.currentThread().interrupt();throw new AssertionError(e);}
   }
   if(stage.equals(sender?"sent":"received"))finished=true;
  }
  private static void put(Vault db,String name,String album,byte[] content)throws IOException{
   db.receive(new ByteArrayInputStream(content),name,album,content.length);
  }
  @Override public Boolean call()throws Exception{
   Vault db=new Vault(root);
   byte[] big=new byte[2*1024*1024+113];new Random(12345).nextBytes(big);
   byte[] shared={3,17,2,9,57},local={2,22,117};
   if(sender){
    if(legacyRecipient)db.setDayReader((file,type)->20240229);
    put(db,"风景.mp4","出游/春天",big);
    put(db,"收藏.jpg","相片",shared);
    put(db,"回收.jpg","相片",new byte[]{19,6});
    put(db,"空.txt","",new byte[0]);
    db.annotate(new int[]{1},"set","标签 🌸","第一行\n第二行");
    db.update("love","",new int[]{1});
    db.update("cover","出游/春天",new int[]{1});
    db.update("trash","",new int[]{3});
    db.privacy(new int[]{2},true);
   }else{
    put(db,"本机.jpg","已有",shared);
    put(db,"独有.png","已有",local);
   }
   task=new Migration(db,this::stage);
   InetAddress loop=InetAddress.getByName("127.0.0.1");
   if(sender&&legacyRecipient)task.send(loop,true,false);
   else if(sender)task.send(loop);
   else{
    String ticket=code.poll(10,TimeUnit.SECONDS);
    if(ticket==null)throw new AssertionError("No pairing code");
    Migration.Ticket parsed=Migration.Ticket.parse(ticket.replace("127.0.0.1","192.168.1.5"));
    task.receive(new Migration.Ticket(loop,parsed.port,parsed.key));
   }
   db=new Vault(root);
   String visible=db.snapshot(true,true),hidden=db.snapshot(true,true,true);
   if(!finished||!visible.contains("风景.mp4")||!visible.contains("春天")||
      !visible.contains("🌸")||!visible.contains("第二行")||!visible.contains("空.txt")||
      !hidden.contains("相片")||db.item(5)!=null)throw new AssertionError("Catalog mismatch");
   Vault.Item clip=db.item(sender?1:3),same=db.item(sender?2:1);
   if(!same.hidden||!clip.liked||!Arrays.equals(big,Files.readAllBytes(db.original(clip).toPath()))||
      !Arrays.equals(shared,Files.readAllBytes(db.original(same).toPath())))throw new AssertionError("Changed original");
   if(sender){
    if(legacyRecipient&&clip.takenDay!=20240229)throw new AssertionError("Source date changed");
    if(!db.item(3).trash)throw new AssertionError("Source changed");
   }else if(visible.contains("回收.jpg")||visible.contains("本机.jpg")||!hidden.contains("本机.jpg")||
      !hidden.contains("已有")||!Arrays.equals(local,Files.readAllBytes(db.original(db.item(2)).toPath()))){
    throw new AssertionError("Hidden duplicate, trash or local file mismatch");
   }
   return true;
  }
  @Override public void close(){if(task!=null)task.close();}
 }
 private static Callable<?> side(URLClassLoader loader,URL source,File file,boolean send,BlockingQueue<String> code,BlockingQueue<String> digits)throws Exception{
  String pkg=VersionMoveCheck.class.getPackage().getName();
  for(String name:new String[]{"Vault","Migration"}){
   Class<?> c=Class.forName(pkg+"."+name,false,loader);
   if(!source.equals(c.getProtectionDomain().getCodeSource().getLocation()))throw new AssertionError("Unexpected version "+name);
  }
  Class<?> side=Class.forName(pkg+".VersionMoveCheck$Side",true,loader);
  boolean legacy=send&&source.equals(VersionMoveCheck.class.getProtectionDomain().getCodeSource().getLocation());
  return (Callable<?>)side.getConstructors()[0].newInstance(file,send,code,digits,legacy);
 }
 private static void test(Path scratch,URL src,URL dst,URL runner)throws Exception{
  Path root=Files.createTempDirectory(scratch,"cross-move-");
  BlockingQueue<String> code=new ArrayBlockingQueue<>(1),digits=new ArrayBlockingQueue<>(1);
  ExecutorService threads=Executors.newFixedThreadPool(2);
  ClassLoader base=ClassLoader.getSystemClassLoader().getParent();
  try(URLClassLoader a=new URLClassLoader(new URL[]{src,runner},base);
      URLClassLoader b=new URLClassLoader(new URL[]{dst,runner},base)){
   Callable<?> from=side(a,src,root.resolve("send").toFile(),true,code,digits);
   Callable<?> to=side(b,dst,root.resolve("receive").toFile(),false,code,digits);
   try{
    Future<?> f=threads.submit(from),g=threads.submit(to);
    g.get(25,TimeUnit.SECONDS);f.get(15,TimeUnit.SECONDS);
   }finally{((Closeable)from).close();((Closeable)to).close();}
  }finally{threads.shutdownNow();}
 }
 public static void main(String[] args)throws Exception{
  if(args.length<2)throw new IllegalArgumentException("scratch previous-classes [more-classes ...]");
  URL here=VersionMoveCheck.class.getProtectionDomain().getCodeSource().getLocation();
  Path scratch=Files.createDirectories(Paths.get(args[0]));
  for(int i=1;i<args.length;i++){
   URL other=Paths.get(args[i]).toRealPath().toUri().toURL();
   if(here.equals(other))throw new IllegalArgumentException("Expected an earlier class directory");
   test(scratch,other,here,here);
   test(scratch,here,other,here);
   System.out.println("Both directions passed with "+args[i]+" including local items, private duplicates, nested albums, notes, empty file and trash");
  }
 }
}
