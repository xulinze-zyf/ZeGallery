package app.shiguang.local;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import java.util.function.BooleanSupplier;
import java.util.function.LongConsumer;

/** Immutable content addressed files. Write a complete replacement manifest before changing the live index. */
final class Vault {
 static final String VERSION="Shiguang/3";
 private static final String DATED_VERSION="Shiguang/4";
 static final int INDEX_LIMIT=32<<20;
 private static final int SEAL_BYTES=8+64; // tab, sha256=, and 64 hex digits
 // Most photos have no notes or tags. Do not allocate three hash tables per
 // record while a large backup and the current library are both in memory.
 private static final class Values extends AbstractSet<String>{
  private String single;
  private LinkedHashSet<String> many;
  @Override public int size(){return many!=null?many.size():single==null?0:1;}
  @Override public boolean contains(Object value){return many!=null?many.contains(value):single!=null&&single.equals(value);}
  @Override public boolean add(String value){
   Objects.requireNonNull(value);
   if(many==null){
    if(single==null){single=value;return true;}
    if(single.equals(value))return false;
    many=new LinkedHashSet<>(4);many.add(single);single=null;
   }
   return many.add(value);
  }
  @Override public boolean remove(Object value){
   if(many!=null)return many.remove(value);
   if(single==null||!single.equals(value))return false;
   single=null;return true;
  }
  @Override public void clear(){single=null;many=null;}
  @Override public Iterator<String> iterator(){
   if(many!=null)return many.iterator();
   if(single==null)return Collections.emptyIterator();
   String value=single;
   return new Iterator<String>(){
    boolean available=true,removable;
    public boolean hasNext(){return available;}
    public String next(){
     if(!available)throw new NoSuchElementException();
     available=false;removable=true;return value;
    }
    public void remove(){
     if(!removable)throw new IllegalStateException();
     Values.this.remove(value);removable=false;
    }
   };
  }
 }
 static final class Item {
  final int id;
  final String hash,name,type;
  final long created,size;
  int takenDay; // Local YYYYMMDD, 0 means unknown. Never infer this from the import date.
  final Set<String> albums=new Values(),tags=new Values(),notes=new Values();
  String note(){return String.join("\n\n",notes);}
  void merge(Item src){
   if(takenDay==0)takenDay=src.takenDay;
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
  boolean dated(){
   for(Item item:items.values())if(item.takenDay!=0)return true;
   return false;
  }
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
  static boolean needsSuffix(Item local,String candidate){
   return local.type.equals("文件")&&candidate.startsWith(local.name+".")&&
     candidate.lastIndexOf('.')==local.name.length()&&!kind(candidate).equals("文件");
  }
  Item withMediaSuffix(Item local,String candidate){
   if(!needsSuffix(local,candidate))return local;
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
  if(name.length()>220){
   // Avoid splitting a UTF-16 pair at either boundary. A broken pair would be
   // written as a question mark and then renamed again when the index reopens.
   int left=160,right=name.length()-48;
   if(Character.isHighSurrogate(name.charAt(left-1)))left--;
   if(Character.isLowSurrogate(name.charAt(right)))right++;
   name=name.substring(0,left)+"_"+name.substring(right);
  }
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
 static String enc(String s)throws IOException{
  // URLEncoder silently turns a lone surrogate into a question mark.
  for(int i=0;i<s.length();i++)if(Character.isSurrogate(s.charAt(i))){
   if(i+1==s.length()||!Character.isSurrogatePair(s.charAt(i),s.charAt(i+1)))
    throw new IOException("文字中有不完整的字符，请重新输入");
   i++;
  }
  return URLEncoder.encode(s,"UTF-8");
 }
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
 // Published indexes and their items are never edited in place. Readers
 // capture one revision even if a document provider blocks the writer.
 private volatile Index state;
 interface DayReader {int read(File file,String type);}
 private volatile DayReader dayReader;
 void setDayReader(DayReader reader){dayReader=reader;}
 private int readDay(File file,String type){
  DayReader reader=dayReader;
  if(reader==null||!("图片".equals(type)||"视频".equals(type)))return 0;
  try{
   int day=reader.read(file,type);
   return CaptureDay.valid(day)?day:0;
  }catch(RuntimeException badMetadata){return 0;}
 }
 // Read original metadata outside the write lock. Publish all changes together
 // only if the same library and privacy scope are still current.
 int fillDates(boolean hidden,ArchiveJob cancel,Progress progress)throws IOException{
  Index snapshot=state;
  int total=0,checked=0;
  for(Item item:snapshot.items.values())if(needsDate(item,hidden))total++;
  Map<Integer,Integer> days=new LinkedHashMap<>();
  progress.update(0,total);
  for(Item item:snapshot.items.values()){
   if(!needsDate(item,hidden))continue;
   cancel.check();
   File file=original(item);
   int day=file.isFile()&&file.length()==item.size?readDay(file,item.type):0;
   if(day!=0)days.put(item.id,day);
   progress.update(++checked,total);
  }
  synchronized(this){
   cancel.check();
   if(snapshot!=state)throw new IOException("图库有变化，请重新读取日期");
   if(days.isEmpty()){cancel.seal();return 0;}
   Index x=edit();
   for(Map.Entry<Integer,Integer> d:days.entrySet())writable(x,x.items.get(d.getKey())).takenDay=d.getValue();
   save(x,cancel::seal);return days.size();
  }
 }
 private static boolean needsDate(Item item,boolean hidden){
  return item.hidden==hidden&&!item.trash&&item.takenDay==0&&("图片".equals(item.type)||"视频".equals(item.type));
 }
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
    if(!mirror.isFile()||damaged.getCause() instanceof OutOfMemoryError)throw damaged;
    Index recovered=readLocal(mirror,true);
    copyLocal(mirror,index);
    state=recovered;
   }
  }
  finishInterruptedOperations();
  File[] interrupted=tmp.listFiles();if(interrupted!=null)for(File f:interrupted)if(f.isFile())f.delete();
 }
 // Local headers carry a digest. ZIP and migration use the unsealed stream.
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
 private static byte[] header(Index x,boolean dates){
  return ((dates&&x.dated()?DATED_VERSION:VERSION)+"\t"+x.next).getBytes(StandardCharsets.US_ASCII);
 }
 static byte[] serialize(Index x)throws IOException{
  ByteArrayOutputStream bytes=new ByteArrayOutputStream();
  writeIndex(x,bytes);return bytes.toByteArray();
 }
 static void writeIndex(Index x,OutputStream out)throws IOException{
  writeIndex(x,out,true);
 }
 static void writeIndex(Index x,OutputStream out,boolean dates)throws IOException{
  out.write(header(x,dates));writeRows(x,out,dates);
 }
 private static void writeRows(Index x,OutputStream out,boolean dates)throws IOException{
  BufferedWriter s=new BufferedWriter(new OutputStreamWriter(out,StandardCharsets.UTF_8),16384);
  s.write('\n');
  for(String folder:x.folders){
   s.append("A\t").append(enc(folder));
   Set<String> layout=x.orders.get(folder);
   if(x.pinned.contains(folder)||layout!=null)s.append(x.pinned.contains(folder)?"\t1":"\t0");
   if(layout!=null)for(String hash:layout)s.append('\t').append(String.valueOf(x.byHash.get(hash).id));
   s.append('\n');
  }
  for(Item it:x.items.values()){
   s.append("F\t").append(String.valueOf(it.id)).append('\t').append(it.hash).append('\t').append(enc(it.name)).append('\t').append(String.valueOf(it.created))
    .append('\t').append(String.valueOf(it.size)).append('\t').append(it.liked?'1':'0').append('\t').append(it.trash?'1':'0');
   for(String f:it.albums)s.append('\t').append(enc(f));
   s.append('\n');
   if(it.hidden)s.append("H\t").append(String.valueOf(it.id)).append('\n');
   if(dates&&it.takenDay!=0)s.append("D\t").append(String.valueOf(it.id)).append('\t').append(String.valueOf(it.takenDay)).append('\n');
   for(String t:it.tags)s.append("T\t").append(String.valueOf(it.id)).append('\t').append(enc(t)).append('\n');
   for(String n:it.notes)s.append("N\t").append(String.valueOf(it.id)).append('\t').append(enc(n)).append('\n');
  }
  for(Map.Entry<String,String> c:x.covers.entrySet())
   s.append("C\t").append(enc(c.getKey())).append('\t').append(c.getValue()).append('\n');
  s.flush();
 }
 private static String recordText(String encoded)throws IOException{
  String text=dec(encoded);
  // URLDecoder replaces truncated UTF-8. Recheck suspect runs, still permitting
  // a literal U+FFFD and either case of valid percent encoding.
  if(text.indexOf('\uFFFD')>=0){
   for(int start=encoded.indexOf('%');start>=0;){
    int end=start;
    while(end<encoded.length()&&encoded.charAt(end)=='%')end+=3;
    byte[] bytes=new byte[(end-start)/3];
    for(int k=0;k<bytes.length;k++){
     int at=start+3*k;
     bytes[k]=(byte)Integer.parseInt(encoded.substring(at+1,at+3),16);
    }
    try{StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes));}
    catch(java.nio.charset.CharacterCodingException bad){throw new IOException("资料库文字编码无效",bad);}
    start=encoded.indexOf('%',end);
   }
  }
  return text;
 }
 private static String recordFolder(String encoded)throws IOException{
  String name=folder(recordText(encoded));
  if(name.isEmpty())throw new IOException("收藏夹记录为空");
  return name;
 }
 private static boolean flag(String value)throws IOException{
  if("0".equals(value))return false;
  if("1".equals(value))return true;
  throw new IOException("资料库状态标记无效");
 }
 private static void checkNext(Index x)throws IOException{
  if(x.next<=0||x.next>=1000000000)throw new IOException("资料库编号超出范围");
 }
 static Index parse(InputStream in)throws IOException{
  try{return parseRecords(in);}
  catch(OutOfMemoryError exhausted){
   // Drop the partial catalog before reporting failure to the caller.
   throw new IOException("目录过大，当前设备内存不足。请保留原件和备份",exhausted);
  }
 }
 private static Index parseRecords(InputStream in)throws IOException{
  // Do not hold the encoded index, its decoded text and the parsed catalog
  // all at once. Each read stays inside this ZIP entry or migration frame.
  InputStream limited=new FilterInputStream(in){
   private long readBytes;
   private int count(int n)throws IOException{
    if(n>0&&(readBytes+=n)>INDEX_LIMIT)throw new IOException("资料库目录太大");
    return n;
   }
   @Override public int read(byte[] b,int off,int len)throws IOException{return count(in.read(b,off,len));}
   @Override public int read()throws IOException{int c=in.read();if(c>=0)count(1);return c;}
  };
  Index x=new Index();
  try{
   BufferedReader r=new BufferedReader(new InputStreamReader(limited,StandardCharsets.UTF_8.newDecoder()));
   String first=r.readLine();
   boolean dated=first!=null&&first.startsWith(DATED_VERSION+"\t");
   if(first==null||(!dated&&!first.startsWith(VERSION+"\t")&&!first.startsWith("Shiguang/2\t")&&!first.startsWith("Shiguang/1\t")))throw new IOException("不支持的资料库版本");
   String[] header=first.split("\t",-1);
   if(header.length!=2)throw new IOException("资料库目录头异常");
   x.next=Integer.parseInt(header[1]);checkNext(x);int declaredNext=x.next;
   Map<String,String[]> ordered=new LinkedHashMap<>();
   String line;
   while((line=r.readLine())!=null){
    String[] t=line.split("\t",-1);
    if(t[0].equals("A")){
     String f=recordFolder(t[1]);if(!x.folders.add(f))throw new IOException("收藏夹记录重复");
     if(t.length>=3&&flag(t[2]))x.pinned.add(f);
     if(t.length>3)ordered.put(f,t);
     continue;
    }
    if(t[0].equals("C")){
     if(t.length!=3||!t[2].matches("[a-f0-9]{64}")||x.covers.put(recordFolder(t[1]),t[2])!=null)
      throw new IOException("无效或重复的封面记录");
     continue;
    }
    if(dated&&t[0].equals("D")){
     Item ref=x.items.get(Integer.parseInt(t[1]));
     if(ref==null||t.length!=3||ref.takenDay!=0||!t[2].matches("[0-9]{8}"))
      throw new IOException("拍摄日期记录重复或不完整");
     int day=Integer.parseInt(t[2]);
     if(!CaptureDay.valid(day))throw new IOException("拍摄日期无效");
     ref.takenDay=day;continue;
    }
    if(t[0].equals("H")){
     Item ref=x.items.get(Integer.parseInt(t[1]));
     if(ref==null||t.length!=2||ref.hidden)throw new IOException("隐私记录重复或不完整");
     ref.hidden=true;continue;
    }
    if(t[0].equals("T")||t[0].equals("N")){
     Item ref=x.items.get(Integer.parseInt(t[1]));
     if(ref==null||t.length!=3)throw new IOException("缺少对应的原件");
     String value=recordText(t[2]);
     if(t[0].equals("T")){
      Set<String> fields=labels(value);
      if(fields.isEmpty()||!Collections.disjoint(ref.tags,fields))throw new IOException("标签记录为空或重复");
      ref.tags.addAll(fields);
     }else if(value.isEmpty()||!ref.notes.add(value))throw new IOException("备注记录为空或重复");
     continue;
    }
    if(!t[0].equals("F")||!t[2].matches("[a-f0-9]{64}"))throw new IOException("目录损坏");
    String name=recordText(t[3]);if(name.trim().isEmpty())throw new IOException("文件名为空");
    Item it=new Item(Integer.parseInt(t[1]),t[2],clean(name),Long.parseLong(t[4]),Long.parseLong(t[5]));
    if(it.id<=0||it.id>=1000000000||it.size<0||x.items.containsKey(it.id)||x.byHash.containsKey(it.hash))throw new IOException("目录记录无效");
    it.liked=flag(t[6]);it.trash=flag(t[7]);
    for(int i=8;i<t.length;i++){
     String f=recordFolder(t[i]);if(!it.albums.add(f))throw new IOException("重复归类记录");
     x.folders.add(f);
    }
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
   if(x.next!=declaredNext)throw new IOException("资料库编号与目录不一致");
   checkNext(x);
   for(Map.Entry<String,String> cover:x.covers.entrySet()){
    Item item=x.byHash.get(cover.getValue());
    if(item==null||!item.albums.contains(cover.getKey()))throw new IOException("收藏夹封面记录无效");
   }
   x.normalize();return x;
  }catch(RuntimeException ex){throw new IOException("无法读取资料库");}
 }
 private Index edit(){return copyOf(state);}
 // The tables are private to each commit. An unchanged record may be shared
 // with a snapshot or a running export. Detach it before the first mutation.
 private static Index copyOf(Index source){
  Index x=new Index();x.next=source.next;x.folders.addAll(source.folders);x.pinned.addAll(source.pinned);x.covers.putAll(source.covers);x.mergeOrders(source);
  x.items.putAll(source.items);x.byHash.putAll(source.byHash);
  return x;
 }
 // Called by writers under this vault's monitor, before publishing x.
 private Item writable(Index x,Item item){
  if(item==null||state.items.get(item.id)!=item)return item;
  Item copy=new Item(item.id,item.hash,item.name,item.created,item.size,item.type);
  copy.trash=item.trash;copy.merge(item);x.add(copy);
  return copy;
 }
 private void mergeItem(Index x,Item item,Item incoming,boolean trash){
  if(item.trash==trash&&(item.hidden||!incoming.hidden)&&(item.liked||!incoming.liked)
     &&item.albums.containsAll(incoming.albums)&&item.tags.containsAll(incoming.tags)
     &&item.notes.containsAll(incoming.notes)&&(item.takenDay!=0||incoming.takenDay==0))return;
  Item dst=writable(x,item);dst.merge(incoming);dst.trash=trash;
 }
 interface CancelCheck {void check()throws IOException;}
 private void save(Index x)throws IOException{save(x,null);}
 private void save(Index x,CancelCheck pending)throws IOException{
  checkNext(x);
  x.normalize();
  File fresh=new File(base,"index.new");
  try{
   try(FileOutputStream out=new FileOutputStream(fresh)){
    // The on-disk digest covers the unsealed index.
    // Reserve its header slot, then fill it without buffering the whole file.
    byte[] prefix=header(x,true);MessageDigest md=digest();
    out.write(prefix);md.update(prefix);out.write(new byte[SEAL_BYTES]);
    writeRows(x,new DigestOutputStream(out,md),true);
    if(out.getChannel().size()>INDEX_LIMIT+SEAL_BYTES)throw new IOException("资料库目录太大");
    x.revision=hex(md.digest());
    out.getChannel().position(prefix.length);out.write(seal(x.revision));
    out.getFD().sync();
   }
   if(pending!=null)pending.check();
   // Invalidate before publication so a crash can never restore a stale mirror.
   if(mirror.isFile())Files.delete(mirror.toPath());
   Files.move(fresh.toPath(),index.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
   state=x;
  }finally{if(fresh.isFile())fresh.delete();}
  // A mirror failure must not roll back already committed originals.
  try{copyLocal(index,mirror);}catch(IOException ignored){}
 }
 private static byte[] seal(String revision){
  return ("\tsha256="+revision).getBytes(StandardCharsets.US_ASCII);
 }
 private void copyLocal(File source,File target)throws IOException{
  File fresh=new File(base,"index.new");
  try{
   long length=source.length();
   try(FileInputStream in=new FileInputStream(source);FileOutputStream out=new FileOutputStream(fresh)){
    if(copy(in,out,INDEX_LIMIT+SEAL_BYTES)!=length)throw new IOException("资料库目录复制不完整");
    out.getFD().sync();
   }
   Files.move(fresh.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
  }finally{if(fresh.isFile())fresh.delete();}
 }
 Item item(int id){return state.items.get(id);}
 Item livePhoto(String hash){
  Item it=state.byHash.get(hash);
  return it!=null&&!it.hidden&&!it.trash&&"图片".equals(it.type)?it:null;
 }
 Item scopedItem(int id,boolean hidden){
  Item i=state.items.get(id);return i!=null&&i.hidden==hidden?i:null;
 }
 boolean hasPrivate(){
  for(Item it:state.items.values())if(it.hidden)return true;
  return false;
 }
 List<Item> publicImages(){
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
   writable(x,it).hidden=hide;
  }
  save(x);
 }
 synchronized void addFromPC(int id,String folder)throws IOException{
  Item it=scopedItem(id,false);
  if(it==null||it.trash)throw new IOException("文件不可用");
  update("add",folder,new int[]{id});
 }
 static String parent(String f){int i=f.lastIndexOf('/');return i<0?"":f.substring(0,i);}
 synchronized void arrange(String base,List<String> order,Set<String> pins,String expected)throws IOException{
  if(!state.revision.equals(expected))throw new IOException("图库已变化，请取消后重新排序");
  arrange(base,order,pins);
 }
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
 Map<Long,Set<String>> imported(){
  return imported(false);
 }
 // For an active import, avoid a stat of every original on disk. The
 // candidate is verified in full at lookup and again before publication.
 Map<Long,Set<String>> imported(boolean pictureLookup){
  Map<Long,Set<String>> matches=new HashMap<>();
  for(Item i:state.items.values()){
   if(i.trash||i.hidden)continue;
   if(pictureLookup){
    if(!"图片".equals(i.type))continue;
   }else{
    File file=original(i);if(!file.isFile()||file.length()!=i.size)continue;
   }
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
   if(Collections.disjoint(it.albums,changed.keySet()))continue;
   Set<String> replace=new LinkedHashSet<>();
   for(String f:it.albums)replace.add(changed.getOrDefault(f,f));
   Item target=writable(x,it);target.albums.clear();target.albums.addAll(replace);
  }
  save(x);
  return name;
 }
 // The UI can wait behind a merge or a privacy change. Always recheck its
 // original scope while holding the same lock that publishes the edit.
 private void checkScope(int[] ids,boolean hidden)throws IOException{
  for(int id:ids)if(scopedItem(id,hidden)==null)throw new IOException("文件已改变，请重新选择");
 }
 synchronized void annotateScoped(int[] ids,String mode,String raw,String note,String album,boolean cover,boolean hidden)throws IOException{
  checkScope(ids,hidden);annotate(ids,mode,raw,note,album,cover);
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
   it=writable(x,it);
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
 int mergeVerified(Index incoming,Set<String> stagedFiles,CancelCheck pending)throws IOException{
  return mergeVerified(incoming,stagedFiles,pending,(n,total)->{});
 }
 // Re-read the copies we will actually use before publishing any metadata or
 // moving a file. A previous digest, size or timestamp cannot certify them.
 int mergeVerified(Index incoming,Set<String> stagedFiles,CancelCheck pending,Progress progress)throws IOException{
  if(!incoming.byHash.keySet().containsAll(stagedFiles))throw new IOException("文件有变化，请重新扫码");
  byte[] block=new byte[131072];int checked=0;
  for(Item it:incoming.items.values()){
   pending.check();
   if(it.trash)throw new IOException("不支持迁移回收站");
   File file=stagedFiles.contains(it.hash)?staged(it.hash):original(it);
   requireCopy(file,it.hash,it.size,pending,block);
   progress.update(++checked,incoming.items.size());
  }
  return publishMove(incoming,stagedFiles,pending);
 }
 private synchronized int publishMove(Index incoming,Set<String> stagedFiles,CancelCheck pending)throws IOException{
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
   mergeItem(x,saved,i,false);
  }
  x.mergeCovers(incoming);
  File plan=installPlan(stagedFiles,true);boolean published=false;
  try{
   for(String h:stagedFiles){
    pending.check();
    File from=staged(h),to=original(incoming.byHash.get(h));
    Files.move(from.toPath(),to.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
   }
   save(x,pending);published=true;return count;
  }finally{finishInstall(plan,published);}
 }
 File original(Item it){return new File(store,it.hash);}
 boolean references(String hash){return state.byHash.containsKey(hash);}
 // Journal hashes only. New copies must never be confused with existing
 // originals, successful repairs or unrelated files from older versions.
 private File installPlan(Collection<String> incoming,boolean migration)throws IOException{
  List<String> fresh=new ArrayList<>();
  for(String hash:incoming){
   if(!references(hash)&&Files.notExists(new File(store,hash).toPath(),LinkOption.NOFOLLOW_LINKS))fresh.add(hash);
  }
  return plan(migration?"resume":"import",fresh);
 }
 private File purgePlan(List<Item> selected)throws IOException{
  List<String> hashes=new ArrayList<>(selected.size());
  for(Item item:selected)hashes.add(item.hash);
  return plan("purge",hashes);
 }
 private File plan(String kind,List<String> hashes)throws IOException{
  if(hashes.isEmpty())return null;
  File temp=File.createTempFile("plan",".new",tmp);
  MessageDigest md=digest();
  try{
   try(FileOutputStream file=new FileOutputStream(temp);
       OutputStream out=new BufferedOutputStream(new DigestOutputStream(file,md))){
    for(String hash:hashes)out.write(hash.getBytes(StandardCharsets.US_ASCII));
    out.flush();file.getFD().sync();
   }
   File plan=new File(base,kind+"-"+hex(md.digest())+".lst");
   Files.move(temp.toPath(),plan.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
   return plan;
  }finally{temp.delete();}
 }
 private static boolean unlink(File file){
  Path path=file.toPath();
  try{
   if(Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS))Files.deleteIfExists(path);
   return Files.notExists(path,LinkOption.NOFOLLOW_LINKS);
  }catch(IOException|SecurityException error){return false;}
 }
 private void finishInstall(File plan,boolean published){
  if(plan==null)return;
  if(published)plan.delete();else recoverPlan(plan);
 }
 private void finishInterruptedOperations(){
  File[] plans=base.listFiles((dir,name)->name.endsWith(".lst"));
  if(plans!=null)for(File plan:plans)recoverPlan(plan);
 }
 private void recoverPlan(File plan){
  try{
   String name=plan.getName();long length=plan.length();
   if(!name.matches("(purge|import|resume)-[a-f0-9]{64}[.]lst")||length<=0||length%64!=0||length>32L<<20||
      !Files.isRegularFile(plan.toPath(),LinkOption.NOFOLLOW_LINKS)||
      !verified(plan,name.substring(name.indexOf('-')+1,name.length()-4),length))return;
   boolean complete=true;
   try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(plan)))){
    byte[] id=new byte[64];
    for(long off=0;off<length;off+=64){
     in.readFully(id);String hash=new String(id,StandardCharsets.US_ASCII);
     if(!hash.matches("[a-f0-9]{64}")){complete=false;break;}
     if(references(hash))continue;
     File original=new File(store,hash);
     if(name.startsWith("resume-")){
      if(Files.notExists(original.toPath(),LinkOption.NOFOLLOW_LINKS))continue;
      File part=staged(hash);
      if(!Files.isRegularFile(original.toPath(),LinkOption.NOFOLLOW_LINKS)||
         !Files.notExists(part.toPath(),LinkOption.NOFOLLOW_LINKS)){complete=false;continue;}
      Files.move(original.toPath(),part.toPath(),StandardCopyOption.ATOMIC_MOVE);
     }else if(!unlink(original)||name.startsWith("purge-")&&!unlink(staged(hash)))complete=false;
    }
   }
   if(complete)plan.delete();
  }catch(IOException|SecurityException ignored){/* Retry on the next start. */}
 }
 private static boolean matches(InputStream in,String hash,long size,BooleanSupplier active)throws IOException{
  return matches(in,hash,size,active,new byte[131072]);
 }
 private static boolean matches(InputStream in,String hash,long size,BooleanSupplier active,byte[] block)throws IOException{
  return matches(in,hash,size,active,block,null);
 }
 private static boolean matches(InputStream in,String hash,long size,BooleanSupplier active,byte[] block,LongConsumer progress)throws IOException{
  MessageDigest md=digest();long count=0;
  for(int n;active.getAsBoolean()&&(n=in.read(block))!=-1;){
   count+=n;if(count>size)return false;md.update(block,0,n);
   if(progress!=null)progress.accept(count);
  }
  return active.getAsBoolean()&&count==size&&hex(md.digest()).equals(hash);
 }
 // The input digest proves what arrived, not what survived in the staging file.
 private static void requireCopy(File f,String hash,long size,CancelCheck pending,byte[] block)throws IOException{
  requireCopy(f,hash,size,pending,block,null);
 }
 private static void requireCopy(File f,String hash,long size,CancelCheck pending,byte[] block,LongConsumer progress)throws IOException{
  if(pending!=null)pending.check();
  if(f.isFile()&&f.length()==size){
   MessageDigest md=digest();
   long count=0;
   try(InputStream in=new FileInputStream(f)){
    for(int n;(n=in.read(block))!=-1;){
     if(pending!=null)pending.check();
     count+=n;if(count>size)break;
     md.update(block,0,n);
      if(progress!=null)progress.accept(count);
    }
   }
   if(count==size&&hex(md.digest()).equals(hash))return;
  }
  throw new IOException("文件校验失败，请检查原件或可用空间后重试");
 }
 private boolean verified(File file,String hash,long size)throws IOException{
  if(!file.isFile()||file.length()!=size)return false;
  try(InputStream in=new FileInputStream(file)){return matches(in,hash,size,()->true);}
 }
 // Verify and rewind the same file descriptor before publishing a copy or an HTTP response.
 FileInputStream openVerified(Item item,BooleanSupplier active)throws IOException{
  return openVerified(item,active,null);
 }
 FileInputStream openVerified(Item item,BooleanSupplier active,LongConsumer progress)throws IOException{
  if(item==null)throw new IOException("文件已改变，请重新选择");
  File file=original(item);
  if(!file.isFile()||file.length()!=item.size)throw new IOException("找不到完整的原件，请检查备份");
  FileInputStream in=new FileInputStream(file);
  try{
   if(!matches(in,item.hash,item.size,active,new byte[131072],progress))throw new IOException("原件校验失败，请检查备份或重新导入");
   in.getChannel().position(0);return in;
  }catch(IOException|RuntimeException|Error ex){in.close();throw ex;}
 }
 boolean hasVerifiedCopy(String hash,BooleanSupplier active)throws IOException{
  Item item;
  synchronized(this){item=state.byHash.get(hash);}
  if(item==null||item.hidden||item.trash||!active.getAsBoolean())return false;
  try(FileInputStream checked=openVerified(item,active)){
   Item current=scopedItem(item.id,false);
   return active.getAsBoolean()&&current!=null&&!current.trash&&current.hash.equals(hash)&&checked.getChannel().size()==current.size;
  }
 }
 String snapshot(boolean includeItems,boolean local){return snapshot(includeItems,local,false);}
 String snapshot(boolean includeItems,boolean local,boolean hidden){
  return new Snapshot(state,includeItems,local,hidden).read(Integer.MAX_VALUE);
 }
 Snapshot pages(boolean hidden){return new Snapshot(state,true,true,hidden);}
 // Caller serializes the edit and this result under the same vault lock.
 // Never send a record to a WebView in a different privacy scope.
 synchronized String editedItem(String before,int id,boolean hidden){
  Item item=scopedItem(id,hidden);
  if(item==null||item.trash)return "null";
  StringBuilder b=new StringBuilder("{\"base\":").append(quote(before))
    .append(",\"revision\":").append(quote(state.revision)).append(",\"item\":");
  Snapshot.appendItem(b,item,true);
  return b.append('}').toString();
 }
 // Hold one published index, and only one row of the PC response at a time.
 void writePC(Writer out,boolean share)throws IOException{
  Index view=state;boolean comma=false;
  out.write("{\"folders\":[");
  for(String name:view.folders){
   if(comma)out.write(',');comma=true;
   out.write(quote(name));
  }
  out.write("],\"items\":[");
  if(share){
   StringBuilder row=new StringBuilder(384);comma=false;
   for(Item item:view.items.values()){
    if(item.hidden||item.trash)continue;
    if(comma)out.write(',');comma=true;
    row.setLength(0);Snapshot.appendItem(row,item,false);out.write(row.toString());
   }
  }
  out.write("]}");
 }
 // Keep one immutable catalog for the entire read. Each WebView call ends at a
 // complete value so a long note never gets split between JavaScript strings.
 static final class Snapshot {
  private final Index source;
  private final boolean local,hidden;
  private final Iterator<String> folders,pins;
  private final Iterator<Map.Entry<String,LinkedHashSet<String>>> orders;
  private final Iterator<Map.Entry<String,String>> covers;
  private final Iterator<Item> items;
  private Snapshot(Index snapshot,boolean includeItems,boolean local,boolean hidden){
   if(!local&&hidden)throw new IllegalArgumentException();
   this.source=snapshot;this.local=local;this.hidden=hidden;
   folders=source.folders.iterator();
   pins=local?source.pinned.iterator():Collections.emptyIterator();
   orders=local&&!hidden?source.orders.entrySet().iterator():Collections.emptyIterator();
   covers=local?source.covers.entrySet().iterator():Collections.emptyIterator();
   items=includeItems?source.items.values().iterator():Collections.emptyIterator();
  }
  boolean more(){return folders.hasNext()||pins.hasNext()||orders.hasNext()||covers.hasNext()||items.hasNext();}
  String revision(){return source.revision;}
  String nextPage(){return read(96*1024);}
  private static void appendItem(StringBuilder b,Item i,boolean local){
    b.append("{\"id\":").append(i.id).append(",\"name\":").append(quote(i.name)).append(",\"type\":").append(quote(i.type))
     .append(",\"time\":").append(i.created).append(",\"size\":").append(i.size).append(",\"liked\":").append(i.liked)
     .append(",\"trash\":").append(i.trash).append(",\"albums\":").append(list(i.albums));
    if(local)b.append(",\"tags\":").append(list(i.tags)).append(",\"note\":").append(quote(i.note()));
    if(local&&i.takenDay!=0)b.append(",\"takenDay\":").append(i.takenDay);
    b.append('}');
  }
  private static void names(StringBuilder b,Iterator<String> names,int limit){
   boolean comma=false;
   while(names.hasNext()&&b.length()<limit){
    if(comma)b.append(',');comma=true;
    b.append(quote(names.next()));
   }
   b.append(']');
  }
  private String read(int limit){
   StringBuilder b=new StringBuilder("{\"folders\":[");
   names(b,folders,limit);
   if(pins.hasNext()&&b.length()<limit){b.append(",\"pinned\":[");names(b,pins,limit);}
   boolean any=false;
   while(orders.hasNext()&&b.length()<limit){
    Map.Entry<String,LinkedHashSet<String>> entry=orders.next();
    boolean comma=false;
    for(String hash:entry.getValue()){
     Item it=source.byHash.get(hash);
     if(it==null||it.hidden||it.trash)continue;
     if(!comma){
      if(!any)b.append(",\"orders\":[");else b.append(',');
      any=true;b.append('[').append(quote(entry.getKey())).append(",[");
     }else b.append(',');
     b.append(it.id);comma=true;
    }
    if(comma)b.append("]]");
   }
   if(any)b.append(']');
   if(local){
    b.append(",\"covers\":[");boolean comma=false;
    while(covers.hasNext()&&b.length()<limit){
     Map.Entry<String,String> c=covers.next();
     Item it=source.byHash.get(c.getValue());if(it==null||it.trash||it.hidden!=hidden)continue;
     if(comma)b.append(',');comma=true;
     b.append('[').append(quote(c.getKey())).append(',').append(it.id).append(']');
    }
    b.append(']');
   }
   b.append(",\"items\":[");
   boolean comma=false;
   while(items.hasNext()&&b.length()<limit){
    Item i=items.next();
    if(i.hidden!=hidden||!local&&i.trash)continue;
    if(comma)b.append(',');comma=true;
    appendItem(b,i,local);
   }
   return b.append(more()?"],\"more\":true}":"]}").toString();
  }
 }
 // Hash large videos off the gallery lock. Recheck scope before publishing the recovered items.
 private void restore(int[] ids,Boolean hidden)throws IOException{restore(ids,hidden,null);}
 void undoTrash(int[] ids,boolean hidden,String revision)throws IOException{
  if(ids==null||ids.length==0||!state.revision.equals(revision))throw new IOException("图库已变化，请到回收站恢复");
  restore(ids,hidden,revision);
 }
 private void restore(int[] ids,Boolean hidden,String expected)throws IOException{
  List<Item> good=new ArrayList<>();
  for(int id:ids){
   Item item=item(id);
   if(item==null||!item.trash||hidden!=null&&item.hidden!=hidden)throw new IOException("回收站已变化，请重新选择");
   try{if(verified(original(item),item.hash,item.size))good.add(item);}
   catch(IOException unreadable){/* Keep this entry available for repair. */}
  }
  if(!good.isEmpty())synchronized(this){
   if(expected!=null&&!state.revision.equals(expected))throw new IOException("图库已变化，请到回收站恢复");
   Index x=edit();
   for(Item prior:good){
    Item live=x.items.get(prior.id);
    if(live==null||!live.trash||live.hidden!=prior.hidden||!live.hash.equals(prior.hash))
     throw new IOException("回收站已变化，请重新选择");
    writable(x,live).trash=false;
   }
   save(x);
  }
  int left=ids.length-good.size();
  if(left>0)throw new IOException((good.isEmpty()?"":"已恢复 "+good.size()+" 项，")+left+" 项原件未通过校验，仍在回收站，请检查备份");
 }
 void update(String op,String name,int[] ids)throws IOException{
  if(op.equals("restore"))restore(ids,null);else updateIndex(op,name,ids);
 }
 void updateScoped(String op,String name,int[] ids,boolean hidden)throws IOException{
  if(op.equals("restore"))restore(ids,hidden);
  else synchronized(this){checkScope(ids,hidden);updateIndex(op,name,ids);}
 }
 // A multi-album edit is one transaction. A mixed checkbox left alone makes
 // no change, including to memberships not shown in the filtered list.
 synchronized void memberships(int[] ids,String expected,List<String> add,List<String> remove)throws IOException{
  String retry="收藏夹或图库已变化，请重新选择";
  if(!state.revision.equals(expected)||ids==null||ids.length==0||add.isEmpty()&&remove.isEmpty())throw new IOException(retry);
  Set<String> folders=new HashSet<>();
  for(List<String> change:Arrays.asList(add,remove))for(String key:change){
   if(key==null||key.isEmpty()||!state.folders.contains(key)||!folders.add(key))throw new IOException(retry);
  }
  Set<Integer> unique=new HashSet<>();Index x=edit();boolean changed=false;
  for(int id:ids){
   Item item=state.items.get(id);
   if(item==null||item.trash||item.hidden||!unique.add(id))throw new IOException(retry);
   if(item.albums.containsAll(add)&&Collections.disjoint(item.albums,remove))continue;
   Item row=writable(x,item);row.albums.removeAll(remove);row.albums.addAll(add);changed=true;
  }
  if(changed)save(x);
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
   it=writable(x,it);
   if(assign){x.folders.add(f);it.albums.add(f);}else it.albums.remove(f);
   save(x);return;
  }
  if(op.equals("make")||op.equals("add")){
   if(f.isEmpty())throw new IOException("需要收藏夹名称");
   x.folders.add(f);
  }
  if(op.equals("drop")){
   for(String child:x.folders)if(child.startsWith(f+"/"))throw new IOException("请先移出子收藏夹");
   x.folders.remove(f);for(Item i:x.items.values())if(i.albums.contains(f))writable(x,i).albums.remove(f);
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
    case "add":if(!i.albums.contains(f))writable(x,i).albums.add(f);break;
    case "remove":if(i.albums.contains(f))writable(x,i).albums.remove(f);break;
    case "love":if(!i.liked)writable(x,i).liked=true;break;
    case "unlove":if(i.liked)writable(x,i).liked=false;break;
    case "trash":if(!i.trash)writable(x,i).trash=true;break;
    case "purge":remove.add(i);x.remove(i);break;
   }
  }
  if(remove.isEmpty()){save(x);return;}
  Index previous=state;
  File plan=purgePlan(remove);
  save(x);
  // Never mutate a published snapshot: a scanner may still be reading it.
  Set<String> failed=new HashSet<>();
  boolean cleaned=true;
  for(Item item:remove){
   if(!unlink(original(item)))failed.add(item.hash);
   else if(!unlink(staged(item.hash)))cleaned=false;
  }
  if(!failed.isEmpty()){
   Index retry=copyOf(previous);
   for(Item item:remove)if(!failed.contains(item.hash))retry.remove(item);
   save(retry);
  }
  if(cleaned)plan.delete();
  if(!failed.isEmpty())throw new IOException("有 "+failed.size()+" 项未能删除，已保留在回收站中，请重试");
  if(!cleaned)throw new IOException("原件已删除，部分换机缓存清理失败，请在存储空间中重试");
 }
 // Keep an import group small. A failure or process restart never commits a
 // partial index, and the picker keeps its draft until the group is saved.
 static final class Staged implements AutoCloseable {
  final File file;
  final String hash,name;
  final long size;
  private Staged(File f,String hash,String name,long size){
   this.file=f;this.hash=hash;this.name=clean(name);this.size=size;
  }
  int takenDay;
  // Alternative Android view of a verified existing picture. An ordinary
  // import can add tags or folders but must not change its location data.
  Item samePhoto;
  public void close(){file.delete();}
 }
 Staged stage(InputStream in,String name,long size)throws IOException{
  if(size>=0)space(tmp,size);
  File file=File.createTempFile("import",".part",tmp);
  boolean done=false;
  try{
   MessageDigest md=digest();long n;
   try(FileOutputStream out=new FileOutputStream(file)){
    n=copy(in,new DigestOutputStream(out,md),tmp.getUsableSpace()-16777216);
    if(size>=0&&size!=n)throw new IOException("原文件未完整读取");
    out.getFD().sync();
   }
   Staged prepared=new Staged(file,hex(md.digest()),name,n);
   done=true;return prepared;
  }finally{if(!done)file.delete();}
 }
 Result receive(InputStream in,String name,String folder,long size)throws IOException{return receive(in,name,folder,size,"");}
 Result receive(InputStream in,String name,String folder,long size,String tags)throws IOException{
  try(Staged file=stage(in,name,size)){
   return commitImports(Collections.singletonList(file),folder,tags,null).get(0);
  }
 }
 Result commit(File f,String hash,String name,String folder,String tags)throws IOException{
  return commit(f,hash,name,folder,tags,null);
 }
 Result commit(File f,String hash,String name,String folder,String tags,CancelCheck pending)throws IOException{
  Staged file=new Staged(f,hash,name,f.length());
  return commitImports(Collections.singletonList(file),folder,tags,pending).get(0);
 }
 List<Result> commitImports(List<Staged> group,String folder,String tags,CancelCheck pending)throws IOException{
  byte[] block=new byte[131072];
  for(Staged file:group){
   requireCopy(file.file,file.hash,file.size,pending,block);
   if(!CaptureDay.valid(file.takenDay))file.takenDay=readDay(file.file,kind(file.name));
  }
  return publishImports(group,folder(folder),labels(tags),pending);
 }
 private synchronized List<Result> publishImports(List<Staged> group,String path,Set<String> tags,CancelCheck pending)throws IOException{
  Index before=state,x=before;
  List<Result> results=new ArrayList<>(group.size());
  Set<String> hashes=new LinkedHashSet<>();
  for(Staged part:group)hashes.add(part.hash);
  File plan=installPlan(hashes,false);boolean published=false;
  try{
   for(Staged file:group){
    if(pending!=null)pending.check();
    if(!file.file.isFile()||file.file.length()!=file.size)throw new IOException("临时文件已变化，请重试");
    Item i=x.byHash.get(file.hash);
    if(i==null&&file.samePhoto!=null){
     Item linked=x.byHash.get(file.samePhoto.hash);
     if(linked==null||linked.id!=file.samePhoto.id||linked.hidden||linked.trash||
         linked.size!=file.size||!"图片".equals(linked.type)||!verified(original(linked),linked.hash,linked.size))
      throw new IOException("原有照片已变化，请重新导入");
     i=linked;
    }
    boolean dupe=i!=null;
    // Only allocate a new index when metadata actually changes. A normal
    // import must never expose, relabel or restore a private original.
    if(!dupe||!i.hidden&&(i.trash||!i.tags.containsAll(tags)||!path.isEmpty()&&!i.albums.contains(path)
      ||i.takenDay==0&&file.takenDay!=0||Index.needsSuffix(i,file.name))){
     // A location-only duplicate keeps the existing hash. edit() shares
     // the original record until writable() detaches it below.
     if(x==before)x=edit();
     if(dupe)i=x.withMediaSuffix(i,file.name);
     else{i=new Item(x.next,file.hash,file.name,System.currentTimeMillis(),file.size);x.add(i);}
     i=writable(x,i);
     if(i.takenDay==0)i.takenDay=file.takenDay;
     i.trash=false;i.tags.addAll(tags);
     if(!path.isEmpty()){x.folders.add(path);i.albums.add(path);}
    }
    File dest=original(i);
    boolean missing=!dest.isFile();
    boolean replace=i.hash.equals(file.hash)&&(missing||!verified(dest,file.hash,file.size));
    if(pending!=null)pending.check();
    if(replace){
     Files.move(file.file.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    }
    results.add(new Result(i,dupe));
   }
   if(x!=before)save(x,pending);
   published=true;return results;
  }finally{finishInstall(plan,published);}
 }
 // Called only after explicit consent. Keep the existing identity and all
 // annotations. The old file stays referenced until the new index commits.
 interface LocationCheck {String withoutLocation(Staged full)throws IOException;}
 Item completePhoto(Item expected,Staged full,LocationCheck projection,CancelCheck cancel)throws IOException{
  cancel.check();
  if(expected==null||expected.size!=full.size||expected.hash.equals(full.hash)||
     !expected.hash.equals(projection.withoutLocation(full)))throw new IOException("无法确认照片版本");
  requireCopy(full.file,full.hash,full.size,cancel,new byte[131072]);
  return publishPhoto(expected,full,cancel);
 }
 private synchronized Item publishPhoto(Item expected,Staged full,CancelCheck cancel)throws IOException{
  Item old=livePhoto(expected.hash);
  if(old==null||old.id!=expected.id||references(full.hash))throw new IOException("图库中的照片已变化");
  requireCopy(original(old),old.hash,old.size,cancel,new byte[131072]);
  Item next=new Item(old.id,full.hash,old.name,old.created,full.size,old.type);
  next.merge(old);
  Index x=edit();
  x.byHash.remove(old.hash);x.add(next);
  x.covers.replaceAll((key,value)->value.equals(old.hash)?next.hash:value);
  for(Map.Entry<String,LinkedHashSet<String>> e:x.orders.entrySet()){
   if(!e.getValue().contains(old.hash))continue;
   LinkedHashSet<String> order=new LinkedHashSet<>();
   for(String key:e.getValue())order.add(key.equals(old.hash)?next.hash:key);
   e.setValue(order);
  }
  File dest=original(next);
  if(!Files.notExists(dest.toPath(),LinkOption.NOFOLLOW_LINKS))throw new IOException("需要重新核对照片");
  // The same journal cleans up either interrupted installs or superseded
  // versions. Recovery always skips the file referenced by the live index.
  File journal=plan("import",Arrays.asList(next.hash,old.hash));
  try{
   cancel.check();
   Files.move(full.file.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE);
   requireCopy(dest,next.hash,next.size,cancel,new byte[131072]);
   save(x,cancel);
   return next;
  }finally{recoverPlan(journal);}
 }
 interface CopyTarget {OutputStream open()throws IOException;}
 private void checkRevision(String expected)throws IOException{
  if(!state.revision.equals(expected))throw new IOException("图库已变化，请重新导出");
 }
 void exportOriginal(int id,boolean hidden,String expected,CopyTarget target)throws IOException{
  checkRevision(expected);
  Item item=scopedItem(id,hidden);
  writeOriginal(item,()->{
   // Hashing a video may take a while. Check again before opening the
   // destination, which may truncate a document on the selected provider.
   synchronized(this){checkRevision(expected);return target.open();}
  });
 }
 void writeOriginal(Item item,CopyTarget target)throws IOException{
  try(InputStream in=openVerified(item,()->true);OutputStream out=target.open()){
   if(out==null)throw new IOException("无法写入");
   if(copy(in,out,item.size)!=item.size)throw new IOException("原件未完整读取");
  }
 }
 // User cancellation is accepted only before the first non-reversible write.
 // Switching to the final step and accepting cancellation share one monitor.
 static class ArchiveJob implements CancelCheck {
  private volatile boolean cancelled;
  private boolean sealed,deciding;
  // Pause at the next I/O boundary. seal() shares this monitor so a confirmation
  // that has opened can never race through to publication in the background.
  synchronized boolean pauseForDecision(){
   if(sealed||cancelled||deciding)return false;
   deciding=true;return true;
  }
  synchronized void proceed(){deciding=false;notifyAll();}
  synchronized boolean cancel(){
   if(sealed)return false;
   cancelled=true;proceed();return true;
  }
  boolean active(){return !cancelled;}
  synchronized boolean cancellable(){return !sealed&&!cancelled;}
  public synchronized void check()throws InterruptedIOException{
   while(deciding&&!cancelled){
    try{wait();}
    catch(InterruptedException interrupted){
     Thread.currentThread().interrupt();cancel();
    }
   }
   if(cancelled)throw new InterruptedIOException("已取消操作");
  }
  synchronized void seal()throws InterruptedIOException{check();sealed=true;}
  void progress(String step,int done,int count,long bytes,long total,long need,long free){}
  LongConsumer stream(String step,int done,int count,long bytes,long total,long need,long free){
   progress(step,done,count,bytes,total,need,free);
   return n->progress(step,done,count,bytes+n,total,need,free);
  }
 }
 static final class RestoreReport {
  int added,updated,recovered,repaired,liked,labels,notes,assigned,dated,unchanged,folders;
  int ordinaryAdded,ordinaryUpdated;
  boolean layout;
  final List<Integer> examples=new ArrayList<>();
  boolean changed(){return added!=0||updated!=0||layout||folders!=0;}
  void record(Item old,Item now,boolean repair){
   if(old==null)added++;
   else{
    // Unchanged records are shared. An existing file can also be repaired
    // without changes to its index record.
    if(old==now&&!repair){unchanged++;return;}
    updated++;
    if(repair)repaired++;
    if(old.trash&&!now.trash)recovered++;
    if(!old.liked&&now.liked)liked++;
    if(old.tags.size()!=now.tags.size())labels++;
    if(old.notes.size()!=now.notes.size())notes++;
    if(old.albums.size()!=now.albums.size())assigned++;
    if(old.takenDay!=now.takenDay)dated++;
   }
   if(!now.hidden&&!now.trash){if(old==null)ordinaryAdded++;else ordinaryUpdated++;}
   if(!now.hidden&&examples.size()<10)examples.add(now.id);
  }
  String json(){
   return "{\"added\":"+added+",\"updated\":"+updated+",\"unchanged\":"+unchanged+
    ",\"ordinaryAdded\":"+ordinaryAdded+",\"ordinaryUpdated\":"+ordinaryUpdated+
    ",\"recovered\":"+recovered+",\"repaired\":"+repaired+",\"liked\":"+liked+",\"labels\":"+labels+
    ",\"notes\":"+notes+",\"assigned\":"+assigned+",\"dated\":"+dated+",\"folders\":"+folders+
    ",\"layout\":"+layout+",\"examples\":"+examples+"}";
  }
 }
 private static long totalSize(Index index)throws IOException{
  long total=0;
  for(Item item:index.items.values()){
   if(item.size>Long.MAX_VALUE-total)throw new IOException("原件总大小超出范围");
   total+=item.size;
  }
  return total;
 }
 private void writeZipOriginal(Item item,OutputStream out,ArchiveJob job,int count,Report report,long total,byte[] block)throws IOException{
  if(item==null)throw new IOException("文件已改变，请重新选择");
  File file=original(item);
  if(!file.isFile()||file.length()!=item.size)throw new IOException("找不到完整的原件，请检查备份");
  MessageDigest md=digest();
  long size=0;
  try(InputStream in=new DigestInputStream(new FileInputStream(file),md)){
   for(int n;(n=in.read(block))!=-1;){
    job.check();size+=n;
    if(size>item.size)throw new IOException("文件大小已变化，请重新备份");
    out.write(block,0,n);
    job.progress("正在导出原件",count,report.total,report.bytes+size,total,total,-1);
   }
   if(size!=item.size||!hex(md.digest()).equals(item.hash))
    throw new IOException("原件校验失败，请勿使用此次导出的文件");
  }
 }
 // Full-library reports never expose private IDs. Private reports have a separate
 // in-memory page of issue codes available only to the unlocked private activity.
 interface Progress {void update(int checked,int total);}
 static final class Report {
  final String revision;
  final int total;
  final List<Integer> issues=new ArrayList<>();
  int missing,damaged,unreadable;
  long bytes;
  String archive="";
  final List<String> privateDetails;
  Report(Index snapshot){this(snapshot,false);}
  Report(Index snapshot,boolean privateOnly){
   revision=snapshot.revision;
   privateDetails=privateOnly?new ArrayList<>():null;
   if(privateOnly){
    int count=0;for(Item item:snapshot.items.values())if(item.hidden)count++;
    total=count;
   }else total=snapshot.items.size();
  }
  void issue(Item item,int kind){
   if(privateDetails!=null){if(item.hidden)privateDetails.add("["+item.id+","+kind+"]");}
   else if(!item.hidden&&issues.size()<10)issues.add(item.id);
  }
  String privatePage(int start){
   if(privateDetails==null||start<0||start>=privateDetails.size())return "[]";
   return privateDetails.subList(start,start+Math.min(30,privateDetails.size()-start)).toString();
  }
  int problems(){return missing+damaged+unreadable;}
 }
 String revision(){return state.revision;}
 private static void checkActive(BooleanSupplier active)throws IOException{
  if(!active.getAsBoolean())throw new InterruptedIOException("已取消检查");
 }
 Report audit(boolean authorized,BooleanSupplier active,Progress progress)throws IOException{
  return auditScope(authorized,false,active,progress);
 }
 Report auditPrivate(boolean authorized,BooleanSupplier active,Progress progress)throws IOException{
  if(!authorized)throw new IOException("请先验证身份");
  return auditScope(true,true,active,progress);
 }
 private Report auditScope(boolean authorized,boolean privateOnly,BooleanSupplier active,Progress progress)throws IOException{
  Index snapshot;
  synchronized(this){
   if(!authorized&&hasPrivate())throw new IOException("请先验证身份");
   snapshot=state;
  }
  // Every edit publishes a new Index. Hashing long videos need not block readers.
  Report report=new Report(snapshot,privateOnly);
  byte[] block=new byte[131072];
  int checked=0;progress.update(0,report.total);
  for(Item item:snapshot.items.values()){
   if(privateOnly&&!item.hidden)continue;
   checkActive(active);
   File file=original(item);
   try{
    if(!file.isFile()){report.missing++;report.issue(item,0);}
    else try(InputStream in=new FileInputStream(file)){
     if(file.length()!=item.size||!matches(in,item.hash,item.size,active,block)){
      report.damaged++;report.issue(item,1);
     }else report.bytes+=item.size;
    }
   }catch(IOException|SecurityException ex){report.unreadable++;report.issue(item,2);}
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
  // Keep the user's sibling order, including ancestors with no direct items.
  view.normalize();
  Set<String> used=new HashSet<>(view.folders);
  view.folders.clear();
  for(String name:state.folders)if(used.contains(name))view.folders.add(name);
  view.mergeCovers(state);view.normalize();
  return view;
 }
 synchronized void exportZip(OutputStream target)throws IOException{exportZip(target,true);}
 synchronized void exportZip(OutputStream target,boolean includePrivate)throws IOException{
  exportBackup(target,includePrivate,false);
 }
 synchronized Report exportBackup(OutputStream target,boolean authorized,boolean ordinary)throws IOException{
  return exportBackup(()->target,authorized,ordinary,state.revision);
 }
 synchronized Report exportBackup(CopyTarget destination,boolean authorized,boolean ordinary,String expected)throws IOException{
  return exportBackup(destination,authorized,ordinary,expected,new ArchiveJob());
 }
 synchronized Report exportBackup(CopyTarget destination,boolean authorized,boolean ordinary,String expected,ArchiveJob job)throws IOException{
  job.check();
  checkRevision(expected);
  if(!ordinary&&!authorized&&hasPrivate())throw new IOException("请重新验证后导出完整备份");
  Index snapshot=ordinary?ordinaryBackup():state;
  long total=totalSize(snapshot);
  job.progress("正在写入备份目录",0,snapshot.items.size(),0,total,total,-1);
  job.check();
  OutputStream target=destination.open();
  if(target==null)throw new IOException("无法写入");
  MessageDigest md=digest();
  Report report=new Report(snapshot);
  try(ZipOutputStream out=new ZipOutputStream(new BufferedOutputStream(new DigestOutputStream(target,md)))){
   out.setLevel(0);out.putNextEntry(new ZipEntry("index.tsv"));writeIndex(snapshot,out);out.closeEntry();
   byte[] block=new byte[131072];int count=0;
   for(Item item:snapshot.items.values()){
    job.check();
    out.putNextEntry(new ZipEntry("files/"+item.hash));
    writeZipOriginal(item,out,job,count,report,total,block);
    out.closeEntry();report.bytes+=item.size;count++;
   }
   job.seal();job.progress("正在完成备份",count,count,total,total,total,-1);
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
  // Bind central directory fields to the actual local entries the ZIP reader
  // consumed. Keep compact metadata only; original file contents stay streamed.
  private static final class Local {
   long start,crc,compressed,size;
   int flags,method;
  }
  private final ArrayList<Local> records=new ArrayList<>();
  private long nextOffset,dataOffset;
  private ZipEntry pending;
  private static IOException badDirectory(){return new IOException("备份目录异常");}
  private long field(long at,int bytes)throws IOException{
   if(at<0||at>length-bytes||length-at>window.length)throw badDirectory();
   return number((int)(length-at),bytes);
  }
  private void record(ZipInputStream zip)throws IOException{
   if(pending==null)return;
   zip.closeEntry();
   Local prev=records.get(records.size()-1);
   prev.crc=pending.getCrc();prev.size=pending.getSize();prev.compressed=pending.getCompressedSize();
   if(prev.crc<0||prev.size<0||prev.compressed<0||prev.compressed>length-dataOffset)throw badDirectory();
   nextOffset=dataOffset+prev.compressed;
   if((prev.flags&8)!=0){
    // The data descriptor can start with a signature. ZIP64 uses two long sizes.
    if(field(nextOffset,4)==0x08074b50L)nextOffset+=4;
    nextOffset+=prev.size>=0xffffffffL||prev.compressed>=0xffffffffL?20:12;
   }
   pending=null;
  }
  private void next(ZipInputStream zip,String expected,String message)throws IOException{
   record(zip);
   ZipEntry e=zip.getNextEntry();
   if(e==null||!expected.equals(e.getName()))throw new IOException(message);
   long at=nextOffset;
   if(field(at,4)!=0x04034b50L||field(at+26,2)!=expected.length())throw badDirectory();
   Local entry=new Local();
   entry.start=at;entry.flags=(int)field(at+6,2);entry.method=e.getMethod();
   dataOffset=at+30+expected.length()+field(at+28,2);
   records.add(entry);pending=e;
  }
  private static long longField(byte[] extra,int pos,int end)throws IOException{
   if(pos<0||pos+8>end)throw badDirectory();
   return u32(extra,pos)|(u32(extra,pos+4)<<32);
  }
  private static void central(Local entry,byte[] h,byte[] extra)throws IOException{
   long size=u32(h,24),compressed=u32(h,20),at=u32(h,42);
   if(size==0xffffffffL||compressed==0xffffffffL||at==0xffffffffL){
    if(extra==null)throw badDirectory();
    int pos=0;
    while(pos+4<=extra.length&&u16(extra,pos)!=1)pos+=4+u16(extra,pos+2);
    if(pos+4>extra.length)throw badDirectory();
    int end=pos+4+u16(extra,pos+2);pos+=4;
    if(end>extra.length)throw badDirectory();
    if(size==0xffffffffL){size=longField(extra,pos,end);pos+=8;}
    if(compressed==0xffffffffL){compressed=longField(extra,pos,end);pos+=8;}
    if(at==0xffffffffL)at=longField(extra,pos,end);
   }
   if(u16(h,8)!=entry.flags||u16(h,10)!=entry.method||u32(h,16)!=entry.crc||
      size!=entry.size||compressed!=entry.compressed||at!=entry.start)throw badDirectory();
  }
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
   if(offset!=nextOffset||records.size()!=index.items.size()+2)throw badDirectory();
   for(int n=0;n<records.size();n++){
    checkActive(active);
    dir.readFully(header);
    Item item=n>0&&files.hasNext()?files.next():null;
    String expected=n==0?"index.tsv":item==null?"complete":"files/"+item.hash;
    if(u32(header,0)!=0x02014b50L||u16(header,28)!=expected.length()||u16(header,34)!=0)
     throw badDirectory();
    dir.readFully(name,0,expected.length());
    if(!expected.equals(new String(name,0,expected.length(),StandardCharsets.US_ASCII)))throw new IOException("备份目录异常");
    int len=u16(header,30);
    byte[] extra=len==0?null:new byte[len];
    if(len>0)dir.readFully(extra);
    central(records.get(n),header,extra);
    for(int comment=u16(header,32);comment>0;comment-=skip.length)dir.readFully(skip,0,Math.min(comment,skip.length));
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
   next(zip,"complete","备份结束标记异常");
   if(zip.read()!=1||zip.read()!=-1)throw new IOException("备份结束标记异常");
   record(zip);
   if(zip.getNextEntry()!=null)
    throw new IOException("备份结束标记异常");
   long offset=directory(index);
   checkActive(active);
   if(!complete(index.items.size()+2,offset))throw new IOException("备份尾部不完整");
  }
 }
 private static Index readBackup(ZipInputStream zip,Archive raw)throws IOException{
  raw.next(zip,"index.tsv","请选择拾光导出的 ZIP 文件");
  return parse(zip);
 }
 static Report verifyBackup(InputStream source,BooleanSupplier active,Progress progress)throws IOException{
  MessageDigest md=digest();
  Archive raw=new Archive(source,active,md);
  try(ZipInputStream in=new ZipInputStream(new BufferedInputStream(raw,65536))){
   Index incoming=readBackup(in,raw);
   Report report=new Report(incoming);
   byte[] block=new byte[131072];
   int checked=0;progress.update(0,report.total);
   for(Item item:incoming.items.values()){
    checkActive(active);
    raw.next(in,"files/"+item.hash,"备份不完整");
    if(!matches(in,item.hash,item.size,active,block))throw new IOException("备份原件校验失败");
    report.bytes=Math.addExact(report.bytes,item.size);
    progress.update(++checked,report.total);
   }
   raw.finish(in,incoming);report.archive=hex(md.digest());
   return report;
  }
 }
 synchronized int importZip(InputStream source)throws IOException{
  return restoreZip(source,new ArchiveJob()).added;
 }
 // Count a repair once even if the same item also gains a folder or label.
 synchronized RestoreReport restoreZip(InputStream source,ArchiveJob job)throws IOException{
  job.check();
  RestoreReport changes=new RestoreReport();
  Map<File,Item> pending=new LinkedHashMap<>();
  List<Item> reused=new ArrayList<>();
  Set<String> repairs=new HashSet<>();
  File plan=null;boolean saved=false;
  Archive raw=new Archive(source,job::active,null);
  try(ZipInputStream in=new ZipInputStream(new BufferedInputStream(raw,65536))){
   Index incoming=readBackup(in,raw);
   int count=incoming.items.size(),checked=0;
   long expected=totalSize(incoming),bytes=0,needed=0,free=tmp.getUsableSpace();
   byte[] block=new byte[131072];
   // First estimate uses sizes only. If an equal-length file fails its hash
   // check, include its replacement in the estimate before staging it.
   for(Item item:incoming.items.values()){
    job.check();File local=original(item);
    if(!local.isFile()||local.length()!=item.size)needed+=item.size;
   }
   job.progress("正在检查可用空间",0,count,0,expected,needed,free);
   job.check();
   if(needed>0)space(tmp,needed);
   for(Item i:incoming.items.values()){
    job.check();
    raw.next(in,"files/"+i.hash,"备份不完整");
    File dest=original(i);
    boolean sameSize=dest.isFile()&&dest.length()==i.size;
    boolean exists=false;
    if(sameSize){
     // This pass is per-file. Do not mix bytes from the local copy with ZIP bytes.
     LongConsumer checkLocal=job.stream("核对第 "+(checked+1)+" 项本机副本",checked,count,0,i.size,needed,free);
     try(InputStream local=new FileInputStream(dest)){exists=matches(local,i.hash,i.size,job::active,block,checkLocal);}
     job.check();
    }
    File stage=null;
    if(exists){
     reused.add(i);
    }else{
     if(sameSize){
      needed+=Math.min(expected-needed,i.size);
      job.progress("正在准备修复副本",checked,count,bytes,expected,needed,free);
      job.check();
     }
     if(state.byHash.containsKey(i.hash))repairs.add(i.hash);
     space(tmp,i.size);
     stage=File.createTempFile("restore",".part",tmp);pending.put(stage,i);
    }
    MessageDigest md=digest();long size=0;
    try(FileOutputStream out=stage==null?null:new FileOutputStream(stage)){
     for(int n;(n=in.read(block))!=-1;){
      job.check();size+=n;
      if(size>i.size)throw new IOException("备份校验失败");
      md.update(block,0,n);
      if(out!=null)out.write(block,0,n);
      job.progress("正在读取并校验备份",checked,count,bytes+size,expected,needed,free);
     }
     if(size!=i.size||!hex(md.digest()).equals(i.hash))throw new IOException("备份校验失败");
     if(out!=null)out.getFD().sync();
    }
    checked++;bytes+=i.size;
   }
   job.progress("正在核对备份目录",count,count,bytes,expected,needed,free);
   raw.finish(in,incoming);
   // Recheck both local files and stages after the last ZIP entry, before any repair.
   checked=0;bytes=0;
   for(Item item:reused){
    requireCopy(original(item),item.hash,item.size,job,block,job.stream("正在复核原件",checked++,count,bytes,expected,needed,free));bytes+=item.size;
   }
   for(Map.Entry<File,Item> entry:pending.entrySet()){
    Item item=entry.getValue();
    requireCopy(entry.getKey(),item.hash,item.size,job,block,job.stream("正在复核原件",checked++,count,bytes,expected,needed,free));bytes+=item.size;
   }
   job.check();
   // Do not allocate a third set of lookup tables until the entire ZIP is valid.
   Index x=edit();x.folders.addAll(incoming.folders);
   changes.folders=x.folders.size()-state.folders.size();
   for(Item i:incoming.items.values()){
    job.check();
    Item k=x.byHash.get(i.hash);
    Item old=k;
    if(k==null){k=new Item(x.next,i.hash,i.name,i.created,i.size);k.trash=i.trash;x.add(k);}
    else if(k.hidden==i.hidden)k=x.withMediaSuffix(k,i.name);
    mergeItem(x,k,i,k.trash&&i.trash);
    changes.record(old,x.byHash.get(i.hash),repairs.contains(i.hash));
   }
   x.mergeCovers(incoming);
   changes.layout=!x.covers.equals(state.covers)||!x.pinned.equals(state.pinned)||!x.orders.equals(state.orders);
   job.seal();
   job.progress("正在保存合并结果",count,count,expected,expected,needed,free);
   if(!changes.changed()&&pending.isEmpty()){saved=true;return changes;}
   List<String> hashes=new ArrayList<>(pending.size());
   for(Item item:pending.values())hashes.add(item.hash);
   plan=installPlan(hashes,false);
   for(Map.Entry<File,Item> entry:pending.entrySet()){
    File dest=original(entry.getValue());
    Files.move(entry.getKey().toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
   }
   save(x);saved=true;return changes;
  }finally{
   if(!saved)for(File stage:pending.keySet())stage.delete();
   finishInstall(plan,saved);
  }
 }
}
