package app.shiguang.local;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Close just a child test process between installing originals and publishing its index. */
public class InstallCheck {
 static final int HALT=73;
 static final byte[] ORIGINAL=bytes(0),EXISTING=bytes(-1),FOREIGN=bytes(-2);
 static byte[] bytes(int i){return ("generated-image-"+i).getBytes(StandardCharsets.UTF_8);}
 static String hash(byte[] b){return Vault.hex(Vault.digest().digest(b));}
 static void check(boolean pass,String msg){if(!pass)throw new AssertionError(msg);}
 static void crash(Path root,String type)throws Exception{
  Vault db=new Vault(root.toFile());
  Path first=db.store.toPath().resolve(hash(bytes(1)));
  Vault.CancelCheck stop=()->{if(Files.isRegularFile(first))Runtime.getRuntime().halt(HALT);};
  if(type.equals("import")){
   List<Vault.Staged> group=new ArrayList<>();
   for(int i=-1;i<=8;i++)group.add(db.stage(new ByteArrayInputStream(bytes(i)),i+".jpg",bytes(i).length));
   db.commitImports(group,"new","tag",stop);
  }else{
   Path source=Files.createDirectory(root.resolve("source")),files=Files.createDirectory(source.resolve("originals"));
   Vault.Index catalog=new Vault.Index();
   Set<String> staged=new LinkedHashSet<>();
   for(int i=-1;i<86;i++){
    byte[] data=bytes(i);String h=hash(data);
    Vault.Item it=new Vault.Item(i+2,h,i+".jpg",12000+i,data.length);
    it.albums.add("new");
    char[] note=new char[10000];Arrays.fill(note,'测');it.notes.add(new String(note));
    catalog.add(it);catalog.folders.add("new");
    if(type.equals("move")){Files.write(db.staged(h).toPath(),data);staged.add(h);}
    else Files.write(files.resolve(h),data);
   }
   if(type.equals("move"))db.mergeVerified(catalog,staged,stop);
   else{
    Files.write(source.resolve("index.tsv"),Vault.serialize(catalog));
    ByteArrayOutputStream zip=new ByteArrayOutputStream();
    new Vault(source.toFile()).exportZip(zip);
    Thread watcher=new Thread(()->{while(!Files.isRegularFile(first))Thread.yield();Runtime.getRuntime().halt(HALT);});
    watcher.setDaemon(true);watcher.start();
    db.importZip(new ByteArrayInputStream(zip.toByteArray()));
   }
  }
  throw new AssertionError("interruption was missed");
 }
 static boolean run(Path root,String type)throws Exception{
  Vault db=new Vault(root.toFile());
  db.receive(new ByteArrayInputStream(ORIGINAL),"kept.jpg","kept",ORIGINAL.length);
  db.privacy(new int[]{1},true);
  Files.delete(db.original(db.item(1)).toPath());
  for(byte[] keep:new byte[][]{EXISTING,FOREIGN})Files.write(db.store.toPath().resolve(hash(keep)),keep);
  String old=db.revision();
  Process p=new ProcessBuilder(Paths.get(System.getProperty("java.home"),"bin","java").toString(),
    "-Xmx160m","-cp",System.getProperty("java.class.path"),InstallCheck.class.getName(),root.toString(),type).inheritIO().start();
  check(p.waitFor(45,TimeUnit.SECONDS)&&p.exitValue()==HALT,"interruption failed for "+type);
  int before=db.store.list().length-3;
  db=new Vault(root.toFile());
  check(old.equals(db.revision())&&db.item(1).hidden&&!db.live().folders.contains("new"),"unexpected partial publication");
  for(byte[] keep:new byte[][]{EXISTING,FOREIGN,ORIGINAL})
   check(Arrays.equals(keep,Files.readAllBytes(db.store.toPath().resolve(hash(keep)))),"pre-existing or repaired original not retained");
  int after=db.store.list().length-3;
  boolean canResume=!type.equals("move")||db.staged(hash(bytes(1))).isFile()&&Arrays.equals(bytes(1),Files.readAllBytes(db.staged(hash(bytes(1))).toPath()));
  System.out.println(type+" uncommitted originals at restart: "+before+" -> "+after+"; cache intact: "+canResume);
  return before>0&&after==0&&canResume&&db.tmp.list().length==0;
 }
 public static void main(String[] args)throws Exception{
  if(args.length==2){crash(Paths.get(args[0]),args[1]);return;}
  int failed=0;
  for(String type:new String[]{"import","zip","move"}){
   Path root=Files.createTempDirectory(Paths.get(args[0]),"install-"+type+"-");
   if(!run(root,type))failed++;
  }
  if(failed>0)throw new AssertionError(failed+" interrupted installs leaked content");
  System.out.println("Interrupted direct import, ZIP merge and migration retained private repairs, unrelated files and resumable parts");
 }
}
