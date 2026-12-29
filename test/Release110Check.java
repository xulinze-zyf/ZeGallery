package app.shiguang.local;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

/** Release cases with real catalogs, byte streams and a local migration pair. */
public final class Release110Check {
 private static final int[] ONE={1};
 private static final byte[] IMAGE=MoveCheck.data(15,320173);
 interface Action {void run()throws Exception;}
 static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
 static void fails(Action action,String label)throws Exception{
  try{action.run();throw new AssertionError(label);}catch(IOException expected){/* rejected */}
 }
 static ByteArrayInputStream read(byte[] data){return new ByteArrayInputStream(data);}
 static void add(Vault v,byte[] bytes,String name,int day)throws Exception{
  try(Vault.Staged staged=v.stage(read(bytes),name,bytes.length)){
   staged.takenDay=day;
   v.commitImports(Collections.singletonList(staged),"甲/旅行","",null);
  }
 }
 static byte[] zip(Vault v,boolean ordinary)throws Exception{
  ByteArrayOutputStream dest=new ByteArrayOutputStream();
  v.exportBackup(dest,!ordinary,ordinary);
  return dest.toByteArray();
 }
 static class Job extends Vault.ArchiveJob {
  final String stop;
  final Set<String> steps=new LinkedHashSet<>();
  long needed=-1;
  int chunks;
  Job(String stop){this.stop=stop;}
  @Override void progress(String step,int done,int count,long bytes,long total,long need,long free){
   checkBounds(done,count,bytes,total);
   if(step.contains("检查可用空间"))needed=need;
   steps.add(step);
   if(step.contains("读取并校验")&&bytes>0&&bytes<total)chunks++;
   if(stop!=null&&step.contains(stop))cancel();
  }
  static void checkBounds(int done,int count,long bytes,long total){
   Release110Check.check(done>=0&&done<=count&&bytes>=0&&bytes<=total,"bad progress");
  }
 }
 static void dates(File dir)throws Exception{
  check(CaptureDay.metadata("2024:02:29 23:59:59",false)==20240229,"leap day");
  check(CaptureDay.metadata("2023:02:29 04:05:06",false)==0,"invalid leap day");
  check(CaptureDay.metadata("20241231T235959.000Z",true)==20241231,"video day");
  check(CaptureDay.metadata("19040101T000000.000Z",true)==0&&CaptureDay.metadata("19700101T000000+0000",true)==0,"placeholder video");
  check(CaptureDay.metadata(null,true)==0&&CaptureDay.metadata("0000:00:00",false)==0,"unknown");
  long near=Instant.parse("2025-12-31T16:10:00Z").toEpochMilli();
  check(CaptureDay.fromMillis(near,ZoneOffset.UTC)==20251231&&CaptureDay.fromMillis(near,ZoneId.of("Asia/Shanghai"))==20260101,"time zone rollover");
  Vault v=new Vault(new File(dir,"old"));
  add(v,IMAGE,"旧图.jpg",0);add(v,new byte[]{1},"私密.jpg",0);add(v,new byte[]{2},"回收.jpg",0);
  add(v,new byte[]{3},"资料.pdf",0);add(v,new byte[]{4},"视频.mp4",0);
  v.privacy(new int[]{2},true);v.update("trash","",new int[]{3});
  String before=v.revision();
  check(new String(Vault.serialize(v.live()),StandardCharsets.UTF_8).startsWith("Shiguang/3\t"),"v3 no dates");
  v.setDayReader((f,t)->t.equals("图片")?20240229:0);
  Job cancel=new Job(null);
  fails(()->v.fillDates(false,cancel,(n,total)->{if(n==1)cancel.cancel();}),"backfill cancellation");
  check(v.revision().equals(before)&&v.item(1).takenDay==0,"cancel leaves no dates");
  check(v.fillDates(false,new Job(null),(n,total)->check(total==2,"scoped dates"))==1,"one new date");
  check(v.item(1).takenDay==20240229&&v.item(2).takenDay==0&&v.item(3).takenDay==0&&v.item(4).takenDay==0&&v.item(5).takenDay==0,"scoped date read");
  check(v.fillDates(false,new Job(null),(n,total)->{})==0,"skip dated");
  check(v.fillDates(true,new Job(null),(n,total)->check(total==1,"only private"))==1,"private date");
  check(v.editedItem(before,2,false).equals("null")&&v.editedItem(before,1,true).equals("null")&&v.editedItem(before,3,false).equals("null"),"private edit isolation");
  Vault.Snapshot snap=v.pages(false);String base=snap.revision();
  v.updateScoped("love","",ONE,false);
  String result=v.editedItem(base,1,false);
  check(snap.revision().equals(base)&&!base.equals(v.revision())&&result.contains(base)&&result.contains(v.revision())&&result.contains("20240229"),"edit revision");
  add(v,new byte[]{5},"import.jpg",20211231);add(v,new byte[]{6},"pc.jpg",0);
  check(v.item(6).takenDay==20211231&&v.item(7).takenDay==20240229,"media date precedence and fallback");
  add(v,IMAGE,"dup.jpg",20251231);check(v.item(1).takenDay==20240229,"keep known date");
  v.setDayReader((f,t)->{throw new IllegalArgumentException();});
  add(v,new byte[]{7},"damaged-metadata.jpg",0);check(v.item(8).takenDay==0,"optional metadata");
  String index=new String(Vault.serialize(v.live()),StandardCharsets.UTF_8);
  check(index.startsWith("Shiguang/4\t")&&index.contains("D\t1\t20240229\n"),"v4 capture date");
  for(String bad:new String[]{index+"D\t1\t20240229\n",index.replace("D\t1\t20240229","D\t1\t20230229"),index.replace("Shiguang/4","Shiguang/3"),index+"D\t99\t20240229\n"}){
   fails(()->Vault.parse(read(bad.getBytes(StandardCharsets.UTF_8))),"invalid date record");
  }
  ByteArrayOutputStream old=new ByteArrayOutputStream();Vault.writeIndex(v.live(),old,false);
  check(old.toString("UTF-8").startsWith("Shiguang/3\t")&&!old.toString("UTF-8").contains("\nD\t")&&Vault.parse(read(old.toByteArray())).items.get(1).takenDay==0,"legacy move");
  Vault reopen=new Vault(new File(dir,"old"));
  check(reopen.item(1).takenDay==20240229&&reopen.item(1).liked,"reopen");
  Vault dest=new Vault(new File(dir,"phone"));
  try(MoveCheck.Pair pair=new MoveCheck.Pair(reopen,dest)){pair.go();}
  check(dest.item(1).takenDay==20240229&&dest.item(2).hidden&&dest.live().items.size()==7,"dated move excludes trash");
  Vault pub=new Vault(new File(dir,"pub"));
  byte[] safe=zip(reopen,true);
  Vault.RestoreReport ordinary=pub.restoreZip(read(safe),new Job(null));
  check(ordinary.added==6&&!pub.hasPrivate()&&pub.item(1).takenDay==20240229,"public archive");
  Vault full=new Vault(new File(dir,"full"));
  Vault.RestoreReport all=full.restoreZip(read(zip(reopen,false)),new Job(null));
  check(all.added==8&&all.examples.size()==7&&!all.examples.contains(2)&&full.item(2).hidden&&full.item(3).trash,"full scope, no private examples");
  System.out.println("Capture dates, scope, edit revisions, v3/v4, migration and both ZIP scopes passed");
 }
 static void decision(File dir,byte[] copy,boolean stop)throws Exception{
  Vault target=new Vault(new File(dir,stop?"cancel-prompt":"resume-prompt"));
  CountDownLatch opened=new CountDownLatch(1);
  Vault.ArchiveJob job=new Vault.ArchiveJob(){
   @Override void progress(String step,int n,int total,long bytes,long size,long need,long free){
    if(!step.contains("复核原件")||bytes!=size||opened.getCount()==0)return;
    if(!pauseForDecision()||pauseForDecision())throw new AssertionError("one decision at a time");
    opened.countDown();
   }
  };
  ExecutorService worker=Executors.newSingleThreadExecutor();
  try{
   Future<Vault.RestoreReport> future=worker.submit(()->target.restoreZip(read(copy),job));
   check(opened.await(6,TimeUnit.SECONDS),"no pause before commit");
   try{future.get(160,TimeUnit.MILLISECONDS);throw new AssertionError("published while deciding");}
   catch(TimeoutException expected){check(target.item(1)==null,"visible while deciding");}
   if(stop){
    check(job.cancel(),"cancel accepted");
    try{future.get(5,TimeUnit.SECONDS);throw new AssertionError("continued after cancellation");}
    catch(ExecutionException cancelled){check(cancelled.getCause() instanceof InterruptedIOException,"unexpected cancel error");}
    check(target.item(1)==null&&target.tmp.list().length==0,"cancel decision cleaned staging");
   }else{
    job.proceed();
    check(future.get(5,TimeUnit.SECONDS).added==1&&target.item(1)!=null&&!job.pauseForDecision(),"resumed and sealed");
   }
  }finally{job.cancel();worker.shutdownNow();}
 }
 static void reports(File dir)throws Exception{
  File original=new File(dir,"merge");
  Vault source=new Vault(original);add(source,IMAGE,"照片.jpg",20240229);
  source.annotateScoped(ONE,"set","旧标签","旧备注","",false,false);
  source.updateScoped("love","",ONE,false);byte[] copy=zip(source,false);
  decision(dir,copy,true);decision(dir,copy,false);
  source.updateScoped("unlove","",ONE,false);
  source.annotateScoped(ONE,"set","新标签","新备注","",false,false);
  source.updateScoped("trash","",ONE,false);
  Job j=new Job(null);
  Vault.RestoreReport first=source.restoreZip(read(copy),j);
  check(first.added==0&&first.updated==1&&first.recovered==1&&first.liked==1&&first.labels==1&&first.notes==1&&first.examples.equals(Arrays.asList(1)),"recovered count");
  check(j.needed==0&&j.chunks>0&&!j.cancel(),"duplicate space estimate and final commit");
  Vault reopened=new Vault(original);Vault.Item item=reopened.item(1);
  check(item.liked&&!item.trash&&item.tags.size()==2&&item.notes.size()==2&&Arrays.equals(IMAGE,Files.readAllBytes(reopened.original(item).toPath())),"persistent merge");
  String v=reopened.revision();
  Vault.RestoreReport second=reopened.restoreZip(read(copy),new Job(null));
  check(!second.changed()&&second.unchanged==1&&second.examples.isEmpty()&&v.equals(reopened.revision()),"idempotent result");
  Files.write(reopened.original(item).toPath(),new byte[IMAGE.length]);
  Vault.RestoreReport repair=reopened.restoreZip(read(copy),new Job(null));
  check(repair.updated==1&&repair.repaired==1&&Arrays.equals(IMAGE,Files.readAllBytes(reopened.original(item).toPath())),"same size repair");
  reopened.update("make","空文件夹",new int[0]);
  Vault other=new Vault(new File(dir,"empty"));
  other.restoreZip(read(zip(reopened,false)),new Job(null));
  reopened.update("make","另一个空文件夹",new int[0]);
  Vault.RestoreReport info=other.restoreZip(read(zip(reopened,false)),new Job(null));
  check(info.folders==1&&info.updated==0&&info.added==0&&info.changed(),"folder-only report");
  Vault fresh=new Vault(new File(dir,"fresh"));
  String empty=fresh.snapshot(true,true);
  // An archive with an impossible declaration must be rejected before staging any file.
  ByteArrayOutputStream huge=new ByteArrayOutputStream();
  try(ZipOutputStream out=new ZipOutputStream(huge)){
   Vault.Index index=new Vault.Index();
   index.add(new Vault.Item(1,item.hash,"large.mp4",item.created,Long.MAX_VALUE));
   out.putNextEntry(new ZipEntry("index.tsv"));Vault.writeIndex(index,out);out.closeEntry();
  }
  Job insufficient=new Job(null);
  try{fresh.restoreZip(read(huge.toByteArray()),insufficient);throw new AssertionError("space not checked");}
  catch(IOException ex){check("手机存储空间不足".equals(ex.getMessage()),"wrong error on space preflight");}
  check(insufficient.needed==Long.MAX_VALUE&&fresh.tmp.list().length==0&&fresh.snapshot(true,true).equals(empty),"no writes on insufficient space");
  for(String phase:new String[]{"检查可用空间","读取并校验","核对备份目录","复核原件"}){
   Job interrupt=new Job(phase);
   fails(()->fresh.restoreZip(read(copy),interrupt),"cancel "+phase);
   check(!interrupt.active()&&interrupt.needed==IMAGE.length&&fresh.snapshot(true,true).equals(empty)&&fresh.tmp.list().length==0,"cancel clean "+phase);
  }
  fails(()->fresh.restoreZip(read(Arrays.copyOf(copy,copy.length-8)),new Job(null)),"broken tail");
  check(fresh.snapshot(true,true).equals(empty)&&fresh.tmp.list().length==0,"incomplete ZIP no changes");
  InputStream badClose=new ByteArrayInputStream(copy){
   @Override public void close()throws IOException{throw new IOException("provider failed on close");}
  };
  fails(()->fresh.restoreZip(badClose,new Job(null)),"provider failed while closing");
  check(fresh.snapshot(true,true).equals(empty)&&fresh.tmp.list().length==0,"close error must precede publication");
  ByteArrayOutputStream partial=new ByteArrayOutputStream();
  fails(()->reopened.exportBackup(()->partial,true,false,reopened.revision(),new Job("导出原件")),"interrupt export");
  fails(()->Vault.verifyBackup(read(partial.toByteArray()),()->true,(n,t)->{}),"interrupted ZIP not accepted");
  Job commit=new Job("保存合并结果");
  Vault.RestoreReport fin=fresh.restoreZip(read(copy),commit);
  check(commit.active()&&!commit.cancel()&&fin.added==1&&fresh.item(1).liked,"too late to cancel");
  System.out.println("Recovered and repeated merges, repairs, scope-safe examples, cancellation, truncation and commit passed");
 }
 public static void main(String[] args)throws Exception{
  File dir=Files.createTempDirectory(Paths.get(args[0]),"release110-").toFile();
  dates(dir);reports(dir);
 }
}
