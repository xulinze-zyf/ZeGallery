package app.shiguang.local;

import java.io.*;
import java.net.InetAddress;
import java.nio.file.*;
import java.util.*;

/** Simulate a storage failure after a successful input read. Only touches fresh test directories. */
public class StagingCheck {
 static int passed,failed;
 static void check(boolean ok,String label){
  if(ok)passed++;
  else{System.err.println("FAILED "+label);failed++;}
 }
 static final byte[] DATA=new byte[350001];
 static {new Random(20261227).nextBytes(DATA);}
 static void damage(File f,int mode)throws IOException{
  if(mode==0)Files.delete(f.toPath());
  else try(RandomAccessFile out=new RandomAccessFile(f,"rw")){
   if(mode==1)out.setLength(15);
   else{out.seek(7);out.write(DATA[7]^2);}
  }
 }
 static File temp(Vault db,String prefix){
  File[] files=db.tmp.listFiles((dir,name)->name.startsWith(prefix));
  if(files==null||files.length!=1)throw new AssertionError("Expected one stage");
  return files[0];
 }
 static void pc(File root,int mode)throws Exception{
  Vault db=new Vault(new File(root,"pc-"+mode));
  Transfer t=new Transfer(InetAddress.getByName("127.0.0.1"),db,new byte[0],"",false,()->{});
  Map<String,String> q=new HashMap<>();
  q.put("uid","examplephoto");q.put("name","photo.jpg");q.put("total",""+DATA.length);
  try{
   int cut=69000;
   q.put("start","0");
   t.part(new ByteArrayInputStream(DATA),cut,q,"test");
   damage(temp(db,"lan"),mode);
   q.put("start",""+cut);
   boolean rejected=false;
   try{
    String reply=t.part(new ByteArrayInputStream(DATA,cut,DATA.length-cut),DATA.length-cut,q,"test");
    rejected=reply.equals("{\"next\":0}");
   }catch(IOException expected){rejected=true;}
   check(rejected&&db.item(1)==null&&t.received==0,"PC must not report success with a damaged temporary file "+mode);
   q.put("start","0");
   String reply=t.part(new ByteArrayInputStream(DATA),DATA.length,q,"test");
   check(reply.contains("\"done\":true")&&Arrays.equals(DATA,Files.readAllBytes(db.original(db.item(1)).toPath())),
         "PC retry must publish the complete original "+mode);
   check(db.tmp.listFiles().length==0,"no PC scratch left "+mode);
  }finally{t.close();}
 }
 static void move(Vault from,File root)throws Exception{
  Vault db=new Vault(new File(root,"move"));
  Vault.Index incoming=from.live();
  for(Vault.Item it:incoming.items.values())Files.copy(from.original(it).toPath(),db.staged(it.hash).toPath());
  Vault.Item it=from.item(1);damage(db.staged(it.hash),2);
  boolean rejected=false;
  try{db.mergeVerified(incoming,incoming.byHash.keySet(),()->{});}catch(IOException expected){rejected=true;}
  check(rejected&&db.live().items.isEmpty()&&db.store.listFiles().length==0,"same-size damaged phone move");
  Files.copy(from.original(it).toPath(),db.staged(it.hash).toPath(),StandardCopyOption.REPLACE_EXISTING);
  for(Vault.Item item:incoming.items.values())if(!db.staged(item.hash).exists())
    Files.copy(from.original(item).toPath(),db.staged(item.hash).toPath());
  db.mergeVerified(incoming,incoming.byHash.keySet(),()->{});
  check(Arrays.equals(DATA,Files.readAllBytes(db.original(db.item(1)).toPath())),"move retry");
 }
 static void restore(Vault from,File root)throws Exception{
  ByteArrayOutputStream dest=new ByteArrayOutputStream();from.exportZip(dest);
  Vault db=new Vault(new File(root,"restore"));
  // Alter the completed first stage when the ZIP reader reaches the next entry.
  boolean[] changed={false};
  InputStream in=new FilterInputStream(new ByteArrayInputStream(dest.toByteArray())){
   public int read(byte[] b,int off,int len)throws IOException{
    if(!changed[0]){
     for(File f:db.tmp.listFiles())if(f.length()==DATA.length){
      damage(f,2);changed[0]=true;break;
     }
    }
    return super.read(b,off,Math.min(len,8192));
   }
  };
  boolean rejected=false;
  try{db.importZip(in);}catch(IOException expected){rejected=true;}
  check(changed[0]&&rejected&&db.live().items.isEmpty()&&db.store.listFiles().length==0,"restore must recheck stage before committing");
  check(db.tmp.listFiles().length==0,"failed restore temp cleanup");
  db.importZip(new ByteArrayInputStream(dest.toByteArray()));
  check(Arrays.equals(DATA,Files.readAllBytes(db.original(db.item(1)).toPath())),"restore retry");
 }
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory(Paths.get(args[0]),"stages-").toFile();
  Vault from=new Vault(new File(root,"source"));
  from.receive(new ByteArrayInputStream(DATA),"first.png","Home",DATA.length);
  from.receive(new ByteArrayInputStream(DATA,7,DATA.length-7),"second.mp4","Home",DATA.length-7);
  for(int i=0;i<3;i++)pc(root,i);
  move(from,root);restore(from,root);
  System.out.println("Stage integrity checks: "+passed+" passed, "+failed+" failed");
  if(failed>0)throw new AssertionError("Staging failed");
 }
}
