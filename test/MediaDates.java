package app.shiguang.local;

import android.database.Cursor;
import java.lang.reflect.Proxy;

/** Exercise the production row mapper without an Android device or a real photo library. */
public final class MediaDates {
 static Cursor cursor(Object... fields){
  return (Cursor)Proxy.newProxyInstance(Cursor.class.getClassLoader(),new Class<?>[]{Cursor.class},(proxy,method,params)->{
   Object value=fields[(Integer)params[0]];
   switch(method.getName()){
    case "isNull":return value==null;
    case "getLong":return value==null?0L:((Number)value).longValue();
    case "getString":return value;
    default:throw new AssertionError(method);
   }
  });
 }
 static void row(boolean video,int takenIndex,Object[] fields,String expected){
  Cursor cursor=cursor(fields);
  StringBuilder json=new StringBuilder();
  new DeviceLibrary.Entry(video,cursor,takenIndex,-1).append(json);
  if(!json.toString().equals(expected))throw new AssertionError(json.toString());
 }
 public static void main(String[] args){
  row(false,5,new Object[]{42L,"photo.jpg","1","Camera",1770000000L,1767196799999L},"[\"p42\",\"photo.jpg\",\"1\",\"Camera\",1770000000,0,1767196799999,-1]");
  row(true,6,new Object[]{7L,"clip.mp4","3","Video",1770000001L,22099L,1767196800000L},"[\"v7\",\"clip.mp4\",\"3\",\"Video\",1770000001,22,1767196800000,-1]");
  row(false,-1,new Object[]{9L,"old.jpg","8","Old",0L},"[\"p9\",\"old.jpg\",\"8\",\"Old\",0,0,0,-1]");
  row(false,5,new Object[]{10L,"new.jpg","8","Old",123L,null},"[\"p10\",\"new.jpg\",\"8\",\"Old\",123,0,0,-1]");
  row(true,-1,new Object[]{10L,"old.mp4","9","Old",124L,18000L},"[\"v10\",\"old.mp4\",\"9\",\"Old\",124,18,0,-1]");
  System.out.println("DeviceLibrary metadata mapping passed for photo, video, missing or null capture time and independent duration");
 }
}
