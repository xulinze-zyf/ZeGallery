package app.shiguang.local;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

public class Privacy {
 static void require(boolean ok,String what){if(!ok)throw new AssertionError(what);}
 static BufferedImage scale(BufferedImage image,int w,int h){
  BufferedImage out=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
  Graphics2D g=out.createGraphics();
  g.drawImage(image.getScaledInstance(w,h,Image.SCALE_AREA_AVERAGING),0,0,null);g.dispose();return out;
 }
 static Comparison.Sample signature(int id,BufferedImage image){
  int w=image.getWidth(),h=image.getHeight();
  return Comparison.fromPixels(id,w,h,image.getRGB(0,0,w,h,null,0,w));
 }
 public static void main(String[] args)throws Exception{
  File base=Files.createTempDirectory(Paths.get(args[0]),"privacy").toFile();
  Vault db=new Vault(new File(base,"gallery"));
  byte[] bytes=Files.readAllBytes(Paths.get(args[0],"boat.jpg"));
  db.receive(new ByteArrayInputStream(bytes),"hidden.jpg","summer",bytes.length);
  db.annotate(new int[]{1},"set","hidden-tag","secret message","summer",true);
  db.receive(new ByteArrayInputStream(new byte[]{1}),"another.jpg","",1);
  db.privacy(new int[]{1},true);
  db=new Vault(db.base);
  String local=db.snapshot(true,true),pc=db.snapshot(true,false),secret=db.snapshot(true,true,true);
  require(db.hasPrivate()&&!local.contains("hidden")&&!local.contains("secret")&&!local.contains("summer\",1]")&&!pc.contains("hidden"),"public leak");
  require(secret.contains("hidden.jpg")&&secret.contains("secret message")&&!secret.contains("another.jpg"),"private scope");
  require(db.scopedItem(1,false)==null&&db.scopedItem(1,true)!=null&&db.publicImages().size()==1,"scope");
  try{db.privacy(new int[]{2,1},true);throw new AssertionError("partial");}catch(IOException expected){}
  require(!db.item(2).hidden,"partial batch");
  db.update("trash","",new int[]{1});
  require(db.receive(new ByteArrayInputStream(bytes),"duplicate.jpg","new",bytes.length).duplicate,"dedup");
  require(db.item(1).hidden&&db.item(1).trash&&!db.item(1).albums.contains("new"),"hidden undeleted");
  ByteArrayOutputStream saved=new ByteArrayOutputStream();
  try{db.exportZip(saved,false);throw new AssertionError("unverified export");}catch(IOException expected){}
  require(saved.size()==0,"wrote unauthorized data");
  db.exportZip(saved,true);Vault copy=new Vault(new File(base,"copy"));
  require(copy.importZip(new ByteArrayInputStream(saved.toByteArray()))==2,"ZIP partial");
  require(copy.item(1).hidden&&copy.item(1).trash&&copy.item(1).tags.contains("hidden-tag"),"private ZIP");
  copy.update("restore","",new int[]{1});copy.privacy(new int[]{1},false);
  require(copy.snapshot(true,true).contains("hidden.jpg")&&!copy.hasPrivate(),"public restore");
  File cache=new File(base,"preview");require(cache.mkdir(),"cache directory");
  File preview=new File(cache,copy.item(1).hash+".jpg"),other=new File(cache,"other.jpg");
  Files.write(preview.toPath(),bytes);Files.write(other.toPath(),bytes);
  require(new PreviewCache(cache,false).bytes==bytes.length,"stats");
  PreviewCache clean=new PreviewCache(cache,true);
  require(clean.released==bytes.length&&!preview.exists()&&other.isFile(),"limited cleanup");
  require(Arrays.equals(bytes,Files.readAllBytes(copy.original(copy.item(1)).toPath())),"lost original");
  System.out.println("Privacy scopes, atomic moves, duplicate imports, guarded backup, private trash and cache safety passed");
  BufferedImage photo=ImageIO.read(new ByteArrayInputStream(bytes));
  BufferedImage smaller=scale(photo,photo.getWidth()/2,photo.getHeight()/2);
  ByteArrayOutputStream jpg=new ByteArrayOutputStream();ImageIO.write(smaller,"jpg",jpg);
  Comparison comparison=new Comparison();
  comparison.add(signature(1,photo));
  comparison.add(signature(2,ImageIO.read(new ByteArrayInputStream(jpg.toByteArray()))));
  comparison.add(signature(3,new BufferedImage(photo.getWidth(),photo.getHeight(),BufferedImage.TYPE_INT_RGB)));
  comparison.add(signature(4,scale(photo,photo.getWidth(),photo.getHeight()*2)));
  require("[[1, 2]]".equals(comparison.json()),"candidate set "+comparison.json());
  System.out.println("JPEG recompression and 50% resize grouped. Unrelated and different-aspect pictures excluded.");
 }
}
