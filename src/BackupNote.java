package app.shiguang.local;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Local export history only. The user may have since moved or lost the ZIP. */
final class BackupNote {
 private BackupNote(){}
 static String describe(long exported,long matched,long failed,boolean current){
  if(failed>0)return "最近一次备份验证未通过，请先确认有可恢复的备份。";
  if(exported<=0)return "本机没有完整备份记录，建议先导出并验证备份。";
  String date=new SimpleDateFormat("yyyy年M月d日 HH:mm",Locale.CHINA).format(new Date(exported));
  boolean verified=matched>0&&matched>=exported;
  String state=verified?"已验证":"尚未验证";
  return date+" 的完整备份"+state+"。"+(!current?"此后图库有变化，建议重新备份。":
    verified?"请确认备份文件仍可用。":"请先到数据安全中心验证。");
 }
}
