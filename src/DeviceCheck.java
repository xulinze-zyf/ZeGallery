package app.shiguang.local;

import android.app.*;
import android.content.*;
import android.hardware.biometrics.*;
import android.os.*;
import android.widget.Toast;

/** No credentials are stored in the app. Keep one system challenge bound to its original operation. */
final class DeviceCheck {
 static final int REQUEST=89;
 private final Activity host;
 private Runnable allowed,declined;
 private CancellationSignal signal;
 private boolean legacy,resumed;
 private Boolean pending;
 DeviceCheck(Activity host){this.host=host;}
 boolean running(){return allowed!=null;}
 void request(String reason,Runnable success,Runnable cancel){
  if(running()||!resumed){cancel.run();return;}
  KeyguardManager manager=(KeyguardManager)host.getSystemService(Context.KEYGUARD_SERVICE);
  if(manager==null||!manager.isDeviceSecure()){
   Toast.makeText(host,"请先在手机系统设置中启用锁屏密码，再回来验证",Toast.LENGTH_LONG).show();
   cancel.run();return;
  }
  allowed=success;declined=cancel;
  if(Build.VERSION.SDK_INT>=30){
   try{
    signal=new CancellationSignal();
    Modern.begin(host,reason,signal,this);return;
   }catch(RuntimeException unavailable){signal=null;}
  }
  try{
   Intent confirm=manager.createConfirmDeviceCredentialIntent("拾光",reason);
   if(confirm!=null){legacy=true;host.startActivityForResult(confirm,REQUEST);return;}
  }catch(RuntimeException ignored){}
  Toast.makeText(host,"手机暂时无法验证身份，请稍后重试",Toast.LENGTH_LONG).show();
  finish(false);
 }
 private static final class Modern {
  static void begin(Activity activity,String reason,CancellationSignal cancel,DeviceCheck check){
   BiometricPrompt prompt=new BiometricPrompt.Builder(activity).setTitle("拾光").setSubtitle(reason)
    .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG|BiometricManager.Authenticators.DEVICE_CREDENTIAL)
    .build();
   prompt.authenticate(cancel,activity.getMainExecutor(),new BiometricPrompt.AuthenticationCallback(){
    @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r){
     if(check.signal==cancel)check.finish(true);
    }
    @Override public void onAuthenticationError(int code,CharSequence msg){
     if(check.signal!=cancel)return;
     if(code!=BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED&&code!=BiometricPrompt.BIOMETRIC_ERROR_CANCELED)
      Toast.makeText(activity,msg,Toast.LENGTH_LONG).show();
     check.finish(false);
    }
   });
  }
 }
 void result(boolean ok){if(legacy)finish(ok);}
 void pause(){resumed=false;}
 void resume(){resumed=true;if(pending!=null)finish(pending);}
 private void finish(boolean ok){
  if(!running())return;
  if(!resumed){pending=ok;return;}
  Runnable next=ok?allowed:declined;
  allowed=declined=null;pending=null;legacy=false;signal=null;
  if(!host.isFinishing()&&!host.isDestroyed())next.run();
 }
 void close(){
  CancellationSignal previous=signal;
  allowed=declined=null;pending=null;legacy=false;signal=null;
  if(previous!=null)previous.cancel();
 }
}
