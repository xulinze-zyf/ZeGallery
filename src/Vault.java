package app.shiguang.local;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import java.util.function.BooleanSupplier;

/** Immutable content addressed files. Write a complete replacement manifest before changing the live index. */
final class Vault {
 static final String VERSION="Shiguang/3";
 static final class Item {
  final int id;
  final String hash,name,type;
  final long created,size;
  final Set<String> albums=new LinkedHashSet<>();
  final Set<String> tags=new LinkedHashSet<>(),notes=new LinkedHashSet<>();
  String note(){return String.join("\n\n",notes);}
  void merge(Item src){
   albums.addAll(src.albums);liked|=src.liked;hidden|=src.hidden;tags.addAll(src.tags);notes.addAll(src.notes);
  }
  boolean liked,trash,hidden;
  Item(int id,String h,String n,long date,long size){this(id,h,n,date,size,kind(n));}
  Item(int id,String h,String n,long date,long size,String type){this.id=id;hash=h;name=n;created=date;this.size=size;this.type=type;}
 }
 static final class Index {
  String revision="";
  int next=1;
  final LinkedHashMap<Integer,Item> items=new LinkedHashMap<>();
  final LinkedHashSet<String> folders=new LinkedHashSet<>(),pinned=new LinkedHashSet<>();
  final LinkedHashMap<String,String> covers=new LinkedHashMap<>();
  final LinkedHashMap<String,LinkedHashSet<String>> orders=new LinkedHashMap<>();
  void normalize(){
   LinkedHashSet<String> tree=new LinkedHashSet<>();
   for(String folder:folders){
    for(int pos=folder.indexOf('/');pos>0;pos=folder.indexOf('/',pos+1))tree.add(folder.substring(0,pos));
    if(!folder.isEmpty())tree.add(folder);
   }
   folders.clear();folders.addAll(tree);pinned.retainAll(folders);
   Iterator<Map.Entry<String,LinkedHashSet<String>>> layouts=orders.entrySet().iterator();
   while(layouts.hasNext()){
    Map.Entry<String,LinkedHashSet<String>> e=layouts.next();
    e.getValue().removeIf(hash->{
     Item it=byHash.get(hash);
     return it==null||!it.albums.contains(e.getKey());
    });
    if(!folders.contains(e.getKey())||e.getValue().isEmpty())layouts.remove();
   }
   Iterator<Map.Entry<String,String>> itr=covers.entrySet().iterator();
   while(itr.hasNext()){
    Map.Entry<String,String> entry=itr.next();
    Item item=byHash.get(entry.getValue());
    if(item==null||!folders.contains(entry.getKey())||!item.albums.contains(entry.getKey()))itr.remove();
   }
  }
  void mergeOrders(Index source){
   for(Map.Entry<String,LinkedHashSet<String>> e:source.orders.entrySet())
    orders.computeIfAbsent(e.getKey(),key->new LinkedHashSet<>()).addAll(e.getValue());
  }
  void mergeCovers(Index source){
   pinned.addAll(source.pinned);
   mergeOrders(source);
   for(Map.Entry<String,String> e:source.covers.entrySet())if(!covers.containsKey(e.getKey()))covers.put(e.getKey(),e.getValue());
  }
  final HashMap<String,Item> byHash=new HashMap<>();
  void add(Item it){items.put(it.id,it);byHash.put(it.hash,it);next=Math.max(next,it.id+1);}
  void remove(Item it){items.remove(it.id);byHash.remove(it.hash);}
  // Only supplement a missing media suffix on a byte-identical duplicate.
  Item withMediaSuffix(Item local,String candidate){
   if(!local.type.equals("文件")||!candidate.startsWith(local.name+".")||
      candidate.lastIndexOf('.')!=local.name.length()||kind(candidate).equals("文件"))return local;
   Item fixed=new Item(local.id,local.hash,candidate,local.created,local.size);
   fixed.merge(local);fixed.trash=local.trash;
   add(fixed);return fixed;
  }
 }
 static final class Result {
  final Item item;
  final boolean duplicate;
  Result(Item i,boolean d){item=i;duplicate=d;}
 }
 static String quote(String s){
  StringBuilder b=new StringBuilder("\"");
  for(char c:s.toCharArray()){
   if(c=='"'||c=='\\')b.append('\\').append(c);
   else if(c<32||c==0x2028||c==0x2029||c=='<')b.append(String.format(Locale.ROOT,"\\u%04x",(int)c));
   else b.append(c);
  }
  return b.append('"').toString();
 }
 static String list(Collection<String> strings){
  StringBuilder b=new StringBuilder("[");
  for(String s:strings){if(b.length()>1)b.append(',');b.append(quote(s));}
  return b.append(']').toString();
 }
 static String kind(String name){
  String x=name.toLowerCase(Locale.ROOT);
  if(x.matches(".*\\.(jpg|jpeg|jpe|png|apng|gif|webp|heic|heif|avif|bmp|jfif)"))return "图片";
  if(x.matches(".*\\.(mp4|m4v|mov|mkv|webm|3gp|3gpp|avi|mpeg|mpg|ts)"))return "视频";
  if(x.matches(".*\\.(aac|mp3|m4a|wav|ogg|opus|flac|wma)"))return "音频";
  return "文件";
 }
 static String importName(String name,String extension){
  if(extension==null||!extension.matches("[a-zA-Z0-9]{1,16}")||!kind(name).equals("文件"))return name;
  String withSuffix=name+"."+extension;
  return name.contains(".")&&kind(withSuffix).equals("文件")?name:withSuffix;
 }
 static String clean(String raw){
  String name=raw.replaceAll("[\\p{Cntrl}\\\\/:*?\"<>|]","_").trim();
  if(name.length()>220)name=name.substring(0,160)+"_"+name.substring(name.length()-48);
  return name.isEmpty()||name.equals(".")||name.equals("..")?"未命名":name;
 }
 static String folder(String raw)throws IOException{
  raw=raw.trim();
  if(raw.isEmpty())return "";
  if(raw.length()>512)throw new IOException("收藏夹路径太长");
  StringBuilder b=new StringBuilder();
  for(String part:raw.replace('\\','/').split("/")){
   if(part.trim().isEmpty()||part.trim().equals(".")||part.trim().equals(".."))throw new IOException("请检查收藏夹名称");
   if(b.length()>0)b.append('/');
   b.append(clean(part));
  }
  if(b.length()==0)throw new IOException("收藏夹不能为空");
  return b.toString();
 }
 static String enc(String s)throws IOException{return URLEncoder.encode(s,"UTF-8");}
 static Set<String> labels(String value)throws IOException{
  Set<String> tokens=new LinkedHashSet<>();
  for(String raw:value.split("[,，、;；\\s\\u3000#＃]+")){
   if(raw.isEmpty())continue;
   if(raw.length()>48)throw new IOException("每个标签请控制在 48 个字符以内");
   tokens.add(raw);
  }
  return tokens;
 }
 static String dec(String s)throws IOException{return URLDecoder.decode(s,"UTF-8");}
 static String hex(byte[] data){
  StringBuilder x=new StringBuilder();
  for(byte b:data)x.append("0123456789abcdef".charAt((b>>4)&15)).append("0123456789abcdef".charAt(b&15));
  return x.toString();
 }
 static MessageDigest digest(){
  try{return MessageDigest.getInstance("SHA-256");}catch(Exception e){throw new IllegalStateException(e);}
 }
 static long copy(InputStream in,OutputStream out,long max)throws IOException{
  byte[] buf=new byte[65536];long total=0;
  for(int n;(n=in.read(buf))!=-1;){
   total+=n;if(total>max)throw new IOException("文件超过限制或空间不足");
   out.write(buf,0,n);
  }
  return total;
 }
 static void space(File dir,long bytes)throws IOException{
  if(bytes<0||bytes>dir.getUsableSpace()-16777216L)throw new IOException("手机存储空间不足");
 }
 final File base,store,tmp,index;
 private final File mirror;
 private volatile Index state;
 Vault(File base)throws IOException{
  this.base=base;store=new File(base,"originals");tmp=new File(base,"pending");index=new File(base,"index.tsv");
  for(File d:new File[]{base,store,tmp})if(!d.isDirectory()&&!d.mkdirs())throw new IOException("存储目录不可用");
  mirror=new File(base,"index.mirror");
  if(!index.exists()&&!mirror.exists()){
   String[] entries=store.list();
   if(entries==null||entries.length!=0)throw new IOException("原件仍在，但找不到资料库目录");
   save(new Index());
  }else{
   try{state=readLocal(index,mirror.isFile());}
   catch(IOException damaged){
    // This is a second copy of the same commit, never a previous privacy state.
    if(!mirror.isFile())throw damaged;
    Index recovered=readLocal(mirror,true);
    byte[] data=serialize(recovered);
    recovered.revision=hex(digest().digest(data));
    replaceLocal(index,data,seal(recovered.revision),null,false);
    state=recovered;
   }
  }
  File[] interrupted=tmp.listFiles();if(interrupted!=null)for(File f:interrupted)if(f.isFile())f.delete();
 }
 // The extra first-line field is only for local storage. ZIP and migration
 // continue to use the unmodified Shiguang/3 byte stream, including its header.
 private static Index readLocal(File file,boolean requireCheck)throws IOException{
  try(BufferedInputStream in=new BufferedInputStream(new FileInputStream(file))){
   StringBuilder line=new StringBuilder();
   for(int ch;(ch=in.read())!='\n';){
    if(ch<0||ch>127||line.length()>=128)throw new IOException("资料库目录头不完整");
    line.append((char)ch);
   }
   String[] fields=line.toString().split("\t",-1);
   boolean legacy=fields.length==2&&!requireCheck;
   if(!legacy&&(fields.length!=3||!fields[2].matches("sha256=[a-f0-9]{64}")))
    throw new IOException("资料库目录校验信息无效");
   byte[] header=(fields[0]+"\t"+fields[1]+"\n").getBytes(StandardCharsets.UTF_8);
   InputStream plain=new SequenceInputStream(new ByteArrayInputStream(header),in);
   MessageDigest md=digest();
   Index loaded=parse(new DigestInputStream(plain,md));
   loaded.revision=hex(md.digest());
   if(!legacy&&!fields[2].equals("sha256="+loaded.revision))throw new IOException("资料库目录校验失败");
   return loaded;
  }
 }
 static byte[] serialize(Index x)throws IOException{
  StringBuilder s=new StringBuilder(VERSION+"\t"+x.next+"\n");
  for(String folder:x.folders){
   s.append("A\t").append(enc(folder));
   Set<String> layout=x.orders.get(folder);
   if(x.pinned.contains(folder)||layout!=null)s.append(x.pinned.contains(folder)?"\t1":"\t0");
   if(layout!=null)for(String hash:layout)s.append('\t').append(x.byHash.get(hash).id);
   s.append('\n');
  }
  for(Item it:x.items.values()){
   s.append("F\t").append(it.id).append('\t').append(it.hash).append('\t').append(enc(it.name)).append('\t').append(it.created)
    .append('\t').append(it.size).append('\t').append(it.liked?1:0).append('\t').append(it.trash?1:0);
   for(String f:it.albums)s.append('\t').append(enc(f));
   s.append('\n');
   if(it.hidden)s.append("H\t").append(it.id).append('\n');
   for(String t:it.tags)s.append("T\t").append(it.id).append('\t').append(enc(t)).append('\n');
   for(String n:it.notes)s.append("N\t").append(it.id).append('\t').append(enc(n)).append('\n');
  }
  for(Map.Entry<String,String> c:x.covers.entrySet())
   s.append("C\t").append(enc(c.getKey())).append('\t').append(c.getValue()).append('\n');
  return s.toString().getBytes(StandardCharsets.UTF_8);
 }
 static Index parse(InputStream in)throws IOException{
  ByteArrayOutputStream bytes=new ByteArrayOutputStream();
  copy(in,bytes,32L<<20);
  Index x=new Index();
  try{
   BufferedReader r=new BufferedReader(new StringReader(bytes.toString("UTF-8")));
   String first=r.readLine();
   if(first==null||(!first.startsWith(VERSION+"\t")&&!first.startsWith("Shiguang/2\t")&&!first.startsWith("Shiguang/1\t")))throw new IOException("不支持的资料库版本");
   x.next=Integer.parseInt(first.split("\t")[1]);if(x.next<=0||x.next>1000000000)throw new IOException();
   Map<String,String[]> ordered=new LinkedHashMap<>();
   String line;
   while((line=r.readLine())!=null){
    String[] t=line.split("\t");
    if(t[0].equals("A")){
     String f=folder(dec(t[1]));x.folders.add(f);
     if(t.length>=3&&"1".equals(t[2]))x.pinned.add(f);
     if(t.length>3)ordered.put(f,t);
     continue;
    }
    if(t[0].equals("C")){
     if(!t[2].matches("[a-f0-9]{64}"))throw new IOException("无效封面");
     x.covers.put(folder(dec(t[1])),t[2]);continue;
    }
    if(t[0].equals("H")){
     Item ref=x.items.get(Integer.parseInt(t[1]));
     if(ref==null||t.length!=2)throw new IOException("隐私记录不完整");
     ref.hidden=true;continue;
    }
    if(t[0].equals("T")||t[0].equals("N")){
     Item ref=x.items.get(Integer.parseInt(t[1]));
     if(ref==null||t.length!=3)throw new IOException("缺少对应的原件");
     String value=dec(t[2]);
     if(t[0].equals("T"))ref.tags.addAll(labels(value));
     else if(!value.isEmpty())ref.notes.add(value);
     continue;
    }
    if(!t[0].equals("F")||!t[2].matches("[a-f0-9]{64}"))throw new IOException("目录损坏");
    Item it=new Item(Integer.parseInt(t[1]),t[2],clean(dec(t[3])),Long.parseLong(t[4]),Long.parseLong(t[5]));
    if(it.id<=0||it.id>=1000000000||it.size<0||x.items.containsKey(it.id)||x.byHash.containsKey(it.hash))throw new IOException("目录记录无效");
    it.liked=t[6].equals("1");it.trash=t[7].equals("1");
    for(int i=8;i<t.length;i++){String f=folder(dec(t[i]));it.albums.add(f);x.folders.add(f);}
    x.add(it);
   }
   for(Map.Entry<String,String[]> e:ordered.entrySet()){
    String[] fields=e.getValue();LinkedHashSet<String> layout=new LinkedHashSet<>();
    for(int i=3;i<fields.length;i++){
     Item it=x.items.get(Integer.parseInt(fields[i]));
     if(it==null||!it.albums.contains(e.getKey())||!layout.add(it.hash))throw new IOException("收藏夹排序记录无效");
    }
    x.orders.put(e.getKey(),layout);
   }
   x.normalize();return x;
  }catch(RuntimeException ex){throw new IOException("无法读取资料库");}
 }
 private Index edit(){
  Index x=new Index();x.next=state.next;x.folders.addAll(state.folders);x.pinned.addAll(state.pinned);x.covers.putAll(state.covers);x.mergeOrders(state);
  for(Item it:state.items.values()){
   Item copy=new Item(it.id,it.hash,it.name,it.created,it.size,it.type);
   copy.trash=it.trash;copy.merge(it);x.add(copy);
  }
  return x;
 }
 interface CancelCheck {void check()throws IOException;}
 private void save(Index x)throws IOException{save(x,null);}
 private void save(Index x,CancelCheck pending)throws IOException{
  x.normalize();
  byte[] data=serialize(x);
  if(data.length>(32L<<20))throw new IOException("资料库目录太大");
  x.revision=hex(digest().digest(data));
  byte[] checksum=seal(x.revision);
  replaceLocal(index,data,checksum,pending,true);
  state=x;
  // A failure here must not roll back already committed originals. A later save retries.
  try{replaceLocal(mirror,data,checksum,null,false);}catch(IOException ignored){}
 }
 private static byte[] seal(String revision){
  return ("\tsha256="+revision).getBytes(StandardCharsets.US_ASCII);
 }
 private void replaceLocal(File target,byte[] data,byte[] seal,CancelCheck pending,boolean invalidate)throws IOException{
  File fresh=new File(base,"index.new");
  int end=0;while(end<data.length&&data[end]!='\n')end++;
  try{
   try(FileOutputStream out=new FileOutputStream(fresh)){
    out.write(data,0,end);out.write(seal);out.write(data,end,data.length-end);
    out.getFD().sync();
   }
   if(pending!=null)pending.check();
   // Invalidate before publication so a crash can never restore a stale mirror.
   if(invalidate&&mirror.isFile())Files.delete(mirror.toPath());
   Files.move(fresh.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
  }finally{
   if(fresh.isFile())fresh.delete();
  }
 }
 synchronized Item item(int id){return state.items.get(id);}
 synchronized Item scopedItem(int id,boolean hidden){
  Item i=state.items.get(id);return i!=null&&i.hidden==hidden?i:null;
 }
 synchronized boolean hasPrivate(){
  for(Item it:state.items.values())if(it.hidden)return true;
  return false;
 }
 synchronized List<Item> publicImages(){
  List<Item> items=new ArrayList<>();
  for(Item it:state.items.values())if(!it.hidden&&!it.trash&&it.type.equals("图片"))items.add(it);
  return items;
 }
 synchronized void privacy(int[] ids,boolean hide)throws IOException{
  Index x=edit();
  if(ids.length==0)throw new IOException("请选择文件");
  for(int id:ids){
   Item it=x.items.get(id);
   if(it==null||it.trash||it.hidden==hide)throw new IOException("项目已改变，请重新选择");
   it.hidden=hide;
  }
  save(x);
 }
 synchronized void addFromPC(int id,String folder)throws IOException{
  Item it=scopedItem(id,false);
  if(it==null||it.trash)throw new IOException("文件不可用");
  update("add",folder,new int[]{id});
 }
 static String parent(String f){int i=f.lastIndexOf('/');return i<0?"":f.substring(0,i);}
 // The UI reads sibling order in reverse insertion order. Keep descendants with their parent.
 synchronized void arrange(String parent,List<String> order,Set<String> pins)throws IOException{
  Index x=edit();
  Map<String,List<String>> blocks=new LinkedHashMap<>();
  for(String path:x.folders)if(parent(path).equals(parent))blocks.put(path,new ArrayList<>());
  if(blocks.isEmpty()||blocks.size()!=order.size()||!blocks.keySet().equals(new HashSet<>(order))||!blocks.keySet().containsAll(pins))
   throw new IOException("收藏夹已变化，请重新排序");
  String prefix=parent.isEmpty()?"":parent+"/";
  List<String> rest=new ArrayList<>();int insertion=-1;
  for(String path:x.folders){
   if(!path.startsWith(prefix)){rest.add(path);continue;}
   if(insertion<0)insertion=rest.size();
   int slash=path.indexOf('/',prefix.length());
   blocks.get(slash<0?path:path.substring(0,slash)).add(path);
  }
  x.folders.clear();x.folders.addAll(rest.subList(0,insertion));
  for(int k=order.size()-1;k>=0;k--)x.folders.addAll(blocks.get(order.get(k)));
  x.folders.addAll(rest.subList(insertion,rest.size()));
  x.pinned.removeAll(order);x.pinned.addAll(pins);
  save(x);
 }
 synchronized Map<Long,Set<String>> imported(){
  Map<Long,Set<String>> matches=new HashMap<>();
  for(Item i:state.items.values()){
   if(i.trash||i.hidden)continue;
   File file=original(i);if(file.isFile()&&file.length()==i.size)
    matches.computeIfAbsent(i.size,k->new HashSet<>()).add(i.hash);
  }
  return matches;
 }
 static String movedPath(String path,String from,String to){
  if(!path.equals(from)&&!path.startsWith(from+"/"))return path;
  return to==null?"":to+path.substring(from.length());
 }
 synchronized String rename(String from,String raw)throws IOException{
  String name=folder(raw);
  if(!state.folders.contains(from)||name.length()==0)throw new IOException("请检查收藏夹名称");
  if(name.equals(from))return name;
  if(name.startsWith(from+"/"))throw new IOException("不能移到自己的子收藏夹中");
  if(state.folders.contains(name))throw new IOException("目标位置已有同名收藏夹");
  Index x=edit();Map<String,String> changed=new LinkedHashMap<>();
  for(String f:state.folders){
   String target=movedPath(f,from,name);
   if(!target.equals(f))changed.put(f,folder(target));
  }
  for(Map.Entry<String,String> e:changed.entrySet()){
   if(x.pinned.remove(e.getKey()))x.pinned.add(e.getValue());
   LinkedHashSet<String> order=x.orders.remove(e.getKey());if(order!=null)x.orders.put(e.getValue(),order);
   String cover=x.covers.remove(e.getKey());if(cover!=null)x.covers.put(e.getValue(),cover);
  }
  x.folders.clear();
  for(String path:state.folders)x.folders.add(changed.getOrDefault(path,path));
  for(Item it:x.items.values()){
   Set<String> replace=new LinkedHashSet<>();
   for(String f:it.albums)replace.add(changed.getOrDefault(f,f));
   it.albums.clear();it.albums.addAll(replace);
  }
  save(x);
  return name;
 }
 synchronized void annotate(int[] ids,String mode,String raw,String note)throws IOException{
  annotate(ids,mode,raw,note,"",false);
 }
 synchronized void annotate(int[] ids,String mode,String raw,String note,String album,boolean chooseCover)throws IOException{
  if(ids.length==0)throw new IOException("请选择要编辑的文件");
  if("set".equals(mode)&&ids.length!=1)throw new IOException("请单独编辑备注");
  Set<String> tags=labels(raw);Index x=edit();
  for(int id:ids){
   Item it=x.items.get(id);if(it==null||it.trash)throw new IOException("找不到文件");
   switch(mode){
    case "set":
     it.tags.clear();it.tags.addAll(tags);
     if(!it.note().equals(note)){
      if(note.length()>16000)throw new IOException("备注过长");
      it.notes.clear();if(!note.isEmpty())it.notes.add(note);
     }
     break;
    case "add":it.tags.addAll(tags);break;
    case "remove":it.tags.removeAll(tags);break;
    default:throw new IOException("请检查操作");
   }
   if(!album.isEmpty()){
    if(ids.length!=1||!it.albums.contains(album)||!(it.type.equals("图片")||it.type.equals("视频")))throw new IOException("请检查封面所属的收藏夹");
    if(chooseCover)x.covers.put(album,it.hash);
    else if(it.hash.equals(x.covers.get(album)))x.covers.remove(album);
   }
  }
  save(x);
 }
 synchronized Index live(){
  Index view=new Index();view.folders.addAll(state.folders);view.pinned.addAll(state.pinned);
  for(Item i:state.items.values())if(!i.trash)view.add(i);
  view.covers.putAll(state.covers);view.mergeOrders(state);view.normalize();
  return view;
 }
 File staged(String hash){return new File(base,"move-"+hash+".part");}
 synchronized long pendingMove(boolean clear){
  long bytes=0;File[] files=base.listFiles();if(files==null)return 0;
  for(File f:files)if(f.getName().matches("move-[0-9a-f]{64}[.]part")&&f.isFile()){
   if(!clear||!f.delete())bytes+=f.length();
  }
  return bytes;
 }
 synchronized int mergeVerified(Index incoming,Set<String> stagedFiles,CancelCheck pending)throws IOException{
  pending.check();
  Index x=edit();x.folders.addAll(incoming.folders);int count=0;
  for(Item i:incoming.items.values()){
   pending.check();
   if(i.trash)throw new IOException("不支持迁移回收站");
   File file=stagedFiles.contains(i.hash)?staged(i.hash):original(i);
   if(!file.isFile()||file.length()!=i.size)throw new IOException("文件有变化，请重新扫码");
   Item saved=x.byHash.get(i.hash);
   if(saved==null){saved=new Item(x.next,i.hash,i.name,i.created,i.size);x.add(saved);count++;}
   else if(saved.hidden==i.hidden)saved=x.withMediaSuffix(saved,i.name);
   saved.merge(i);saved.trash=false;
  }
  x.mergeCovers(incoming);
  List<String> moved=new ArrayList<>();
  try{
   for(String h:stagedFiles){
    pending.check();
    File from=staged(h),to=original(incoming.byHash.get(h));
    Files.move(from.toPath(),to.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    if(!state.byHash.containsKey(h))moved.add(h);
   }
   save(x,pending);return count;
  }catch(IOException e){
   for(String h:moved)try{
    Files.move(original(incoming.byHash.get(h)).toPath(),staged(h).toPath(),StandardCopyOption.ATOMIC_MOVE);
   }catch(IOException rollback){e.addSuppressed(rollback);}
   throw e;
  }
 }
 File original(Item it){return new File(store,it.hash);}
 private static boolean matches(InputStream in,String hash,long size,BooleanSupplier active)throws IOException{
  return matches(in,hash,size,active,new byte[131072]);
 }
 private static boolean matches(InputStream in,String hash,long size,BooleanSupplier active,byte[] block)throws IOException{
  MessageDigest md=digest();long count=0;
  for(int n;active.getAsBoolean()&&(n=in.read(block))!=-1;){
   count+=n;if(count>size)return false;md.update(block,0,n);
  }
  return active.getAsBoolean()&&count==size&&hex(md.digest()).equals(hash);
 }
 private boolean verified(File file,String hash,long size)throws IOException{
  if(!file.isFile()||file.length()!=size)return false;
  try(InputStream in=new FileInputStream(file)){return matches(in,hash,size,()->true);}
 }
 // Verify and rewind the same file descriptor before publishing a copy or an HTTP response.
 FileInputStream openVerified(Item item,BooleanSupplier active)throws IOException{
  if(item==null)throw new IOException("文件已改变，请重新选择");
  File file=original(item);
  if(!file.isFile()||file.length()!=item.size)throw new IOException("找不到完整的原件，请检查备份");
  FileInputStream in=new FileInputStream(file);
  try{
   if(!matches(in,item.hash,item.size,active))throw new IOException("原件校验失败，请检查备份或重新导入");
   in.getChannel().position(0);return in;
  }catch(IOException|RuntimeException|Error ex){in.close();throw ex;}
 }
 boolean hasVerifiedCopy(String hash,BooleanSupplier active)throws IOException{
  Item item;
  synchronized(this){item=state.byHash.get(hash);}
  if(item==null||item.hidden||item.trash||!active.getAsBoolean())return false;
  try(InputStream checked=openVerified(item,active)){
   Item current=scopedItem(item.id,false);
   return active.getAsBoolean()&&current!=null&&!current.trash&&current.hash.equals(hash);
  }
 }
 synchronized String snapshot(boolean includeItems,boolean local){return snapshot(includeItems,local,false);}
 synchronized String snapshot(boolean includeItems,boolean local,boolean hidden){
  if(!local&&hidden)throw new IllegalArgumentException();
  StringBuilder b=new StringBuilder("{\"folders\":").append(list(state.folders));
  if(local){
   if(!state.pinned.isEmpty())b.append(",\"pinned\":").append(list(state.pinned));
   if(!hidden&&!state.orders.isEmpty()){
    StringBuilder layouts=new StringBuilder();
    for(Map.Entry<String,LinkedHashSet<String>> entry:state.orders.entrySet()){
     StringBuilder ids=new StringBuilder();
     for(String hash:entry.getValue()){
      Item it=state.byHash.get(hash);
      if(it==null||it.hidden||it.trash)continue;
      if(ids.length()>0)ids.append(',');
      ids.append(it.id);
     }
     if(ids.length()==0)continue;
     if(layouts.length()>0)layouts.append(',');
     layouts.append('[').append(quote(entry.getKey())).append(",[").append(ids).append("]]");
    }
    if(layouts.length()>0)b.append(",\"orders\":[").append(layouts).append(']');
   }
   b.append(",\"covers\":[");boolean comma=false;
   for(Map.Entry<String,String> c:state.covers.entrySet()){
    Item it=state.byHash.get(c.getValue());if(it==null||it.trash||it.hidden!=hidden)continue;
    if(comma)b.append(',');comma=true;
    b.append('[').append(quote(c.getKey())).append(',').append(it.id).append(']');
   }
   b.append(']');
  }
  b.append(",\"items\":[");
  if(includeItems)for(Item i:state.items.values()){
   if(i.hidden!=hidden||!local&&i.trash)continue;
   if(b.charAt(b.length()-1)!='[')b.append(',');
   b.append("{\"id\":").append(i.id).append(",\"name\":").append(quote(i.name)).append(",\"type\":").append(quote(i.type))
    .append(",\"time\":").append(i.created).append(",\"size\":").append(i.size).append(",\"liked\":").append(i.liked)
    .append(",\"trash\":").append(i.trash).append(",\"albums\":").append(list(i.albums));
   if(local)b.append(",\"tags\":").append(list(i.tags)).append(",\"note\":").append(quote(i.note()));
   b.append('}');
  }
  return b.append("]}").toString();
 }
 // Hash large videos off the gallery lock. Recheck scope before publishing the recovered items.
 private void restore(int[] ids)throws IOException{
  List<Item> good=new ArrayList<>();
  for(int id:ids){
   Item item=item(id);
   if(item==null||!item.trash)throw new IOException("回收站已变化，请重新选择");
   try{if(verified(original(item),item.hash,item.size))good.add(item);}
   catch(IOException unreadable){/* Keep this entry available for repair. */}
  }
  if(!good.isEmpty())synchronized(this){
   Index x=edit();
   for(Item prior:good){
    Item live=x.items.get(prior.id);
    if(live==null||!live.trash||live.hidden!=prior.hidden||!live.hash.equals(prior.hash))
     throw new IOException("回收站已变化，请重新选择");
    live.trash=false;
   }
   save(x);
  }
  int left=ids.length-good.size();
  if(left>0)throw new IOException((good.isEmpty()?"":"已恢复 "+good.size()+" 项，")+left+" 项原件未通过校验，仍在回收站，请检查备份");
 }
 void update(String op,String name,int[] ids)throws IOException{
  if(op.equals("restore"))restore(ids);else updateIndex(op,name,ids);
 }
 private synchronized void updateIndex(String op,String name,int[] ids)throws IOException{
  String f=folder(name);
  Index x=edit();List<Item> remove=new ArrayList<>();
  if(op.equals("order")){
   if(!x.folders.contains(f))throw new IOException("找不到该收藏夹");
   if(ids.length==0)x.orders.remove(f);
   else{
    LinkedHashSet<String> order=new LinkedHashSet<>();
    for(int id:ids){
     Item it=x.items.get(id);
     if(it==null||it.hidden||it.trash||!it.albums.contains(f)||!order.add(it.hash))
      throw new IOException("收藏夹内容已变化，请重新排序");
    }
    for(Item it:x.items.values())if(!it.hidden&&!it.trash&&it.albums.contains(f)&&!order.contains(it.hash))
     throw new IOException("收藏夹内容已变化，请重新排序");
    // Retain ranks for temporarily unavailable items, without revealing them in snapshots.
    Set<String> previous=x.orders.get(f);
    if(previous!=null){
     Iterator<String> visible=order.iterator();
     LinkedHashSet<String> merged=new LinkedHashSet<>();
     for(String hash:previous){
      Item it=x.byHash.get(hash);
      if(it.trash||it.hidden)merged.add(hash);
      else if(visible.hasNext())merged.add(visible.next());
     }
     while(visible.hasNext())merged.add(visible.next());
     order=merged;
    }
    x.orders.put(f,order);
   }
   save(x);return;
  }
  if(op.equals("fileOne")||op.equals("undoFile")){
   Item it=ids.length==1?x.items.get(ids[0]):null;
   boolean assign=op.equals("fileOne");
   if(it==null||it.hidden||it.trash||f.isEmpty()||assign==it.albums.contains(f))
    throw new IOException("项目已变化，请重新打开快速整理");
   if(assign){x.folders.add(f);it.albums.add(f);}else it.albums.remove(f);
   save(x);return;
  }
  if(op.equals("make")||op.equals("add")){
   if(f.isEmpty())throw new IOException("需要收藏夹名称");
   x.folders.add(f);
  }
  if(op.equals("drop")){
   for(String child:x.folders)if(child.startsWith(f+"/"))throw new IOException("请先移出子收藏夹");
   x.folders.remove(f);for(Item i:x.items.values())i.albums.remove(f);
  }
  if(op.equals("cover")){
   Item it=ids.length==1?x.items.get(ids[0]):null;
   if(it==null||it.trash||!it.albums.contains(f)||!(it.type.equals("图片")||it.type.equals("视频")))throw new IOException("请选择此收藏夹内的图片或视频");
   x.covers.put(f,it.hash);
  }
  if(op.equals("uncover"))x.covers.remove(f);
  for(int id:ids){
   Item i=x.items.get(id);
   if(op.equals("purge")&&(i==null||!i.trash))throw new IOException("回收站已变化，请重新选择");
   if(i==null)continue;
   switch(op){
    case "add":i.albums.add(f);break;
    case "remove":i.albums.remove(f);break;
    case "love":i.liked=true;break;
    case "unlove":i.liked=false;break;
    case "trash":i.trash=true;break;
    case "purge":remove.add(i);x.remove(i);break;
   }
  }
  Index previous=state;
  save(x);
  // Commit the smaller index before unlinking originals. If storage refuses a
  // deletion, retain that item's original trash metadata so it can be retried.
  int failed=0;
  for(Item item:remove){
   Path path=original(item).toPath();
   try{
    if(Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS))Files.deleteIfExists(path);
    else if(!Files.notExists(path,LinkOption.NOFOLLOW_LINKS)){failed++;continue;}
    previous.remove(item);
   }catch(IOException|SecurityException error){failed++;}
  }
  if(failed>0){
   save(previous);
   throw new IOException("有 "+failed+" 项未能删除，已保留在回收站中，请重试");
  }
 }
 Result receive(InputStream in,String name,String folder,long size)throws IOException{return receive(in,name,folder,size,"");}
 Result receive(InputStream in,String name,String folder,long size,String tags)throws IOException{
  if(size>=0)space(tmp,size);
  File file=File.createTempFile("import",".part",tmp);
  try{
   MessageDigest md=digest();
   try(FileOutputStream out=new FileOutputStream(file)){
    long n=copy(in,new DigestOutputStream(out,md),tmp.getUsableSpace()-16777216);
    if(size>=0&&size!=n)throw new IOException("原文件未完整读取");
    out.getFD().sync();
   }
   return commit(file,hex(md.digest()),name,folder,tags);
  }finally{file.delete();}
 }
 synchronized Result commit(File f,String hash,String name,String folder)throws IOException{
  return commit(f,hash,name,folder,"");
 }
 synchronized Result commit(File f,String hash,String name,String folder,String tags)throws IOException{
  String path=folder(folder);Index x=edit();
  Item i=x.byHash.get(hash);boolean dupe=i!=null;
  if(i==null){i=new Item(x.next,hash,clean(name),System.currentTimeMillis(),f.length());x.add(i);}
  // A normal import must never expose, relabel or restore a private original.
  if(i.hidden){
   File dest=original(i);
   if(!verified(dest,hash,f.length()))Files.move(f.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
   return new Result(i,true);
  }
  if(dupe)i=x.withMediaSuffix(i,clean(name));
  i.trash=false;
  i.tags.addAll(labels(tags));
  if(!path.isEmpty()){x.folders.add(path);i.albums.add(path);}
  File dest=original(i);
  boolean created=!dest.isFile();
  if(created||!verified(dest,hash,f.length()))Files.move(f.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
  try{save(x);}catch(IOException e){if(created&&!dupe)dest.delete();throw e;}
  return new Result(i,dupe);
 }
 interface CopyTarget {OutputStream open()throws IOException;}
 void writeOriginal(Item item,CopyTarget target)throws IOException{
  try(InputStream in=openVerified(item,()->true);OutputStream out=target.open()){
   if(out==null)throw new IOException("无法写入");
   if(copy(in,out,item.size)!=item.size)throw new IOException("原件未完整读取");
  }
 }
 private void writeZipOriginal(Item item,OutputStream out)throws IOException{
  if(item==null)throw new IOException("文件已改变，请重新选择");
  File file=original(item);
  if(!file.isFile()||file.length()!=item.size)throw new IOException("找不到完整的原件，请检查备份");
  MessageDigest md=digest();
  try(InputStream in=new DigestInputStream(new FileInputStream(file),md)){
   if(copy(in,out,item.size)!=item.size||!hex(md.digest()).equals(item.hash))
    throw new IOException("原件校验失败，请勿使用此次导出的文件");
  }
 }
 // Reports contain only ordinary item IDs for on-screen diagnostics, never private names.
 interface Progress {void update(int checked,int total);}
 static final class Report {
  final String revision;
  final int total;
  final List<Integer> issues=new ArrayList<>();
  int missing,damaged,unreadable;
  long bytes;
  String archive="";
  Report(Index snapshot){revision=snapshot.revision;total=snapshot.items.size();}
  void issue(Item item){if(!item.hidden&&issues.size()<10)issues.add(item.id);}
  int problems(){return missing+damaged+unreadable;}
 }
 String revision(){return state.revision;}
 private static void checkActive(BooleanSupplier active)throws IOException{
  if(!active.getAsBoolean())throw new InterruptedIOException("已取消检查");
 }
 Report audit(boolean authorized,BooleanSupplier active,Progress progress)throws IOException{
  Index snapshot;
  synchronized(this){
   if(!authorized&&hasPrivate())throw new IOException("请先验证身份");
   snapshot=state;
  }
  // Every edit publishes a new Index. Hashing long videos need not block readers.
  Report report=new Report(snapshot);
  byte[] block=new byte[131072];
  int checked=0;progress.update(0,report.total);
  for(Item item:snapshot.items.values()){
   checkActive(active);
   File file=original(item);
   try{
    if(!file.isFile()){report.missing++;report.issue(item);}
    else try(InputStream in=new FileInputStream(file)){
     if(file.length()!=item.size||!matches(in,item.hash,item.size,active,block)){
      report.damaged++;report.issue(item);
     }else report.bytes+=item.size;
    }
   }catch(IOException|SecurityException ex){report.unreadable++;report.issue(item);}
   checkActive(active);
   progress.update(++checked,report.total);
  }
  checkActive(active);
  if(state!=snapshot)throw new IOException("检查期间图库有变化，请重新检查");
  return report;
 }
 // Only referenced folders and their ancestors may leave the device in this mode.
 private Index ordinaryBackup()throws IOException{
  Index view=new Index();
  for(Item it:state.items.values())if(!it.hidden&&!it.trash){
   view.add(it);view.folders.addAll(it.albums);
  }
  if(view.items.isEmpty())throw new IOException("普通图库暂无可备份的原件");
  view.mergeCovers(state);view.normalize();
  return view;
 }
 synchronized void exportZip(OutputStream target)throws IOException{exportZip(target,true);}
 synchronized void exportZip(OutputStream target,boolean includePrivate)throws IOException{
  exportBackup(target,includePrivate,false);
 }
 synchronized Report exportBackup(OutputStream target,boolean authorized,boolean ordinary)throws IOException{
  if(!ordinary&&!authorized&&hasPrivate())throw new IOException("请重新验证后导出完整备份");
  Index snapshot=ordinary?ordinaryBackup():state;
  MessageDigest md=digest();
  Report report=new Report(snapshot);
  try(ZipOutputStream out=new ZipOutputStream(new BufferedOutputStream(new DigestOutputStream(target,md)))){
   out.setLevel(0);out.putNextEntry(new ZipEntry("index.tsv"));out.write(serialize(snapshot));out.closeEntry();
   for(Item item:snapshot.items.values()){
    out.putNextEntry(new ZipEntry("files/"+item.hash));
    writeZipOriginal(item,out);
    out.closeEntry();report.bytes+=item.size;
   }
   out.putNextEntry(new ZipEntry("complete"));out.write(1);out.closeEntry();
  }
  report.archive=hex(md.digest());
  return report;
 }
 // ZipInputStream stops at the last local entry, even if the ZIP directory was cut off.
 // Retain a small raw tail (including read-ahead) and require the end record of our
 // single-volume, comment-free ZIP or ZIP64 export. No second copy on the phone.
 private static final class Archive extends FilterInputStream {
  private final byte[] one=new byte[1],window=new byte[131072];
  private final BooleanSupplier active;
  private final MessageDigest md;
  private long length;
  Archive(InputStream in,BooleanSupplier active,MessageDigest md){
   super(in);this.active=active;this.md=md;
  }
  @Override public int read()throws IOException{return read(one,0,1)<0?-1:one[0]&255;}
  @Override public int read(byte[] b,int start,int size)throws IOException{
   checkActive(active);
   int n=in.read(b,start,Math.min(size,window.length));
   if(n>0){
    if(md!=null)md.update(b,start,n);
    int pos=(int)(length%window.length),first=Math.min(window.length-pos,n);
    System.arraycopy(b,start,window,pos,first);
    if(first<n)System.arraycopy(b,start+first,window,0,n-first);
    length+=n;
   }
   return n;
  }
  private long number(int back,int size){
   long value=0;
   for(int i=size-1;i>=0;i--)value=(value<<8)|(window[(int)((length-back+i)%window.length)]&255);
   return value;
  }
  private static int u16(byte[] b,int pos){return (b[pos]&255)|((b[pos+1]&255)<<8);}
  private static long u32(byte[] b,int pos){return u16(b,pos)|((long)u16(b,pos+2)<<16);}
  // The inflater can read past the last entry. Replay its small read-ahead window,
  // then read the rest of the directory directly from the same non-seekable stream.
  private long directory(Index index)throws IOException{
   // Providers can return a single byte per read. The first CEN name might
   // not yet have reached the inflater when it reports the end of local entries.
   byte[] lead=new byte[55];
   for(int n=0;n<lead.length;){
    int count=read(lead,n,lead.length-n);
    if(count<0)break;
    n+=count;
   }
   int size=(int)Math.min(window.length,length);
   byte[] readAhead=new byte[size];
   int pos=(int)((length-size)%window.length),first=Math.min(window.length-pos,size);
   System.arraycopy(window,pos,readAhead,0,first);
   System.arraycopy(window,0,readAhead,first,size-first);
   int start=size-55;
   while(start>=0){
    if(u32(readAhead,start)==0x02014b50L&&u16(readAhead,start+28)==9&&u32(readAhead,start+42)==0&&
       "index.tsv".equals(new String(readAhead,start+46,9,StandardCharsets.US_ASCII)))break;
    start--;
   }
   if(start<0)throw new IOException("备份尾部不完整");
   long offset=length-size+start;
   InputStream remaining=new SequenceInputStream(new ByteArrayInputStream(readAhead,start,size-start),this);
   DataInputStream dir=new DataInputStream(new BufferedInputStream(remaining,65536));
   byte[] header=new byte[46],name=new byte[70],skip=new byte[4096];
   Iterator<Item> files=index.items.values().iterator();
   long previous=-1;
   for(int n=0;n<index.items.size()+2;n++){
    checkActive(active);
    dir.readFully(header);
    Item item=n>0&&files.hasNext()?files.next():null;
    String expected=n==0?"index.tsv":item==null?"complete":"files/"+item.hash;
    long at=u32(header,42),unpacked=u32(header,24);
    if(u32(header,0)!=0x02014b50L||u16(header,28)!=expected.length()||u16(header,34)!=0||
       (at!=0xffffffffL&&(at<=previous||at>=offset))||
       (item!=null&&unpacked!=0xffffffffL&&unpacked!=item.size))
     throw new IOException("备份目录异常");
    if(at!=0xffffffffL)previous=at;
    dir.readFully(name,0,expected.length());
    if(!expected.equals(new String(name,0,expected.length(),StandardCharsets.US_ASCII)))throw new IOException("备份目录异常");
    for(int extra=u16(header,30)+u16(header,32);extra>0;extra-=skip.length)dir.readFully(skip,0,Math.min(extra,skip.length));
   }
   long footer=0;
   for(int n;(n=dir.read(skip))!=-1;){
    footer+=n;
    if(footer>98)throw new IOException("备份尾部不完整");
   }
   if(footer!=22&&footer!=98)throw new IOException("备份尾部不完整");
   return offset;
  }
  private boolean complete(int entries,long directoryOffset){
   if(length<22||number(22,4)!=0x06054b50L||number(18,4)!=0||number(2,2)!=0)return false;
   long count=number(12,2),bytes=number(10,4),offset=number(6,4),end=length-22;
   if(number(14,2)!=count)return false;
   if(count==65535||bytes==0xffffffffL||offset==0xffffffffL){
    if(length<98||number(42,4)!=0x07064b50L||number(38,4)!=0||number(34,8)!=length-98||number(26,4)!=1||
       number(98,4)!=0x06064b50L||number(94,8)!=44||number(82,8)!=0||number(74,8)!=entries)return false;
    count=number(66,8);bytes=number(58,8);offset=number(50,8);end=length-98;
   }
   return count==entries&&bytes>=46L*entries&&offset>0&&offset==directoryOffset&&offset==end-bytes;
  }
  void finish(ZipInputStream zip,Index index)throws IOException{
   ZipEntry e=zip.getNextEntry();
   if(e==null||!"complete".equals(e.getName())||zip.read()!=1||zip.read()!=-1||zip.getNextEntry()!=null)
    throw new IOException("备份结束标记异常");
   long offset=directory(index);
   checkActive(active);
   if(!complete(index.items.size()+2,offset))throw new IOException("备份尾部不完整");
  }
 }
 private static Index readBackup(ZipInputStream zip)throws IOException{
  ZipEntry e=zip.getNextEntry();
  if(e==null||!"index.tsv".equals(e.getName()))throw new IOException("请选择拾光导出的 ZIP 文件");
  return parse(zip);
 }
 private static void expectOriginal(ZipInputStream zip,Item item)throws IOException{
  ZipEntry e=zip.getNextEntry();
  if(e==null||!e.getName().equals("files/"+item.hash))throw new IOException("备份不完整");
 }
 static Report verifyBackup(InputStream source,BooleanSupplier active,Progress progress)throws IOException{
  MessageDigest md=digest();
  Archive raw=new Archive(source,active,md);
  try(ZipInputStream in=new ZipInputStream(new BufferedInputStream(raw,65536))){
   Index incoming=readBackup(in);
   Report report=new Report(incoming);
   byte[] block=new byte[131072];
   int checked=0;progress.update(0,report.total);
   for(Item item:incoming.items.values()){
    checkActive(active);
    expectOriginal(in,item);
    if(!matches(in,item.hash,item.size,active,block))throw new IOException("备份原件校验失败");
    report.bytes=Math.addExact(report.bytes,item.size);
    progress.update(++checked,report.total);
   }
   raw.finish(in,incoming);report.archive=hex(md.digest());
   return report;
  }
 }
 synchronized int importZip(InputStream source)throws IOException{
  Map<File,Item> pending=new LinkedHashMap<>();
  List<File> created=new ArrayList<>();boolean saved=false;
  Archive raw=new Archive(source,()->true,null);
  try(ZipInputStream in=new ZipInputStream(new BufferedInputStream(raw,65536))){
   Index incoming=readBackup(in),x=edit();x.folders.addAll(incoming.folders);int count=0;
   for(Item i:incoming.items.values()){
    expectOriginal(in,i);
    File dest=original(i);boolean exists=verified(dest,i.hash,i.size);
    if(exists){
     if(!matches(in,i.hash,i.size,()->true))throw new IOException("备份校验失败");
    }else{
     space(tmp,i.size);
     File stage=File.createTempFile("restore",".part",tmp);pending.put(stage,i);
     MessageDigest md=digest();
     try(FileOutputStream out=new FileOutputStream(stage)){
      if(copy(in,new DigestOutputStream(out,md),i.size)!=i.size||!hex(md.digest()).equals(i.hash))throw new IOException("备份校验失败");
      out.getFD().sync();
     }
    }
    Item k=x.byHash.get(i.hash);
    if(k==null){k=new Item(x.next,i.hash,i.name,i.created,i.size);k.trash=i.trash;x.add(k);count++;}
    else if(k.hidden==i.hidden)k=x.withMediaSuffix(k,i.name);
    k.merge(i);k.trash&=i.trash;
   }
   raw.finish(in,incoming);
   x.mergeCovers(incoming);
   // Even repairs to existing entries must wait for all payloads and the final marker.
   for(Map.Entry<File,Item> entry:pending.entrySet()){
    Item item=entry.getValue();File dest=original(item);
    boolean fresh=!state.byHash.containsKey(item.hash)&&!dest.exists();
    Files.move(entry.getKey().toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    if(fresh)created.add(dest);
   }
   save(x);saved=true;return count;
  }finally{
   if(!saved){
    for(File stage:pending.keySet())stage.delete();
    for(File f:created)f.delete();
   }
  }
 }
}
