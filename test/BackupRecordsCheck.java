package app.shiguang.local;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Valid ZIP containers can still contain contradictory or unreadable gallery records. */
public class BackupRecordsCheck {
 static final List<String> issues=new ArrayList<>();
 static int tested;
 static void reject(Vault db,String what,String records)throws Exception{
  byte[] archive=DataEdgeCheck.archive(records);
  String previous=db.revision();
  boolean verified=false,merged=false;
  try{Vault.verifyBackup(new ByteArrayInputStream(archive),()->true,(n,m)->{});verified=true;}catch(IOException expected){}
  try{db.importZip(new ByteArrayInputStream(archive));merged=true;}catch(IOException expected){}
  if(verified||merged||!previous.equals(db.revision())||!previous.equals(new Vault(db.base).revision())
    ||db.tmp.listFiles().length!=0||db.store.listFiles().length!=1)issues.add(what);
  tested++;
 }
 static void originalChanged(File root)throws Exception{
  Vault from=new Vault(new File(root,"source")),to=new Vault(new File(root,"reused"));
  byte[] data=MoveCheck.data(27,300013);
  MoveCheck.add(from,data,"first.jpg","旅行");MoveCheck.add(to,data,"first.jpg","手机");
  MoveCheck.add(from,MoveCheck.data(1723,260001),"next.jpg","桌面");
  String before=to.revision();
  byte[] good=DataEdgeCheck.backup(from,false);
  boolean[] damaged={false};
  try(InputStream input=new FilterInputStream(new ByteArrayInputStream(good)){
   @Override public int read(byte[] b,int off,int len)throws IOException{
    if(!damaged[0]&&to.tmp.listFiles().length>0){
     Files.write(to.original(to.item(1)).toPath(),MoveCheck.data(3,data.length));
     damaged[0]=true;
    }
    return super.read(b,off,Math.min(8192,len));
   }
  }){
   try{to.importZip(input);issues.add("changed reused ZIP original accepted");}catch(IOException expected){}
  }
  if(!damaged[0])throw new AssertionError("fault not exercised");
  if(!before.equals(to.revision())||to.store.listFiles().length!=1||to.tmp.listFiles().length!=0)issues.add("ZIP committed after original changed");
  to.importZip(new ByteArrayInputStream(good));
  Vault reopened=new Vault(to.base);
  if(!Arrays.equals(data,Files.readAllBytes(reopened.original(reopened.item(1)).toPath()))||
    reopened.live().items.size()!=2||!reopened.item(1).albums.contains("旅行"))throw new AssertionError("bad retry");
 }
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory(Paths.get(args[0]),"records-").toFile();
  String digest=Vault.hex(Vault.digest().digest(new byte[]{1})),a="A\tTrip\n",h="Shiguang/3\t2\n";
  String row="F\t1\t"+digest+"\tflower.jpg\t1770000000000\t1\t0\t0",item=row+"\tTrip\n",ok=h+a+item;
  String tag="T\t1\tblue\n",hide="H\t1\n",note="N\t1\tRose\n",cover="C\tTrip\t"+digest+"\n";
  Map<String,String> cases=new LinkedHashMap<>();
  cases.put("empty directory",h+"A\t%20\n"+item);
  cases.put("empty membership",h+a+row+"\t%20\n");
  cases.put("trailing delimiter",h+a+item.replace("Trip\n","Trip\t\n"));
  cases.put("duplicate membership",h+a+row+"\tTrip\tTrip\n");
  cases.put("duplicate album and pin",h+a+"A\tTrip\t1\n"+item);
  cases.put("duplicate hidden",ok+hide+hide);
  cases.put("duplicate cover",ok+cover+cover);
  cases.put("extra cover field",ok+cover.replace("\n","\textra\n"));
  cases.put("duplicate note",ok+note+note);
  cases.put("duplicate tag",ok+tag+tag);
  cases.put("empty filename",ok.replace("flower.jpg","%20"));
  cases.put("empty tag",ok+"T\t1\t%2C\n");
  cases.put("malformed encoded tag",ok+"T\t1\t%FF\n");
  cases.put("malformed encoded note",ok+"N\t1\t%E7%8C\n");
  cases.put("malformed encoded name",ok.replace("flower","%C0%AF"));
  cases.put("malformed encoded folder",ok.replace("Trip","%80"));
  cases.put("split UTF-8 sequence",ok+"N\t1\t%EF%BF%BD+%FF\n");
  cases.put("wrong next number",ok.replace("/3\t2","/3\t1"));
  for(Map.Entry<String,String> test:cases.entrySet()){
   Vault v=new Vault(new File(root,"case-"+tested));DataEdgeCheck.put(v,2,"本机");
   reject(v,test.getKey(),test.getValue());
  }
  String valid="猫😀+100% 雨\n\uFFFD";
  Vault db=new Vault(new File(root,"valid"));
  byte[] zip=DataEdgeCheck.archive(ok+tag+hide+cover+note+"N\t1\t"+Vault.enc(valid)+"\n");
  Vault.verifyBackup(new ByteArrayInputStream(zip),()->true,(n,m)->{});
  db.importZip(new ByteArrayInputStream(zip));
  db=new Vault(db.base);
  if(!db.item(1).hidden||!db.item(1).note().equals("Rose\n\n"+valid)||!db.item(1).tags.contains("blue"))throw new AssertionError("lossy UTF-8");
  String before=db.revision();
  try{db.annotate(new int[]{1},"set","rose","bad\ud800");issues.add("broken surrogate written");}catch(IOException expected){}
  if(!db.revision().equals(before)||!new Vault(db.base).revision().equals(before))issues.add("broken surrogate modified saved note");
  originalChanged(root);
  if(!issues.isEmpty())throw new AssertionError(issues);
  System.out.println(tested+" malformed ZIP catalogs rejected on both paths, on-disk state unchanged. Valid Unicode, past notes, private item and damaged-original retry passed.");
 }
}
