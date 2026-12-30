package app.shiguang.local;

import app.shiguang.local.AlbumCopies.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.BooleanSupplier;

/** No MediaStore mutations. Simulates grants, stale rows and damaged originals. */
public final class AlbumCopiesCheck {
 private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 static class Library implements AlbumCopies.Reader {
  final Map<String,Source> rows=new LinkedHashMap<>();
  final Map<String,byte[]> content=new HashMap<>();
  final Set<String> denied=new HashSet<>();
  int queries;
  boolean playable=true;
  Source add(String uri,byte[] data,long generation,boolean video){
   Source row=new Source(uri,"IMG."+ (video?"mp4":"jpg"),"DCIM/",data.length,12,generation,video);
   rows.put(uri,row);content.put(uri,data);return row;
  }
  public List<Source> find(Set<Long> sizes,boolean video,BooleanSupplier active){
   queries++;List<Source> found=new ArrayList<>();
   for(Source row:rows.values())if(sizes.contains(row.size)&&row.video==video)found.add(row);
   return found;
  }
  public Source current(Source source){return rows.get(source.uri);}
  public InputStream original(Source source)throws IOException{
   if(denied.contains(source.uri))throw new IOException("redacted");
   return new ByteArrayInputStream(content.get(source.uri));
  }
  public boolean playable(File file,boolean video){return playable;}
  public String withoutLocation(PhotoVersions.Stream stream,String raw,long size,BooleanSupplier active)throws IOException{return "";}
 }
 private static AlbumCopies locate(Vault db,Library library,Vault.Item... items)throws IOException{
  AlbumCopies plan=new AlbumCopies(db,library,()->true);plan.locate(Arrays.asList(items));return plan;
 }
 private static void rejected(AlbumCopies plan,String message)throws IOException{
  try{plan.recheck();throw new AssertionError(message);}catch(IOException expected){/* required */}
 }
 private static List<Pair> picked(Vault.Item item,Source source){return Collections.singletonList(new Pair(item,source));}
 public static void main(String[] args)throws Exception{
  File base=Files.createTempDirectory(Paths.get(args[0]),"album-originals-").toFile();
  Vault db=new Vault(base);
  byte[] image=Files.readAllBytes(Paths.get(args[0],"boat.jpg")),other=image.clone();other[other.length/2]^=1;
  byte[] film={111,15,15,1};
  Vault.Item first=db.receive(new ByteArrayInputStream(image),"beach.jpg","旅行/海边",image.length).item;
  int[] one={first.id};
  db.update("add","摄影",one);db.update("love","",one);
  db.annotate(one,"set","海风","记得这片海","旅行/海边",true);
  Vault.Item photo=db.item(first.id),video=db.receive(new ByteArrayInputStream(film),"sample.mp4","旅行",film.length).item;
  Library lib=new Library();Source right=lib.add("album-21",image,8,false);
  Source wrong=lib.add("album-22",other,8,false);Source clip=lib.add("video-23",film,1,true);
  String before=db.snapshot(true,true),revision=db.revision();
  AlbumCopies plan=locate(db,lib,photo,video);
  check(plan.matches.size()==2&&plan.stillAvailable(),"earlier import could not be verified");
  check(plan.recheck().equals(Arrays.asList(right.uri,clip.uri)),"same size/name must not select other content");
  check(right.label().equals("DCIM/IMG.jpg"),"show actual shared path");
  Source changedPath=new Source(right.uri,right.name,"Documents/",right.size,right.added,right.generation,false);
  lib.rows.put(right.uri,changedPath);rejected(plan,"moved to another folder");lib.rows.put(right.uri,right);
  check(!new Source("id","a\n\u202ejpg","Pictures/",34,1,1,false).label().contains("\n"),"misleading multiline name");
  check(before.equals(db.snapshot(true,true))&&revision.equals(db.revision()),"review mutated albums, visibility, cover or notes");
  check(!db.hasPrivate()&&db.scopedItem(first.id,false).liked&&photo.albums.size()==2&&photo.tags.contains("海风"),"ordinary metadata lost");
  lib.add(clip.uri,film,2,true);rejected(plan,"batch not stopped by generation change");
  lib.rows.put(clip.uri,clip);lib.content.put(right.uri,other);
  rejected(plan,"different bytes, same size and generation");
  lib.content.put(right.uri,image);lib.denied.add(wrong.uri);
  check(locate(db,lib,photo).unreadable==1,"unreadable same-size file could be a duplicate");lib.denied.clear();
  lib.rows.put("null-column",Source.unknown(image.length,false));
  AlbumCopies malformed=locate(db,lib,photo,video);
  check(malformed.unreadable==1&&malformed.matches.size()==1&&malformed.matches.get(0).item==video,"malformed media row affected unrelated clip");
  lib.rows.remove("null-column");
  Library partial=new Library(){
   @Override public List<Source> find(Set<Long> sizes,boolean videos,BooleanSupplier active){
    if(!videos)throw new SecurityException("photo permission changed");
    return super.find(sizes,true,active);
   }
  };
  partial.add(clip.uri,film,1,true);
  AlbumCopies oneType=locate(db,partial,photo,video);
  check(oneType.unreadable==1&&oneType.recheck().equals(Collections.singletonList(clip.uri)),"lost readable media type");
  Source extra=lib.add("album-duplicate",image,14,false);
  AlbumCopies duplicates=locate(db,lib,photo);
  check(duplicates.matches.isEmpty()&&duplicates.ambiguous==1,"ambiguous old item chosen automatically");
  int queries=lib.queries;AlbumCopies direct=new AlbumCopies(db,lib,()->true);
  direct.picked(Arrays.asList(new Pair(photo,extra),new Pair(photo,null),new Pair(photo,wrong),new Pair(photo,extra)));
  check(direct.recheck().equals(Collections.singletonList(extra.uri))&&lib.queries==queries,"new import expanded beyond picked rows");
  lib.rows.remove(extra.uri);rejected(direct,"vanished selection replaced with nearby duplicate");
  AlbumCopies changed=new AlbumCopies(db,lib,()->true);
  changed.picked(picked(photo,extra));check(changed.matches.isEmpty()&&lib.queries==queries,"failure broadened search");
  lib.playable=false;check(locate(db,lib,photo).matches.isEmpty(),"bad image accepted");lib.playable=true;
  final boolean[] live={true};
  AlbumCopies pending=new AlbumCopies(db,lib,()->live[0]);pending.picked(picked(photo,right));live[0]=false;
  rejected(pending,"background action");
  try{pending.locate(Collections.singletonList(photo));throw new AssertionError("ignored cancellation");}
  catch(InterruptedIOException expected){/* expected */}
  Vault reopened=new Vault(base);
  check(before.equals(reopened.snapshot(true,true)),"reopen changed metadata");
  AlbumCopies restored=locate(reopened,lib,photo);
  reopened.privacy(one,true);rejected(restored,"now private");check(!restored.stillAvailable(),"scope changed");
  check(locate(reopened,lib,photo).matches.isEmpty(),"private file exposed");
  reopened.privacy(one,false);reopened.update("trash","",one);
  rejected(restored,"now in recycle bin");check(locate(reopened,lib,photo).matches.isEmpty(),"recycled target");
  reopened.update("restore","",one);
  check(restored.recheck().size()==1,"restored file");
  Files.write(reopened.original(photo).toPath(),other);
  rejected(restored,"damaged copy");
  check(locate(reopened,lib,photo).matches.isEmpty(),"invalid app original at first scan");
  Files.delete(reopened.original(photo).toPath());
  rejected(restored,"missing copy");
  System.out.println("Album review: ordinary classification retained, exact selected rows, duplicate/permission/scope/cancel/corruption guards passed.");
 }
}
