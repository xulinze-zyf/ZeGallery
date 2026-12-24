package app.shiguang.local;

import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

public class SafetyCheck {
 static void check(boolean good,String what){if(!good)throw new AssertionError(what);}
 interface Trial {void run()throws Exception;}
 static void rejected(Trial t,String reason)throws Exception{
  try{t.run();throw new AssertionError(reason);}catch(IOException expected){}
 }
 static ByteArrayInputStream stream(byte[] b){return new ByteArrayInputStream(b);}
 static Vault.Report verify(byte[] b)throws IOException{
  // A provider is free to return short reads, including in the middle of the end record.
  return Vault.verifyBackup(new FilterInputStream(stream(b)){
   public int read(byte[] b,int off,int n)throws IOException{return super.read(b,off,Math.min(n,127));}
  },()->true,(done,total)->check(done<=total,"progress"));
 }
 static Map<String,byte[]> read(byte[] zip)throws IOException{
  Map<String,byte[]> contents=new LinkedHashMap<>();
  try(ZipInputStream in=new ZipInputStream(stream(zip))){
   for(ZipEntry e;(e=in.getNextEntry())!=null;){
    ByteArrayOutputStream buf=new ByteArrayOutputStream();
    Vault.copy(in,buf,4<<20);contents.put(e.getName(),buf.toByteArray());
   }
  }
  return contents;
 }
 static byte[] repack(Map<String,byte[]> map)throws IOException{
  ByteArrayOutputStream raw=new ByteArrayOutputStream();
  try(ZipOutputStream out=new ZipOutputStream(raw)){
   for(Map.Entry<String,byte[]> e:map.entrySet()){
    out.putNextEntry(new ZipEntry(e.getKey()));out.write(e.getValue());out.closeEntry();
   }
  }
  return raw.toByteArray();
 }
 static void checkZip64(Path path)throws Exception{
  // Force the ZIP64 entry count without needing gigabytes on disk.
  Vault.Index index=new Vault.Index();
  for(int i=0;i<65534;i++){
   byte[] data={(byte)i,(byte)(i>>8)};
   index.add(new Vault.Item(i+1,Vault.hex(Vault.digest().digest(data)),"item.bin",0,2));
  }
  try(ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(path)))){
   zip.putNextEntry(new ZipEntry("index.tsv"));zip.write(Vault.serialize(index));zip.closeEntry();
   int i=0;
   for(Vault.Item item:index.items.values()){
    zip.putNextEntry(new ZipEntry("files/"+item.hash));zip.write(i);zip.write(i>>8);zip.closeEntry();i++;
   }
   zip.putNextEntry(new ZipEntry("complete"));zip.write(1);zip.closeEntry();
  }
 }
 static void largerThanHeap()throws Exception{
  byte[] block=new byte[65536];MessageDigest md=Vault.digest();
  for(int i=0;i<1536;i++)md.update(block);
  String key=Vault.hex(md.digest());
  Vault.Index index=new Vault.Index();index.add(new Vault.Item(1,key,"clip.mp4",0,96L<<20));
  ByteArrayOutputStream data=new ByteArrayOutputStream();
  try(ZipOutputStream zip=new ZipOutputStream(data)){
   zip.putNextEntry(new ZipEntry("index.tsv"));zip.write(Vault.serialize(index));zip.closeEntry();
   zip.putNextEntry(new ZipEntry("files/"+key));
   for(int i=0;i<1536;i++)zip.write(block);
   zip.closeEntry();zip.putNextEntry(new ZipEntry("complete"));zip.write(1);zip.closeEntry();
  }
  check(verify(data.toByteArray()).bytes==(96L<<20),"large payload");
  System.out.println("96 MiB synthetic entry verified with limited heap");
 }
 public static void main(String[] args)throws Exception{
  if(args.length>1&&args[1].equals("large")){largerThanHeap();return;}
  if(args.length>1&&args[1].equals("zip64")){
   Path path=Files.createTempFile(Paths.get(args[0]),"many-",".zip");
   try{
    checkZip64(path);
    try(InputStream in=Files.newInputStream(path)){
     Vault.Report report=Vault.verifyBackup(in,()->true,(d,t)->{});
     check(report.total==65534&&report.bytes==131068,"ZIP64");
    }
   }finally{Files.deleteIfExists(path);}
   System.out.println("ZIP64 with 65,536 directory entries passed");return;
  }
  if(args.length>1&&args[1].equals("legacy")){
   try(InputStream in=Files.newInputStream(Paths.get(args[0]))){
    check(Vault.verifyBackup(in,()->true,(d,t)->{}).total>0,"empty legacy ZIP");
   }
   return;
  }
  File root=Files.createTempDirectory(Paths.get(args[0]),"safety-").toFile();
  Vault db=new Vault(new File(root,"gallery"));
  String initial=db.revision();
  ByteArrayOutputStream empty=new ByteArrayOutputStream();db.exportZip(empty);
  check(verify(empty.toByteArray()).total==0,"empty ZIP");
  try(InputStream slow=new FilterInputStream(stream(empty.toByteArray())){
   public int read(byte[] b,int off,int n)throws IOException{return super.read(b,off,Math.min(n,1));}
  }){
   check(Vault.verifyBackup(slow,()->true,(d,t)->{}).total==0,"byte-by-byte provider");
  }
  rejected(()->db.exportBackup(new ByteArrayOutputStream(),false,true),"empty ordinary");
  Random random=new Random(51);
  byte[] big=new byte[2*1024*1024+5];random.nextBytes(big);
  db.receive(stream(big),"旅途.mp4","海岛/落日",big.length,"海滩");
  db.receive(stream(new byte[]{5,6,7}),"private.jpg","private-only",3,"private-tag");
  db.receive(stream(new byte[]{8}),"deleted.jpg","trash-only",1);
  db.receive(stream(new byte[]{9,10}),"hidden-trash.jpg","hidden-only",2);
  db.annotate(new int[]{2},"set","private-tag","hidden note","private-only",true);
  db.privacy(new int[]{2,4},true);db.update("trash","",new int[]{3,4});
  check(!initial.equals(db.revision())&&db.revision().equals(new Vault(db.base).revision()),"revision across restart");
  rejected(()->db.audit(false,()->true,(d,t)->{}),"private inspection without identity");
  rejected(()->db.exportBackup(new ByteArrayOutputStream(),false,false),"full export without identity");
  Vault.Report local=db.audit(true,()->true,(d,t)->{});
  check(local.total==4&&local.bytes==big.length+6L&&local.problems()==0,"local coverage");
  ByteArrayOutputStream out=new ByteArrayOutputStream();
  Vault.Report sent=db.exportBackup(out,true,false);
  byte[] zip=out.toByteArray();
  Vault.Report got=verify(zip);
  check(got.total==4&&got.bytes==local.bytes&&sent.revision.equals(db.revision()),"verification totals");
  check(sent.archive.equals(got.archive)&&got.archive.equals(Vault.hex(MessageDigest.getInstance("SHA-256").digest(zip))),"whole ZIP fingerprint");
  ByteArrayOutputStream normal=new ByteArrayOutputStream();
  db.exportBackup(normal,false,true);
  byte[] filtered=normal.toByteArray();
  check(verify(filtered).total==1&&!verify(filtered).archive.equals(sent.archive),"different export");
  Map<String,byte[]> names=read(filtered);
  check(names.size()==3&&names.containsKey("files/"+db.item(1).hash),"no hidden payload");
  Vault copy=new Vault(new File(root,"copy"));
  check(copy.importZip(stream(filtered))==1&&!copy.hasPrivate(),"filtered restore");
  String snapshot=copy.snapshot(true,true);
  check(!snapshot.contains("only")&&!snapshot.contains("private")&&!snapshot.contains("hidden")&&!snapshot.contains("deleted"),"metadata leaked");
  check(snapshot.contains("海岛/落日")&&snapshot.contains("海滩"),"ordinary classification lost");
  System.out.println("Read-only ZIP verification, short reads, fingerprint, private/trash exclusion and revision passed");

  byte[] tail=Arrays.copyOf(zip,zip.length-1),badCount=zip.clone();badCount[badCount.length-12]++;
  List<byte[]> bad=new ArrayList<>(Arrays.asList(new byte[0],new byte[]{1,2,3},tail,badCount,Arrays.copyOf(zip,zip.length-100),Arrays.copyOf(zip,zip.length/2)));
  int first=new String(zip,"ISO-8859-1").lastIndexOf("index.tsv");
  check(first>zip.length/2,"directory in fixture");
  byte[] renamed=zip.clone(),changed=zip.clone(),broken=zip.clone();
  renamed[first]='X';changed[first+9+24]^=1;broken[first-46]^=1;
  bad.add(renamed);bad.add(changed);bad.add(broken);
  Map<String,byte[]> map=read(zip);
  map.get("files/"+db.item(2).hash)[0]^=1;bad.add(repack(map)); // same size, fresh ZIP CRC
  map=read(zip);map.put("extra",new byte[]{1});bad.add(repack(map));
  map=read(zip);map.remove("complete");bad.add(repack(map));
  map=read(zip);map.put("index.tsv",new byte[]{7});bad.add(repack(map));
  Vault target=new Vault(new File(root,"new"));
  for(byte[] part:bad){
   rejected(()->verify(part),"accepted damaged ZIP");
   rejected(()->target.importZip(stream(part)),"restored damaged ZIP");
   check(target.item(1)==null&&target.tmp.list().length==0&&target.store.list().length==0,"partial restore");
  }
  int[] reads={0};
  rejected(()->Vault.verifyBackup(stream(zip),()->++reads[0]<6,(d,t)->{}),"ignored cancel");
  reads[0]=0;rejected(()->db.audit(true,()->++reads[0]<4,(d,t)->{}),"ignored local cancel");
  byte[] index=Files.readAllBytes(db.index.toPath());
  Files.write(db.original(db.item(2)).toPath(),new byte[]{4,3,2});
  Files.delete(db.original(db.item(3)).toPath());
  Files.write(db.original(db.item(1)).toPath(),new byte[]{1,2});
  Vault.Report fail=db.audit(true,()->true,(d,t)->{});
  check(fail.missing==1&&fail.damaged==2&&fail.issues.equals(Arrays.asList(1,3)),"diagnostics expose private ID or wrong counts");
  check(Arrays.equals(index,Files.readAllBytes(db.index.toPath()))&&!db.original(db.item(3)).exists(),"audit mutated gallery");
  check(db.importZip(stream(zip))==0&&db.audit(true,()->true,(d,t)->{}).problems()==0,"repair from full backup");
  String before=db.revision();
  db.annotate(new int[]{1},"set","新标签","注释");
  check(!db.revision().equals(before),"stale metadata still current");
  System.out.println(bad.size()+" invalid archives rejected by verify and restore, no partial writes, cancellation, safe diagnostics and repair passed");
 }
}
