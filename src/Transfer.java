package app.shiguang.local;

import java.io.*;
import java.net.*;
import java.security.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/** Temporary, user-started LAN session. The phone serves the PC page and accepts one paired browser. */
final class Transfer implements Closeable {
 final Vault vault;
 final ServerSocket socket=new ServerSocket();
 final byte[] page;
 final String host,code,secret,preferred;
 final boolean share;
 final Set<Socket> clients=Collections.newSetFromMap(new ConcurrentHashMap<Socket,Boolean>());
 final ExecutorService pool=Executors.newFixedThreadPool(5);
 volatile boolean paired,stopped;
 volatile long last=System.nanoTime();
 volatile int received;
 volatile int added;
 private int tries;
 private final HashMap<String,String> done=new HashMap<>();
 private final Object upload=new Object();
 private static final long IDLE_NANOS=TimeUnit.MINUTES.toNanos(10);
 private static final class Upload {
  final File file;
  final MessageDigest digest=Vault.digest();
  long offset,touched;
  Upload(File dir)throws IOException{file=File.createTempFile("lan",".part",dir);}
 }
 private final Map<String,Upload> partials=new HashMap<>();
 final Runnable changed;
 static final int CHUNK=2*1024*1024;
 Transfer(InetAddress addr,Vault lib,byte[] html,String folder,boolean allowRead,Runnable changed)throws IOException{
  this.changed=changed;vault=lib;page=html;preferred=folder;share=allowRead;
  SecureRandom rand=new SecureRandom();
  code=String.format(Locale.ROOT,"%08d",rand.nextInt(100000000));byte[] buf=new byte[32];rand.nextBytes(buf);
  secret=Vault.hex(buf);
  socket.setReuseAddress(true);
  try{socket.bind(new InetSocketAddress(addr,8765),8);}catch(BindException e){socket.bind(new InetSocketAddress(addr,0),8);}
  socket.setSoTimeout(1000);host=addr.getHostAddress()+":"+socket.getLocalPort();
  new Thread(this::listen,"Shiguang-LAN").start();
 }
 void listen(){
  try{
   while(!stopped){
    if((System.nanoTime()-last)>IDLE_NANOS||tries>=6)break;
    try{
     Socket s=socket.accept();if(stopped||clients.size()>=10){s.close();continue;}
     clients.add(s);s.setSoTimeout(30000);
     try{pool.execute(()->serve(s));}catch(RejectedExecutionException ex){s.close();}
    }catch(SocketTimeoutException ignored){}
   }
  }catch(IOException ignored){}finally{close();}
 }
 public void close(){
  synchronized(this){if(stopped)return;stopped=true;}
  try{socket.close();}catch(IOException ignored){}
  for(Socket s:clients)try{s.close();}catch(IOException ignored){}
  pool.shutdownNow();
  synchronized(upload){clearPartials(true);}
  changed.run();
 }
 String status(){
  return "{\"url\":"+Vault.quote("http://"+host)+",\"code\":"+Vault.quote(paired?"":code)+",\"paired\":"+paired+",\"count\":"+received+",\"added\":"+added+",\"share\":"+share+",\"stopped\":"+stopped+"}";
 }
 static String line(InputStream in)throws IOException{
  StringBuilder b=new StringBuilder();
  int n;
  while((n=in.read())!=-1&&n!='\n'){
   if(b.length()>12288)throw new IOException();
   if(n!='\r')b.append((char)n);
  }
  if(n<0)throw new EOFException();
  return b.toString();
 }
 static String reason(int status){
  switch(status){case 200:return "OK";case 403:return "Forbidden";case 409:return "Conflict";case 206:return "Partial Content";case 404:return "Not Found";default:return "Bad Request";}
 }
 static void head(OutputStream o,int status,String mime,long len,String extra)throws IOException{
  String header="HTTP/1.1 "+status+" "+reason(status)+"\r\nContent-Type: "+mime+(len<0?"":"\r\nContent-Length: "+len)+
   "\r\nConnection: close\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY\r\nCross-Origin-Resource-Policy: same-origin\r\nContent-Security-Policy: default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src 'self' blob:; media-src 'self' blob:; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'\r\n"+extra+"\r\n";
  o.write(header.getBytes(StandardCharsets.US_ASCII));
 }
 static void json(OutputStream out,int status,String body,String extra)throws IOException{
  byte[] data=body.getBytes(StandardCharsets.UTF_8);head(out,status,"application/json; charset=utf-8",data.length,extra);out.write(data);
 }
 static void ok(OutputStream o,String body)throws IOException{json(o,200,body,"");}
 static void error(OutputStream o,int status,String msg)throws IOException{json(o,status,"{\"error\":"+Vault.quote(msg)+"}","");}
 static boolean cookie(Map<String,String> h,String secret){
  for(String c:h.getOrDefault("cookie","").split(";"))if(c.trim().equals("sg_private="+secret))return true;
  return false;
 }
 private synchronized void pair(String value,OutputStream o)throws IOException{
  if(stopped||paired||tries>=6){error(o,403,"配对码已失效，请在手机上重新开启直传");return;}
  if(!code.equals(value)){tries++;error(o,403,"配对码不正确，请查看手机");return;}
  last=System.nanoTime();paired=true;
  json(o,200,"{}","Set-Cookie: sg_private="+secret+"; HttpOnly; SameSite=Strict; Path=/\r\n");changed.run();
 }
 private void serve(Socket s){
  try(Socket closing=s;BufferedInputStream in=new BufferedInputStream(closing.getInputStream(),65536);OutputStream o=closing.getOutputStream()){
   String[] req=line(in).split(" ");if(req.length!=3)return;
   Map<String,String> h=new HashMap<>();
   for(int i=0;i<48;i++){
    String l=line(in);if(l.isEmpty())break;
    int k=l.indexOf(':');if(k<1)return;
    String key=l.substring(0,k).trim().toLowerCase(Locale.ROOT);if(h.put(key,l.substring(k+1).trim())!=null)return;
   }
   if(!host.equals(h.get("host"))||!h.getOrDefault("origin","http://"+host).equals("http://"+host)||h.containsKey("transfer-encoding")){
    error(o,403,"仅允许本机页面");return;
   }
   String[] split=req[1].split("\\?",2);String path=split[0];boolean post="POST".equals(req[0]);
   if(!post&&!"GET".equals(req[0])){error(o,400,"不支持的请求");return;}
   if(!post&&path.equals("/")){head(o,200,"text/html; charset=utf-8",page.length,"");o.write(page);return;}
   if(post&&!"1".equals(h.get("x-shiguang"))){error(o,403,"无效的请求");return;}
   if(post&&path.equals("/pair")){pair(h.get("x-code"),o);return;}
   if(!paired||stopped||!cookie(h,secret)){error(o,403,"请在手机上开启电脑直传并配对");return;}
   last=System.nanoTime();
   Map<String,String> q=new HashMap<>();
   if(split.length>1)for(String p:split[1].split("&")){String[] a=p.split("=",2);if(a.length==2)q.put(a[0],Vault.dec(a[1]));}
   if(!post&&path.equals("/library")){
    // Connection: close delimits this streamed response. No second copy or counting pass.
    head(o,200,"application/json; charset=utf-8",-1,"");
    Writer out=new BufferedWriter(new OutputStreamWriter(o,StandardCharsets.UTF_8),16384);
    out.write("{\"share\":"+share+",\"defaultFolder\":"+Vault.quote(preferred)+",\"library\":");
    vault.writePC(out,share);out.write('}');out.flush();return;
   }
   if(!post&&share&&(path.startsWith("/download/")||path.startsWith("/preview/"))){
    Vault.Item it=vault.scopedItem(Integer.parseInt(path.substring(path.lastIndexOf('/')+1)),false);
    if(it==null||it.trash){error(o,404,"没有此文件");return;}
    boolean inline=path.startsWith("/preview/")&&it.type.equals("图片");
    String mime=inline?mime(it.name):"application/octet-stream";
    InputStream checked;
    try{checked=vault.openVerified(it,()->!stopped);}
    catch(IOException invalid){error(o,409,"原件未通过校验，请在手机上检查备份或重新导入");return;}
    try(InputStream f=checked){
     Vault.Item current=vault.scopedItem(it.id,false);
     if(stopped||current==null||current.trash||!current.hash.equals(it.hash)){error(o,404,"没有此文件");return;}
     head(o,200,mime,it.size,"Content-Disposition: "+(inline?"inline":"attachment")+"; filename*=UTF-8''"+Vault.enc(it.name).replace("+","%20")+"\r\n");
     Vault.copy(f,o,it.size);
    }return;
   }
   if(post){
    try{
     String folder=Vault.folder(q.getOrDefault("folder",""));
     if(path.equals("/folder")||share&&path.equals("/add")){
      if(path.equals("/folder"))vault.update("make",folder,new int[0]);
      else vault.addFromPC(Integer.parseInt(q.get("id")),folder);
      ok(o,"{\"folder\":"+Vault.quote(folder)+"}");changed.run();return;
     }
     if(path.equals("/part")){
      long len=Long.parseLong(h.getOrDefault("content-length","0"));
      String result=part(in,len,q,folder);
      ok(o,result);return;
     }
    }catch(Exception e){error(o,400,e instanceof IOException&&e.getMessage()!=null?e.getMessage():"传输中断，请重试");return;}
   }
   error(o,404,"不可用");
  }catch(Exception ignored){}finally{clients.remove(s);}
 }
 static String mime(String name){
  String ext=name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
  switch(ext){
   case "jpg":case "jpeg":case "jpe":case "jfif":return "image/jpeg";
   case "png":case "apng":return "image/png";
   case "avif":case "gif":case "webp":case "bmp":case "heif":case "heic":return "image/"+ext;
   case "m4v":case "mp4":return "video/mp4";case "mp3":return "audio/mpeg";case "mov":return "video/quicktime";
   case "m4a":return "audio/mp4";case "mkv":return "video/x-matroska";case "webm":return "video/webm";case "3gp":case "3gpp":return "video/3gpp";
   case "wav":case "flac":case "ogg":case "aac":return "audio/"+ext;
   default:return "application/octet-stream";
  }
 }
 // Protect every upload's cursor, hash and file together with the upload lock.
 private void clearPartials(boolean all){
  long now=System.nanoTime();
  Iterator<Upload> it=partials.values().iterator();
  while(it.hasNext()){
   Upload u=it.next();
   if(all||now-u.touched>IDLE_NANOS){it.remove();u.file.delete();}
  }
 }
 String part(InputStream in,long bytes,Map<String,String> q,String folder)throws IOException{
  String name=Vault.clean(q.get("name")),uid=q.getOrDefault("uid","");
  long total=Long.parseLong(q.get("total")),start=Long.parseLong(q.get("start"));
  if(bytes<0||bytes>CHUNK||start<0||total<0||start>total||bytes>total-start||!uid.matches("[A-Za-z0-9_-]{8,72}"))throw new IOException("请重试该文件");
  String tags=q.getOrDefault("tags","");if(tags.length()>240)throw new IOException("标签内容过长");
  String key=uid+"\n"+name+"\n"+total+"\n"+folder+"\n"+tags;
  byte[] buf=new byte[(int)bytes];new DataInputStream(in).readFully(buf);
  synchronized(upload){
   if(stopped)throw new IOException("直传已关闭");
   if(done.containsKey(key))return done.get(key);
   clearPartials(false);
   Upload u=partials.get(key);
   if(u==null){
    if(start!=0)return "{\"next\":0}";
    Vault.space(vault.tmp,total);
    u=new Upload(vault.tmp);partials.put(key,u);
   }
   if(!u.file.isFile()||u.file.length()!=u.offset){
    partials.remove(key);u.file.delete();
    return "{\"next\":0}";
   }
   u.touched=System.nanoTime();
   if(u.offset==start){
    try{
     Vault.space(vault.tmp,bytes);
     try(RandomAccessFile f=new RandomAccessFile(u.file,"rw")){
      f.seek(u.offset);f.write(buf);f.setLength(u.offset+bytes);
      if(u.offset+bytes==total)f.getFD().sync();
     }
    }catch(IOException ex){partials.remove(key);u.file.delete();throw new IOException("写入失败，请检查手机空间");}
    u.digest.update(buf);u.offset+=bytes;
   }
   if(u.offset<total)return "{\"next\":"+u.offset+"}";
   try{
    Vault.Result result=vault.commit(u.file,Vault.hex(u.digest.digest()),name,folder,tags,()->{
     if(stopped)throw new InterruptedIOException("直传已关闭");
    });
    String reply="{\"next\":"+total+",\"done\":true,\"duplicate\":"+result.duplicate+"}";
    if(done.size()>4096)done.clear();
    done.put(key,reply);if(!result.duplicate)added++;received++;changed.run();return reply;
   }finally{partials.remove(key);u.file.delete();}
  }
 }
}
