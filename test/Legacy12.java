package app.shiguang.local;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
public class Legacy12 {
 public static void main(String[] args)throws Exception{
  File base=new File(args[0]);
  Vault v=new Vault(new File(base,"index12"));
  byte[] data="real 1.2".getBytes(StandardCharsets.UTF_8);
  v.receive(new ByteArrayInputStream(data),"老照片.jpg","旅行/老照片",data.length);
  v.annotate(new int[]{1},"set","夏天 回忆","第一行\n第二行","旅行/老照片",true);
  v.update("love","",new int[]{1});
  v.receive(new ByteArrayInputStream(new byte[]{12,34}),"archive.mp4","素材",2);
  v.update("trash","",new int[]{2});
  try(OutputStream zip=new FileOutputStream(new File(base,"backup12.zip"))){v.exportZip(zip);}
  Files.write(new File(base,"before.json").toPath(),v.snapshot(true,true).getBytes(StandardCharsets.UTF_8));
 }
}
