package app.shiguang.local;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;

/** Use the actual loopback receiver and consume its JSON with a fixed-size buffer. */
public class PCIndexCheck {
 private static final String FOLDER="旅行🌊";
 private static HttpURLConnection open(Transfer server,String path)throws IOException{
  HttpURLConnection req=(HttpURLConnection)new URL("http://"+server.host+path).openConnection(Proxy.NO_PROXY);
  req.setConnectTimeout(5000);req.setReadTimeout(45000);req.setUseCaches(false);
  return req;
 }
 private static void write(MessageDigest md,String s){md.update(s.getBytes(StandardCharsets.UTF_8));}
 private static byte[] expected(boolean share,int count){
  MessageDigest md=Vault.digest();
  write(md,"{\"share\":"+share+",\"defaultFolder\":\""+FOLDER+"\",\"library\":{\"folders\":[\""+FOLDER+"\"],\"items\":[");
  boolean first=true;
  if(share)for(int i=1;i<=count;i++){
   if(i==3||i==5)continue;
   write(md,(first?"":",")+"{\"id\":"+i+",\"name\":\"照片"+i+".jpg\",\"type\":\"图片\",\"time\":1700000000000,\"size\":123456,\"liked\":false,\"trash\":false,\"albums\":[\""+FOLDER+"\"]}");
   first=false;
  }
  write(md,"]}}");
  return md.digest();
 }
 static void read(Vault v,int count,boolean share)throws Exception{
  byte[] expected=expected(share,count);
  try(Transfer t=new Transfer(InetAddress.getByName("127.0.0.1"),v,new byte[0],FOLDER,share,()->{})){
   HttpURLConnection pair=open(t,"/pair");
   pair.setRequestMethod("POST");pair.setRequestProperty("X-Shiguang","1");pair.setRequestProperty("X-Code",t.code);
   pair.setDoOutput(true);pair.setFixedLengthStreamingMode(0);pair.getOutputStream().close();
   if(pair.getResponseCode()!=200)throw new AssertionError("pair failed");
   String cookie=pair.getHeaderField("Set-Cookie").split(";")[0];pair.disconnect();
   HttpURLConnection req=open(t,"/library");req.setRequestProperty("Cookie",cookie);
   MessageDigest md=Vault.digest();long length=0;
   try(InputStream in=req.getInputStream()){
    byte[] buf=new byte[32768];
    for(int n;(n=in.read(buf))!=-1;){md.update(buf,0,n);length+=n;}
   }finally{req.disconnect();}
   if(!Arrays.equals(expected,md.digest()))throw new AssertionError("library payload changed");
   System.out.println("PC library "+(share?"shared":"send only")+": "+length+" bytes, full response matched. "+(share?count-2:0)+" visible entries");
  }
 }
 public static void main(String[] args)throws Exception{
  int count=args.length>1?Integer.parseInt(args[1]):100000;
  Path path=Files.createTempDirectory(Paths.get(args[0]),"pc-library-");
  String folder=Vault.enc(FOLDER);
  try(BufferedWriter out=Files.newBufferedWriter(path.resolve("index.tsv"),StandardCharsets.UTF_8)){
   out.write("Shiguang/3\t"+(count+1)+"\nA\t"+folder+"\n");
   for(int i=1;i<=count;i++){
    String hash=Vault.hex(Vault.digest().digest(("item-"+i).getBytes(StandardCharsets.UTF_8)));
    out.write("F\t"+i+"\t"+hash+"\t"+Vault.enc("照片"+i+".jpg")+"\t1700000000000\t123456\t0\t"+(i==5?1:0)+"\t"+folder+"\n");
    if(i==3)out.write("H\t3\n");
    if(i%100==0)out.write("N\t"+i+"\tLocalOnly\nT\t"+i+"\tblue\n");
   }
  }
  Vault v=new Vault(path.toFile());
  read(v,count,false);read(v,count,true);
 }
}
