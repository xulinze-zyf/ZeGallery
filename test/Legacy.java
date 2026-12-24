package app.shiguang.local;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
public class Legacy {
 static void put(Vault v,String value,String name,String path)throws Exception{
  byte[] data=value.getBytes(StandardCharsets.UTF_8);
  v.receive(new ByteArrayInputStream(data),name,path,data.length);
 }
 public static void main(String[] args)throws Exception{
  File dir=new File(args[0]);
  Vault v=new Vault(new File(dir,"gallery"));
  put(v,"photo","海边.jpg","旅行/夏天/海边");put(v,"photo","另一个名字.jpg","素材");
  put(v,"video","风.mp4","旅行/夏天/海边");put(v,"cat","猫.jpg","旅行相册");
  v.update("love","",new int[]{1});v.update("trash","",new int[]{2});
  try(OutputStream out=new FileOutputStream(new File(dir,"v11.zip"))){v.exportZip(out);}
 }
}
