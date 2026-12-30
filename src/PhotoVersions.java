package app.shiguang.local;

import android.media.ExifInterface;
import android.os.Build;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.BooleanSupplier;

/**
 * Recognize the two byte streams Android can return for one photo. Compare a
 * projection with a verified raw digest, never two projections. This is only
 * an import/consent hint. Removal always requires two byte-identical files.
 */
final class PhotoVersions {
 interface Stream {InputStream open()throws IOException;}
 private static final String[] GPS={
  "GPSVersionID","GPSLatitudeRef","GPSLatitude","GPSLongitudeRef","GPSLongitude",
  "GPSAltitudeRef","GPSAltitude","GPSTimeStamp","GPSSatellites","GPSStatus",
  "GPSMeasureMode","GPSDOP","GPSSpeedRef","GPSSpeed","GPSTrackRef","GPSTrack",
  "GPSImgDirectionRef","GPSImgDirection","GPSMapDatum","GPSDestLatitudeRef",
  "GPSDestLatitude","GPSDestLongitudeRef","GPSDestLongitude","GPSDestBearingRef",
  "GPSDestBearing","GPSDestDistanceRef","GPSDestDistance","GPSProcessingMethod",
  "GPSAreaInformation","GPSDateStamp","GPSDifferential","GPSHPositioningError"
 };
 private PhotoVersions(){}
 static String withoutLocation(File file,String hash,long size,BooleanSupplier active)throws IOException{
  return withoutLocation(()->new FileInputStream(file),hash,size,active);
 }
 static String withoutLocation(Stream file,String hash,long size,BooleanSupplier active)throws IOException{
  if(Build.VERSION.SDK_INT<29||size<=0)return "";
  List<long[]> fields=new ArrayList<>();
  if(!active.getAsBoolean())throw new InterruptedIOException();
  try(InputStream in=file.open()){
   if(in==null)return "";
   ExifInterface exif=new ExifInterface(in);
   for(String tag:GPS){
    long[] field=exif.getAttributeRange(tag);
    if(field!=null&&field.length==2&&field[1]>0)fields.add(field);
   }
  }catch(IOException|RuntimeException unsupported){return "";}
  if(fields.isEmpty())return "";
  try(InputStream in=file.open()){
   return in==null?"":masked(in,hash,size,fields,active);
  }
 }
 // Mask GPS values in the read buffer only. Reject overlapping, implausible
 // or stale ranges and verify the unmodified bytes in the same pass.
 static String masked(InputStream in,String hash,long size,List<long[]> fields,BooleanSupplier active)throws IOException{
  fields.sort(Comparator.comparingLong(row->row[0]));
  long end=0,bytes=0;
  for(long[] r:fields){
   if(r[0]<8||r[0]<end||r[1]<=0||r[1]>4096||r[0]>size-r[1])return "";
   end=r[0]+r[1];bytes+=r[1];
  }
  if(bytes==0||bytes>16384||bytes>=size)return "";
  MessageDigest exact=Vault.digest(),redacted=Vault.digest();
  byte[] buf=new byte[65536];long pos=0;int next=0;
  for(;;){
   if(!active.getAsBoolean())throw new InterruptedIOException();
   int n=in.read(buf);if(n<0)break;
   if(n>size-pos)return "";
   exact.update(buf,0,n);
   while(next<fields.size()){
    long[] r=fields.get(next);
    if(r[0]>=pos+n)break;
    long limit=r[0]+r[1];
    Arrays.fill(buf,(int)Math.max(0,r[0]-pos),(int)Math.min(n,limit-pos),(byte)0);
    if(limit>pos+n)break;
    next++;
   }
   redacted.update(buf,0,n);pos+=n;
  }
  if(pos!=size||!Vault.hex(exact.digest()).equals(hash))return "";
  String variant=Vault.hex(redacted.digest());
  return hash.equals(variant)?"":variant;
 }
 // Cache only for a single scan. No persistent coordinates, source URIs or
 // alternative hashes. Ignore private and recycled items even on cache hits.
 static final class Lookup {
  private final Vault vault;
  private final BooleanSupplier active;
  private final Map<Long,Set<String>> sizes;
  private final Map<String,String> masked=new HashMap<>();
  Lookup(Vault vault,BooleanSupplier active,Map<Long,Set<String>> sizes){
   this.vault=vault;this.active=active;this.sizes=sizes;
  }
  Vault.Item find(Stream incoming,String hash,long size)throws IOException{
   Set<String> candidates=sizes.get(size);
   if(candidates==null||candidates.isEmpty()||vault.references(hash))return null;
   String projected=withoutLocation(incoming,hash,size,active);
   return findKnown(hash,size,candidates,projected,item->withoutLocation(vault.original(item),item.hash,size,active));
  }
  interface Project {String digest(Vault.Item item)throws IOException;}
  Vault.Item findKnown(String hash,long size,Set<String> candidates,String projected,Project project)throws IOException{
   Vault.Item found=null;
   for(String target:candidates){
    if(!active.getAsBoolean())throw new InterruptedIOException();
    Vault.Item item=vault.livePhoto(target);
    if(item==null||item.size!=size||hash.equals(item.hash))continue;
    if(!target.equals(projected)){
     if(!projected.isEmpty())continue; // Two full originals with different coordinates are distinct.
     String alternative=masked.get(target);
     if(alternative==null){
      try{alternative=project.digest(item);}
      catch(InterruptedIOException interrupted){throw interrupted;}
      catch(IOException|RuntimeException unreadable){continue;}
      masked.put(target,alternative);
     }
     if(!hash.equals(alternative))continue;
    }
    if(!vault.hasVerifiedCopy(target,active))continue;
    if(found!=null)throw new Ambiguous();
    found=item;
   }
   return found;
  }
 }
 static final class Ambiguous extends IOException {
  private static final long serialVersionUID=1L;
  Ambiguous(){super("有多份拍摄信息不同的照片，请授权读取完整原图后再试");}
 }
}
