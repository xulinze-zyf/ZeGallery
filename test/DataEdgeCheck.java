package app.shiguang.local;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Synthetic backup and save/restart cases. The only files touched are new test fixtures. */
public class DataEdgeCheck {
 static int passed;
 static final List<String> failures=new ArrayList<>();
 static void check(boolean ok,String why){
  if(!ok){failures.add(why);System.out.println("FAIL "+why);}else passed++;
 }
 static int get16(byte[] a,int p){return (a[p]&255)|((a[p+1]&255)<<8);}
 static int get32(byte[] a,int p){return get16(a,p)+(get16(a,p+2)<<16);}
 static void put32(byte[] a,int p,int number){
  for(int i=0;i<4;i++)a[p+i]=(byte)(number>>>(8*i));
 }
 static void put(Vault v,int n,String folder)throws IOException{
  v.receive(new ByteArrayInputStream(new byte[]{(byte)n}),"Item "+n+".jpg",folder,1);
 }
 static byte[] backup(Vault v,boolean ordinary)throws IOException{
  ByteArrayOutputStream bytes=new ByteArrayOutputStream();
  v.exportBackup(bytes,true,ordinary);
  return bytes.toByteArray();
 }
 static byte[] archive(String manifest)throws IOException{
  ByteArrayOutputStream bytes=new ByteArrayOutputStream();
  try(ZipOutputStream zip=new ZipOutputStream(bytes)){
   zip.putNextEntry(new ZipEntry("index.tsv"));zip.write(manifest.getBytes(StandardCharsets.UTF_8));zip.closeEntry();
   zip.putNextEntry(new ZipEntry("files/"+Vault.hex(Vault.digest().digest(new byte[]{1}))));zip.write(1);zip.closeEntry();
   zip.putNextEntry(new ZipEntry("complete"));zip.write(1);zip.closeEntry();
  }
  return bytes.toByteArray();
 }
 static void reject(Vault v,byte[] raw,String label)throws IOException{
  boolean bad=false;
  try{Vault.verifyBackup(new ByteArrayInputStream(raw),()->true,(d,t)->{});}catch(IOException e){bad=true;}
  check(bad,"verify / "+label);
  byte[] prior=Files.readAllBytes(v.index.toPath());
  Set<String> files=new TreeSet<>(Arrays.asList(v.store.list()));
  bad=false;
  try{v.importZip(new ByteArrayInputStream(raw));}catch(IOException e){bad=true;}
  check(bad,"restore / "+label);
  check(Arrays.equals(prior,Files.readAllBytes(v.index.toPath()))&&
    files.equals(new TreeSet<>(Arrays.asList(v.store.list())))&&v.tmp.list().length==0,"restore touched data / "+label);
 }
 static String repeated(String s,int count){StringBuilder out=new StringBuilder();for(int i=0;i<count;i++)out.append(s);return out.toString();}
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory(Paths.get(args[0]),"data-edges-").toFile();
  Vault v=new Vault(new File(root,"ordinary"));
  put(v,1,"一/乙");put(v,2,"二");put(v,3,"三");put(v,4,"一/甲");
  v.arrange("",Arrays.asList("二","三","一"),Collections.singleton("二"));
  v.arrange("一",Arrays.asList("一/乙","一/甲"),Collections.<String>emptySet());
  put(v,5,"private");v.privacy(new int[]{5},true);
  put(v,6,"trash");v.update("trash","",new int[]{6});
  byte[] archive=backup(v,true);
  Vault restored=new Vault(new File(root,"restored"));
  restored.importZip(new ByteArrayInputStream(archive));
  List<String> expected=new ArrayList<>(v.live().folders);
  expected.remove("private");expected.remove("trash");
  check(expected.equals(new ArrayList<>(restored.live().folders)),"ordinary ZIP changed sibling order: "+expected+" -> "+restored.live().folders);
  check(restored.live().pinned.contains("二"),"pin lost");
  check(restored.live().items.size()==4&&!restored.hasPrivate(),"ordinary ZIP privacy");
  Vault single=new Vault(new File(root,"single"));put(single,1,"hello");
  String manifest=new String(Vault.serialize(single.live()),StandardCharsets.UTF_8);
  byte[] raw=backup(single,false);
  int directory=get32(raw,raw.length-6);
  int file=directory+46+get16(raw,directory+28)+get16(raw,directory+30)+get16(raw,directory+32);
  int complete=file+46+get16(raw,file+28)+get16(raw,file+30)+get16(raw,file+32);
  int n=0;
  for(int pos:new int[]{directory+16,directory+24,file+10,file+16,file+20,file+42,complete+16,complete+24,complete+42}){
   byte[] changed=raw.clone();changed[pos]^=1;
   reject(new Vault(new File(root,"case-"+ ++n)),changed,"central field "+(pos-(pos<file?directory:pos<complete?file:complete))+" in "+(pos<file?"index":pos<complete?"file":"end"));
  }
  String[] cases={
   manifest.replace("\t0\t0\thello","\t0\t9\thello"),
   manifest.replace("\t0\t0\thello","\tX\t0\thello"),
   manifest.replace("\t2\nA","\t1000000000\nA"),
   manifest+"C\thello\t"+repeated("0",64)+"\n",
   manifest.replace("A\thello","A\thello\t3")
  };
  String[] labels={"trash flag","favorite flag","exhausted index","dangling cover","pin flag"};
  for(int i=0;i<cases.length;i++){
   if(manifest.equals(cases[i]))throw new AssertionError("bad fixture "+i);
   reject(new Vault(new File(root,"case-"+ ++n)),archive(cases[i]),labels[i]);
  }
  String veryLong=repeated("藏",159)+"🐬"+repeated("花",70)+".jpg";
  String cleaned=Vault.clean(veryLong);
  check(cleaned.equals(new String(cleaned.getBytes(StandardCharsets.UTF_8),StandardCharsets.UTF_8)),"filename split emoji");
  Vault unicode=new Vault(new File(root,"unicode"));
  unicode.receive(new ByteArrayInputStream(new byte[]{1}),veryLong,"",1);
  String before=unicode.snapshot(true,true);Vault reopened=new Vault(unicode.base);
  check(reopened.snapshot(true,true).equals(before),"name changed after restart");
  System.out.println("Data edge checks: "+passed+" passed, "+failures.size()+" failed");
  if(!failures.isEmpty())throw new AssertionError("See failures");
 }
}
