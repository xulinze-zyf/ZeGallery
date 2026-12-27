package app.shiguang.local;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Compare a sequence of real saves against a separate, plain collection model. */
public class LibraryModelCheck {
 static final int COUNT=16;
 static final String[] labels={"sun","雪","cat","山","🌊","blue"};
 static final String[] paths={"出游","出游/2024","出游/2025","收藏+","家/猫","工作/项目/📁"};
 static final class Expected {
  final int id;
  final byte[] bytes;
  final String name;
  boolean liked,trash,hidden;
  String note="";
  final LinkedHashSet<String> tags=new LinkedHashSet<>(),albums=new LinkedHashSet<>();
  Expected(int id){
   this.id=id;bytes=MoveCheck.data(1753+id,96+id);
   name="QA_"+id+"-😺.%+."+(id%2==0?"mp4":"jpg");
  }
  void check(Vault db,String where)throws Exception{
   Vault.Item item=db.item(id);
   if(item==null||item.id!=id||item.liked!=liked||item.hidden!=hidden||item.trash!=trash||!item.name.equals(name)||
     !note.equals(item.note())||!new ArrayList<>(item.tags).equals(new ArrayList<>(tags))||
     !new ArrayList<>(item.albums).equals(new ArrayList<>(albums))||
     !Arrays.equals(bytes,Files.readAllBytes(db.original(item).toPath())))throw new AssertionError("state mismatch "+id+" at "+where);
   if(db.scopedItem(id,!hidden)!=null||db.scopedItem(id,hidden)!=item)throw new AssertionError("scope mismatch "+where);
  }
 }
 static void compare(Vault db,List<Expected> model,String where)throws Exception{
  String normal=db.snapshot(true,true),privateView=db.snapshot(true,true,true),pc=db.snapshot(true,false);
  for(Expected e:model){
   e.check(db,where);
   if(normal.contains(e.name)==e.hidden||privateView.contains(e.name)!=e.hidden||pc.contains(e.name)!=(!e.hidden&&!e.trash))
    throw new AssertionError("visibility mismatch at "+where+" id "+e.id);
  }
 }
 static void run(Path root,int seed,int steps)throws Exception{
  Random rng=new Random(seed);List<Expected> model=new ArrayList<>();
  File base=root.resolve("library-"+seed).toFile();Vault db=new Vault(base);
  for(int id=1;id<=COUNT;id++){
   Expected e=new Expected(id);model.add(e);
   db.receive(new ByteArrayInputStream(e.bytes),e.name,"",e.bytes.length);
  }
  for(int k=1;k<=steps;k++){
   Expected e=model.get(rng.nextInt(COUNT));int[] ids={e.id};
   String album=paths[rng.nextInt(paths.length)],tag=labels[rng.nextInt(labels.length)];
   int operation=rng.nextInt(12);if(e.trash&&operation!=8)operation=9;
   String where=seed+":"+k+" op="+operation;
   Vault.Index snapshot=db.live();byte[] old=Vault.serialize(snapshot);
   switch(operation){
    case 0:
     db.updateScoped(e.liked?"unlove":"love","",ids,e.hidden);e.liked=!e.liked;break;
    case 1:case 2:
     db.updateScoped("add",album,ids,e.hidden);e.albums.add(album);break;
    case 3:
     if(!e.albums.isEmpty())album=e.albums.iterator().next();
     db.updateScoped("remove",album,ids,e.hidden);e.albums.remove(album);break;
    case 4:case 5:
     db.annotateScoped(ids,"add",tag,"","",false,e.hidden);e.tags.add(tag);break;
    case 6:
     if(!e.tags.isEmpty())tag=e.tags.iterator().next();
     db.annotateScoped(ids,"remove",tag,"","",false,e.hidden);e.tags.remove(tag);break;
    case 7:
     e.note=rng.nextBoolean()?"笔记 "+k+"\n😺，蓝色 + %":"";
     db.annotateScoped(ids,"set",tag+" "+tag+"#cat",e.note,"",false,e.hidden);
     e.tags.clear();e.tags.add(tag);e.tags.add("cat");break;
    case 8:
     Vault.Result copy=db.receive(new ByteArrayInputStream(e.bytes),"copy.jpg",album,e.bytes.length,tag);
     if(!copy.duplicate)throw new AssertionError("new copy "+where);
     if(!e.hidden){e.albums.add(album);e.tags.add(tag);e.trash=false;}
     break;
    case 9:
     db.updateScoped(e.trash?"restore":"trash","",ids,e.hidden);e.trash=!e.trash;break;
    case 10:
     db.privacy(ids,!e.hidden);e.hidden=!e.hidden;break;
    default:
     String before=db.revision();
     try{db.updateScoped("trash","",ids,!e.hidden);throw new AssertionError("bad scope "+where);}catch(IOException expected){}
     if(!before.equals(db.revision()))throw new AssertionError("failed edit changed state "+where);
   }
   if(!Arrays.equals(old,Vault.serialize(snapshot)))throw new AssertionError("altered earlier snapshot at "+where);
   e.check(db,where);
   if(k%20==0){db=new Vault(base);compare(db,model,where);}
   if(k%100==0){
    byte[] zip=DataEdgeCheck.backup(db,false);
    Vault.verifyBackup(new ByteArrayInputStream(zip),()->true,(i,total)->{});
    Vault restored=new Vault(Files.createTempDirectory(root,"restored-").toFile());
    if(restored.importZip(new ByteArrayInputStream(zip))!=COUNT)throw new AssertionError("record count "+where);
    compare(new Vault(restored.base),model,where+" ZIP");
   }
  }
  compare(new Vault(base),model,"end "+seed);
 }
 public static void main(String[] args)throws Exception{
  Path root=Files.createTempDirectory(Paths.get(args[0]),"model-");
  int count=args.length>1?Integer.parseInt(args[1]):3;
  for(int n=0;n<count;n++)run(root,2389+n*137,300);
  System.out.println("Model matched "+(count*300)+" operations, "+(count*15)+" intermediate restarts and "+(count*3)+" independently verified ZIP restores");
 }
}
