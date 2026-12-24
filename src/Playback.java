package app.shiguang.local;

/** Pure playback rules. Times are milliseconds. */
final class Playback {
 static int resume(int ms,int duration){
  return ms>=2500&&duration-ms>2500?ms:0;
 }
 static int target(long ms,int duration){
  return (int)Math.max(0,Math.min(ms,(long)duration));
 }
 static float speed(double value){
  for(float rate:new float[]{0.25f,0.5f,0.75f,1f,1.25f,1.5f,1.75f,2f,2.5f,3f})
   if(Math.abs(rate-value)<0.001)return rate;
  return 1f;
 }
 static float clamp(double value,float min,float max){
  if(!Double.isFinite(value))return min;
  return (float)Math.max(min,Math.min(value,max));
 }
 // A second seek only replaces the queued destination, never the in-flight one.
 static final class Seeking{
  private int pending=-1,queued=-1;
  int position(int actual){return queued>=0?queued:pending>=0?pending:actual;}
  boolean busy(){return pending>=0;}
  boolean begin(int target){
   if(busy()){queued=target;return false;}
   pending=target;return true;
  }
  int finish(){
   int next=queued;pending=-1;queued=-1;return next;
  }
 }
 private Playback(){}
}
