package app.shiguang.local;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** JVM heap regression and real WebView bridge payloads for phone.cjs. */
public final class SnapshotCheck {
 private static void check(boolean pass,String detail){if(!pass)throw new AssertionError(detail);}
 private static String repeat(char c,int n){char[] buf=new char[n];Arrays.fill(buf,c);return new String(buf);}
 private static String hash(int k){return Vault.hex(Vault.digest().digest(("unique-"+k).getBytes(StandardCharsets.UTF_8)));}
 private static void large(Path parent)throws Exception{
  Path scratch=Files.createTempDirectory(parent,"notes-"),table=scratch.resolve("index.tsv");
  String note=repeat('A',15100);int count=1550;
  try(BufferedWriter out=Files.newBufferedWriter(table,StandardCharsets.UTF_8)){
   out.write("Shiguang/3\t"+(count+1)+"\n");
   for(int k=1;k<=count;k++){
    out.write("F\t"+k+"\t"+hash(k)+"\tphoto"+k+".jpg\t"+(20000+k)+"\t8\t1\t0\n");
    out.write("N\t"+k+"\t"+note+"\n");
   }
  }
  Vault db=new Vault(scratch.toFile());
  Vault.Snapshot page=db.pages(false);
  int seen=0,max=0,num=0;
  while(page.more()){
   String next=page.nextPage();
   for(int at=0;(at=next.indexOf(note,at))>=0;at+=note.length())seen++;
   num++;max=Math.max(max,next.length());
   check(next.endsWith(",\"more\":true}")==page.more(),"continuation");
  }
  check(seen==count&&num>100&&max<120000,"long note page bounds");
  System.out.println(Files.size(table)+" byte catalog, "+seen+" long notes across "+num+" pages, largest "+max+" characters");
 }
 private static void pageFixture(Path parent,boolean hidden)throws Exception{
  Path root=Files.createTempDirectory(parent,"pages-");
  Vault.Index x=new Vault.Index();String suffix=repeat('旅',145);
  for(int k=1;k<=740;k++){
   String name=k+suffix;
   x.folders.add(name);x.pinned.add(name);
   Vault.Item it=new Vault.Item(k,hash(k),"img-"+k+".jpg",1000000L+k,k);
   it.hidden=k%5==0;it.trash=k%7==0;it.albums.add(name);
   it.tags.add("纪念");it.notes.add("文字 < "+k+" \"\n😀");x.add(it);
   x.covers.put(name,it.hash);x.orders.put(name,new LinkedHashSet<>(Collections.singleton(it.hash)));
  }
  Files.write(root.resolve("index.tsv"),Vault.serialize(x));
  Vault db=new Vault(root.toFile());
  Path path=parent.resolve(hidden?"pages-private.json":"pages-common.json");
  String full=db.snapshot(true,true,hidden);
  Vault.Snapshot pages=db.pages(hidden);
  try(BufferedWriter out=Files.newBufferedWriter(path,StandardCharsets.UTF_8)){
   out.write("{\"expected\":"+full+",\"pages\":[");
   int count=0;
   do{
    if(count>0)out.write(',');
    out.write(pages.nextPage());
    if(++count==1)db.privacy(new int[]{5},false);
   }while(pages.more());
   check(count>=3,"expected multiple pages");
   out.write("]}");
  }
  check(!db.item(5).hidden,"concurrent update");
 }
 public static void main(String[] args)throws Exception{
  Path path=Paths.get(args[0]);large(path);
  pageFixture(path,false);pageFixture(path,true);
  System.out.println("Paged public and private snapshots captured before a later edit for phone.cjs");
 }
}
