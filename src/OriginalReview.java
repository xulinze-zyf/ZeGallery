package app.shiguang.local;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import java.util.function.Consumer;

/** One foreground-only review. Neither a URI list nor a deletion choice survives recreation. */
final class OriginalReview {
 static final int REQUEST=93;
 private final Activity host;
 private final Executor work;
 private final Runnable changed,finished;
 private final Supplier<String> backup;
 private final Consumer<String> notice;
 private final boolean dark;
 private final int pad;
 private final Context theme;
 private final CancellationSignal stop=new CancellationSignal();
 private final DeviceOriginals reader;
 private final AlbumCopies plan;
 private AlertDialog dialog;
 private TextView status;
 private ProgressBar meter;
 private volatile boolean closed;
 private boolean submitted,permanent,checkingResult,processing,awaitingChoice;
 private volatile int step;
 private long lastUpdate;
 private String summary;
 OriginalReview(Activity host,Vault vault,Executor work,boolean dark,Supplier<String> backup,Consumer<String> notice,Runnable changed,Runnable finished){
  this.host=host;this.work=work;this.dark=dark;this.backup=backup;this.changed=changed;this.finished=finished;
  this.notice=notice;
  pad=(int)(host.getResources().getDisplayMetrics().density*22);
  theme=new ContextThemeWrapper(host,dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert);
  reader=new DeviceOriginals(host.getContentResolver(),stop);
  plan=new AlbumCopies(vault,reader,()->!closed,this::update);
 }
 String pause(){
  if(submitted||closed)return null;
  String note=checkingResult?"系统已受理，请到手机相册核对处理结果。":
    processing||awaitingChoice?"核对已停止。拾光中已保存的内容会保留，手机相册未改动。":null;
  close();return note;
 }
 void close(){
  if(closed)return;
  closed=true;stop.cancel();
  if(dialog!=null){dialog.dismiss();dialog=null;}
  finished.run();
 }
 private void cancel(){
  String message=pause();
  if(message!=null)notice.accept(message);
 }
 private boolean ready(){return !closed&&!host.isFinishing()&&!host.isDestroyed();}
 private AlertDialog.Builder panel(String title){
  return new AlertDialog.Builder(host,dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert).setTitle(title).setOnCancelListener(d->cancel());
 }
 private void show(AlertDialog.Builder builder){show(builder,false);}
 private void show(AlertDialog.Builder builder,boolean busy){
  if(!ready()){close();return;}
  step++;processing=busy;
  if(dialog!=null)dialog.dismiss();
  dialog=builder.create();
  dialog.setCanceledOnTouchOutside(false);
  dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE|
    (busy?WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON:0));
  try{dialog.show();}catch(RuntimeException unavailable){close();}
 }
 private void info(String title,String message){
  awaitingChoice=false;
  AlertDialog.Builder builder=panel(title).setMessage(message).setPositiveButton("知道了",(d,b)->close());
  if(Build.VERSION.SDK_INT>=30&&DeviceLibrary.access(host)!=2)
   builder.setNeutralButton("查看权限",(d,b)->settings());
  show(builder);
 }
 private void settings(){
  close();
  try{host.startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
    Uri.fromParts("package",host.getPackageName(),null)));}
  catch(RuntimeException unavailable){Toast.makeText(host,"请在系统设置里查看拾光的照片和视频权限",Toast.LENGTH_LONG).show();}
 }
 private void keep(String reason){
  info("未改动手机相册",summary+"\n\n"+reason);
 }
 private LinearLayout list(){
  LinearLayout list=new LinearLayout(theme);list.setOrientation(LinearLayout.VERTICAL);
  list.setPadding(pad,pad/2,pad,pad/3);return list;
 }
 private TextView text(LinearLayout list,String message,int size){
  TextView view=new TextView(theme);view.setTextSize(size);view.setText(message);
  view.setPadding(0,pad/5,0,pad/4);list.addView(view);return view;
 }
 private Button button(LinearLayout list,String label,Runnable action){
  Button b=new Button(theme);b.setText(label);b.setOnClickListener(v->{if(ready()&&!submitted)action.run();});
  list.addView(b);return b;
 }
 private ScrollView scroll(LinearLayout list){
  ScrollView scroll=new ScrollView(theme);scroll.addView(list);return scroll;
 }
 private void progress(String message){
  LinearLayout list=list();
  status=text(list,"正在准备…",16);
  meter=new ProgressBar(theme,null,android.R.attr.progressBarStyleHorizontal);
  meter.setIndeterminate(true);meter.setMax(1000);list.addView(meter);
  text(list,checkingResult?"系统已受理。停止查看不会撤销系统操作。":
    "取消或离开页面会停止核对。已保存的内容会保留，手机相册不会改动。",14);
  show(panel(message).setView(scroll(list)).setNegativeButton(checkingResult?"稍后自行核对":"取消核对",(d,b)->cancel()),true);
 }
 // Only the current progress panel can receive an update from the worker.
 private void update(String title,int at,int total,long bytes,long size){
  if(closed)return;
  long now=SystemClock.elapsedRealtime();
  if(now-lastUpdate<130&&!(at==total&&size==bytes))return;
  lastUpdate=now;int token=step;
  double part=size<=0?0:Math.min(1,bytes/(double)size);
  back(()->{
   if(!processing||token!=step)return;
   status.setText(title+(total>0?"  "+at+" / "+total:"")+(size>=1024*1024?" · "+(int)(part*100)+"%":""));
   meter.setIndeterminate(total<=0);
   if(total>0)meter.setProgress((int)(1000*(Math.max(0,at-1)+part)/total));
  });
 }
 private void back(Runnable next){
  host.runOnUiThread(()->{if(ready())next.run();});
 }
 void start(String message,List<Vault.Item> items,List<AlbumCopies.Pair> picked){
  summary=message;
  int count=picked==null?items.size():picked.size();
  if(Build.VERSION.SDK_INT<30){
   keep("Android 8–10 需要手动处理。请先在拾光中打开文件并备份，再到手机相册处理原图和最近删除。");return;
  }
  if(count>AlbumCopies.MAX){
   keep("每次最多核对 "+AlbumCopies.MAX+" 项，请分批选择。");return;
  }
  if(DeviceLibrary.access(host)==0){
   keep("请先授权拾光读取照片和视频，再重新核对。");return;
  }
  progress("正在核对 "+count+" 项");
  work.execute(()->{
   try{
    if(picked==null)plan.locate(items);else plan.picked(picked);
    back(()->{if(plan.supplements.isEmpty())offer();else askSupplement();});
   }catch(IOException|RuntimeException|OutOfMemoryError failed){
    back(()->keep("无法完整读取手机相册，请检查照片权限和存储设备后重试。"));
   }
  });
 }
 private void targets(LinearLayout list,List<AlbumCopies.Pair> pairs){
  StringBuilder names=new StringBuilder();
  for(AlbumCopies.Pair pair:pairs){
   if(names.length()>0)names.append('\n');
   names.append(pair.source.label());
  }
  TextView paths=text(list,names.toString(),14);
  if(pairs.size()>2){
   paths.setVisibility(View.GONE);
   String label="查看将处理的 "+pairs.size()+" 个文件";
   Button toggle=new Button(theme);toggle.setText(label);
   toggle.setOnClickListener(v->{
    boolean expand=paths.getVisibility()==View.GONE;
    paths.setVisibility(expand?View.VISIBLE:View.GONE);
    toggle.setText(expand?"收起文件列表":label);
   });
   list.addView(toggle,list.indexOfChild(paths));
  }
 }
 private void askSupplement(){
  awaitingChoice=true;
  int n=plan.supplements.size();
  LinearLayout body=list();
  text(body,"这 "+n+" 张照片在拾光里缺少原图中的拍摄地点等信息。是否用相册里的完整原图补全？",16);
  targets(body,plan.supplements);
  text(body,"原有分类、喜欢、备注和顺序会保留。补全后另存、备份和换机也将包含这些信息。即使随后取消移出，已补全的内容仍会保留。",14);
  button(body,"补全并重新核对",this::supplement);
  if(!plan.matches.isEmpty())button(body,"跳过这 "+n+" 张，继续核对其他项目",()->{
   summary+="\n已跳过 "+n+" 张拍摄信息不同的照片。";offer();
  });
  show(panel("补全拍摄信息？").setView(scroll(body)).setNegativeButton("保持原样",(d,b)->close()));
 }
 private void supplement(){
  progress("正在补全并重新核对");
  work.execute(()->{
   try{
    int n=plan.completeSelected();
    back(()->{summary+="\n已补全 "+n+" 张照片。";offer();});
   }catch(IOException|RuntimeException|OutOfMemoryError e){
    back(()->keep("补全未能全部完成，请检查拾光中的照片后再试。"));
   }finally{changed.run();}
  });
 }
 private String skipped(){
  StringBuilder note=new StringBuilder();
  if(plan.missing>0)note.append("\n").append(plan.missing).append(" 项没有找到完全一致的可见原图，可能已移出、已变更或未授权。");
  if(plan.invalid>0)note.append("\n").append(plan.invalid).append(" 项无法在普通图库中核实可用副本。");
  if(plan.unreadable>0)note.append("\n").append(plan.unreadable).append(" 项无法完整核对，可能有记录异常、文件变化或权限不足。");
  if(plan.ambiguous>0)note.append("\n").append(plan.ambiguous).append(" 项有多份相同或拍摄信息不同的文件。请到「导入」单独勾选要处理的原图。");
  if(DeviceLibrary.access(host)!=2)note.append("\n仅核对了已授权的照片和视频。其他原图可能仍在相册。");
  return note.toString();
 }
 private void offer(){
  int n=plan.matches.size();
  if(n==0){
   keep(skipped().trim()+"\n\n请检查授权和拾光中的文件。确认另有可用备份后再处理外部文件。");return;
  }
  LinearLayout body=list();
  awaitingChoice=true;
  text(body,summary+"\n已核对 "+n+" 项，内容一致且拾光副本可打开。"+skipped(),16);
  targets(body,plan.matches);
  text(body,"拾光内：普通图库照常可见、可分类，不会加锁。",14);
  text(body,"手机相册：移到系统回收站后，「最近删除」仍可查看。云同步可能影响其他设备，其他副本请另查。",14);
  text(body,"卸载拾光或清除数据会丢失本机副本。"+backup.get(),14);
  button(body,"移到系统回收站",()->verify(false));
  Button more=button(body,"更多处理方式",()->{});
  Button erase=button(body,"永久删除相册原图…",()->confirmErase(n));
  erase.setTextColor(dark?0xffffa89e:0xffa52c2c);erase.setVisibility(View.GONE);
  more.setOnClickListener(v->{
   if(!ready()||submitted)return;
   more.setVisibility(View.GONE);erase.setVisibility(View.VISIBLE);
   erase.announceForAccessibility("永久删除相册原图，无法撤销，请先确认有可用备份");
  });
  if(DeviceLibrary.access(host)!=2)button(body,"去设置检查相册权限",this::settings);
  show(panel("从手机相册移出 "+n+" 项？").setView(scroll(body)).setNegativeButton("保留原图",(d,b)->close()));
 }
 private void confirmErase(int n){
  show(panel("永久删除 "+n+" 项相册原图？").setMessage(
   "相册原图不会进入回收站。拾光里的照片或视频可能成为唯一副本，卸载应用或清除数据后可能无法找回。\n\n"+
   backup.get()+"\n\n删除无法撤销。请核对下一步系统列出的文件。")
   .setNegativeButton("保留原图",(d,b)->close()).setPositiveButton("继续到系统确认",(d,b)->verify(true)));
 }
 private void verify(boolean erase){
  if(!ready()||submitted||processing)return;
  progress("正在再次核对原图和拾光副本");
  work.execute(()->{
   try{
    List<String> uris=plan.recheck();
    if(closed)return;
    PendingIntent prompt=reader.prompt(uris,erase);
    back(()->request(prompt,erase));
   }catch(IOException|RuntimeException|OutOfMemoryError failed){
    back(()->keep("原件或权限可能已变化，或系统不支持此操作。请重新核对。"));
   }
  });
 }
 private void request(PendingIntent prompt,boolean erase){
  if(!plan.stillAvailable()){keep("拾光中的文件已改变，请重新选择。");return;}
  dialog.dismiss();dialog=null;processing=false;permanent=erase;submitted=true;
  try{host.startIntentSenderForResult(prompt.getIntentSender(),REQUEST,null,0,0,0);}
  catch(Exception error){submitted=false;keep("系统确认未打开，请稍后再试。");}
 }
 void result(boolean ok){
  if(!ready()||!submitted)return;
  submitted=false;
  if(!ok){info("未确认处理","拾光中的文件已保留。请到手机相册核对原图。");return;}
  checkingResult=true;progress("正在确认相册处理结果");
  work.execute(()->{
   int visible=0,unknown=0,at=0;
   for(AlbumCopies.Pair pair:plan.matches){
    if(closed)return;
    update("检查相册记录",++at,plan.matches.size(),0,0);
    try{if(reader.stillVisible(pair.source))visible++;}
    catch(IOException|RuntimeException e){unknown++;}
   }
   boolean partial=DeviceLibrary.access(host)!=2;
   boolean clear=visible==0&&unknown==0&&!partial;
   String why=(visible>0?"\n仍可见 "+visible+" 项。":"")+(unknown>0?"\n有 "+unknown+" 项无法复查。":"")+
     (partial?"\n目前只有部分访问权限，不能据此确认原图都已移出。":"");
   back(()->{
    checkingResult=false;
    info(clear?"已从本机相册移出":"请核对手机相册",
      "系统已受理 "+plan.matches.size()+" 项"+(permanent?"永久删除请求。":"回收请求。「最近删除」中仍可查看或恢复。")+
    why+"\n\n分类不变。需要放回时，在大图点「分享」或多选后点「更多」，再点「放回系统相册」。其他副本、云端和同步设备请另行检查。");
   });
  });
 }
}
