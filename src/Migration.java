package app.shiguang.local;

import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import javax.crypto.*;
import javax.crypto.spec.*;

/** A single foreground-only migration, with a new random QR secret for each session. */
final class Migration implements Closeable {
 interface Events {void on(String stage,String detail,int percent,int count,long total);}
 private static final int BLOCK=256*1024;
 private static final int MAGIC=0x53474d32;
 private static final SecureRandom R=new SecureRandom();
 private static final byte[] PULL={0x52,0x45,0x51}, OK={0x4f,0x4b};
 private volatile Socket peer;
 private volatile ServerSocket server;
 private volatile boolean stopped,approved;
 private final CountDownLatch ready=new CountDownLatch(1);
 private final Vault db;
 private final Events events;
 private long lastEvent;
 static final class Failure extends IOException {Failure(String msg){super(msg);}}
 static byte[] random(int count){byte[] b=new byte[count];R.nextBytes(b);return b;}
 Migration(Vault db,Events events){this.db=db;this.events=events;}
 void cancel(){stopped=true;ready.countDown();}
 public void close(){
  cancel();
  try{if(server!=null)server.close();}catch(Exception ignored){}
  try{if(peer!=null)peer.close();}catch(Exception ignored){}
 }
 void allow(){approved=true;ready.countDown();}
 private void check()throws IOException{if(stopped)throw new InterruptedIOException("已取消");}
 static final class Ticket{
  final InetAddress address;
  final int port;
  final byte[] key;
  Ticket(InetAddress a,int p,byte[] k){address=a;port=p;key=k;}
  String code(){return "SG2:"+address.getHostAddress()+":"+port+":"+Vault.hex(key).toUpperCase(Locale.ROOT);}
  static Ticket parse(String raw)throws IOException{
   try{
    String[] fields=raw.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+","").split(":",-1);
    if(fields.length!=4||!fields[0].equals("SG2")||!fields[1].matches("[0-9]{1,3}([.][0-9]{1,3}){3}")||
       !fields[2].matches("[0-9]{4,5}")||!fields[3].matches("[A-F0-9]{32}"))throw new IllegalArgumentException();
    byte[] ip=new byte[4],key=new byte[16];
    String[] parts=fields[1].split("[.]");
    for(int i=0;i<4;i++){int n=Integer.parseInt(parts[i]);if(n>255)throw new IllegalArgumentException();ip[i]=(byte)n;}
    InetAddress addr=InetAddress.getByAddress(ip);int port=Integer.parseInt(fields[2]);
    if(!addr.isSiteLocalAddress()||port<1024||port>65535)throw new IllegalArgumentException();
    for(int i=0;i<key.length;i++)key[i]=(byte)Integer.parseInt(fields[3].substring(2*i,2*i+2),16);
    return new Ticket(addr,port,key);
   }catch(Exception ex){throw new Failure("换机码无效。请扫描旧手机当前显示的二维码，或输入完整换机码");}
  }
 }
 private static byte[] kdf(byte[] secret,byte[] nonces,int label)throws GeneralSecurityException{
  Mac h=Mac.getInstance("HmacSHA256");h.init(new SecretKeySpec(secret,"HmacSHA256"));
  h.update("Shiguang/migration/v2".getBytes(StandardCharsets.US_ASCII));h.update((byte)label);return h.doFinal(nonces);
 }
 private static final class Channel {
  private final DataOutputStream out;
  private final DataInputStream in;
  private final SecretKeySpec tx,rx;
  private long sent,received;
  final String digits;
  Channel(Socket s,boolean source,byte[] secret)throws Exception{
   s.setTcpNoDelay(true);s.setSoTimeout(12000);
   out=new DataOutputStream(new BufferedOutputStream(s.getOutputStream(),65536));
   in=new DataInputStream(new BufferedInputStream(s.getInputStream(),65536));
   byte[] nonce=random(64);
   if(source){
    if(in.readInt()!=MAGIC)throw new IOException();
    in.readFully(nonce,0,32);out.write(nonce,32,32);out.flush();
   }else{
    out.writeInt(MAGIC);out.write(nonce,0,32);out.flush();in.readFully(nonce,32,32);
   }
   tx=new SecretKeySpec(kdf(secret,nonce,source?1:2),"AES");
   rx=new SecretKeySpec(kdf(secret,nonce,source?2:1),"AES");
   int value=ByteBuffer.wrap(kdf(secret,nonce,3)).getInt()&0x7fffffff;
   digits=String.format(Locale.ROOT,"%06d",value%1000000);
   if(source){expect(PULL);send(OK);}
   else{send(PULL);expect(OK);}
   s.setSoTimeout(600000);
  }
  private static Cipher cipher(SecretKeySpec key,long seq,int mode)throws Exception{
   Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
   c.init(mode,key,new GCMParameterSpec(128,ByteBuffer.allocate(12).putInt(MAGIC).putLong(seq).array()));
   return c;
  }
  void send(byte[] b)throws Exception{send(b,0,b.length);}
  void send(byte[] b,int start,int n)throws Exception{
   if(n>BLOCK)throw new IOException();
   byte[] sealed=cipher(tx,sent++,Cipher.ENCRYPT_MODE).doFinal(b,start,n);
   out.writeInt(sealed.length);out.write(sealed);out.flush();
  }
  byte[] receive(int max)throws Exception{
   int size=in.readInt();if(size<=16||size>max+16||size>BLOCK+16)throw new IOException();
   byte[] sealed=new byte[size];in.readFully(sealed);
   return cipher(rx,received++,Cipher.DECRYPT_MODE).doFinal(sealed);
  }
  void expect(byte[] b)throws Exception{if(!MessageDigest.isEqual(b,receive(b.length)))throw new IOException();}
  void number(long v)throws Exception{send(ByteBuffer.allocate(8).putLong(v).array());}
  long number()throws Exception{byte[] b=receive(8);if(b.length!=8)throw new IOException();return ByteBuffer.wrap(b).getLong();}
 }
 private static long bytes(Vault.Index index)throws IOException{
  long size=0;
  for(Vault.Item it:index.items.values()){
   if(it.trash||it.size>Long.MAX_VALUE-size)throw new IOException();
   size+=it.size;
  }
  return size;
 }
 private void progress(String stage,int number,int count,long done,long size){
  long now=System.nanoTime();
  if(lastEvent!=0&&now-lastEvent<180000000L)return;
  lastEvent=now;
  events.on(stage,number+" / "+count+" 项",size==0?0:(int)Math.min(99,100.0*done/size),count,size);
 }
 void send(InetAddress address)throws Exception{send(address,true);}
 void send(InetAddress address,boolean authorized)throws Exception{
  if(address==null||(!address.isSiteLocalAddress()&&!address.isLoopbackAddress()))throw new Failure("请先连接家庭 Wi-Fi，再开启换机");
  Vault.Index index=db.live();
  if(!authorized)for(Vault.Item item:index.items.values())if(item.hidden)throw new Failure("请重新验证身份后发送");
  if(index.items.isEmpty()&&index.folders.isEmpty())throw new Failure("还没有可迁移的收藏");
  int count=index.items.size();long total=bytes(index);
  server=new ServerSocket();check();server.bind(new InetSocketAddress(address,0),2);
  Ticket ticket=new Ticket(address,server.getLocalPort(),random(16));
  events.on("qr",ticket.code(),0,count,total);
  long end=System.nanoTime()+300000000000L;Channel ch=null;
  for(int attempt=0;attempt<6;attempt++){
   check();long left=(end-System.nanoTime())/1000000L;
   if(left<=0)break;
   server.setSoTimeout((int)left);
   try{peer=server.accept();}catch(SocketTimeoutException timeout){break;}
   try{check();ch=new Channel(peer,true,ticket.key);break;}catch(Exception bad){peer.close();}
  }
  server.close();
  if(ch==null)throw new Failure("换机码已过期，请重新生成");
  events.on("approve",ch.digits,0,count,total);
  if(!ready.await(3,TimeUnit.MINUTES)||!approved)throw new Failure("本次换机未确认");
  check();
  byte[] manifest=Vault.serialize(index);ch.number(manifest.length);
  for(int i=0;i<manifest.length;i+=BLOCK)ch.send(manifest,i,Math.min(BLOCK,manifest.length-i));
  byte[] buffer=new byte[BLOCK];long done=0;int n=0;
  events.on("sending","正在核对已有文件",0,count,total);
  for(Vault.Item it:index.items.values()){
   check();n++;long offset=ch.number();if(offset<0||offset>it.size)throw new IOException();
   done+=offset;
   if(offset<it.size){
    try(RandomAccessFile src=new RandomAccessFile(db.original(it),"r")){
     if(src.length()!=it.size)throw new Failure("有原件无法读取，请检查旧手机");
     src.seek(offset);
     while(offset<it.size){
      check();int len=(int)Math.min(BLOCK,it.size-offset);src.readFully(buffer,0,len);
      ch.send(buffer,0,len);done+=len;offset+=len;progress("sending",n,count,done,total);
     }
    }
   }
  }
  events.on("sending","等待新手机完成校验",99,count,total);
  ch.expect(OK);events.on("sent","新手机已确认接收，旧手机的原件全部保留。",100,count,total);
 }
 private void hashFile(File f,MessageDigest md)throws IOException{
  try(InputStream in=new FileInputStream(f)){byte[] b=new byte[BLOCK];for(int n;(n=in.read(b))!=-1;){check();md.update(b,0,n);}}
 }
 private boolean same(File f,Vault.Item it)throws IOException{
  if(!f.isFile()||f.length()!=it.size)return false;
  MessageDigest md=Vault.digest();hashFile(f,md);return Vault.hex(md.digest()).equals(it.hash);
 }
 void receive(Ticket t)throws Exception{
  peer=new Socket();check();peer.connect(new InetSocketAddress(t.address,t.port),12000);
  Channel ch=new Channel(peer,false,t.key);events.on("waiting",ch.digits,0,0,0);
  long length=ch.number();if(length<=0||length>(32L<<20))throw new IOException();
  byte[] bytes=new byte[(int)length];
  for(int off=0;off<length;){
   check();byte[] next=ch.receive((int)Math.min(BLOCK,length-off));System.arraycopy(next,0,bytes,off,next.length);off+=next.length;
  }
  Vault.Index index=Vault.parse(new ByteArrayInputStream(bytes));
  Set<String> stage=new LinkedHashSet<>();
  long total=bytes(index),needed=0,done=0;int count=index.items.size(),n=0;
  for(Vault.Item it:index.items.values()){
   File f=db.original(it),p=db.staged(it.hash);
   if(!f.isFile()||f.length()!=it.size)needed+=it.size-(p.length()<=it.size?p.length():0);
  }
  if(needed>db.base.getUsableSpace()-16777216L)throw new Failure("新手机空间不足，清理空间后重新扫码即可续传");
  events.on("receiving","正在核对已有文件",0,count,total);
  for(Vault.Item it:index.items.values()){
   check();n++;
   File dst=db.original(it),file=db.staged(it.hash);
   if(same(dst,it)){
    ch.number(it.size);file.delete();done+=it.size;progress("receiving",n,count,done,total);continue;
   }
   MessageDigest md=Vault.digest();
   long offset=file.length();
   if(offset>it.size||offset==it.size&&offset>0&&!same(file,it))offset=0;
   if(offset>0)hashFile(file,md);
   if(it.size-offset>db.base.getUsableSpace()-16777216L)throw new Failure("手机可用空间不足");
   ch.number(offset);done+=offset;
   try(RandomAccessFile out=new RandomAccessFile(file,"rw")){
    out.setLength(offset);out.seek(offset);
    while(offset<it.size){
     check();byte[] chunk=ch.receive((int)Math.min(BLOCK,it.size-offset));
     out.write(chunk);md.update(chunk);offset+=chunk.length;done+=chunk.length;progress("receiving",n,count,done,total);
    }
    out.getFD().sync();
   }
   if(!Vault.hex(md.digest()).equals(it.hash)){file.delete();throw new Failure("有文件校验失败，未合并。请检查旧手机原件后重试");}
   stage.add(it.hash);
  }
  check();events.on("receiving","校验通过，正在合并收藏夹",99,count,total);
  int added=db.mergeVerified(index,stage,this::check);
  try{ch.send(OK);}catch(Exception ignored){}
  events.on("received","新增 "+added+" 项，合并 "+(count-added)+" 项。已保留新手机原有的收藏。",100,count,total);
 }
}
