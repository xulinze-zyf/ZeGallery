package app.shiguang.local;

import android.app.*;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.content.*;
import android.net.*;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.graphics.*;
import android.media.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public class Main extends Activity {
 private static final String SITE="https://shiguang.invalid/";
 private final ExecutorService work=Executors.newSingleThreadExecutor();
 private WebView web;
 private Vault vault;
 private volatile Transfer lan;
 private volatile Migration moving;
 private volatile int moveSeq;
 private volatile boolean active=false;
 private volatile int transferRequest;
 private String folder="",documentTags="",installedVersion="";
 private List<Uri> incoming=Collections.emptyList();
 private int shareId;
 private static final int FULL=-1,ORDINARY=-2;
 private int exportId=Integer.MIN_VALUE;
 private static Vault shared;
 private static synchronized Vault library(File base)throws IOException{
  if(shared==null){
   shared=new Vault(base);
   shared.setDayReader(Main::readCaptureDay);
  }
  return shared;
 }
 private static int readCaptureDay(File original,String type){
  try{
   if("图片".equals(type)){
    ExifInterface exif=new ExifInterface(original.getAbsolutePath());
    return CaptureDay.metadata(exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL),false);
   }
   if("视频".equals(type)){
    MediaMetadataRetriever reader=new MediaMetadataRetriever();
    try{
     reader.setDataSource(original.getAbsolutePath());
     return CaptureDay.metadata(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE),true);
    }finally{reader.release();}
   }
  }catch(IOException|RuntimeException unsupported){/* Metadata is optional. */}
  return 0;
 }
 private final boolean privateView=this instanceof PrivateGallery;
 private static final Object thumbnails=new Object();
 private SharedPreferences prefs;
 private DeviceCheck check;
 private LinearLayout curtain;
 private volatile boolean guarded;
 private boolean loaded,wasAway,askOnResume,allowBackup;
 private String exportRevision="";
 private boolean recreatedPicker;
 private Runnable pendingResult;
 private static final int PLAYER_REQUEST=22;
 private int playingId;
 private String playingHash="",playingFolder="";
 private boolean restoreViewer;
 private volatile int comparisonGeneration;
 private volatile boolean scanning;
 private boolean protectedView(){return privateView||prefs.getBoolean("locked",false);}
 private final ExecutorService checks=Executors.newSingleThreadExecutor();
 private volatile DeviceLibrary device;
 private boolean browsing,askingAccess,resumed;
 private int albumEpoch;
 private OriginalReview reviewing;
 private static final int ALBUM_ACCESS=94;
 private static final int LEGACY_PUBLISH=95;
 private Outgoing waitingForStorage;
 private boolean storageReplied;
 private Runnable pendingAlbumAccess;
 private boolean albumPermissionReturned;
 private String albumInterruption;
 private int mediaGeneration;
 private String mediaDestination="";
 private void cancelQuery(){
  DeviceLibrary prior=device;device=null;
  if(prior!=null)prior.close();
 }
 private void closeMedia(){
  browsing=false;cancelQuery();guardWindow();
 }
 private void refreshDevice(){
  if(!browsing||askingAccess||pendingAlbumAccess!=null||!active||!resumed||guarded||!alive)return;
  cancelQuery();
  final int access=DeviceLibrary.access(this);
  if(access==0){post("pickerDenied()");return;}
  DeviceLibrary source=new DeviceLibrary(++mediaGeneration,getContentResolver());
  device=source;
  post("pickerLoading("+source.generation+")");
  work.execute(()->{
   try{
    source.scan();
    ui.post(()->{
     if(alive&&active&&!guarded&&device==source&&source.ready)
      web.evaluateJavascript("pickerReady("+source.generation+","+source.size()+","+access+","+source.someFailed+")",null);
    });
   }catch(OperationCanceledException ignored){}
   catch(RuntimeException|OutOfMemoryError e){
    ui.post(()->{if(device==source){cancelQuery();post("pickerUnavailable()");}});
   }
  });
 }
 @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
  super.onRequestPermissionsResult(code,permissions,results);
  if(code==DeviceLibrary.REQUEST){askingAccess=false;refreshDevice();}
  if(code==ALBUM_ACCESS&&pendingAlbumAccess!=null){
   albumPermissionReturned=true;
   deliverResult();
  }
  if(code==LEGACY_PUBLISH&&waitingForStorage!=null){
   storageReplied=true;
   deliverResult();
  }
 }
 private boolean canPublish(){
  return Build.VERSION.SDK_INT>=29||checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)==android.content.pm.PackageManager.PERMISSION_GRANTED;
 }
 private boolean canSendBatch(){
  return alive&&active&&resumed&&!guarded&&!isFinishing()&&!privateView&&!browsing&&reviewing==null&&
   pendingAlbumAccess==null&&waitingForStorage==null&&operation==null&&moving==null&&lan==null&&!inspecting&&!check.running();
 }
 private void stopBatch(String message){post("batchStopped("+Vault.quote(message)+")");}
 private void beginBatch(boolean share,String json,String revision){
  if(!canSendBatch()){stopBatch("请回到普通图库后重新选择");return;}
  Outgoing plan;
  try{
   if(json==null||json.length()>4096)throw new JSONException("selection");
   JSONArray list=new JSONArray(json);
   if(list.length()<1||list.length()>Outgoing.LIMIT)throw new JSONException("count");
   int[] ids=new int[list.length()];
   for(int k=0;k<ids.length;k++)ids[k]=list.getInt(k);
   plan=Outgoing.select(vault,revision,ids,share);
  }catch(JSONException|IOException invalid){stopBatch("选择已失效，请重新选择，最多 200 项");return;}
  if(!share&&!canPublish()){
   // Only Android 8 and 9 require the legacy write grant. Keep consent in
   // memory for this request only. A recreated activity never resumes it.
   waitingForStorage=plan;storageReplied=false;
   try{requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE},LEGACY_PUBLISH);}
   catch(RuntimeException failed){waitingForStorage=null;stopBatch("无法申请相册写入权限，未放回任何文件");}
   return;
  }
  approveBatch(plan);
 }
 private void approveBatch(Outgoing plan){
  Runnable start=()->{
   if(!canSendBatch()||!vault.revision().equals(plan.revision)){stopBatch("选择已变化，请重新核对");return;}
   libraryOperation(plan.sharing?"send":"putBack",job->{
    if(plan.sharing){
     plan.verifyShare(job);
     job.toShare=plan;
     return "waiting(false)";
    }
    MediaAlbum album=new MediaAlbum(Main.this);
    Outgoing.Result result=plan.putBack(album,job);
    result.limited|=album.limited;
    return "batchReturned("+result.json()+")";
   });
  };
  if(requireCheck())challenge(plan.sharing?"验证后打开系统分享面板":"验证后放回系统相册",start,()->stopBatch("已取消验证，未发送或放回文件"));
  else start.run();
 }
 private boolean canReadOriginals(){
  return Build.VERSION.SDK_INT<30||(DeviceLibrary.access(this)!=0&&
   checkSelfPermission(android.Manifest.permission.ACCESS_MEDIA_LOCATION)==android.content.pm.PackageManager.PERMISSION_GRANTED);
 }
 // Request unredacted media only after the user has chosen to review originals.
 // This grants access to metadata embedded in shared files, never live location.
 private void withOriginalAccess(boolean importing,Runnable start){
  if(pendingAlbumAccess!=null){
   if(importing)post("pickerInvalid('请先完成本次授权')");
   return;
  }
  if(canReadOriginals()){start.run();return;}
  Runnable resume=()->{
   if(importing&&(!browsing||device==null||!device.ready||DeviceLibrary.access(this)==0)){
    post("pickerStale()");return;
   }
   if(canReadOriginals()){start.run();return;}
   post("albumAccessDenied("+importing+")");
  };
  List<String> needed=new ArrayList<>();
  if(DeviceLibrary.access(this)==0)Collections.addAll(needed,DeviceLibrary.permissions());
  needed.add(android.Manifest.permission.ACCESS_MEDIA_LOCATION);
  albumPermissionReturned=false;pendingAlbumAccess=resume;
  try{requestPermissions(needed.toArray(new String[0]),ALBUM_ACCESS);}
  catch(RuntimeException e){pendingAlbumAccess=null;resume.run();}
 }
 private void importSelection(int generation,String json,String target,String tags,boolean move){
  DeviceLibrary source=device;
  if(privateView||!active||guarded||!browsing||source==null||!source.ready||source.generation!=generation||DeviceLibrary.access(this)==0){
   post("pickerStale()");return;
  }
  Map<Uri,DeviceLibrary.Entry> selection=new LinkedHashMap<>();
  try{
   JSONArray keys=new JSONArray(json);
   for(int i=0;i<keys.length();i++){
    DeviceLibrary.Entry entry=source.selected(keys.getString(i));
    if(entry==null){post("pickerStale()");return;}
    selection.put(entry.uri(),entry);
   }
  }catch(JSONException e){post("pickerStale()");return;}
  if(selection.isEmpty()){post("pickerStale()");return;}
  if(move&&selection.size()>AlbumCopies.MAX){post("pickerInvalid('每次最多核对 200 项，请分批选择')");return;}
  try{
   target=Vault.folder(target);Vault.labels(tags);
  }catch(IOException invalid){post("pickerInvalid("+Vault.quote(invalid.getMessage())+")");return;}
  String dest=target;
  Runnable accepted=()->{
   if(!active||!resumed||guarded||!browsing||device!=source||!source.ready||DeviceLibrary.access(this)==0){
    post("pickerStale()");return;
   }
   closeMedia();post("pickerAccepted()");
   importFiles(new ArrayList<>(selection.keySet()),dest,tags,selection,move);
  };
  if(move)withOriginalAccess(true,accepted);else accepted.run();
 }
 // The system album and the app's privacy setting are independent. Only
 // review live ordinary items, and never toggle a record's hidden flag here.
 private void selectedOriginals(String json){
  if(privateView||!active||!resumed||guarded||browsing||reviewing!=null||pendingAlbumAccess!=null)return;
  List<Vault.Item> items=new ArrayList<>();
  try{
   JSONArray ids=new JSONArray(json);
   Set<Integer> seen=new HashSet<>();
   for(int i=0;i<ids.length();i++){
    int id=ids.getInt(i);
    if(!seen.add(id))continue;
    Vault.Item item=vault.scopedItem(id,false);
    if(item==null||item.trash){toast("文件已变化，请重新选择");return;}
    items.add(item);
   }
  }catch(JSONException e){toast("请重新选择照片或视频");return;}
  if(items.isEmpty()||items.size()>AlbumCopies.MAX)return;
  withOriginalAccess(false,()->reviewOriginals(albumEpoch,"仍在拾光普通图库，分类和备注不变。",items,null));
 }
 private void reviewOriginals(int epoch,String status,List<Vault.Item> items,List<AlbumCopies.Pair> picked){
  ui.post(()->{
   // A completed import stays in the ordinary library. Leaving the app
   // cancels any unsubmitted system action, even if the user returns quickly.
   if(privateView||!alive||isFinishing()||reviewing!=null)return;
   if(guarded||!resumed||!active||epoch!=albumEpoch){
    albumInterruption=status+" 已离开页面，未移出手机相册原图。";showAlbumInterruption();return;
   }
   Runnable start=()->{
    if(!resumed||!active||guarded||reviewing!=null)return;
    reviewing=new OriginalReview(this,vault,work,prefs.getBoolean("dark",false),this::backupNote,this::toast,
      ()->post("albumPhotoUpdated()"),()->{reviewing=null;if(alive)guardWindow();});
    guardWindow();
    reviewing.start(status,items,picked);
   };
   if(requireCheck()&&Build.VERSION.SDK_INT>=30&&DeviceLibrary.access(this)>0)
    challenge("验证后核对手机相册原图",start,()->toast("已保留手机相册原图"));
   else start.run();
  });
 }
 private boolean requireCheck(){return prefs.getBoolean("outgoingCheck",false);}
 private String backupNote(){
  return BackupNote.describe(prefs.getLong("fullAt",0),prefs.getLong("matchedAt",0),
    prefs.getLong("verifyFailed",0),vault.revision().equals(prefs.getString("fullRevision","")));
 }
 private void showAlbumInterruption(){
  if(albumInterruption!=null&&active&&resumed&&alive&&!guarded&&pageReady){
   toast(albumInterruption);albumInterruption=null;
  }
 }
 private boolean screenShield(){return prefs.getBoolean("shield",false);}
 private boolean pageReady;
 private volatile int inspectionId;
 private boolean inspecting,showingReport;
 private volatile Vault.Report privateReport;
 // The result may arrive after process recreation, before the WebView is
 // ready, or while the lock screen is covering the gallery.
 private void deliverResult(){
  if(!resumed||!active||guarded||!pageReady||!alive||isFinishing())return;
  showAlbumInterruption();
  if(storageReplied&&waitingForStorage!=null){
   Outgoing plan=waitingForStorage;waitingForStorage=null;storageReplied=false;
   if(canPublish())approveBatch(plan);
   else stopBatch("未获得写入权限，未放回文件。可在系统设置中允许存储权限后重试。");
  }
  if(albumPermissionReturned&&pendingAlbumAccess!=null){
   Runnable complete=pendingAlbumAccess;pendingAlbumAccess=null;albumPermissionReturned=false;complete.run();
  }
  if(pendingResult==null)return;
  Runnable action=pendingResult;pendingResult=null;action.run();
 }
 private void stopInspection(){
  inspectionId++;privateReport=null;
  if(inspecting)getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  inspecting=false;showingReport=false;guardWindow();
 }
 private void startInspection(Uri archive,boolean authorized){
  if(!alive||guarded||!active||inspecting||privateView&&(!authorized||archive!=null||!resumed))return;
  privateReport=null;
  final int token=++inspectionId;
  final boolean backup=archive!=null;
  inspecting=true;guardWindow();getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  post("inspectionStart("+backup+")");
  work.execute(()->{
   java.util.function.BooleanSupplier activeCheck=()->token==inspectionId;
   Vault.Progress progress=new Vault.Progress(){
    long last;
    public void update(int count,int total){
     long now=SystemClock.elapsedRealtime();
     if(count!=0&&count!=total&&now-last<175)return;
     last=now;
     ui.post(()->{
      if(token==inspectionId&&alive&&inspecting)web.evaluateJavascript("inspectionProgress("+count+","+total+")",null);
     });
    }
   };
   try{
    Vault.Report result;
    if(backup){
     try(InputStream source=getContentResolver().openInputStream(archive)){
      if(source==null)throw new IOException("无法读取备份");
      result=Vault.verifyBackup(source,activeCheck,progress);
     }
    }else result=privateView?vault.auditPrivate(authorized,activeCheck,progress):vault.audit(authorized,activeCheck,progress);
    ui.post(()->finishInspection(token,backup,result,""));
   }catch(Exception|OutOfMemoryError failure){
    String detail=inspectionFailure(backup,failure);
    ui.post(()->finishInspection(token,backup,null,detail));
   }
  });
 }
 // Never forward provider paths, ZIP entry names or private file names to a report.
 private static String inspectionFailure(boolean backup,Throwable cause){
  if(cause instanceof OutOfMemoryError)return "可用内存不足，请关闭其他应用后重试。";
  if(!backup)return "检查期间图库发生变化或读取失败。";
  if(cause instanceof EOFException||cause instanceof java.util.zip.ZipException)return "ZIP 数据损坏或传输中断。";
  String message=cause.getMessage();
  if("备份原件校验失败".equals(message))return "有原件的大小或内容与备份目录不一致。";
  if("备份尾部不完整".equals(message)||"备份结束标记异常".equals(message))return "没有读到完整的 ZIP 结束记录。";
  if("备份不完整".equals(message))return "备份中的原件缺失或顺序与目录不符。";
  if("请选择拾光导出的 ZIP 文件".equals(message)||"不支持的资料库版本".equals(message))return "没有找到支持的拾光备份目录。";
  return "文件无法完整读取，或资料库目录有误。";
 }
 private void finishInspection(int token,boolean backup,Vault.Report result,String detail){
  if(token!=inspectionId||!alive||!inspecting)return;
  inspecting=false;showingReport=true;
  getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  // Private details are never passed to the ordinary WebView or written to
  // shared preferences. Leaving the activity invalidates the entire report.
  if(privateView){
   if(!active||!resumed||guarded){stopInspection();post("inspectionAway()");return;}
   privateReport=result;
   if(result==null)post("inspectionDone(null,"+Vault.quote(detail)+")");
   else post("inspectionDone({privateOnly:true,total:"+result.total+",bytes:"+result.bytes+
     ",missing:"+result.missing+",damaged:"+result.damaged+",unreadable:"+result.unreadable+"})");
   return;
  }
  boolean latest=false;
  long time=System.currentTimeMillis();
  SharedPreferences.Editor edit=prefs.edit();
  if(result==null){
   edit.putLong(backup?"verifyFailed":"scanFailed",time).apply();
   post("inspectionDone(null,"+Vault.quote(detail)+")");return;
  }
  if(backup){
   latest=result.archive.equals(prefs.getString("fullArchive",""));
   edit.putLong("verifiedAt",time).remove("verifyFailed");
   if(latest)edit.putLong("matchedAt",time);
  }else{
   edit.putLong("checkedAt",time).putString("checkedRevision",result.revision)
    .putBoolean("hasIssues",result.problems()>0).remove("scanFailed");
  }
  edit.apply();
  post("inspectionDone({total:"+result.total+",bytes:"+result.bytes+",latest:"+latest+
    ",missing:"+result.missing+",damaged:"+result.damaged+",unreadable:"+result.unreadable+
    ",issues:"+result.issues+"})");
 }
 private void selectBackup(boolean verify){
  if(!active||privateView||guarded)return;
  recreatedPicker=false;
  try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),verify?14:12);}
  catch(RuntimeException e){toast("无法打开系统文件选择器");}
 }
 private void guardWindow(){
  if(protectedView()||screenShield()||guarded||browsing||reviewing!=null||inspecting||showingReport||moving!=null||lan!=null||operation!=null)getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
 }
 private void colors(boolean dark){
  int color=dark?0xff11151c:Color.WHITE;
  getWindow().setStatusBarColor(color);getWindow().setNavigationBarColor(color);
  getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
  web.setBackgroundColor(color);
 }
 private void lock(){
  if(web==null)return;
  guarded=true;guardWindow();
  web.setVisibility(View.INVISIBLE);
  curtain.setVisibility(View.VISIBLE);
  askOnResume=true;
 }
 private void unlock(){
  if(!active||!guarded||check.running())return;
  askOnResume=false;
  check.request(privateView?"验证后查看隐私收藏夹":"验证后打开拾光",()->{
   guarded=false;guardWindow();curtain.setVisibility(View.GONE);web.setVisibility(View.VISIBLE);
   if(!loaded){loaded=true;web.loadUrl(SITE);}
   else{
    post("afterUnlock()");
    if(!incoming.isEmpty())post("offerShare("+shareId+","+incoming.size()+")");
   }
   boolean permission=pendingAlbumAccess!=null;
   deliverResult();if(!permission)refreshDevice();
  },()->{});
 }
 private void challenge(String why,Runnable verified,Runnable cancelled){
  if(!active||guarded||check.running()){cancelled.run();return;}
  wasAway=false;
  check.request(why,()->{
   if(wasAway){curtain.setVisibility(View.GONE);web.setVisibility(View.VISIBLE);}
   wasAway=false;verified.run();
  },()->{
   if(wasAway&&protectedView())lock();
   wasAway=false;cancelled.run();
  });
 }
 // Older WebViews on Android 8-10 can omit whole tiles, including the
 // gallery header and video controls. Keep the video TextureView accelerated.
 static boolean legacyWebView(){
  if(Build.VERSION.SDK_INT>Build.VERSION_CODES.Q)return false;
  try{
   android.content.pm.PackageInfo provider=WebView.getCurrentWebViewPackage();
   if(provider==null||provider.versionName==null)return false;
   String version=provider.versionName;
   int dot=version.indexOf('.');
   int major=Integer.parseInt(dot<0?version:version.substring(0,dot));
   return major>0&&major<=74;
  }catch(RuntimeException unavailable){return false;}
 }
 private void createViews(){
  FrameLayout root=new FrameLayout(this);
  web=new WebView(this);web.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
  if(legacyWebView())web.setLayerType(View.LAYER_TYPE_SOFTWARE,null);
  web.setSaveEnabled(false);
  root.addView(web,new FrameLayout.LayoutParams(-1,-1));
  curtain=new LinearLayout(this);curtain.setOrientation(LinearLayout.VERTICAL);curtain.setGravity(Gravity.CENTER);
  boolean night=prefs.getBoolean("dark",false);
  curtain.setBackgroundColor(night?0xff11151c:0xfff4f7fc);
  TextView title=new TextView(this);title.setText(privateView?"隐私收藏夹":"拾光已锁定");title.setTextSize(25);title.setTextColor(night?Color.WHITE:0xff182136);
  TextView caption=new TextView(this);caption.setText("使用手机锁屏验证身份");caption.setTextSize(15);caption.setTextColor(night?0xffaebbd0:0xff53647a);
  int d=Math.round(getResources().getDisplayMetrics().density*16);
  caption.setPadding(0,d/2,0,2*d);
  Button button=new Button(this);button.setText("验证并打开");button.setTextColor(Color.WHITE);button.setTextSize(16);
  android.graphics.drawable.GradientDrawable shape=new android.graphics.drawable.GradientDrawable();shape.setColor(0xff1468e5);shape.setCornerRadius(d);button.setBackground(shape);
  button.setOnClickListener(v->unlock());
  curtain.addView(title);curtain.addView(caption);curtain.addView(button,new LinearLayout.LayoutParams(d*12,d*3));
  root.addView(curtain,new FrameLayout.LayoutParams(-1,-1));
  curtain.setVisibility(View.GONE);setContentView(root);
  colors(prefs.getBoolean("dark",false));
 }
 private Vault.Item allowedItem(int id){return vault.scopedItem(id,privateView);}
 private void selectExport(int id,boolean authorized){
  Vault.Item it=allowedItem(id);
  if(id>=0&&it==null){toast("请重新选择文件");return;}
  exportId=id;exportRevision=vault.revision();allowBackup=authorized;recreatedPicker=false;
  Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(id<0?"application/zip":Transfer.mime(it.name));
  i.putExtra(Intent.EXTRA_TITLE,id<0?(id==ORDINARY?"拾光-普通图库-":"拾光-完整-")+new java.text.SimpleDateFormat("yyyyMMdd-HHmm",Locale.ROOT).format(new Date())+".zip":it.name);
  try{startActivityForResult(i,11);}catch(RuntimeException e){exportId=Integer.MIN_VALUE;allowBackup=false;toast("无法打开系统文件选择器");}
 }
 private void comparePhotos(){
  if(scanning||guarded||privateView||!active)return;
  final int task=++comparisonGeneration;scanning=true;
  work.execute(()->{
   Comparison matches=new Comparison();int count=0,skipped=0;
   try{
    List<Vault.Item> list=vault.publicImages();
    long last=0;
    for(Vault.Item it:list){
     if(task!=comparisonGeneration||!active)return;
     Bitmap bitmap=null;
     try{
      File file=thumbnail(it);
      if(file!=null)bitmap=BitmapFactory.decodeFile(file.getAbsolutePath());
      if(bitmap==null){skipped++;continue;}
      int width=bitmap.getWidth(),height=bitmap.getHeight();
      int[] rgb=new int[width*height];bitmap.getPixels(rgb,0,width,0,0,width,height);
      matches.add(Comparison.fromPixels(it.id,width,height,rgb));
     }catch(Exception|OutOfMemoryError ignore){skipped++;}
     finally{
      if(bitmap!=null)bitmap.recycle();
      count++;
      long now=SystemClock.elapsedRealtime();
      if(now-last>=150){reportScan(task,"scanProgress("+count+","+list.size()+")");last=now;}
     }
    }
    reportScan(task,"scanFinished("+matches.json()+","+count+","+skipped+")");
   }catch(RuntimeException|OutOfMemoryError e){reportScan(task,"scanInterrupted()");}
   finally{ui.post(()->{if(task==comparisonGeneration)scanning=false;});}
  });
 }
 private void reportScan(int generation,String code){
  ui.post(()->{if(alive&&active&&generation==comparisonGeneration&&web!=null)web.evaluateJavascript(code,null);});
 }
 private void endScan(){
  comparisonGeneration++;
  if(scanning){scanning=false;post("scanInterrupted()");}
 }
 private void checkSpace(boolean clear){
  work.execute(()->{
   PreviewCache report;
   synchronized(thumbnails){report=new PreviewCache(thumbs,clear);}
   post("spaceResult("+report.bytes+","+vault.pendingMove(false)+","+thumbs.getUsableSpace()+","+(clear?report.released:-1)+")");
  });
 }
 private void prunePreviews(){
  synchronized(thumbnails){PreviewCache.prune(thumbs,vault::references);}
  SharedPreferences positions=getSharedPreferences("positions",MODE_PRIVATE);
  SharedPreferences.Editor edit=positions.edit();
  for(String key:positions.getAll().keySet())if(key.matches("[a-f0-9]{64}")&&!vault.references(key))edit.remove(key);
  edit.apply();
 }
 private File thumbs;
 private AlertDialog pageQuestion;
 private AlertDialog.Builder dialog(){
  return new AlertDialog.Builder(this,prefs.getBoolean("dark",false)?
    android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert);
 }
 private boolean confirmPage(String url,String message,JsResult result){
  if(!SITE.equals(url)||!alive||isFinishing()||guarded||!resumed||pageQuestion!=null){
   result.cancel();return true;
  }
  try{
   AlertDialog question=dialog().setTitle("拾光").setMessage(message)
    .setPositiveButton("确定",(d,b)->{
     if(pageQuestion==d&&!guarded&&active&&resumed){pageQuestion=null;result.confirm();}
    }).setNegativeButton("取消",null).create();
   pageQuestion=question;
   question.setOnDismissListener(d->{
    if(pageQuestion==d){pageQuestion=null;result.cancel();}
   });
   question.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
   question.setCanceledOnTouchOutside(false);question.show();
  }catch(RuntimeException failure){pageQuestion=null;result.cancel();}
  return true;
 }
 private boolean alive=true;
 private final Handler ui=new Handler(Looper.getMainLooper());
 @Override public void onCreate(Bundle saved){
  super.onCreate(saved);active=true;
  if(saved!=null){
   folder=saved.getString("pickFolder","");
   documentTags=saved.getString("pickTags","");
   exportId=saved.getInt("pendingExport",Integer.MIN_VALUE);
   exportRevision=saved.getString("exportRevision","");
   playingId=saved.getInt("playingId",0);
   playingHash=saved.getString("playingHash","");
   playingFolder=saved.getString("playingFolder","");
   restoreViewer=playingId>0;
   recreatedPicker=true;
  }
  try{
   String name=getPackageManager().getPackageInfo(getPackageName(),0).versionName;
   if(name!=null)installedVersion=name;
  }catch(android.content.pm.PackageManager.NameNotFoundException ignored){}
  prefs=getSharedPreferences("settings",MODE_PRIVATE);check=new DeviceCheck(this);
  guardWindow();
  try{
   vault=library(new File(getFilesDir(),"Shiguang"));
   thumbs=new File(getCacheDir(),"preview");thumbs.mkdirs();
   if(!privateView)work.execute(this::prunePreviews);
  }catch(Exception e){
   TextView t=new TextView(this);t.setText("资料库暂时无法读取。请勿卸载或清除数据，检查存储空间后重新打开。");t.setPadding(54,124,54,0);setContentView(t);return;
  }
  try{createViews();}
  catch(RuntimeException|LinkageError unavailable){
   web=null;
   TextView error=new TextView(this);
   error.setText("无法打开系统网页组件。请在系统设置中启用或更新 Android System WebView（部分手机使用 Chrome），然后重新打开拾光。请勿卸载拾光或清除应用数据。");
   error.setPadding(48,120,48,48);error.setTextSize(17);setContentView(error);return;
  }
  WebSettings settings=web.getSettings();
  settings.setJavaScriptEnabled(true);settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);
  settings.setCacheMode(WebSettings.LOAD_NO_CACHE);settings.setDomStorageEnabled(false);
  settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
  web.setWebChromeClient(new WebChromeClient(){
   @Override public boolean onJsConfirm(WebView view,String url,String message,JsResult result){
    return confirmPage(url,message,result);
   }
  });
  web.addJavascriptInterface(new Phone(),"Phone");
  web.setWebViewClient(new WebViewClient(){
   @Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){return true;}
   @Override public WebResourceResponse shouldInterceptRequest(WebView w,WebResourceRequest r){
    try{
     Uri u=r.getUrl();String url=u.toString();
     if(SITE.equals(url))return new WebResourceResponse("text/html","UTF-8",getAssets().open("index.html"));
     DeviceLibrary source=device;
     if(!guarded&&active&&!privateView&&source!=null&&url.startsWith(SITE+"device/"+source.generation+"/")){
      try{
       byte[] content=source.thumbnail(u.getLastPathSegment(),"1".equals(u.getQueryParameter("large")));
       if(content!=null&&active&&!guarded&&device==source)
        return new WebResourceResponse("image/jpeg",null,200,"OK",Collections.singletonMap("Cache-Control","no-store"),new ByteArrayInputStream(content));
      }catch(OutOfMemoryError ignored){}
     }
     if(url.startsWith(SITE+"photo/")||url.startsWith(SITE+"thumb/")){
      Vault.Item it=allowedItem(Integer.parseInt(u.getLastPathSegment()));
      if(it!=null){
       boolean small=url.startsWith(SITE+"thumb/");
       File img=small?thumbnail(it):null;
       if(img!=null)return new WebResourceResponse("image/jpeg",null,new FileInputStream(img));
       if(it.type.equals("图片")){
        File original=vault.original(it);
        String mime=Transfer.mime(it.name);
        // Older WebViews ignore JPEG orientation. Read metadata on the resource
        // loading thread and tie the reply to this exact open, never to a page index.
        String request=u.getQueryParameter("orientation");
        if(!small&&request!=null&&"image/jpeg".equals(mime)){
         try{
          int token=Integer.parseInt(request);
          int orientation=new ExifInterface(original.getAbsolutePath()).getAttributeInt(ExifInterface.TAG_ORIENTATION,1);
          if(orientation>=2&&orientation<=8)post("photoOrientation("+token+","+orientation+")");
         }catch(Exception|OutOfMemoryError ignored){} // A bad metadata block must not hide the original.
        }
        return new WebResourceResponse(mime,null,new FileInputStream(original));
       }
      }
     }
    }catch(Exception ignored){}
    return new WebResourceResponse("text/plain","UTF-8",404,"Missing",Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
   }
  });
  if(!privateView)acceptIntent(getIntent());
  if(protectedView())lock();else{loaded=true;web.loadUrl(SITE);}
 }
 @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);acceptIntent(intent);}
 private void acceptIntent(Intent intent){
  if(intent==null||web==null)return;
  String action=intent.getAction();
  if(!Intent.ACTION_SEND.equals(action)&&!Intent.ACTION_SEND_MULTIPLE.equals(action))return;
  if((intent.getFlags()&Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)!=0)return;
  Set<Uri> entries=new LinkedHashSet<>();
  try{
   ClipData clip=intent.getClipData();
   if(clip!=null)for(int i=0;i<clip.getItemCount();i++)collect(entries,clip.getItemAt(i).getUri());
   if(entries.isEmpty()){
    if(Intent.ACTION_SEND_MULTIPLE.equals(action)){
     ArrayList<Uri> list=intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
     if(list!=null)for(Uri u:list)collect(entries,u);
    }else collect(entries,intent.getParcelableExtra(Intent.EXTRA_STREAM));
   }
   if(entries.size()>2000){Toast.makeText(this,"请分批分享，每批最多 2000 项",Toast.LENGTH_LONG).show();return;}
  }catch(RuntimeException ignored){entries.clear();}
  if(entries.isEmpty()){Toast.makeText(this,"请分享图片、视频、音频或 PDF 原件",Toast.LENGTH_LONG).show();return;}
  ++shareId;incoming=new ArrayList<>(entries);
  setIntent(new Intent(this,Main.class));
  if(!guarded&&web.getUrl()!=null)post("if(typeof offerShare==='function')offerShare("+shareId+","+incoming.size()+")");
 }
 private void collect(Set<Uri> entries,Uri u){
  if(u!=null&&"content".equals(u.getScheme())&&u.getAuthority()!=null&&!SharedOriginals.AUTHORITY.equals(u.getAuthority()))entries.add(u);
 }
 private File thumbnail(Vault.Item it){
  File out=new File(thumbs,it.hash+".jpg");if(out.isFile())return out;
  synchronized(thumbnails){
   if(!vault.references(it.hash))return null;
   if(out.isFile())return out;
   Bitmap bmp=null;File tmp=new File(thumbs,"building.jpg");
   try{
    String src=vault.original(it).getAbsolutePath();
    if(it.type.equals("视频")){
     MediaMetadataRetriever r=new MediaMetadataRetriever();
     try{r.setDataSource(src);bmp=Build.VERSION.SDK_INT>=27?r.getScaledFrameAtTime(0,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,512,512):r.getFrameAtTime(0,MediaMetadataRetriever.OPTION_CLOSEST_SYNC);}
     finally{r.release();}
    }else if(it.type.equals("图片")){
     BitmapFactory.Options ops=new BitmapFactory.Options();ops.inJustDecodeBounds=true;BitmapFactory.decodeFile(src,ops);
     ops.inSampleSize=1;while(Math.max(ops.outHeight,ops.outWidth)/ops.inSampleSize>850)ops.inSampleSize*=2;
     ops.inJustDecodeBounds=false;bmp=BitmapFactory.decodeFile(src,ops);
     if(bmp!=null){
      try{
       int ex=new ExifInterface(src).getAttributeInt(ExifInterface.TAG_ORIENTATION,1);
       int deg=ex==3||ex==4?180:ex==5||ex==8?270:ex==6||ex==7?90:0;
       boolean flip=ex==2||ex==4||ex==5||ex==7;
       if(deg!=0||flip){Matrix m=new Matrix();if(flip)m.postScale(-1,1);m.postRotate(deg);Bitmap corrected=Bitmap.createBitmap(bmp,0,0,bmp.getWidth(),bmp.getHeight(),m,true);if(corrected!=bmp)bmp.recycle();bmp=corrected;}
      }catch(Exception ignored){}
     }
    }
    if(bmp==null)return null;
    try(FileOutputStream os=new FileOutputStream(tmp)){if(!bmp.compress(Bitmap.CompressFormat.JPEG,86,os))return null;}
    return tmp.renameTo(out)?out:null;
   }catch(Exception|OutOfMemoryError ignored){return null;}
   finally{if(bmp!=null)bmp.recycle();tmp.delete();}
  }
 }
 private void post(String js){ui.post(()->{if(alive&&web!=null)web.evaluateJavascript(js,null);});}
 private void done(String msg){post("complete("+Vault.quote(msg)+")");}
 private void toast(String msg){post("tip("+Vault.quote(msg)+")");}
 private void safely(Runnable r){ui.post(()->{if(!alive||guarded)return;try{r.run();}catch(Exception e){done("操作失败，请检查系统文件选择器");}});}
 private void runJob(Job job){runJob(job,false);}
 private void runJob(Job job,boolean savingOriginal){
  post("waiting(true)");
  work.execute(()->{
   try{job.run();}catch(Exception|OutOfMemoryError e){
    String message=e instanceof OutOfMemoryError?"内存不足，请保留原件和备份，重新打开后核对图库":"操作未完成。"+(e instanceof IOException&&e.getMessage()!=null?e.getMessage():"请检查文件或剩余空间");
    if(savingOriginal)post("originalSaved("+Vault.quote(message)+")");
    else post("complete("+Vault.quote(message)+",true)");
   }
  });
 }
 interface Job{void run()throws Exception;}
 private String qrData(String code){
  try{
   com.google.zxing.common.BitMatrix m=QR.encode(code);int w=m.getWidth();
   int[] px=new int[w*w];
   for(int y=0;y<w;y++)for(int x=0;x<w;x++)px[y*w+x]=m.get(x,y)?Color.BLACK:Color.WHITE;
   Bitmap b=Bitmap.createBitmap(px,w,w,Bitmap.Config.ARGB_8888);
   ByteArrayOutputStream out=new ByteArrayOutputStream();
   b.compress(Bitmap.CompressFormat.PNG,100,out);b.recycle();
   return "data:image/png;base64,"+android.util.Base64.encodeToString(out.toByteArray(),android.util.Base64.NO_WRAP);
  }catch(Exception e){return "";}
 }
 private void emitMove(int generation,String stage,String message,int pct,int count,long size){
  String img=stage.equals("qr")?qrData(message):"";
  ui.post(()->{
   if(alive&&web!=null&&generation==moveSeq){
    web.evaluateJavascript("migrationEvent("+Vault.quote(stage)+","+Vault.quote(message)+","+pct+","+count+","+size+","+Vault.quote(img)+")",null);
   }
  });
 }
 private void haltMove(){
  ++moveSeq;Migration old=moving;moving=null;
  if(old!=null){old.cancel();new Thread(old::close).start();getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);guardWindow();}
 }
 private void beginMove(boolean sender,String ticket,boolean authorized){
  stopTransfer();haltMove();
  int current=moveSeq;
  Migration task=new Migration(vault,(stage,msg,pct,count,size)->emitMove(current,stage,msg,pct,count,size));
  moving=task;getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON|WindowManager.LayoutParams.FLAG_SECURE);
  work.execute(()->{
   try{
    if(sender)task.send(address(),authorized,!"legacy".equals(ticket));
    else task.receive(Migration.Ticket.parse(ticket));
   }catch(Exception|OutOfMemoryError ex){
    String reason=ex instanceof OutOfMemoryError||ex.getCause() instanceof OutOfMemoryError?
     "当前设备内存不足，请保留两台手机的原件和备份":ex instanceof Migration.Failure?ex.getMessage():"连接已中断。请检查两台手机是否在同一 Wi-Fi，再重新扫码续传。";
    emitMove(current,"failed",reason,0,0,0);
   }finally{
    task.close();
    ui.post(()->{if(current==moveSeq){moving=null;getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);guardWindow();}});
   }
  });
 }
 public class Phone {
  @JavascriptInterface public String backupWarning(){
   return guarded||!active?"":backupNote();
  }
  @JavascriptInterface public String safety(){
   if(privateView||guarded||!active)return "{}";
   String key=vault.revision();
   return "{\"free\":"+vault.base.getUsableSpace()+",\"exported\":"+prefs.getLong("fullAt",0)+
    ",\"same\":"+key.equals(prefs.getString("fullRevision",""))+",\"matched\":"+prefs.getLong("matchedAt",0)+
    ",\"verified\":"+prefs.getLong("verifiedAt",0)+",\"verifyFailed\":"+prefs.getLong("verifyFailed",0)+
    ",\"checked\":"+prefs.getLong("checkedAt",0)+",\"scanFailed\":"+prefs.getLong("scanFailed",0)+
    ",\"current\":"+key.equals(prefs.getString("checkedRevision",""))+",\"bad\":"+prefs.getBoolean("hasIssues",false)+"}";
  }
  @JavascriptInterface public void inspect(boolean backup){safely(()->{
   if(!active||inspecting||guarded)return;
   if(privateView){if(!backup&&resumed)startInspection(null,true);return;}
   if(backup)selectBackup(true);
   else if(vault.hasPrivate())challenge("检查全部原件，含隐私收藏和回收站",()->startInspection(null,true),()->toast("已取消检查"));
   else startInspection(null,false);
  });}
  @JavascriptInterface public String privateProblems(int start){
   Vault.Report report=privateReport;
   if(!privateView||!active||guarded||report==null||!vault.revision().equals(report.revision))return "[]";
   return report.privatePage(start);
  }
  @JavascriptInterface public void privateRecovery(){safely(()->{
   if(privateView&&active&&resumed&&!inspecting){
    stopInspection();setResult(RESULT_OK);finish();
   }
  });}
  @JavascriptInterface public void endInspection(){ui.post(()->{if(alive)stopInspection();});}
  @JavascriptInterface public void cancelOperation(){safely(()->{
   if(active&&operation!=null)operation.askToCancel();
  });}
  @JavascriptInterface public void readDates(){safely(()->{
   if(active&&!guarded)libraryOperation("dates",job->{
    int n=vault.fillDates(privateView,job,(done,total)->job.progress("正在读取拍摄日期",done,total,0,0,0,-1));
    return "datesRead("+n+")";
   });
  });}
  @JavascriptInterface public void sortByCapture(boolean enabled){
   if(!guarded)prefs.edit().putBoolean("byCapture",enabled).apply();
  }
  @JavascriptInterface public void storageUnderstood(){
   if(!guarded&&!privateView)prefs.edit().putBoolean("storageUnderstood",true).apply();
  }
  @JavascriptInterface public void protection(String setting,boolean enabled){safely(()->{
   if(!active||privateView||(!setting.equals("shield")&&!setting.equals("outgoingCheck")))return;
   Runnable change=()->{
    boolean saved=prefs.edit().putBoolean(setting,enabled).commit();
    guardWindow();post("protectionChanged("+saved+")");
   };
   if(setting.equals("outgoingCheck"))challenge(enabled?"开启敏感操作验证":"关闭敏感操作验证",change,()->toast("未更改验证设置"));
   else change.run();
  });}
  @JavascriptInterface public void clearPickHistory(){safely(()->{
   if(!active||privateView||browsing)return;
   boolean saved=getSharedPreferences("picker",MODE_PRIVATE).edit().remove("draft").remove("position").commit();
   post("clearedHistory("+saved+")");
  });}
  @JavascriptInterface public String options(){
   return "{\"version\":"+Vault.quote(installedVersion)+",\"privateView\":"+privateView+",\"locked\":"+prefs.getBoolean("locked",false)+",\"shield\":"+screenShield()+",\"outgoingCheck\":"+requireCheck()+",\"dark\":"+prefs.getBoolean("dark",false)+",\"columns\":"+prefs.getInt("columns",3)+",\"hasPrivate\":"+vault.hasPrivate()+
     ",\"folderColumns\":"+prefs.getInt("folderColumns",3)+",\"albumActions\":"+(Build.VERSION.SDK_INT>=30)+",\"legacyWrite\":"+!canPublish()+",\"byCapture\":"+prefs.getBoolean("byCapture",false)+",\"storageUnderstood\":"+prefs.getBoolean("storageUnderstood",false)+"}";
  }
  @JavascriptInterface public void folderLayout(int cols){
   if(!guarded&&!privateView&&cols>=2&&cols<=5)prefs.edit().putInt("folderColumns",cols).apply();
  }
  @JavascriptInterface public void layout(int cols,boolean dark){
   if(guarded||cols<2||cols>5)return;
   prefs.edit().putInt("columns",cols).putBoolean("dark",dark).apply();
   safely(()->colors(dark));
  }
  @JavascriptInterface public void space(boolean clear){if(!guarded&&!privateView)checkSpace(clear);}
  @JavascriptInterface public void compare(){safely(()->comparePhotos());}
  @JavascriptInterface public void stopCompare(){safely(()->endScan());}
  @JavascriptInterface public void setLock(boolean enable){
   safely(()->{
    if(privateView)return;
    challenge(enable?"开启应用锁":"关闭应用锁",()->{
     boolean ok=prefs.edit().putBoolean("locked",enable).commit();
     guardWindow();post("lockChanged("+ok+")");
    },()->toast("未更改应用锁"));
   });
  }
  @JavascriptInterface public void lockNow(){safely(()->{if(protectedView())lock();});}
  @JavascriptInterface public void privateGallery(){safely(()->{
   if(!privateView&&active)startActivityForResult(new Intent(Main.this,PrivateGallery.class),21);
  });}
  @JavascriptInterface public void privacy(String keys){
   safely(()->{
    Runnable proceed=()->runJob(()->{
     JSONArray list=new JSONArray(keys);int[] ids=new int[list.length()];
     for(int i=0;i<ids.length;i++)ids[i]=list.getInt(i);
     vault.privacy(ids,!privateView);
     done(privateView?"已移回普通图库":"已移入隐私收藏夹");
    });
    if(privateView)proceed.run();
    else challenge("将所选文件移入隐私收藏夹",proceed,()->toast("未移动文件"));
   });
  }
  @JavascriptInterface public void ready(){ui.post(()->{
   if(!alive)return;
   pageReady=true;deliverResult();
   if(!guarded&&!incoming.isEmpty())post("offerShare("+shareId+","+incoming.size()+")");
  });}
  @JavascriptInterface public void accept(int id,String dest,boolean consent){
   safely(()->{
    if(id!=shareId||incoming.isEmpty()){toast("分享内容已更新，请重新选择");return;}
    List<Uri> files=incoming;incoming=Collections.emptyList();
    if(consent)importFiles(files,dest);
   });
  }
  @JavascriptInterface public void rename(String before,String after){
   runJob(()->{
    String target=vault.rename(before,after);
    updateDraftFolder(before,target);
    done("收藏夹已重命名");
   });
  }
  @JavascriptInterface public void scan(){safely(()->startActivityForResult(new Intent(Main.this,Scanner.class),13));}
  @JavascriptInterface public void migrate(boolean sender,String ticket){safely(()->{
   if(!active||privateView){post("migrationAway()");return;}
   if(sender&&(vault.hasPrivate()||requireCheck()))challenge(vault.hasPrivate()?"换机将一并发送隐私收藏，请确认身份":"验证后发送图库到新手机",()->beginMove(true,ticket,true),()->post("migrationAway()"));
   else beginMove(sender,ticket,false);
  });}
  @JavascriptInterface public void confirmMove(){Migration m=moving;if(m!=null)m.allow();}
  @JavascriptInterface public void stopMove(){safely(()->haltMove());}
  @JavascriptInterface public long moveSize(){return vault.pendingMove(false);}
  @JavascriptInterface public void cleanMove(){if(moving==null)runJob(()->done(vault.pendingMove(true)==0?"已清理未完成的迁移缓存":"部分缓存暂时无法删除"));}
  private Vault.Snapshot pages;
  private String pageRevision="";
  @JavascriptInterface public String snapshot(){pages=vault.pages(privateView);pageRevision=pages.revision();return nextSnapshot();}
  @JavascriptInterface public String snapshotRevision(){return pageRevision;}
  private void doneOne(String message,String base,int id){
   post("complete("+Vault.quote(message)+",false,"+vault.editedItem(base,id,privateView)+")");
  }
  @JavascriptInterface public String nextSnapshot(){
   if(pages==null)return "{\"items\":[],\"folders\":[]}";
   String page=pages.nextPage();
   if(!pages.more())pages=null;
   return page;
  }
  @JavascriptInterface public void annotate(String keys,String mode,String tags,String note,String folder,boolean cover){
   runJob(()->{
    JSONArray list=new JSONArray(keys);int[] ids=new int[list.length()];
    for(int i=0;i<ids.length;i++)ids[i]=list.getInt(i);
    if(ids.length==1&&"set".equals(mode)&&"".equals(folder)){
     synchronized(vault){
      String base=vault.revision();
      vault.annotateScoped(ids,mode,tags,note,folder,cover,privateView);
      doneOne("收藏信息已保存",base,ids[0]);
     }
    }else{
     vault.annotateScoped(ids,mode,tags,note,folder,cover,privateView);
     done("set".equals(mode)?"收藏信息已保存":"已更新 "+ids.length+" 项");
    }
   });
  }
  private int[] selectedIds(String json)throws JSONException{
   JSONArray array=new JSONArray(json);int[] ids=new int[array.length()];
   for(int i=0;i<ids.length;i++)ids[i]=array.getInt(i);
   return ids;
  }
  private List<String> selectedAlbums(String json)throws JSONException{
   JSONArray array=new JSONArray(json);List<String> result=new ArrayList<>();
   for(int i=0;i<array.length();i++)result.add(array.getString(i));
   return result;
  }
  @JavascriptInterface public void memberships(String keys,String add,String remove,String revision){
   if(privateView||!active||guarded){post("complete('请返回普通图库重试',true)");return;}
   runJob(()->{
    vault.memberships(selectedIds(keys),revision,selectedAlbums(add),selectedAlbums(remove));
    done("已更新收藏夹，原件保留");
   });
  }
  @JavascriptInterface public void undoTrash(String keys,String revision){
   if(guarded||!active){post("complete('请到回收站恢复',true)");return;}
   runJob(()->{vault.undoTrash(selectedIds(keys),privateView,revision);done("已撤销，原件已恢复");});
  }
  @JavascriptInterface public void update(String op,String name,String json){
   runJob(()->{
    int[] ids=selectedIds(json);
    if(privateView&&(op.equals("order")||op.equals("fileOne")||op.equals("undoFile")))throw new IOException("请在普通图库中整理");
    if(ids.length==1&&(op.equals("love")||op.equals("unlove")||op.equals("add"))){
     synchronized(vault){
      String base=vault.revision();
      vault.updateScoped(op,name,ids,privateView);
      doneOne(op.equals("add")?"已加入收藏夹":"已保存",base,ids[0]);
     }
     return;
    }
    if(op.equals("purge")){
     List<Vault.Item> pending=new ArrayList<>();
     for(int id:ids){Vault.Item item=allowedItem(id);if(item!=null&&item.trash)pending.add(item);}
     try{vault.updateScoped(op,name,ids,privateView);}
     finally{
      SharedPreferences.Editor positions=getSharedPreferences("positions",MODE_PRIVATE).edit();
      synchronized(thumbnails){
       for(Vault.Item item:pending)if(!vault.references(item.hash)){
        new File(thumbs,item.hash+".jpg").delete();positions.remove(item.hash);
       }
      }
      positions.apply();
     }
    }else{
     vault.updateScoped(op,name,ids,privateView);
     if(op.equals("drop"))updateDraftFolder(name,null);
    }
    if(op.equals("fileOne")||op.equals("undoFile")){post("filed()");return;}
    done(op.equals("order")?"已保存排列方式":op.equals("trash")?"已移到回收站":op.equals("purge")?"已永久删除":op.equals("add")?"已加入收藏夹":"已保存");
   });
  }
  // Store just an ordinary item ID and pixel offset for each chronological
  // ordering. Never retain filenames, searches, album paths or private positions.
  @JavascriptInterface public String galleryPosition(boolean taken){
   return privateView||guarded||!active?"":prefs.getString(taken?"homeTaken":"homeImported","");
  }
  @JavascriptInterface public void rememberGallery(boolean taken,int id,int offset){
   if(privateView||guarded||!active||id<0||Math.abs((long)offset)>32000)return;
   String key=taken?"homeTaken":"homeImported";
   if(id==0){prefs.edit().remove(key).apply();return;}
   Vault.Item item=vault.scopedItem(id,false);
   if(item!=null&&!item.trash)prefs.edit().putString(key,id+","+offset).apply();
  }
  @JavascriptInterface public String readPickMemory(boolean selection){
   if(privateView||guarded||!active||DeviceLibrary.access(Main.this)==0)return "";
   return getSharedPreferences("picker",MODE_PRIVATE).getString(selection?"draft":"position","");
  }
  @JavascriptInterface public boolean rememberPick(boolean selection,String value){
   if(privateView||value==null||value.length()>8388608)return false;
   String key=selection?"draft":"position";
   SharedPreferences.Editor edit=getSharedPreferences("picker",MODE_PRIVATE).edit();
   if(value.isEmpty())edit.remove(key);else edit.putString(key,value);
   edit.apply();return true;
  }
  @JavascriptInterface public int mediaAccess(){return DeviceLibrary.access(Main.this);}
  @JavascriptInterface public boolean originalAccess(){return canReadOriginals();}
  @JavascriptInterface public int pickerColumns(){return prefs.getInt("pickerCols",5);}
  @JavascriptInterface public void pickerLayout(int columns){
   if(columns>=3&&columns<=6)prefs.edit().putInt("pickerCols",columns).apply();
  }
  @JavascriptInterface public void mediaStart(String destination,boolean ask){
   safely(()->{
    if(privateView||!active||askingAccess)return;
    browsing=true;mediaDestination=destination;guardWindow();
    if(ask){
     cancelQuery();askingAccess=true;
     try{requestPermissions(DeviceLibrary.permissions(),DeviceLibrary.REQUEST);}
     catch(RuntimeException e){askingAccess=false;refreshDevice();}
    }else refreshDevice();
   });
  }
  @JavascriptInterface public void mediaSettings(){
   safely(()->startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.fromParts("package",getPackageName(),null))));
  }
  @JavascriptInterface public String mediaPage(int generation,int offset){
   DeviceLibrary source=device;
   if(privateView||guarded||!active||source==null||generation!=source.generation)return "[]";
   return source.page(offset);
  }
  @JavascriptInterface public void mediaImport(int generation,String keys,String dest,String tags){
   safely(()->importSelection(generation,keys,dest==null?mediaDestination:dest,tags==null?"":tags,false));
  }
  @JavascriptInterface public void mediaMove(int generation,String keys,String dest,String tags){
   safely(()->importSelection(generation,keys,dest==null?mediaDestination:dest,tags==null?"":tags,true));
  }
  @JavascriptInterface public void albumOriginals(String keys){
   safely(()->selectedOriginals(keys));
  }
  @JavascriptInterface public long albumFreeBytes(){
   return privateView||guarded||!active?-1:MediaAlbum.volumeSpace();
  }
  @JavascriptInterface public void sendBatch(boolean share,String keys,String revision){
   ui.post(()->{if(alive)beginBatch(share,keys,revision);});
  }
  @JavascriptInterface public void detectImported(int generation){
   final DeviceLibrary session=device;
   if(guarded||privateView||!active||session==null||session.generation!=generation||!session.ready)return;
   checks.execute(()->{
    if(session!=device||!session.ready)return;
    try{
     session.findImported(vault,DeviceLibrary.fullMedia(Main.this),(ids,n,total,failed)->{
      if(session==device&&session.ready&&active&&!guarded)
       post("knownFiles("+generation+","+Vault.list(ids)+","+n+","+total+","+failed+")");
     });
    }catch(RuntimeException|OutOfMemoryError problem){
     if(session==device)post("knownFiles("+generation+",[],0,0,1)");
    }
   });
  }
  @JavascriptInterface public void arrange(String base,String paths,String pinned,String revision){
   if(privateView||guarded||!active)return;
   runJob(()->{
    JSONArray list=new JSONArray(paths),flags=new JSONArray(pinned);
    List<String> layout=new ArrayList<>();Set<String> fixed=new LinkedHashSet<>();
    for(int i=0;i<list.length();i++)layout.add(list.getString(i));
    for(int i=0;i<flags.length();i++)fixed.add(flags.getString(i));
    vault.arrange(base,layout,fixed,revision);done("收藏夹顺序已保存");
   });
  }
  @JavascriptInterface public void immersive(boolean enable){
   safely(()->{
    if(enable&&active)getWindow().getDecorView().setSystemUiVisibility(
     View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_FULLSCREEN|
     View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    else colors(prefs.getBoolean("dark",false));
   });
  }
  @JavascriptInterface public void mediaLeave(){ui.post(()->{if(alive)closeMedia();});}
  @JavascriptInterface public void choose(String f,boolean media){pickDocuments(f,media,"");}
  @JavascriptInterface public void chooseTagged(String f,String tags){pickDocuments(f,true,tags);}
  private void pickDocuments(String f,boolean media,String tags){
   safely(()->{
    Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
    if(media)pick.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/*","video/*"});
    startActivityForResult(pick,10);
    folder=f;documentTags=tags;
   });
  }
  @JavascriptInterface public void restore(){
   safely(()->{
    if(privateView||!active)return;
    if(requireCheck())challenge("验证后选择备份合并到本机",()->selectBackup(false),()->toast("已取消恢复"));
    else selectBackup(false);
   });
  }
  @JavascriptInterface public void save(int id){
   safely(()->{
    if(!active||id<0&&(privateView||id!=FULL&&id!=ORDINARY))return;
    if(id==FULL&&vault.hasPrivate())challenge("导出未加密的完整 ZIP，包含隐私收藏和回收站",()->selectExport(id,true),()->toast("已取消导出"));
    else if(requireCheck())challenge(id<0?"验证后导出未加密的 ZIP":"验证后另存原件",()->selectExport(id,false),()->toast("已取消导出"));
    else selectExport(id,false);
   });
  }
  @JavascriptInterface public void play(int id){playFrom(id,"");}
  @JavascriptInterface public void playFrom(int id,String parent){
   safely(()->{
    Vault.Item it=allowedItem(id);
    if(it==null||!(it.type.equals("视频")||it.type.equals("音频"))||!active)return;
    Intent player=new Intent(Main.this,Player.class).putExtra("audio",it.type.equals("音频"))
     .putExtra("file",vault.original(it).getAbsolutePath()).putExtra("title",it.name)
     .putExtra("hash",it.hash).putExtra("protected",protectedView()).putExtra("shield",screenShield());
    startActivityForResult(player,PLAYER_REQUEST);
    playingId=id;playingHash=it.hash;restoreViewer=false;
    playingFolder=parent!=null&&it.albums.contains(parent)?parent:"";
   });
  }
  @JavascriptInterface public void start(String f,boolean read){
   safely(()->{
    if(!active||privateView)return;
    if(read&&requireCheck())challenge("允许电脑查看和下载普通图库原件",()->startLan(f,true),()->post("lanError('未授权，直传未开启')"));
    else startLan(f,read);
   });
  }
  private void startLan(String f,boolean read){
    if(!active||guarded||privateView)return;
    stopTransfer();
    int request=transferRequest;
    work.execute(()->{
     try{
      InetAddress a=address();
      if(a==null){if(request==transferRequest)post("lanError('未找到局域网地址，请连接家庭 Wi-Fi 后重试')");return;}
      ByteArrayOutputStream bytes=new ByteArrayOutputStream();try(InputStream in=getAssets().open("pc.html")){Vault.copy(in,bytes,1<<20);}
      if(request!=transferRequest||!active)return;
      Transfer opened=new Transfer(a,vault,bytes.toByteArray(),f,read,()->{if(request==transferRequest)post("syncLan()");});
      ui.post(()->{
       if(!active||!alive||transferRequest!=request){new Thread(opened::close).start();return;}
       lan=opened;guardWindow();getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);post("syncLan()");
      });
     }catch(Exception e){if(request==transferRequest)post("lanError('无法启动直传，请检查 Wi-Fi 和局域网权限')");}
    });
  }
  @JavascriptInterface public String status(){Transfer l=lan;return l==null?"{}":l.status();}
  @JavascriptInterface public void stop(){safely(()->stopTransfer());}
  @JavascriptInterface public void leave(){safely(()->{if(privateView)finish();else moveTaskToBack(true);});}
 }
 private InetAddress address()throws Exception{
  ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
  for(Network net:cm.getAllNetworks()){
   NetworkCapabilities nc=cm.getNetworkCapabilities(net);
   if(nc==null||(!nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)&&!nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)))continue;
   LinkProperties p=cm.getLinkProperties(net);
   if(p!=null)for(LinkAddress a:p.getLinkAddresses())if(a.getAddress() instanceof Inet4Address&&a.getAddress().isSiteLocalAddress())return a.getAddress();
  }
  for(NetworkInterface iface:Collections.list(NetworkInterface.getNetworkInterfaces())){
   if(!iface.isUp()||!iface.getName().matches("(?i)(wlan|ap|swlan|wifi|eth|softap).*"))continue;
   for(InetAddress a:Collections.list(iface.getInetAddresses()))if(a instanceof Inet4Address&&a.isSiteLocalAddress())return a;
  }
  return null;
 }
 private void stopTransfer(){
  transferRequest++;
  Transfer l=lan;lan=null;guardWindow();
  getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  if(l!=null)new Thread(l::close).start();
 }
 private Vault.Staged stageUri(Uri uri,DeviceLibrary.Entry picked,boolean exact)throws IOException{
  if(uri==null||!"content".equals(uri.getScheme()))throw new IOException("请从文件选择器打开");
  String name=null;long size=-1;ContentResolver cr=getContentResolver();
  try(Cursor c=cr.query(uri,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null)){
   if(c!=null&&c.moveToFirst()){
    name=DeviceLibrary.text(c,c.getColumnIndex(OpenableColumns.DISPLAY_NAME));
    size=DeviceLibrary.number(c,c.getColumnIndex(OpenableColumns.SIZE),-1);
   }
  }catch(Exception ignored){}
  if(picked!=null)size=picked.checkedSize(name,size);
  if(name==null||name.isEmpty())name=picked==null?"文件":picked.name;
  if(Vault.kind(name).equals("文件")){
   try{
    String type=cr.getType(uri);
    if(type!=null)name=Vault.importName(name,MimeTypeMap.getSingleton().getExtensionFromMimeType(type));
   }catch(RuntimeException ignored){} // The provider may still supply the original stream.
  }
  Vault.Staged file=null;
  try(InputStream in=DeviceLibrary.mediaStream(cr,uri,picked!=null&&DeviceLibrary.fullMedia(this),exact)){
   if(in==null)throw new IOException("无法读取文件");
   file=vault.stage(in,name,size);
   if(picked!=null)file.takenDay=CaptureDay.fromMillis(picked.takenMs,java.time.ZoneId.systemDefault());
   return file;
  }catch(IOException|RuntimeException e){
   if(file!=null)file.close();
   throw e;
  }
 }
 @Override protected void onSaveInstanceState(Bundle saved){
  saved.putString("pickFolder",folder);saved.putString("pickTags",documentTags);
  if(playingId>0&&!privateView){
   saved.putInt("playingId",playingId);saved.putString("playingHash",playingHash);
   saved.putString("playingFolder",playingFolder);
  }
  // Restore the intended export, never the authorization to disclose it.
  if(exportId!=Integer.MIN_VALUE){
   saved.putInt("pendingExport",exportId);
   saved.putString("exportRevision",exportRevision);
  }
  super.onSaveInstanceState(saved);
 }
 @Override protected void onActivityResult(int code,int result,Intent data){
  super.onActivityResult(code,result,data);
  if(code==SharedOriginals.CHOOSER_REQUEST){
   // A chooser returning says nothing about delivery or cancellation.
   pendingResult=()->post("shareReturned()");deliverResult();return;
  }
  if(code==21){
   pendingResult=()->post("privateClosed("+(result==RESULT_OK)+")");deliverResult();return;
  }
  if(code==OriginalReview.REQUEST){
   OriginalReview sent=reviewing;
   // An approved MediaStore request normally returns no Intent data.
   if(sent!=null){pendingResult=()->{if(reviewing==sent)sent.result(result==RESULT_OK);};deliverResult();}
   return;
  }
  if(code==DeviceCheck.REQUEST){check.result(result==RESULT_OK);return;}
  if(code==PLAYER_REQUEST){
   int id=playingId;String hash=playingHash,parent=playingFolder;
   playingId=0;playingHash="";playingFolder="";
   if(restoreViewer&&web!=null&&!privateView){
    restoreViewer=false;
    pendingResult=()->{
     Vault.Item current=allowedItem(id);
     if(current!=null&&current.hash.equals(hash)&&incoming.isEmpty())
      post("returnToViewer("+id+","+Vault.quote(parent)+")");
    };
    deliverResult();
   }
   return;
  }
  if(web==null||code<10||code>14)return;
  if(result!=RESULT_OK||data==null){
   if(code==10){folder="";documentTags="";}
   if(code==11){
    int id=exportId;String revision=exportRevision;
    exportId=Integer.MIN_VALUE;allowBackup=false;exportRevision="";
    if(recreatedPicker){
     recreatedPicker=false;pendingResult=()->reopenExport(id,revision);deliverResult();
    }
   }
   return;
  }
  pendingResult=()->handleResult(code,data);
  deliverResult();
 }
 private void reopenExport(int id,String revision){
  // Only restore an ordinary, still-current item after the page and any app lock are ready.
  if(!privateView&&id>0&&incoming.isEmpty()&&revision.equals(vault.revision())&&allowedItem(id)!=null)
   post("returnToViewer("+id+",'')");
 }
 private void handleResult(int code,Intent data){
  String target=folder,tags=documentTags;
  if(code==10){folder="";documentTags="";}
  final int id=exportId;final boolean verified=allowBackup;
  final String revision=exportRevision;
  final boolean restarted=recreatedPicker;recreatedPicker=false;
  if(code==11){
   exportId=Integer.MIN_VALUE;allowBackup=false;exportRevision="";
   if(restarted)reopenExport(id,revision);
  }
  if(code==13){
   String ticket=data.getStringExtra("ticket");
   if(ticket!=null)post("scanned("+Vault.quote(ticket)+")");
   return;
  }
  final Uri uri=data.getData();
  if(uri!=null&&!"content".equals(uri.getScheme())){toast("请选择本机文件");return;}
  if(code==10){
   List<Uri> uris=new ArrayList<>();ClipData clip=data.getClipData();
   if(clip!=null){for(int i=0;i<clip.getItemCount();i++)uris.add(clip.getItemAt(i).getUri());}else if(uri!=null)uris.add(uri);
   importFiles(uris,target,tags,null);
  }else if(code==11&&uri!=null){
   if(id==Integer.MIN_VALUE||!revision.equals(vault.revision())){
    toast("图库已变化或导出中断，请重新导出。请勿使用空文件");return;
   }
   if(restarted&&(requireCheck()||id==FULL&&vault.hasPrivate())){
    challenge("验证后继续上次导出",()->writeExport(uri,id,true,revision),()->toast("未导出，请勿使用空文件"));
   }else writeExport(uri,id,verified,revision);
  }else if(code==12&&uri!=null&&!privateView){
   if(restarted&&requireCheck())challenge("验证后继续合并备份",()->restoreDocument(uri),()->toast("已取消恢复"));
   else restoreDocument(uri);
  }else if(code==14&&uri!=null&&!privateView)startInspection(uri,false);
 }
 private LibraryOperation operation;
 private final class LibraryOperation extends Vault.ArchiveJob {
  final String type;
  Outgoing toShare;
  boolean outgoing(){return "send".equals(type)||"putBack".equals(type);}
  long last;
  String previousStep="";
  long requiredBytes,availableBytes=-1;
  boolean finalSent;
  AlertDialog question;
  LibraryOperation(String type){this.type=type;}
  void askToCancel(){
   if(isFinishing()||question!=null||!pauseForDecision())return;
   String action="export".equals(type)?"导出备份":"dates".equals(type)?"补读日期":"合并恢复";
   String note="export".equals(type)?"取消后，请勿使用尚未完成的 ZIP。":"取消后，不会将本次更改写入图库。";
   if("send".equals(type)){action="准备分享";note="取消后不会打开分享面板。";}
   if("putBack".equals(type)){action="放回相册";note="已完成的副本会保留，尚未处理的文件会留在拾光。";}
   try{
    question=dialog()
      .setTitle("取消"+action+"？").setMessage(note+"离开此页面也会取消本次操作。")
      .setNegativeButton("继续",null)
      .setPositiveButton("确认取消",(dialog,which)->{
       if(cancel())post("operationCancelling()");
      }).create();
    question.setOnDismissListener(dialog->{question=null;proceed();});
    if(question.getWindow()!=null)question.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    question.show();
   }catch(RuntimeException unableToShow){cancel();closeQuestion();}
  }
  void closeQuestion(){
   if(question!=null){question.dismiss();question=null;}
  }
  @Override void progress(String step,int done,int count,long bytes,long total,long need,long free){
   if(free>=0){requiredBytes=need;availableBytes=free;}
   long now=SystemClock.elapsedRealtime();boolean canCancel=cancellable();
   // Never flood the UI on short files, but show the start of each major phase.
   boolean phase=!previousStep.equals(step)&&(done==0||step.equals("正在核对备份目录"));
   if(!active()||finalSent||last!=0&&canCancel&&!phase&&now-last<140)return;
   last=now;previousStep=step;finalSent=!canCancel;
   String js="operationProgress("+Vault.quote(type)+","+Vault.quote(step)+","+done+","+count+","+
      bytes+","+total+","+need+","+free+","+canCancel+")";
   ui.post(()->{if(alive&&operation==this&&active())web.evaluateJavascript(js,null);});
  }
 }
 private interface OperationTask {String run(LibraryOperation operation)throws Exception;}
 private void libraryOperation(String type,OperationTask task){
  if(operation!=null||!alive)return;
  LibraryOperation job=new LibraryOperation(type);operation=job;
  guardWindow();getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  job.progress(job.outgoing()?"正在核对选择":"正在读取目录",0,0,0,0,0,-1);
  work.execute(()->{
   String js;
   try{js=task.run(job);}
   catch(Exception|OutOfMemoryError failure){
    String reason="操作未完成，请保留原件并检查可用空间。";
    boolean noSpace=job.active()&&"手机存储空间不足".equals(failure.getMessage());
    if(!job.active())reason="已取消操作。";
    else if(failure instanceof OutOfMemoryError)reason="内存不足，请保留原件和备份。";
    else if(noSpace)reason="手机存储空间不足，请先腾出空间再重试。";
    else if("restore".equals(type))reason="恢复未完成。请先验证备份，检查手机空间和本机原件。";
    if("export".equals(type))reason+="请勿使用未完成的 ZIP，建议另选位置重新导出。";
    if(job.outgoing()){
     if("send".equals(type))reason=job.active()&&failure instanceof IOException?
      failure.getMessage():"准备分享已停止，未打开分享面板。";
     else reason="放回相册已中断，部分副本可能已保存，请核对系统相册。拾光中的原件保留。";
    }
    js="operationFailed("+Vault.quote(type)+","+Vault.quote(reason)+","+!job.active()+","+
       job.requiredBytes+","+(noSpace?job.availableBytes:-1)+")";
   }
   String result=js;
   ui.post(()->{
    if(!alive||job!=operation)return;
    job.closeQuestion();operation=null;
    boolean report=result.startsWith("restoreFinished(");
    showingReport=report&&active&&!guarded;
    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);guardWindow();
    if(job.toShare!=null){
     if(!job.active()||!canSendBatch()){stopBatch("准备分享已停止，未打开分享面板");return;}
     try{SharedOriginals.choose(Main.this,job.toShare);}
     catch(IOException|RuntimeException failed){stopBatch("无法打开系统分享面板，请检查原件或减少所选数量后重试");return;}
    }
    if(report&&!showingReport)web.evaluateJavascript("complete('已合并备份，请重新核对图库')",null);
    else web.evaluateJavascript(result,null);
   });
  });
 }
 private void writeExport(Uri uri,int id,boolean verified,String revision){
  Vault.CopyTarget destination=()->getContentResolver().openOutputStream(uri,"wt");
  if(id<0){
   libraryOperation("export",job->{
    Vault.Report report=vault.exportBackup(destination,verified,id==ORDINARY,revision,job);
    if(id==FULL)prefs.edit().putLong("fullAt",System.currentTimeMillis()).putString("fullArchive",report.archive)
     .putString("fullRevision",report.revision).remove("matchedAt").apply();
    return "backupSaved("+(id==FULL)+")";
   });
  }else runJob(()->{
   vault.exportOriginal(id,privateView,revision,destination);post("originalSaved('原文件已另存')");
  },true);
 }
 private void restoreDocument(Uri uri){
  libraryOperation("restore",job->{try(InputStream in=getContentResolver().openInputStream(uri)){
   if(in==null)throw new IOException("无法读取备份");
   return "restoreFinished("+vault.restoreZip(in,job).json()+")";
  }});
 }
 private void updateDraftFolder(String before,String after){
  if(before.equals(after))return;
  SharedPreferences store=getSharedPreferences("picker",MODE_PRIVATE);
  String raw=store.getString("draft","");
  if(raw.isEmpty())return;
  try{
   JSONObject draft=new JSONObject(raw);
   if(draft.optInt("v",0)!=1)return;
   String path=draft.optString("dest","");
   String moved=Vault.movedPath(path,before,after);
   if(path.equals(moved))return;
   if(moved.isEmpty()||moved.length()>512){
    draft.put("dest","");draft.put("newTarget",false);draft.put("missingDest",true);
   }else draft.put("dest",moved);
   store.edit().putString("draft",draft.toString()).apply();
  }catch(JSONException ignored){}
 }
 private void finishDraft(Set<String> failures){
  SharedPreferences store=getSharedPreferences("picker",MODE_PRIVATE);
  if(failures.isEmpty()){store.edit().remove("draft").apply();return;}
  try{
   JSONObject draft=new JSONObject(store.getString("draft","{}"));
   JSONArray rows=draft.getJSONArray("picks"),left=new JSONArray();
   for(int i=0;i<rows.length();i++){
    JSONArray row=rows.getJSONArray(i);
    if(failures.contains(row.getString(0)))left.put(row);
   }
   draft.put("picks",left);
   store.edit().putString("draft",draft.toString()).apply();
  }catch(JSONException ignored){}
 }
 private void importFiles(List<Uri> uris,String dest){importFiles(uris,dest,"",null);}
 private void importFiles(List<Uri> uris,String dest,String tags,Map<Uri,DeviceLibrary.Entry> choices){
  importFiles(uris,dest,tags,choices,false);
 }
 private void importFiles(List<Uri> uris,String dest,String tags,Map<Uri,DeviceLibrary.Entry> choices,boolean move){
  int epoch=albumEpoch;
  web.setKeepScreenOn(true);
  runJob(()->{
   try{importBatch(uris,dest,tags,choices,move,epoch);}
   finally{ui.post(()->{if(alive&&web!=null)web.setKeepScreenOn(false);});}
  });
 }
 private void importBatch(List<Uri> uris,String dest,String tags,Map<Uri,DeviceLibrary.Entry> choices,boolean move,int epoch){
   int dup=0,fail=0,changed=0,ambiguous=0,variants=0,idx=0;
   PhotoVersions.Lookup photos=null;
   DeviceOriginals media=move&&Build.VERSION.SDK_INT>=30&&uris.size()<=AlbumCopies.MAX?
     new DeviceOriginals(getContentResolver(),new CancellationSignal()):null;
   List<AlbumCopies.Pair> saved=new ArrayList<>();
   List<AlbumCopies.Source> sources=new ArrayList<>();
   Set<String> failures=new HashSet<>();
   List<Vault.Staged> group=new ArrayList<>();
   List<String> groupKeys=new ArrayList<>();
   long bytes=0,since=SystemClock.elapsedRealtime();
   for(Uri u:uris){
    post("waiting(true,'正在导入 "+(++idx)+" / "+uris.size()+"')");
    DeviceLibrary.Entry picked=choices==null?null:choices.get(u);
    try{
     AlbumCopies.Source source=media==null?null:media.picked(picked);
     Vault.Staged part=stageUri(u,picked,media!=null);
     try{
      if(Build.VERSION.SDK_INT>=29&&"图片".equals(Vault.kind(part.name))&&!vault.references(part.hash)){
       if(photos==null)photos=new PhotoVersions.Lookup(vault,()->true,vault.imported(true));
       part.samePhoto=photos.find(()->new FileInputStream(part.file),part.hash,part.size);
      }
     }catch(IOException|RuntimeException problem){part.close();throw problem;}
     group.add(part);bytes+=part.size;
     if(move)sources.add(source);
     if(picked!=null)groupKeys.add(picked.key);
    }catch(Exception e){
     fail++;if(e instanceof DeviceLibrary.Changed)changed++;
     if(e instanceof PhotoVersions.Ambiguous)ambiguous++;
     if(picked!=null)failures.add(picked.key);
    }
    // Bound the number and accumulated size of small files waiting for one
    // index update. A large video triggers an immediate update.
    if(!group.isEmpty()&&(idx==uris.size()||group.size()>=16||bytes>=16L*1024*1024||
       SystemClock.elapsedRealtime()-since>=1500)){
     try{
      int i=0;
      for(Vault.Result result:vault.commitImports(group,dest,tags,null)){
       if(result.duplicate)dup++;
       if(!group.get(i).hash.equals(result.item.hash))variants++;
       if(move)saved.add(new AlbumCopies.Pair(result.item,sources.get(i)));
       i++;
      }
     }catch(Exception e){fail+=group.size();failures.addAll(groupKeys);}
     finally{
      for(Vault.Staged part:group)part.close();
      group.clear();groupKeys.clear();sources.clear();bytes=0;since=SystemClock.elapsedRealtime();
     }
    }
   }
   if(choices!=null)finishDraft(failures);
   int added=idx-dup-fail;
   String status="新增 "+added+" 项"+(dup>0?"，去重 "+dup+" 项":"")
      +(variants>0?"，其中 "+variants+" 项拍摄信息不同"+(media==null?"，已保留拾光中的版本":""):"")
      +(ambiguous>0?"，"+ambiguous+" 项有多个版本，请授权读取完整原图后再试":"")
      +(changed>0?"，"+changed+" 项名称或大小已变化，请重选":"")
      +(fail>changed+ambiguous?"，"+(fail-changed-ambiguous)+" 项未导入，请检查原件和空间":"");
   if(move){
    post("importComplete("+Vault.quote(status+"。未确认前相册原图会保留")+","+added+",true)");
    if(!saved.isEmpty())reviewOriginals(epoch,status+"。",null,saved);
   }else post("importComplete("+Vault.quote(status)+","+added+")");
 }
 @Override protected void onResume(){
  super.onResume();boolean wasGuarded=guarded;resumed=true;check.resume();
  if(guarded&&askOnResume)unlock();
  boolean permission=pendingAlbumAccess!=null;
  deliverResult();
  if(!permission&&!wasGuarded&&!guarded&&browsing&&!askingAccess)refreshDevice();
 }
 @Override protected void onPause(){
  resumed=false;albumEpoch++;
  if(operation!=null&&operation.outgoing()){operation.cancel();operation.closeQuestion();}
  if(pageQuestion!=null)pageQuestion.dismiss();
  if(reviewing!=null)albumInterruption=reviewing.pause();
  check.pause();super.onPause();
 }
 @Override protected void onStart(){super.onStart();active=true;}
 @Override protected void onStop(){
  if(operation!=null&&("dates".equals(operation.type)||operation.question!=null)){
   operation.cancel();operation.closeQuestion();
  }
  if(inspecting||showingReport){stopInspection();post("inspectionAway()");}
  // A system credential activity may cover the connection sheet before the server starts.
  boolean awaitingPrompt=check.running()&&lan==null;
  active=false;endScan();stopTransfer();post(awaitingPrompt?"exitImmersive()":"lanEnded();exitImmersive()");
  if(web!=null)colors(prefs.getBoolean("dark",false));
  if(browsing&&pendingAlbumAccess==null){cancelQuery();post("pickerPaused()");}
  if(web!=null&&!guarded&&protectedView()){
   if(check.running()){wasAway=true;web.setVisibility(View.INVISIBLE);curtain.setVisibility(View.VISIBLE);}else lock();
  }
  if(moving!=null){haltMove();post("migrationAway()");}
  super.onStop();
 }
 @Override public void onBackPressed(){if(web==null||guarded)finish();else post("goBack()");}
 @Override protected void onDestroy(){
  if(reviewing!=null)reviewing.close();
  pendingAlbumAccess=null;waitingForStorage=null;
  if(operation!=null){operation.cancel();operation.closeQuestion();}
  alive=false;pendingResult=null;inspectionId++;cancelQuery();check.close();endScan();stopTransfer();haltMove();work.shutdown();checks.shutdownNow();
  if(web!=null){web.removeJavascriptInterface("Phone");web.destroy();web=null;}
  super.onDestroy();
 }
}
