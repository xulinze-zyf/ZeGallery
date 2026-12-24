package app.shiguang.local;
public final class PlaybackCheck {
 static void check(boolean condition){if(!condition)throw new AssertionError();}
 public static void main(String[] args){
  check(Playback.target(-500,6000)==0);
  check(Playback.target(Long.MAX_VALUE,3600000)==3600000);
  check(Playback.resume(2499,18000)==0&&Playback.resume(2500,18000)==2500);
  check(Playback.resume(15500,18000)==0&&Playback.resume(11000,18000)==11000);
  check(Playback.speed(0.25)==.25f&&Playback.speed(0.1)==1f);
  check(Playback.speed(1.75)==1.75f&&Playback.speed(0.5)==.5f&&Playback.speed(3)==3f);
  check(Playback.speed(42)==1f&&Playback.speed(Double.NaN)==1f);
  check(Playback.clamp(-0.2,0,1)==0&&Playback.clamp(2,.02f,1)==1);
  Playback.Seeking q=new Playback.Seeking();
  check(!q.busy()&&q.position(123)==123&&q.begin(16300)&&q.busy());
  check(!q.begin(9800)&&!q.begin(11200)&&q.position(200)==11200);
  int next=q.finish();check(next==11200&&!q.busy()&&q.begin(next));
  check(q.finish()==-1&&!q.busy()&&q.position(11800)==11800);
  System.out.println("Native resume boundaries, seek clamping, superseded seeks, rates and control bounds passed");
 }
}
