package app.shiguang.local;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.hardware.Camera;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import com.google.zxing.PlanarYUVLuminanceSource;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

@SuppressWarnings("deprecation")
public final class Scanner extends Activity implements SurfaceHolder.Callback {
 private SurfaceView surface;
 private Camera camera;
 private TextView hint;
 private volatile boolean visible,finished;
 private final ExecutorService scan=Executors.newSingleThreadExecutor();
 private final AtomicBoolean decoding=new AtomicBoolean();
 private long stamp;
 private int px(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
 public void onCreate(Bundle b){
  super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON|WindowManager.LayoutParams.FLAG_SECURE);
  FrameLayout root=new FrameLayout(this);root.setBackgroundColor(0xff10141e);
  surface=new SurfaceView(this);surface.getHolder().addCallback(this);
  root.addView(surface,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
  LinearLayout bar=new LinearLayout(this);bar.setOrientation(LinearLayout.VERTICAL);bar.setBackgroundColor(0xdb111827);bar.setPadding(px(18),px(17),px(18),px(24));
  hint=new TextView(this);hint.setText("对准旧手机上的拾光换机二维码");hint.setTextColor(Color.WHITE);hint.setTextSize(16);hint.setGravity(Gravity.CENTER);
  bar.addView(hint,new LinearLayout.LayoutParams(-1,px(60)));
  Button back=new Button(this);back.setText("返回或手动输入");back.setOnClickListener(v->finish());bar.addView(back);
  root.addView(bar,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));setContentView(root);
  if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.CAMERA},71);
 }
 public void onRequestPermissionsResult(int req,String[] perms,int[] grants){
  super.onRequestPermissionsResult(req,perms,grants);
  if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)start();
  else hint.setText("没有相机权限，可以返回并手动输入换机码");
 }
 @Override protected void onResume(){super.onResume();visible=true;start();}
 @Override protected void onPause(){visible=false;releaseCamera();super.onPause();}
 @Override protected void onDestroy(){scan.shutdownNow();super.onDestroy();}
 public void surfaceCreated(SurfaceHolder holder){start();}
 public void surfaceChanged(SurfaceHolder h,int f,int w,int height){}
 public void surfaceDestroyed(SurfaceHolder h){releaseCamera();}
 private void releaseCamera(){
  Camera c=camera;camera=null;
  if(c!=null){try{c.setPreviewCallback(null);c.stopPreview();}catch(Exception ignored){}c.release();}
 }
 private void start(){
  if(!visible||finished||camera!=null||!surface.getHolder().getSurface().isValid()||checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)return;
  try{
   int id=0;Camera.CameraInfo ci=new Camera.CameraInfo();
   for(int i=0;i<Camera.getNumberOfCameras();i++){Camera.getCameraInfo(i,ci);if(ci.facing==Camera.CameraInfo.CAMERA_FACING_BACK){id=i;break;}}
   Camera.getCameraInfo(id,ci);camera=Camera.open(id);
   Camera.Parameters p=camera.getParameters();
   Camera.Size best=p.getPreviewSize();double score=Double.MAX_VALUE;
   for(Camera.Size sz:p.getSupportedPreviewSizes()){
    double value=Math.abs(sz.width-1280)+Math.abs(sz.height-720);
    if(value<score){best=sz;score=value;}
   }
   final int w=best.width,h=best.height;
   p.setPreviewSize(w,h);p.setPreviewFormat(ImageFormat.NV21);
   if(p.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
   camera.setParameters(p);
   int rot=getWindowManager().getDefaultDisplay().getRotation()*90;
   int angle=ci.facing==Camera.CameraInfo.CAMERA_FACING_FRONT?(360-(ci.orientation+rot)%360)%360:(ci.orientation-rot+360)%360;
   camera.setDisplayOrientation(angle);
   int width=getResources().getDisplayMetrics().widthPixels;
   surface.setLayoutParams(new FrameLayout.LayoutParams(width,angle%180==0?width*h/w:width*w/h,Gravity.CENTER));
   camera.setPreviewDisplay(surface.getHolder());
   camera.setPreviewCallback((buffer,c)->{
    long now=System.nanoTime();
    if(buffer==null||finished||!visible||now-stamp<160000000L||!decoding.compareAndSet(false,true))return;
    stamp=now;
    byte[] pixels=java.util.Arrays.copyOf(buffer,w*h);
    scan.execute(()->{
     try{
      String text=QR.decode(new PlanarYUVLuminanceSource(pixels,w,h,0,0,w,h,false));
      try{Migration.Ticket.parse(text);}catch(Exception e){runOnUiThread(()->hint.setText("请扫描拾光换机码，普通二维码无法使用"));return;}
      runOnUiThread(()->{if(visible&&!finished){finished=true;setResult(RESULT_OK,new Intent().putExtra("ticket",text));finish();}});
     }catch(Exception ignored){}finally{decoding.set(false);}
    });
   });
   camera.startPreview();
  }catch(Exception e){releaseCamera();hint.setText("无法打开相机，可以返回并手动输入换机码");}
 }
}
