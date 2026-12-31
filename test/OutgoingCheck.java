package app.shiguang.local;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Exercise real gallery files, including independent failures in the system album. */
public final class OutgoingCheck {
 static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
 interface Call{void run()throws Exception;}
 static void reject(Call action)throws Exception{
  try{action.run();throw new AssertionError("unexpected approval");}catch(IOException expected){}
 }
 static Vault.Item add(Vault v,byte[] data,String name)throws Exception{
  return v.receive(new ByteArrayInputStream(data),name,"港湾",data.length,"海风").item;
 }
 static class Album implements Outgoing.Album {
  Set<String> exists=new HashSet<>();
  Map<String,byte[]> saved=new LinkedHashMap<>();
  int started,closed,discarded;
  int fail=-1,corrupt=-1,block=-1,cleanup=-1;
  String writeFailure="item unavailable";
  boolean denied;
  Call afterRead;
  public Set<String> existing(List<Vault.Item> rows,Vault.ArchiveJob job)throws IOException{
   if(denied)throw new IOException();return exists;
  }
  public Outgoing.Pending start(Vault.Item item,String name){
   started++;
   return new Outgoing.Pending(){
    ByteArrayOutputStream out=new ByteArrayOutputStream();boolean publicFile;
    public OutputStream write()throws IOException{
     if(item.id==fail)throw new IOException(writeFailure);
     return out;
    }
    public InputStream read()throws IOException{
     if(afterRead!=null)try{afterRead.run();}catch(Exception error){throw new IOException(error);}
     byte[] data=out.toByteArray();if(item.id==corrupt)data[0]^=1;
     return new ByteArrayInputStream(data);
    }
    public void publish()throws IOException{
     if(item.id==block)throw new IOException("publish failed");
     check(!saved.containsKey(name),"overwrote file");
     saved.put(name,out.toByteArray());exists.add(item.hash);publicFile=true;
    }
    public void close()throws IOException{
     closed++;if(!publicFile)discarded++;
     if(item.id==cleanup)throw new IOException();
    }
   };
  }
 }
 public static void main(String[] args)throws Exception{
  File base=Files.createTempDirectory(Paths.get(args[0]),"outgoing-").toFile();
  Vault v=new Vault(base);
  byte[] a=new byte[390000],b=new byte[501],c=new byte[1025],d=new byte[31];
  new Random(12).nextBytes(a);new Random(14).nextBytes(b);
  Vault.Item one=add(v,a,"海风.jpg"),two=add(v,b,"海风.jpg"),three=add(v,c,"浪花.mp4"),four=add(v,d,"笔记.pdf");
  int[] oneId={one.id},batch={one.id,two.id,three.id};
  v.update("love","",oneId);v.annotate(oneId,"set","海风","不分享备注","港湾",true);
  String rev=v.revision(),before=v.snapshot(true,true,false);
  Outgoing returnFiles=Outgoing.select(v,rev,batch,false);
  Outgoing send=Outgoing.select(v,rev,new int[]{four.id,three.id,one.id},true);
  send.verifyShare(new Vault.ArchiveJob());
  check(send.items.get(0).id==four.id,"share order");
  reject(()->Outgoing.select(v,rev,new int[]{four.id},false));
  reject(()->Outgoing.select(v,rev,new int[]{one.id,one.id},true));
  reject(()->Outgoing.select(v,rev,new int[]{9999},true));
  reject(()->Outgoing.select(v,rev,new int[0],true));
  reject(()->Outgoing.select(v,rev,new int[201],true));
  reject(()->Outgoing.select(v,"stale",oneId,true));
  reject(()->send.putBack(new Album(),new Vault.ArchiveJob()));
  reject(()->returnFiles.verifyShare(new Vault.ArchiveJob()));
  Album good=new Album();
  Outgoing.Result result=returnFiles.putBack(good,new Vault.ArchiveJob());
  check(result.saved==3&&result.photos==2&&result.remaining.isEmpty()&&good.discarded==0&&good.closed==3,"album output");
  check(Arrays.equals(good.saved.get("海风.jpg"),a)&&Arrays.equals(good.saved.get("海风 (2).jpg"),b)
    &&Arrays.equals(good.saved.get("浪花.mp4"),c),"original bytes or filename collision");
  result=returnFiles.putBack(good,new Vault.ArchiveJob());
  check(result.saved==0&&result.existing==3&&good.started==3,"duplicates written");
  Album fault=new Album();fault.corrupt=one.id;fault.fail=two.id;
  result=returnFiles.putBack(fault,new Vault.ArchiveJob());
  check(result.failed==2&&result.saved==1&&result.photos==0&&fault.discarded==2&&fault.closed==3&&
   result.remaining.equals(Arrays.asList(one.id,two.id)),"failed items not retryable");
  fault=new Album();fault.denied=true;fault.block=two.id;fault.cleanup=two.id;
  result=returnFiles.putBack(fault,new Vault.ArchiveJob());
  check(result.failed==1&&result.saved==2&&result.limited&&result.cleanup&&fault.discarded==1,"provider or limited access");
  Album stopped=new Album();Vault.ArchiveJob cancel=new Vault.ArchiveJob(){
   void progress(String phase,int done,int total,long bytes,long size,long need,long free){
    if(done==1&&bytes>0)cancel();
   }
  };
  result=returnFiles.putBack(stopped,cancel);
  check(result.stopped&&result.saved==1&&result.failed==0&&stopped.discarded==1&&
   result.remaining.equals(Arrays.asList(two.id,three.id)),"cancel during copy");
  Vault.ArchiveJob cancelled=new Vault.ArchiveJob();cancelled.cancel();
  reject(()->send.verifyShare(cancelled));
  check(returnFiles.putBack(new Album(),cancelled).remaining.size()==3,"cancel before lookup");
  check(v.revision().equals(rev)&&v.snapshot(true,true,false).equals(before),"classification was modified");
  byte[] broken=a.clone();broken[broken.length-1]^=1;Files.write(v.original(one).toPath(),broken);
  reject(()->send.verifyShare(new Vault.ArchiveJob()));
  Album rejected=new Album();result=returnFiles.putBack(rejected,new Vault.ArchiveJob());
  check(result.failed==1&&result.saved==2&&rejected.discarded==1,"damaged original published");
  Files.write(v.original(one).toPath(),a);
  Album changed=new Album();changed.afterRead=()->v.privacy(oneId,true);
  result=returnFiles.putBack(changed,new Vault.ArchiveJob());
  check(result.changed&&result.saved==0&&changed.discarded==1&&result.remaining.size()==3,"privacy changed in flight");
  check(!Outgoing.available(v,one),"private link valid");
  reject(()->send.verifyShare(new Vault.ArchiveJob()));
  reject(()->Outgoing.select(v,v.revision(),batch,true));
  reject(()->Outgoing.select(v,v.revision(),oneId,false));
  v.privacy(oneId,false);v.update("trash","",oneId);
  check(!Outgoing.available(v,one),"trash link valid");
  reject(()->Outgoing.select(v,v.revision(),oneId,false));
  reject(()->Outgoing.select(v,v.revision(),oneId,true));
  Set<String> used=new HashSet<>();Outgoing.distinct("虹.JPG",used);
  check("虹 (2).jpg".equals(Outgoing.distinct("虹.jpg",used)),"case conflict");
  String name=Outgoing.displayName("../相册\\"+String.join("",Collections.nCopies(70,"🌊"))+"\u202e.png");
  check(name.endsWith(".png")&&!name.contains("/")&&!name.contains("\\")&&!name.startsWith(".")&&!name.contains("\u202e")
    &&name.getBytes("UTF-8").length<=180&&!name.contains("?"),"unsafe public name");
  check("image/*".equals(Outgoing.commonType(Arrays.asList("image/jpeg","image/png"))),"mixed image type");
  check("video/mp4".equals(Outgoing.commonType(Arrays.asList("video/mp4","video/mp4"))),"common type");
  check("*/*".equals(Outgoing.commonType(Arrays.asList("image/jpeg","video/mp4","application/pdf"))),"mixed share type");
  check("application/pdf".equals(Outgoing.mime("说明.PDF"))&&"video/mp2t".equals(Outgoing.mime("录制.ts")),"file types");
  System.out.println("Outbound batches: verified originals, collisions, duplicates, partial failure, retries, cancellation, stale selection, privacy and MIME passed.");
 }
}
