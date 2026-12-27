package app.shiguang.local;

import android.database.Cursor;
import java.lang.reflect.Proxy;

/** Exercise the production row mapper without an Android device or a real photo library. */
public final class MediaDates {
 static Cursor cursor(String[] names,Object... fields){
  return (Cursor)Proxy.newProxyInstance(Cursor.class.getClassLoader(),new Class<?>[]{Cursor.class},(proxy,method,params)->{
   if(method.getName().equals("getColumnIndex"))return java.util.Arrays.asList(names).indexOf(params[0]);
   Object value=fields[(Integer)params[0]];
   switch(method.getName()){
    case "isNull":return value==null;
    case "getLong":return value==null?0L:((Number)value).longValue();
    case "getString":return value;
    default:throw new AssertionError(method);
   }
  });
 }
 static DeviceLibrary.Entry entry(boolean video,String[] names,Object... fields){
  Cursor c=cursor(names,fields);
  return new DeviceLibrary.Entry(video,c,new DeviceLibrary.Columns(c));
 }
 static void row(boolean video,String order,Object[] fields,String expected){
  StringBuilder json=new StringBuilder();
  entry(video,order.split(" "),fields).append(json);
  if(!json.toString().equals(expected))throw new AssertionError(json.toString());
 }
 public static void main(String[] args){
  row(false,"_id _display_name bucket_id bucket_display_name date_added datetaken",new Object[]{42L,"photo.jpg","1","Camera",1770000000L,1767196799999L},"[\"p42\",\"photo.jpg\",\"1\",\"Camera\",1770000000,0,1767196799999,-1]");
  row(true,"_id _display_name bucket_id bucket_display_name date_added duration datetaken",new Object[]{7L,"clip.mp4","3","Video",1770000001L,22099L,1767196800000L},"[\"v7\",\"clip.mp4\",\"3\",\"Video\",1770000001,22,1767196800000,-1]");
  row(false,"_id _display_name bucket_id bucket_display_name date_added",new Object[]{9L,"old.jpg","8","Old",0L},"[\"p9\",\"old.jpg\",\"8\",\"Old\",0,0,0,-1]");
  row(false,"_id _display_name bucket_id bucket_display_name date_added datetaken",new Object[]{10L,"new.jpg","8","Old",123L,null},"[\"p10\",\"new.jpg\",\"8\",\"Old\",123,0,0,-1]");
  row(true,"_id _display_name bucket_id bucket_display_name date_added duration",new Object[]{10L,"old.mp4","9","Old",124L,18000L},"[\"v10\",\"old.mp4\",\"9\",\"Old\",124,18,0,-1]");
  // Returned order: _size, bucket_display_name, bucket_id, _display_name, date_added, duration, _id, datetaken.
  row(true,"_size bucket_display_name bucket_id _display_name date_added duration _id datetaken",new Object[]{34816L,"旅行","100","sea.mp4",99L,5304L,72L,1200L},
      "[\"v72\",\"sea.mp4\",\"100\",\"旅行\",99,5,1200,34816]");
  row(true,"_size _id",new Object[]{999L,24L},"[\"v24\",\"v24\",\"其他相册\",\"其他相册\",0,0,0,999]");
  row(false,"_display_name _id",new Object[]{"海.jpg",8L},"[\"p8\",\"海.jpg\",\"其他相册\",\"其他相册\",0,0,0,-1]");
  try{entry(false,new String[]{"_size"},8L);throw new AssertionError("no valid ID");}catch(IllegalArgumentException expected){}
  System.out.println("DeviceLibrary named columns, missing fields, capture time, video duration and reordered metadata passed");
 }
}
