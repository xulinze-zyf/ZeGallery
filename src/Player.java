package app.shiguang.local;

import android.app.*;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.*;
import android.media.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.util.Collections;

/** Local files stay in MediaPlayer. The transparent WebView only draws controls. */
public final class Player extends Activity implements TextureView.SurfaceTextureListener {
 private static final String PAGE="https://shiguang.invalid/player";
 private final Handler ui=new Handler(Looper.getMainLooper());
 private final Playback.Seeking seeking=new Playback.Seeking();
 private final AudioAttributes media=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
  .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build();
 private MediaPlayer player;
 private TextureView picture;
 private Surface surface;
 private ScrubPreview frames;
 private WebView controls;
 private AudioManager audioManager;
 private AudioFocusRequest focus;
 private String hash,title,file;
 private boolean active,prepared,ready,guarded,audioOnly,ended,dragging,focused,interrupted,failed;
 private boolean wanted=true,playing,looping,holding;
 private boolean customLight,restoreEnded;
 private float rate=1f,effective=1f,loudness=1f,light=.5f;
 private int duration,width,height,startAt,taskPosition=-1;
 private long lastSave;
 private final Runnable ticker=new Runnable(){
  @Override public void run(){
   if(!active||failed)return;
   state();
   if(playing&&SystemClock.elapsedRealtime()-lastSave>6000)save();
   ui.postDelayed(this,playing?250:900);
  }
 };
 @Override public void onCreate(Bundle saved){
  super.onCreate(saved);
  Intent input=getIntent();
  guarded=input.getBooleanExtra("protected",false);
  if(guarded||input.getBooleanExtra("shield",false))getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  hash=input.getStringExtra("hash");title=input.getStringExtra("title");file=input.getStringExtra("file");
  audioOnly=input.getBooleanExtra("audio",false);
  if(hash==null||file==null||guarded&&saved!=null){finish();return;}
  startAt=getSharedPreferences("positions",MODE_PRIVATE).getInt(hash,0);
  try{light=Playback.clamp(Settings.System.getInt(getContentResolver(),Settings.System.SCREEN_BRIGHTNESS,128)/255f,.02f,1f);}catch(RuntimeException ignored){}
  // Recreating this activity must not turn a muted clip back up to full
  // volume. Do not change device settings or carry these over to a new clip.
  if(saved!=null){
   wanted=saved.getBoolean("wanted",true);rate=Playback.speed(saved.getFloat("rate",1f));looping=saved.getBoolean("loop");
   loudness=Playback.clamp(saved.getFloat("loudness",1f),0,1);
   if(saved.containsKey("light"))setLight(saved.getFloat("light",light));
   taskPosition=saved.getInt("taskPosition",-1);
   restoreEnded=saved.getBoolean("ended",false);
  }
  audioManager=(AudioManager)getSystemService(AUDIO_SERVICE);
  setVolumeControlStream(AudioManager.STREAM_MUSIC);
  focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(media)
   .setWillPauseWhenDucked(true).setOnAudioFocusChangeListener(this::focusChange,ui).build();
  FrameLayout root=new FrameLayout(this);root.setBackgroundColor(Color.BLACK);
  if(!audioOnly){
   picture=new TextureView(this);picture.setOpaque(false);picture.setAlpha(0);
   picture.setSurfaceTextureListener(this);root.addView(picture,new FrameLayout.LayoutParams(-1,-1));
  }
  try{controls=new WebView(this);}catch(RuntimeException|LinkageError unavailable){
   android.widget.Toast.makeText(this,"系统网页组件不可用，请启用或更新 Android System WebView",android.widget.Toast.LENGTH_LONG).show();
   finish();return;
  }
  if(Main.legacyWebView())controls.setLayerType(View.LAYER_TYPE_SOFTWARE,null);
  controls.setBackgroundColor(Color.TRANSPARENT);controls.setOverScrollMode(View.OVER_SCROLL_NEVER);
  controls.setVerticalScrollBarEnabled(false);controls.setHorizontalScrollBarEnabled(false);
  WebSettings settings=controls.getSettings();
  settings.setJavaScriptEnabled(true);settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);
  settings.setBlockNetworkLoads(true);settings.setCacheMode(WebSettings.LOAD_NO_CACHE);settings.setSupportZoom(false);
  controls.addJavascriptInterface(new Bridge(),"Deck");
  controls.setWebViewClient(new WebViewClient(){
   @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
   @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
    // Serve only our bundled main document. Blocking every request also
    // blocks loadDataWithBaseURL on some system WebViews, leaving a black player.
    if(r.isForMainFrame()&&PAGE.equals(r.getUrl().toString()))try{
     return new WebResourceResponse("text/html","UTF-8",getAssets().open("player.html"));
    }catch(IOException ignored){ui.post(Player.this::fail);}
    return new WebResourceResponse("text/plain","UTF-8",404,"Missing",Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
   }
  });
  root.addView(controls,new FrameLayout.LayoutParams(-1,-1));
  setContentView(root);immersive();
  controls.loadUrl(PAGE);
  if(audioOnly)prepare();
 }
 private void immersive(){
  getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|
    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
 }
 @Override public void onWindowFocusChanged(boolean has){
  super.onWindowFocusChanged(has);if(has)immersive();
 }
 @Override public void onConfigurationChanged(Configuration c){
  super.onConfigurationChanged(c);immersive();send("rotationChanged()");
 }
 private void prepare(){
  if(player!=null||failed||isFinishing())return;
  try{
   player=new MediaPlayer();
   player.setAudioAttributes(media);
   if(surface!=null)player.setSurface(surface);
   player.setOnVideoSizeChangedListener((mp,w,h)->{
    if(mp==player&&w>0&&h>0){width=w;height=h;dimensions();}
   });
   player.setOnPreparedListener(mp->{
    if(mp!=player||failed||isFinishing())return;
    try{
     prepared=true;duration=Math.max(0,mp.getDuration());
     if(!audioOnly){width=mp.getVideoWidth();height=mp.getVideoHeight();}
     mp.setLooping(looping);mp.setVolume(loudness,loudness);
     dimensions();
     boolean sameTask=taskPosition>=0&&duration>0;
     int target=sameTask?Playback.target(taskPosition,duration):Playback.resume(startAt,duration);
     if(sameTask&&restoreEnded){
      wanted=false;seek(Math.max(0,duration-80));ended=true;
     }else if(target>0||sameTask&&!wanted){
      seek(target);
      if(ready&&wanted&&target>0)send("resuming("+target+")");
     }
     reconcile();state();
    }catch(RuntimeException ex){fail();}
   });
   player.setOnSeekCompleteListener(mp->{
    if(mp!=player||failed)return;
    int next=seeking.finish();
    if(next>=0){seek(next);return;}
    reconcile();state();
   });
   player.setOnCompletionListener(mp->{
    if(mp!=player||seeking.busy()||failed||looping)return;
    ended=true;wanted=false;playing=false;holding=false;dragging=false;
    screen(false);save();releaseFocus();state();
   });
   player.setOnErrorListener((mp,what,extra)->{if(mp==player)fail();return true;});
   try(FileInputStream in=new FileInputStream(file)){player.setDataSource(in.getFD());}
   player.prepareAsync();
  }catch(IOException|RuntimeException e){fail();}
 }
 @Override public void onSurfaceTextureAvailable(SurfaceTexture texture,int w,int h){
  surface=new Surface(texture);
  if(player==null)prepare();else if(!failed){player.setSurface(surface);dimensions();reconcile();}
 }
 @Override public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){dimensions();}
 @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture texture){
  if(player!=null&&!failed)try{player.setSurface(null);}catch(RuntimeException ignored){}
  if(surface!=null)surface.release();surface=null;reconcile();return true;
 }
 @Override public void onSurfaceTextureUpdated(SurfaceTexture t){}
 private void dimensions(){if(width>0&&height>0)send("videoSize("+width+","+height+")");}
 private void send(String code){if(ready&&controls!=null&&!isFinishing())controls.evaluateJavascript(code,null);}
 private void message(String text){send("hint("+Vault.quote(text)+")");}
 private void fail(){
  if(failed||isFinishing())return;
  failed=true;screen(false);
  Toast.makeText(this,"无法播放这个文件，可从详情页另存原件后用其他播放器打开",Toast.LENGTH_LONG).show();
  finish();
 }
 private void screen(boolean on){
  if(on)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
 }
 private void setLight(double value){
  light=Playback.clamp(value,.02f,1f);customLight=true;
  WindowManager.LayoutParams lp=getWindow().getAttributes();
  lp.screenBrightness=light;getWindow().setAttributes(lp);
 }
 private int position(){
  if(ended)return duration;
  try{return seeking.position(player.getCurrentPosition());}catch(RuntimeException ignored){return startAt;}
 }
 private void state(){
  if(!ready||!prepared||failed||player==null)return;
  send("playState("+position()+","+duration+","+playing+","+ended+","+rate+","+looping+","+holding+")");
 }
 private void save(){
  if(!prepared||failed||hash==null||player==null)return;
  lastSave=SystemClock.elapsedRealtime();
  startAt=ended?0:Playback.resume(position(),duration);
  SharedPreferences.Editor ed=getSharedPreferences("positions",MODE_PRIVATE).edit();
  if(startAt>0)ed.putInt(hash,startAt);else ed.remove(hash);
  ed.apply();
 }
 private void focusChange(int change){
  if(player==null||failed)return;
  if(change==AudioManager.AUDIOFOCUS_GAIN){
   if(!interrupted)return;
   interrupted=false;focused=true;
  }else{
   interrupted=change!=AudioManager.AUDIOFOCUS_LOSS;
   if(!interrupted){wanted=false;focused=false;}
   holding=false;
  }
  reconcile();state();
 }
 private void releaseFocus(){
  if(focused&&audioManager!=null)audioManager.abandonAudioFocusRequest(focus);
  focused=false;interrupted=false;
 }
 private void setRate(){
  if(!playing||player==null)return;
  float target=holding?2f:rate;
  if(effective==target)return;
  try{
   player.setPlaybackParams(new PlaybackParams().allowDefaults().setPitch(1f).setSpeed(target));
   effective=target;
  }catch(RuntimeException e){
   holding=false;rate=effective;
   try{player.setPlaybackParams(new PlaybackParams().allowDefaults().setPitch(1f).setSpeed(1f));rate=effective=1f;}catch(RuntimeException ignored){}
   message("当前设备不支持这个倍速");
  }
 }
 private void reconcile(){
  if(!prepared||player==null||failed)return;
  boolean run=active&&!isFinishing()&&wanted&&ready&&!ended&&!dragging&&!interrupted&&(audioOnly||surface!=null);
  try{
   if(!run&&playing){player.pause();playing=false;screen(false);}
   if(!run){if(!wanted||!active)releaseFocus();return;}
   if(!playing&&seeking.busy())return;
   if(!focused){
    focused=audioManager.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
    if(!focused){wanted=false;message("暂时无法播放，请稍后重试");return;}
   }
   if(!playing){player.start();playing=true;screen(true);}
   setRate();
  }catch(RuntimeException ex){fail();}
 }
 private void seek(int ms){
  if(!prepared||duration<=0)return;
  int target=Playback.target(ms,duration);
  ended=false;
  if(!seeking.begin(target))return;
  try{player.seekTo((long)target,MediaPlayer.SEEK_CLOSEST);}
  catch(RuntimeException ex){seeking.finish();message("暂时无法定位到这里");}
 }
 private void command(String action,double value){
  if("exit".equals(action)){finish();return;}
  if("rotate".equals(action)){
   boolean wide=getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE;
   setRequestedOrientation(value<0?ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED:
    wide?ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT:ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
   immersive();return;
  }
  if(!prepared||!active||player==null||failed)return;
  switch(action){
   case "toggle":
    if(ended){wanted=true;seek(0);}else wanted=!wanted;
    holding=false;break;
   case "preview":
    if(!audioOnly&&dragging&&Build.VERSION.SDK_INT>=27){
     if(frames==null)frames=new ScrubPreview(file,(ms,src)->{
      if(active&&dragging)send("framePreview("+ms+",'"+src+"')");
     });
     frames.request(Playback.target(Math.round(value),duration));
    }
    return;
   case "drag":dragging=value>0;holding=false;if(!dragging&&frames!=null)frames.cancel();break;
   case "seek":if(frames!=null)frames.cancel();seek(Playback.target(Math.round(value),duration));dragging=false;break;
   case "rate":rate=Playback.speed(value);holding=false;break;
   case "hold":holding=value>0&&playing;break;
   case "loop":looping=!looping;player.setLooping(looping);break;
   case "light":setLight(value);return;
   case "volume":loudness=Playback.clamp(value,0,1);player.setVolume(loudness,loudness);return;
   default:return;
  }
  reconcile();
  if(!playing&&!dragging)save();
  state();
 }
 public final class Bridge {
  @JavascriptInterface public boolean takeGestureTip(){
   SharedPreferences settings=getSharedPreferences("playerTips",MODE_PRIVATE);
   if(settings.getBoolean("gestures",false))return false;
   settings.edit().putBoolean("gestures",true).apply();return true;
  }
  @JavascriptInterface public void ready(){
   ui.post(()->{
    if(controls==null||isFinishing())return;
    ready=true;send("initialize("+Vault.quote(title==null?"":title)+","+audioOnly+","+light+","+loudness+")");
    dimensions();reconcile();state();
    if(seeking.busy()&&wanted&&position()>0)send("resuming("+position()+")");
   });
  }
  @JavascriptInterface public void action(String name,double value){
   ui.post(()->{
    if(controls!=null&&!isFinishing())try{command(name,value);}catch(RuntimeException ex){message("此操作暂时不可用");}
   });
  }
  @JavascriptInterface public void frame(double sx,double sy,double px,double py){
   ui.post(()->{
    if(picture==null||isFinishing())return;
    float w=picture.getWidth(),h=picture.getHeight();if(w<=0||h<=0)return;
    float a=Playback.clamp(sx,.001f,64f),b=Playback.clamp(sy,.001f,64f);
    float dx=Math.max(0,(a-1)/2),dy=Math.max(0,(b-1)/2);
    // Transform the composited view. A texture transform alone can stay
    // pending until the decoder emits another frame, including after pause/EOF.
    picture.setScaleX(a);picture.setScaleY(b);
    picture.setTranslationX(w*Playback.clamp(px,-dx,dx));
    picture.setTranslationY(h*Playback.clamp(py,-dy,dy));
    picture.setAlpha(1f);
   });
  }
 }
 @Override protected void onResume(){
  super.onResume();active=true;immersive();reconcile();ui.removeCallbacks(ticker);ui.post(ticker);
 }
 @Override protected void onPause(){
  active=false;dragging=false;holding=false;if(frames!=null)frames.cancel();ui.removeCallbacks(ticker);send("suspendGestures()");
  reconcile();save();releaseFocus();super.onPause();
 }
 @Override protected void onStop(){super.onStop();if(guarded&&!isFinishing())finish();}
 @Override public void onBackPressed(){if(ready)send("back()");else finish();}
 @Override protected void onSaveInstanceState(Bundle saved){
  save();saved.putBoolean("wanted",wanted);saved.putFloat("rate",rate);saved.putBoolean("loop",looping);
  saved.putFloat("loudness",loudness);if(customLight)saved.putFloat("light",light);
  saved.putInt("taskPosition",prepared&&!failed?position():taskPosition);
  saved.putBoolean("ended",prepared?ended:restoreEnded);
  super.onSaveInstanceState(saved);
 }
 @Override protected void onDestroy(){
  active=false;ready=false;ui.removeCallbacksAndMessages(null);releaseFocus();
  if(frames!=null){frames.close();frames=null;}
  if(player!=null){player.release();player=null;}
  if(surface!=null){surface.release();surface=null;}
  if(controls!=null){controls.removeJavascriptInterface("Deck");controls.destroy();controls=null;}
  super.onDestroy();
 }
}
