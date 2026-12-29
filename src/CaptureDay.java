package app.shiguang.local;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A calendar day, not an instant. Preserve the original month across time zones. */
final class CaptureDay {
 private CaptureDay(){}
 private static final Pattern EXIF=Pattern.compile("([0-9]{4}):([0-9]{2}):([0-9]{2})(?: [0-9]{2}:[0-9]{2}:[0-9]{2})?");
 private static final Pattern VIDEO=Pattern.compile("([0-9]{4})([0-9]{2})([0-9]{2})T[0-9]{6}(?:[.][0-9]+)?(?:Z|[+-][0-9]{4})?");
 private static int ymd(int year,int month,int day){
  if(year<1000||year>9999)return 0;
  try{LocalDate.of(year,month,day);return year*10000+month*100+day;}
  catch(DateTimeException bad){return 0;}
 }
 static boolean valid(int value){return value>0&&ymd(value/10000,(value/100)%100,value%100)==value;}
 static int fromMillis(long value,ZoneId zone){
  if(value<=0)return 0;
  LocalDate day=Instant.ofEpochMilli(value).atZone(zone).toLocalDate();
  return ymd(day.getYear(),day.getMonthValue(),day.getDayOfMonth());
 }
 static int metadata(String text,boolean video){
  if(text==null)return 0;
  String value=text.trim();
  // A zero creation time in MP4 is often reported as the QuickTime epoch.
  if(video&&value.matches("(?:19040101|19700101)T000000(?:[.]0+)?(?:Z|[+-]0000)?"))return 0;
  Matcher fields=(video?VIDEO:EXIF).matcher(value);
  if(!fields.matches())return 0;
  return ymd(Integer.parseInt(fields.group(1)),Integer.parseInt(fields.group(2)),Integer.parseInt(fields.group(3)));
 }
}
