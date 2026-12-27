package app.shiguang.local;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Check interleaved edits against a separate model, including restarts and ZIP merges. */
public final class SequenceCheck {
 static final long SEED=20261227L;
 static int step;
 static class Record {
  int id;
  byte[] bytes;
  boolean hidden,trash,liked;
  String note="",name;
  Set<String> albums=new HashSet<>(),tags=new HashSet<>();
 }
 static void check(boolean pass,String what){
  if(!pass)throw new AssertionError("seed "+SEED+", step "+step+": "+what);
 }
 static void compare(Vault db,Map<Integer,Record> all,boolean exactId)throws Exception{
  check(db.store.list().length==all.size(),"stored file count");
  int shown=0;
  for(Record saved:all.values()){
   Vault.Item x=null;
   if(exactId)x=db.item(saved.id);
   else{
    for(int k=1;k<=all.size();k++){Vault.Item candidate=db.item(k);if(candidate!=null&&candidate.name.equals(saved.name)){x=candidate;break;}}
   }
   check(x!=null&&x.name.equals(saved.name),"id or name");
   check(x.hidden==saved.hidden&&x.trash==saved.trash&&x.liked==saved.liked,"privacy, trash or likes "+x.id);
   check(x.albums.equals(saved.albums)&&x.tags.equals(saved.tags)&&x.note().equals(saved.note),"metadata "+x.id);
   check(Arrays.equals(saved.bytes,Files.readAllBytes(db.original(x).toPath())),"original "+x.id);
   if(!x.trash)shown++;
  }
  check(db.live().items.size()==shown&&db.tmp.list().length==0,"visible count or temp files");
 }
 public static void main(String[] args)throws Exception{
  Path root=Files.createTempDirectory(Paths.get(args[0]),"sequence-");
  Vault db=new Vault(root.resolve("gallery").toFile());
  Random random=new Random(SEED);
  Map<Integer,Record> all=new LinkedHashMap<>();
  int[] totals=new int[12];
  for(step=1;step<=500;step++){
   int key=random.nextInt(40);Record record=all.get(key);
   int operation=record==null?0:record.trash?1+random.nextInt(3):3+random.nextInt(9);
   totals[operation]++;
   String album="分组"+random.nextInt(4)+"/子集"+random.nextInt(3),tag="标签"+random.nextInt(9);
   if(record==null){
    record=new Record();record.bytes=("test-content-"+key).getBytes(StandardCharsets.UTF_8);
    record.name="照片 "+key+" 🛶.jpg";
    Vault.Result add=db.receive(new ByteArrayInputStream(record.bytes),record.name,album,record.bytes.length,tag);
    check(!add.duplicate,"new entry incorrectly deduplicated");
    record.id=add.item.id;record.tags.add(tag);record.albums.add(album);all.put(key,record);
   }else{
    int[] ids={record.id};boolean scope=record.hidden;
    switch(operation){
     case 1:db.updateScoped("purge","",ids,scope);all.remove(key);break;
     case 2:db.updateScoped("restore","",ids,scope);record.trash=false;break;
     case 3:
      check(db.receive(new ByteArrayInputStream(record.bytes),"other.jpg",album,-1,tag).duplicate,"lost duplicate");
      if(!scope){record.trash=false;record.albums.add(album);record.tags.add(tag);}
      break;
     case 4:db.updateScoped("trash","",ids,scope);record.trash=true;break;
     case 5:db.privacy(ids,!scope);record.hidden=!scope;break;
     case 6:db.updateScoped(record.liked?"unlove":"love","",ids,scope);record.liked=!record.liked;break;
     case 7:db.updateScoped("add",album,ids,scope);record.albums.add(album);break;
     case 8:
      if(!record.albums.isEmpty())album=record.albums.iterator().next();
      db.updateScoped("remove",album,ids,scope);record.albums.remove(album);break;
     case 9:record.note="跨重启 "+step+"\n<> 𠮷 😀";
      db.annotateScoped(ids,"set",tag,record.note,"",false,scope);record.tags.clear();record.tags.add(tag);break;
     case 10:db.annotateScoped(ids,"add",tag,"","",false,scope);record.tags.add(tag);break;
     case 11:db.annotateScoped(ids,"remove",tag,"","",false,scope);record.tags.remove(tag);break;
    }
   }
   if(step%10==0){db=new Vault(db.base);compare(db,all,true);}
   if(step%100==0){
    ByteArrayOutputStream output=new ByteArrayOutputStream();db.exportZip(output,true);
    byte[] raw=output.toByteArray();Vault.Report result=Vault.verifyBackup(new ByteArrayInputStream(raw),()->true,(i,n)->{});
    check(result.total==all.size(),"verified count");
    Vault copy=new Vault(root.resolve("copy-"+step).toFile());
    check(copy.importZip(new ByteArrayInputStream(raw))==all.size(),"restore count");
    check(copy.importZip(new ByteArrayInputStream(raw))==0,"second restore");
    compare(new Vault(copy.base),all,false);
   }
  }
  for(int count:totals)check(count>0,"uncovered action");
  System.out.println("500 interleaved edits, 50 restarts and 5 double restores matched model and original bytes: "+Arrays.toString(totals));
 }
}
